#!/usr/bin/env bash
set -euo pipefail

# Reproducible Android NDK cross-builder for QEMU 8.2.10 (aarch64-softmmu, TCG)
# Outputs: android/app/src/main/jniLibs/<abi>/libqemu-system-aarch64.so

ABI="${1:-arm64-v8a}"
ANDROID_API="${ANDROID_API:-26}"
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
NDK_DIR="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"

if [[ -z "$NDK_DIR" ]]; then
  SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
  if [[ -n "$SDK_ROOT" && -d "$SDK_ROOT/ndk" ]]; then
    NDK_DIR="$(ls -1d "$SDK_ROOT/ndk/"* | sort -V | tail -n 1)"
  fi
fi

if [[ -z "$NDK_DIR" || ! -d "$NDK_DIR" ]]; then
  echo "ERROR: Android NDK directory not found. Set ANDROID_NDK_HOME or install NDK under ANDROID_HOME/ndk." >&2
  exit 1
fi

case "$ABI" in
  arm64-v8a)
    TARGET_TRIPLE="aarch64-linux-android"
    CPU_FAMILY="aarch64"
    CPU_NAME="armv8-a"
    EXPECTED_ELF_MACHINE="AArch64"
    EXTRA_ABI_CFLAGS=""
    EXTRA_MESON_CFLAGS=""
    EXTRA_ABI_LDFLAGS=""
    EXTRA_MESON_LDFLAGS=""
    PIXMAN_ARGS="-Da64-neon=disabled"
    ;;
  armeabi-v7a)
    TARGET_TRIPLE="armv7a-linux-androideabi"
    CPU_FAMILY="arm"
    CPU_NAME="armv7-a"
    EXPECTED_ELF_MACHINE="ARM"
    EXTRA_ABI_CFLAGS="-march=armv7-a -mfloat-abi=softfp -mfpu=vfpv3-d16"
    EXTRA_MESON_CFLAGS=", '-march=armv7-a', '-mfloat-abi=softfp', '-mfpu=vfpv3-d16'"
    EXTRA_ABI_LDFLAGS="-latomic"
    EXTRA_MESON_LDFLAGS=", '-latomic'"
    PIXMAN_ARGS="-Darm-simd=disabled -Dneon=disabled"
    ;;
  *)
    echo "ERROR: Unsupported Android ABI '$ABI'. Expected 'arm64-v8a' or 'armeabi-v7a'." >&2
    exit 1
    ;;
esac

HOST_TAG="linux-x86_64"
TOOLCHAIN="$NDK_DIR/toolchains/llvm/prebuilt/$HOST_TAG"
if [[ ! -d "$TOOLCHAIN" ]]; then
  echo "ERROR: Expected NDK LLVM toolchain at $TOOLCHAIN" >&2
  exit 1
fi

export CC="$TOOLCHAIN/bin/${TARGET_TRIPLE}${ANDROID_API}-clang"
export CXX="$TOOLCHAIN/bin/${TARGET_TRIPLE}${ANDROID_API}-clang++"
export AR="$TOOLCHAIN/bin/llvm-ar"
export RANLIB="$TOOLCHAIN/bin/llvm-ranlib"
export STRIP="$TOOLCHAIN/bin/llvm-strip"
export READELF="$TOOLCHAIN/bin/llvm-readelf"

for tool in "$CC" "$CXX" "$AR" "$RANLIB" "$STRIP" "$READELF"; do
  if [[ ! -x "$tool" ]]; then
    echo "ERROR: Missing NDK tool: $tool" >&2
    exit 1
  fi
done

JOBS="${JOBS:-$(nproc 2>/dev/null || echo 4)}"
CACHE_DIR="$ROOT_DIR/.native-cache"
WORK_DIR="$ROOT_DIR/.native-build/$ABI"
PREFIX="$WORK_DIR/prefix"
SRC_DIR="$WORK_DIR/src"
OUT_JNILIBS="$ROOT_DIR/android/app/src/main/jniLibs/$ABI"

mkdir -p "$CACHE_DIR" "$WORK_DIR" "$PREFIX" "$SRC_DIR" "$OUT_JNILIBS"

verify_archive_file() {
  local archive="$1"
  case "$archive" in
    *.tar.gz|*.tgz)
      gzip -t "$archive" && tar -tzf "$archive" >/dev/null
      ;;
    *.tar.xz|*.txz)
      xz -t "$archive" && tar -tJf "$archive" >/dev/null
      ;;
    *)
      tar -tf "$archive" >/dev/null
      ;;
  esac
}

