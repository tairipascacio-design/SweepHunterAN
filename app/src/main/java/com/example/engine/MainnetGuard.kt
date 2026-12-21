package com.example.engine

import java.net.URI

/**
 * Parámetros deterministas bloqueados exclusivamente a Hyperliquid L1 Mainnet.
 * Testnet estrictamente prohibido (fail-closed).
 */
object MainnetGuard {
    const val INFO_URL = "https://api.hyperliquid.xyz/info"
    const val EXCHANGE_URL = "https://api.hyperliquid.xyz/exchange"
    const val WS_URL = "wss://api.hyperliquid.xyz/ws"
    const val ALLOWED_HOST = "api.hyperliquid.xyz"
    const val STANDALONE_CMD = "MODE=PAPER HL_NETWORK=mainnet node index.js"

    val ALLOWED_INTERVALS = listOf("1m", "5m", "15m", "1h")

    fun assertMainnetUrl(url: String): String {
        val host = URI(url).host
        require(host == ALLOWED_HOST) {
            "[FAIL-CLOSED] Host \"$host\" bloqueado. Solo se permite $ALLOWED_HOST (Mainnet)."
        }
        return url
    }
}
