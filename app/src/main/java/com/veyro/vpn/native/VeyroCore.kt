package com.veyro.vpn.native

object VeyroCore {
    init {
        System.loadLibrary("veyro_core")
        initLogger()
    }

    external fun initLogger()

    external fun buildXrayConfig(
        serverJson: String,
        enableTun: Boolean,
        socksPort: Int,
        httpPort: Int,
        apiPort: Int
    ): String

    external fun buildXrayConfigWithRouting(
        serverJson: String,
        enableTun: Boolean,
        socksPort: Int,
        httpPort: Int,
        apiPort: Int,
        bypassRu: Boolean,
        bypassCn: Boolean,
        blockAds: Boolean = false
    ): String

    external fun buildXrayPingConfig(serverJson: String): String

    external fun buildXrayOutboundPingConfig(serverJson: String): String

    external fun buildXrayMultiProbeConfig(serversJson: String, portsJson: String): String

    external fun buildXrayBalancerConfig(
        membersJson: String,
        strategy: String,
        probeUrl: String,
        enableTun: Boolean,
        socksPort: Int,
        httpPort: Int,
        apiPort: Int
    ): String

    external fun buildXrayBalancerConfigWithRouting(
        membersJson: String,
        strategy: String,
        probeUrl: String,
        enableTun: Boolean,
        socksPort: Int,
        httpPort: Int,
        apiPort: Int,
        bypassRu: Boolean,
        bypassCn: Boolean,
        blockAds: Boolean = false
    ): String

    external fun fetchAndParseSubscriptionWithHeaders(
        url: String,
        userAgent: String,
        hwid: String,
        deviceOs: String,
        verOs: String,
        deviceModel: String,
        appVersion: String,
        timeoutSecs: Int = 15
    ): String

    external fun parseSubscriptionText(payload: String): String

    external fun measurePingSocket(
        host: String,
        port: Int,
        mode: String,
        timeoutMs: Int
    ): Long

    external fun measurePingsBatchSocket(
        targetsJson: String,
        mode: String,
        timeoutMs: Int
    ): String

    external fun startTunBridge(tunFd: Int, socksPort: Int): Boolean

    external fun stopTunBridge()

    external fun getTrafficStats(): LongArray
}