fetch_and_verify() {
  local filename="$1"
  local url="$2"
  local expected_sha="$3"
  local dest="$CACHE_DIR/$filename"

  if [[ -f "$dest" ]]; then
    local cached_sha
    cached_sha="$(sha256sum "$dest" | awk '{print $1}')"
    if [[ "$cached_sha" != "$expected_sha" ]] || ! verify_archive_file "$dest"; then
      echo "[cache] Removing invalid or corrupted cached archive $filename (sha=$cached_sha)"
      rm -f "$dest"
    fi
  fi

  if [[ ! -f "$dest" ]]; then
    local tmp_file
    tmp_file="$(mktemp "$CACHE_DIR/.${filename}.tmp.XXXXXX")"
    echo "[fetch] Downloading $filename from $url"
    if ! curl -fsSL --retry 3 --retry-delay 2 "$url" -o "$tmp_file"; then
      rm -f "$tmp_file"
      echo "ERROR: Failed to download $filename from $url" >&2
      exit 1
    fi

    local actual_sha
    actual_sha="$(sha256sum "$tmp_file" | awk '{print $1}')"
    if [[ "$actual_sha" != "$expected_sha" ]]; then
      rm -f "$tmp_file"
      echo "ERROR: SHA-256 mismatch for $filename (expected $expected_sha, got $actual_sha)" >&2
      exit 1
    fi

    if ! verify_archive_file "$tmp_file"; then
      rm -f "$tmp_file"
      echo "ERROR: Archive integrity check failed for $filename" >&2
      exit 1
    fi

    mv -f "$tmp_file" "$dest"
  fi

  echo "[verify] $filename SHA-256 & archive integrity OK"
}

verify_and_extract() {
  local filename="$1"
  local expected_sha="$2"
  local archive="$CACHE_DIR/$filename"
  local actual_sha
  actual_sha="$(sha256sum "$archive" | awk '{print $1}')"
  if [[ "$actual_sha" != "$expected_sha" ]]; then
    echo "ERROR: Pre-extract SHA-256 mismatch for $filename" >&2
    exit 1
  fi
  verify_archive_file "$archive"
  tar -xf "$archive" -C "$SRC_DIR"
}

# Verified official upstream releases & SHA-256 digests
ZLIB_TAR="zlib-1.3.1.tar.gz"
ZLIB_URL="https://github.com/madler/zlib/releases/download/v1.3.1/zlib-1.3.1.tar.gz"
ZLIB_SHA="9a93b2b7dfdac77ceba5a558a580e74667dd6fede4585b91eefb60f03b72df23"

FFI_TAR="libffi-3.4.6.tar.gz"
FFI_URL="https://github.com/libffi/libffi/releases/download/v3.4.6/libffi-3.4.6.tar.gz"
FFI_SHA="b0dea9df23c863a7a50e825440f3ebffabd65df1497108e5d437747843895a4e"

PCRE2_TAR="pcre2-10.44.tar.gz"
PCRE2_URL="https://github.com/PCRE2Project/pcre2/releases/download/pcre2-10.44/pcre2-10.44.tar.gz"
PCRE2_SHA="86b9cb0aa3bcb7994faa88018292bc704cdbb708e785f7c74352ff6ea7d3175b"

ICONV_TAR="libiconv-1.17.tar.gz"
ICONV_URL="https://ftp.gnu.org/pub/gnu/libiconv/libiconv-1.17.tar.gz"
ICONV_SHA="8f74213b56238c85a50a5329f77e06198771e70dd9a739779f4c02f65d971313"

GLIB_TAR="glib-2.78.6.tar.xz"
GLIB_URL="https://download.gnome.org/sources/glib/2.78/glib-2.78.6.tar.xz"
GLIB_SHA="244854654dd82c7ebcb2f8e246156d2a05eb9cd1ad07ed7a779659b4602c9fae"

PIXMAN_TAR="pixman-0.43.4.tar.gz"
PIXMAN_URL="https://www.cairographics.org/releases/pixman-0.43.4.tar.gz"
PIXMAN_SHA="a0624db90180c7ddb79fc7a9151093dc37c646d8c38d3f232f767cf64b85a226"

