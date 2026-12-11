package com.vinedroid.guest

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.net.InetSocketAddress
import java.net.Socket

object VncFrameClient {

    data class RfbHandshakeInfo(
        val protocolBanner: String
    )

    suspend fun probeRfbHandshake(
        host: String = "127.0.0.1",
        port: Int,
        timeoutMs: Int = 1000
    ): Result<RfbHandshakeInfo> = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                socket.soTimeout = timeoutMs
                val input = BufferedInputStream(socket.getInputStream())
                val bannerBytes = ByteArray(12)
                var readTotal = 0
                while (readTotal < bannerBytes.size) {
                    val n = input.read(bannerBytes, readTotal, bannerBytes.size - readTotal)
                    if (n <= 0) break
                    readTotal += n
                }
                val banner = String(bannerBytes, 0, readTotal, Charsets.US_ASCII).trim()
                require(banner.startsWith("RFB ")) {
                    "Unexpected VNC endpoint response: '$banner'"
                }
                RfbHandshakeInfo(protocolBanner = banner)
            }
        }
    }
}
