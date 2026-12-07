package com.veyro.vpn.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class ServerConfig(
    val id: String,
    val subscriptionId: String = "",
    val name: String,
    val description: String? = null,
    val protocol: String = "vless",
    val address: String,
    val port: Int,
    val uuid: String,
    val security: String = "none",
    val flow: String? = null,
    val sni: String? = null,
    val fingerprint: String? = null,
    val publicKey: String? = null,
    val shortId: String? = null,
    val spiderX: String? = null,
    val alpn: List<String> = emptyList(),
    val network: String = "tcp",
    val headerType: String? = null,
    val path: String? = null,
    val host: String? = null,
    val xhttpMode: String? = null,
    val xhttpExtraJson: String? = null,
    val fragmentJson: String? = null,
    val obfs: String? = null,
    val obfsPassword: String? = null,
    val portHopping: String? = null,
    val hopInterval: Int? = null,
    val brutalUp: String? = null,
    val brutalDown: String? = null,
    val balancerJson: String? = null,
    val rawXrayJson: String? = null,
    val nativeConfig: String? = null,
    val nativeConfigFormat: String? = null,
    val rawUri: String = "",
    val sortOrder: Int = 0,
    val pingMs: Long? = null
) {
    val isBalancer: Boolean
        get() = protocol.equals("balancer", ignoreCase = true) ||
            protocol.equals("Xray Balancer", ignoreCase = true) ||
            port == 0 ||
            address.equals("balancer", ignoreCase = true)

    val isXrayJsonBalancer: Boolean
        get() = isBalancer && !rawXrayJson.isNullOrBlank()

    val protocolSummary: String
        get() {
            if (isBalancer) {
                return "xray"
            }
            if (protocol.equals("hysteria", ignoreCase = true) ||
                protocol.equals("hysteria2", ignoreCase = true) ||
                protocol.equals("hy2", ignoreCase = true)
            ) {
                return "hysteria2"
            }
            val transport = when {
                network.equals("xhttp", ignoreCase = true) ||
                    network.equals("splithttp", ignoreCase = true) -> "xhttp"
                network.equals("ws", ignoreCase = true) -> "ws"
                network.equals("grpc", ignoreCase = true) -> "grpc"
                network.equals("httpupgrade", ignoreCase = true) -> "httpupgrade"
                network.equals("kcp", ignoreCase = true) -> "kcp"
                else -> null
            }
            val secLower = security.trim().lowercase().takeIf { it.isNotEmpty() && it != "none" }
            val protoLower = protocol.trim().lowercase().ifEmpty { "vless" }
            return buildString {
                append(protoLower)
                if (transport != null) {
                    append(" • ")
                    append(transport)
                }
                if (secLower != null && (transport == null || secLower == "reality")) {
                    append(" • ")
                    append(secLower)
                }
            }
        }

    val displayDescription: String
        get() {
            val desc = description?.trim()
            if (desc.isNullOrBlank()) return protocolSummary
            if (desc.startsWith("VLESS", ignoreCase = true) ||
                desc.startsWith("HYSTERIA", ignoreCase = true) ||
                desc.startsWith("TROJAN", ignoreCase = true) ||
                desc.startsWith("VMESS", ignoreCase = true) ||
                desc.startsWith("SHADOWSOCKS", ignoreCase = true) ||
                desc.startsWith("XRAY", ignoreCase = true)
            ) {
                return protocolSummary
            }
            return desc.lowercase()
        }
}