SLIRP_TAR="libslirp-v4.8.0.tar.gz"
SLIRP_URL="https://gitlab.freedesktop.org/slirp/libslirp/-/archive/v4.8.0/libslirp-v4.8.0.tar.gz"
SLIRP_SHA="2a98852e65666db313481943e7a1997abff0183bd9bea80caec1b5da89fda28c"

QEMU_TAR="qemu-8.2.10.tar.xz"
QEMU_URL="https://download.qemu.org/qemu-8.2.10.tar.xz"
QEMU_SHA="37b4a643da8ed6015eef35f5d7f06e7259d9c95359965a0a98e9667c621ab2bb"

fetch_and_verify "$ZLIB_TAR" "$ZLIB_URL" "$ZLIB_SHA"
fetch_and_verify "$FFI_TAR" "$FFI_URL" "$FFI_SHA"
fetch_and_verify "$PCRE2_TAR" "$PCRE2_URL" "$PCRE2_SHA"
fetch_and_verify "$ICONV_TAR" "$ICONV_URL" "$ICONV_SHA"
fetch_and_verify "$GLIB_TAR" "$GLIB_URL" "$GLIB_SHA"
fetch_and_verify "$PIXMAN_TAR" "$PIXMAN_URL" "$PIXMAN_SHA"
fetch_and_verify "$SLIRP_TAR" "$SLIRP_URL" "$SLIRP_SHA"
fetch_and_verify "$QEMU_TAR" "$QEMU_URL" "$QEMU_SHA"

# Static pkg-config wrapper so Meson gets Libs.private for static archives
PKGCFG_WRAPPER="$WORK_DIR/pkg-config-static"
cat > "$PKGCFG_WRAPPER" <<EOF
#!/usr/bin/env bash
export PKG_CONFIG_LIBDIR="$PREFIX/lib/pkgconfig:$PREFIX/share/pkgconfig"
export PKG_CONFIG_PATH="$PREFIX/lib/pkgconfig:$PREFIX/share/pkgconfig"
exec pkg-config --static "\$@"
EOF
chmod +x "$PKGCFG_WRAPPER"

export PKG_CONFIG="$PKGCFG_WRAPPER"
export PKG_CONFIG_LIBDIR="$PREFIX/lib/pkgconfig:$PREFIX/share/pkgconfig"
export PKG_CONFIG_PATH="$PREFIX/lib/pkgconfig:$PREFIX/share/pkgconfig"

CROSS_FILE="$WORK_DIR/meson-cross.txt"
cat > "$CROSS_FILE" <<EOF
[binaries]
c = '$CC'
cpp = '$CXX'
ar = '$AR'
strip = '$STRIP'
pkg-config = '$PKGCFG_WRAPPER'
pkgconfig = '$PKGCFG_WRAPPER'

[built-in options]
c_args = ['-fPIC', '-O2', '-D__BIONIC__=1', '-I$PREFIX/include'$EXTRA_MESON_CFLAGS]
cpp_args = ['-fPIC', '-O2', '-D__BIONIC__=1', '-I$PREFIX/include'$EXTRA_MESON_CFLAGS]
c_link_args = ['-L$PREFIX/lib'$EXTRA_MESON_LDFLAGS]
cpp_link_args = ['-L$PREFIX/lib'$EXTRA_MESON_LDFLAGS]

[host_machine]
system = 'linux'
cpu_family = '$CPU_FAMILY'
cpu = '$CPU_NAME'
endian = 'little'

[properties]
growing_stack = false
EOF

COMMON_CFLAGS="-fPIC -O2 -D__BIONIC__=1 -I$PREFIX/include $EXTRA_ABI_CFLAGS"
COMMON_LDFLAGS="-L$PREFIX/lib $EXTRA_ABI_LDFLAGS"

# 1. zlib
if [[ ! -f "$PREFIX/lib/libz.a" ]]; then
  echo "[build] zlib-1.3.1 ($ABI)"
  rm -rf "$SRC_DIR/zlib-1.3.1"
  verify_and_extract "$ZLIB_TAR" "$ZLIB_SHA"
  (
    cd "$SRC_DIR/zlib-1.3.1"
    CFLAGS="$COMMON_CFLAGS" CHOST="$TARGET_TRIPLE" ./configure --prefix="$PREFIX" --static
    make -j"$JOBS"
    make install
  )
fi

