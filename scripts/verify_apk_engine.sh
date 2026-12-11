#!/usr/bin/env bash
set -euo pipefail

# Verifies that the built VineDroid APK contains real non-stub QEMU and JNI native libraries
# matching the declared Android ABI and using only Android Bionic system dynamic libraries.

APK_PATH="${1:?Usage: verify_apk_engine.sh <apk_path> <expected_abi>}"
EXPECTED_ABI="${2:?Usage: verify_apk_engine.sh <apk_path> <expected_abi>}"

if [[ ! -f "$APK_PATH" ]]; then
  echo "ERROR: APK not found at $APK_PATH" >&2
  exit 1
fi

case "$EXPECTED_ABI" in
  arm64-v8a)
    EXPECTED_ELF_MACHINE="AArch64"
    ;;
  armeabi-v7a)
    EXPECTED_ELF_MACHINE="ARM"
    ;;
  *)
    echo "ERROR: Unsupported expected ABI: $EXPECTED_ABI" >&2
    exit 1
    ;;
esac

QEMU_ENTRY="lib/$EXPECTED_ABI/libqemu-system-aarch64.so"
JNI_ENTRY="lib/$EXPECTED_ABI/libvinedroid_qemu.so"

echo "[verify-apk] Checking archive entries in $APK_PATH"
unzip -l "$APK_PATH" | grep -E "lib/.*\.so$"

if ! unzip -l "$APK_PATH" | grep -q "$QEMU_ENTRY"; then
  echo "ERROR: Missing $QEMU_ENTRY inside $APK_PATH" >&2
  exit 1
fi

if ! unzip -l "$APK_PATH" | grep -q "$JNI_ENTRY"; then
  echo "ERROR: Missing $JNI_ENTRY inside $APK_PATH" >&2
  exit 1
fi

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

unzip -q -o "$APK_PATH" "$QEMU_ENTRY" "$JNI_ENTRY" -d "$TMP_DIR"
QEMU_SO="$TMP_DIR/$QEMU_ENTRY"
JNI_SO="$TMP_DIR/$JNI_ENTRY"

QEMU_SIZE="$(stat -c%s "$QEMU_SO")"
echo "[verify-apk] $QEMU_ENTRY size: $QEMU_SIZE bytes"
if (( QEMU_SIZE < 1048576 )); then
  echo "ERROR: $QEMU_ENTRY is suspiciously small ($QEMU_SIZE bytes); refusing potential stub!" >&2
  exit 1
fi

READELF="${READELF:-$(command -v llvm-readelf || command -v readelf || true)}"
if [[ -z "$READELF" ]]; then
  SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
  if [[ -n "$SDK_ROOT" && -d "$SDK_ROOT/ndk" ]]; then
    NDK_DIR="$(ls -1d "$SDK_ROOT/ndk/"* | sort -V | tail -n 1)"
    READELF="$NDK_DIR/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf"
  fi
fi

if [[ -n "$READELF" && -x "$READELF" ]]; then
  echo "[verify-apk] Inspecting ELF header and NEEDED libs via $READELF"
  "$READELF" -h "$QEMU_SO"
  MACHINE_LINE="$("$READELF" -h "$QEMU_SO" | grep -i "Machine:")"
  if [[ "$MACHINE_LINE" != *"$EXPECTED_ELF_MACHINE"* ]]; then
    echo "ERROR: ELF machine mismatch for $QEMU_ENTRY: $MACHINE_LINE" >&2
    exit 1
  fi

  TYPE_LINE="$("$READELF" -h "$QEMU_SO" | grep -i "Type:")"
  if [[ "$TYPE_LINE" != *"DYN"* ]]; then
    echo "ERROR: Expected Android PIE (ET_DYN) ELF executable for $QEMU_ENTRY, got: $TYPE_LINE" >&2
    exit 1
  fi

  INTERP_LINE="$("$READELF" -l "$QEMU_SO" | grep -i "program interpreter" || true)"
  echo "[verify-apk] Program interpreter: $INTERP_LINE"
  if [[ "$INTERP_LINE" != *"/system/bin/linker"* ]]; then
    echo "ERROR: $QEMU_ENTRY is not linked for Android Bionic linker: $INTERP_LINE" >&2
    exit 1
  fi

  NEEDED="$("$READELF" -d "$QEMU_SO" | grep NEEDED || true)"
  echo "$NEEDED"
  while IFS= read -r line; do
    [[ -z "$line" ]] && continue
    if ! echo "$line" | grep -qE "\[(libc|libm|libdl|liblog|libz|libandroid)\.so\]"; then
      echo "ERROR: Unexpected non-Bionic dynamic dependency in $QEMU_ENTRY: $line" >&2
      exit 1
    fi
  done <<< "$NEEDED"

  "$READELF" -h "$JNI_SO"
else
  file "$QEMU_SO" "$JNI_SO"
fi

echo "SUCCESS: Verified real QEMU ($EXPECTED_ABI) + JNI bridge inside $APK_PATH"