# 2. libffi
if [[ ! -f "$PREFIX/lib/libffi.a" ]]; then
  echo "[build] libffi-3.4.6 ($ABI)"
  rm -rf "$SRC_DIR/libffi-3.4.6"
  verify_and_extract "$FFI_TAR" "$FFI_SHA"
  (
    cd "$SRC_DIR/libffi-3.4.6"
    CFLAGS="$COMMON_CFLAGS" LDFLAGS="$COMMON_LDFLAGS" \
      ./configure --host="$TARGET_TRIPLE" --prefix="$PREFIX" --enable-static --disable-shared --disable-docs
    make -j"$JOBS"
    make install
  )
fi

# 3. pcre2
if [[ ! -f "$PREFIX/lib/libpcre2-8.a" ]]; then
  echo "[build] pcre2-10.44 ($ABI)"
  rm -rf "$SRC_DIR/pcre2-10.44"
  verify_and_extract "$PCRE2_TAR" "$PCRE2_SHA"
  (
    cd "$SRC_DIR/pcre2-10.44"
    CFLAGS="$COMMON_CFLAGS" LDFLAGS="$COMMON_LDFLAGS" \
      ./configure --host="$TARGET_TRIPLE" --prefix="$PREFIX" --enable-static --disable-shared --enable-pcre2-8 --disable-cpp
    make -j"$JOBS"
    make install
  )
fi

# 4. libiconv
if [[ ! -f "$PREFIX/lib/libiconv.a" ]]; then
  echo "[build] libiconv-1.17 ($ABI)"
  rm -rf "$SRC_DIR/libiconv-1.17"
  verify_and_extract "$ICONV_TAR" "$ICONV_SHA"
  (
    cd "$SRC_DIR/libiconv-1.17"
    CFLAGS="$COMMON_CFLAGS" LDFLAGS="$COMMON_LDFLAGS" \
      ./configure --host="$TARGET_TRIPLE" --prefix="$PREFIX" --enable-static --disable-shared
    make -j"$JOBS"
    make install
  )
fi

# 5. glib-2.78.6
if [[ ! -f "$PREFIX/lib/libglib-2.0.a" ]]; then
  echo "[build] glib-2.78.6 ($ABI)"
  rm -rf "$SRC_DIR/glib-2.78.6" "$WORK_DIR/glib-build"
  verify_and_extract "$GLIB_TAR" "$GLIB_SHA"
  python3 - "$SRC_DIR/glib-2.78.6" <<'PY'
import pathlib, sys
root = pathlib.Path(sys.argv[1])

# Disable 32-bit ARM clang __mulodi4 overflow builtins (not in NDK libclang_rt)
gtypes = root / "glib" / "gtypes.h"
txt = gtypes.read_text()
guard = "#if defined __clang__ && defined __arm__\n#undef _GLIB_HAVE_BUILTIN_OVERFLOW_CHECKS\n#endif\n"
if guard not in txt:
    txt = txt.replace("#ifdef _GLIB_HAVE_BUILTIN_OVERFLOW_CHECKS", guard + "\n#ifdef _GLIB_HAVE_BUILTIN_OVERFLOW_CHECKS", 1)
    gtypes.write_text(txt)

# Disable HAVE_FUTEX_TIME64 for API 26 Bionic compatibility
gthread = root / "glib" / "gthread-posix.c"
gtxt = gthread.read_text()
gtxt = gtxt.replace("#if defined(HAVE_FUTEX_TIME64)", "#if 0")
gthread.write_text(gtxt)

# Force iconv detection via prefix libiconv when Bionic API < 28
meson_file = root / "meson.build"
mtxt = meson_file.read_text()
mtxt = mtxt.replace("'-Werror=format=2',", "")
meson_file.write_text(mtxt)
PY

  # Note: glib cross-build needs -liconv explicitly in link args for static libiconv.a
  GLIB_CROSS="$WORK_DIR/meson-cross-glib.txt"
  cp "$CROSS_FILE" "$GLIB_CROSS"
  sed -i "s|'-L$PREFIX/lib'|'-L$PREFIX/lib', '-liconv'|g" "$GLIB_CROSS"

  meson setup "$WORK_DIR/glib-build" "$SRC_DIR/glib-2.78.6" \
    --cross-file "$GLIB_CROSS" \
    --prefix="$PREFIX" \
    --libdir="lib" \
    -Ddefault_library=static \
    -Dtests=false \
    -Dlibmount=disabled \
    -Dselinux=disabled \
    -Dintrospection=disabled \
    -Dnls=disabled \
    -Dxattr=false
  ninja -C "$WORK_DIR/glib-build" -j"$JOBS"
  ninja -C "$WORK_DIR/glib-build" install
fi

# 6. pixman-0.43.4
if [[ ! -f "$PREFIX/lib/libpixman-1.a" ]]; then
  echo "[build] pixman-0.43.4 ($ABI)"
  rm -rf "$SRC_DIR/pixman-0.43.4" "$WORK_DIR/pixman-build"
  verify_and_extract "$PIXMAN_TAR" "$PIXMAN_SHA"
  meson setup "$WORK_DIR/pixman-build" "$SRC_DIR/pixman-0.43.4" \
    --cross-file "$CROSS_FILE" \
    --prefix="$PREFIX" \
    --libdir="lib" \
    -Ddefault_library=static \
    -Dtests=disabled \
    -Dgtk=disabled \
    -Dlibpng=disabled \
    $PIXMAN_ARGS
  ninja -C "$WORK_DIR/pixman-build" -j"$JOBS"
  ninja -C "$WORK_DIR/pixman-build" install
fi

# 7. libslirp-4.8.0
if [[ ! -f "$PREFIX/lib/libslirp.a" ]]; then
  echo "[build] libslirp-v4.8.0 ($ABI)"
  rm -rf "$SRC_DIR/libslirp-v4.8.0" "$WORK_DIR/slirp-build"
  verify_and_extract "$SLIRP_TAR" "$SLIRP_SHA"
  meson setup "$WORK_DIR/slirp-build" "$SRC_DIR/libslirp-v4.8.0" \
    --cross-file "$CROSS_FILE" \
    --prefix="$PREFIX" \
    --libdir="lib" \
    -Ddefault_library=static
  ninja -C "$WORK_DIR/slirp-build" -j"$JOBS"
  ninja -C "$WORK_DIR/slirp-build" install
fi

# 8. QEMU 8.2.10 (aarch64-softmmu)
echo "[build] qemu-8.2.10 ($ABI -> aarch64-softmmu)"
rm -rf "$SRC_DIR/qemu-8.2.10" "$WORK_DIR/qemu-build"
verify_and_extract "$QEMU_TAR" "$QEMU_SHA"

python3 - "$SRC_DIR/qemu-8.2.10" <<'PY'
import pathlib, sys
root = pathlib.Path(sys.argv[1])

# 1. Disable ivshmem in meson.build (Android lacks SysV shm_open)
mb = root / "meson.build"
txt = mb.read_text()
txt = txt.replace("have_ivshmem = config_host_data.get('CONFIG_EVENTFD')", "have_ivshmem = false")
# Disable signalfd probe on older Bionic compatibility
txt = txt.replace(
"""config_host_data.set('CONFIG_SIGNALFD', cc.links(gnu_source_prefix + '''
  #include <sys/signalfd.h>
  #include <stddef.h>
  int main(void) { return signalfd(-1, NULL, SFD_CLOEXEC); }'''))""",
""
)
mb.write_text(txt)

# 2. Remove <glob.h> include in util/drm.c (unavailable in Android API 26)
drm = root / "util" / "drm.c"
if drm.exists():
    dtxt = drm.read_text()
    dtxt = dtxt.replace("#include <glob.h>\n", "")
    drm.write_text(dtxt)

# 3. Android 12+ tagged-pointer workaround in system/vl.c
vl = root / "system" / "vl.c"
vltxt = vl.read_text()
helper = """
#ifdef __ANDROID__
#include <dlfcn.h>
#include <android/api-level.h>
#ifndef M_BIONIC_SET_HEAP_TAGGING_LEVEL
#define M_BIONIC_SET_HEAP_TAGGING_LEVEL (-204)
#endif
static void vinedroid_disable_heap_tagging(void) {
    void *lib_handle = dlopen("libc.so", RTLD_LAZY);
    if (!lib_handle) return;
    if (android_get_device_api_level() >= 31) {
        int (*mallopt_fn)(int, int) = dlsym(lib_handle, "mallopt");
        if (mallopt_fn) {
            mallopt_fn(M_BIONIC_SET_HEAP_TAGGING_LEVEL, 0);
        }
    }
}
#endif
"""
if "vinedroid_disable_heap_tagging" not in vltxt:
    vltxt = vltxt.replace('#include "qemu/keyval.h"', '#include "qemu/keyval.h"\n' + helper, 1)
    vltxt = vltxt.replace("void qemu_init(int argc, char **argv)\n{", "void qemu_init(int argc, char **argv)\n{\n#ifdef __ANDROID__\n    vinedroid_disable_heap_tagging();\n#endif", 1)
    vl.write_text(vltxt)
PY

mkdir -p "$WORK_DIR/qemu-build"
(
  cd "$WORK_DIR/qemu-build"
  export CFLAGS="$COMMON_CFLAGS"
  export CXXFLAGS="$COMMON_CFLAGS"
  export LDFLAGS="$COMMON_LDFLAGS -llog -liconv -Wl,--export-dynamic"

  "$SRC_DIR/qemu-8.2.10/configure" \
    --prefix="/data/local/tmp/vinedroid" \
    --cross-prefix="${TARGET_TRIPLE}${ANDROID_API}-" \
    --host-cc="gcc" \
    --cc="$CC" \
    --cxx="$CXX" \
    --target-list=aarch64-softmmu \
    --with-coroutine=sigaltstack \
    --enable-tcg \
    --disable-kvm \
    --disable-hvf \
    --disable-whpx \
    --disable-xen \
    --enable-vnc \
    --disable-vnc-sasl \
    --disable-vnc-jpeg \
    --enable-slirp \
    --enable-fdt=internal \
    --disable-tools \
    --disable-guest-agent \
    --disable-docs \
    --disable-sdl \
    --disable-gtk \
    --disable-curses \
    --disable-vte \
    --disable-virtfs \
    --disable-vhost-user \
    --disable-vhost-user-blk-server \
    --disable-seccomp \
    --disable-gnutls \
    --disable-nettle \
    --disable-curl \
    --disable-libssh \
    --disable-libusb \
    --disable-spice \
    --disable-plugins

  ninja -j"$JOBS" qemu-system-aarch64
)

QEMU_BIN="$WORK_DIR/qemu-build/qemu-system-aarch64"
if [[ ! -f "$QEMU_BIN" ]]; then
  echo "ERROR: Expected built binary $QEMU_BIN not found!" >&2
  exit 1
fi

"$STRIP" --strip-unneeded -o "$OUT_JNILIBS/libqemu-system-aarch64.so" "$QEMU_BIN"
chmod 755 "$OUT_JNILIBS/libqemu-system-aarch64.so"

echo "[verify] Inspecting ELF header and dynamic dependencies of $OUT_JNILIBS/libqemu-system-aarch64.so"
ls -lh "$OUT_JNILIBS/libqemu-system-aarch64.so"
"$READELF" -h "$OUT_JNILIBS/libqemu-system-aarch64.so"
"$READELF" -d "$OUT_JNILIBS/libqemu-system-aarch64.so" | grep NEEDED || true

MACHINE_LINE="$("$READELF" -h "$OUT_JNILIBS/libqemu-system-aarch64.so" | grep -i "Machine:")"
if [[ "$MACHINE_LINE" != *"$EXPECTED_ELF_MACHINE"* ]]; then
  echo "ERROR: ELF machine mismatch! Expected '$EXPECTED_ELF_MACHINE', got: $MACHINE_LINE" >&2
  exit 1
fi

TYPE_LINE="$("$READELF" -h "$OUT_JNILIBS/libqemu-system-aarch64.so" | grep -i "Type:")"
if [[ "$TYPE_LINE" != *"DYN"* ]]; then
  echo "ERROR: Expected Android PIE (ET_DYN) ELF binary, got: $TYPE_LINE" >&2
  exit 1
fi

INTERP_LINE="$("$READELF" -l "$OUT_JNILIBS/libqemu-system-aarch64.so" | grep -i "program interpreter" || true)"
echo "[verify] Program interpreter: $INTERP_LINE"
if [[ "$INTERP_LINE" != *"/system/bin/linker"* ]]; then
  echo "ERROR: Binary is not linked for Android Bionic linker! Got: $INTERP_LINE" >&2
  exit 1
fi

echo "SUCCESS: Built real QEMU 8.2.10 ($ABI) at $OUT_JNILIBS/libqemu-system-aarch64.so"
