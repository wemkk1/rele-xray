package com.veyro.vpn.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.veyro.vpn.domain.model.ServerConfig

@Entity(
    tableName = "servers",
    foreignKeys = [
        ForeignKey(
            entity = SubscriptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["subscriptionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("subscriptionId")]
)
data class ServerEntity(
    @PrimaryKey val id: String,
    val subscriptionId: String,
    val name: String,
    val description: String?,
    val protocol: String = "vless",
    val address: String,
    val port: Int,
    val uuid: String,
    val security: String,
    val flow: String?,
    val sni: String?,
    val fingerprint: String?,
    val publicKey: String?,
    val shortId: String?,
    val spiderX: String?,
    val alpnCsv: String,
    val network: String,
    val headerType: String?,
    val path: String?,
    val host: String?,
    val xhttpMode: String?,
    val xhttpExtraJson: String?,
    val fragmentJson: String?,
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
    val rawUri: String,
    val sortOrder: Int,
    val pingMs: Long?
) {
    fun toDomain() = ServerConfig(
        id = id,
        subscriptionId = subscriptionId,
        name = name,
        description = description,
        protocol = protocol,
        address = address,
        port = port,
        uuid = uuid,
        security = security,
        flow = flow,
        sni = sni,
        fingerprint = fingerprint,
        publicKey = publicKey,
        shortId = shortId,
        spiderX = spiderX,
        alpn = if (alpnCsv.isBlank()) emptyList() else alpnCsv.split(","),
        network = network,
        headerType = headerType,
        path = path,
        host = host,
        xhttpMode = xhttpMode,
        xhttpExtraJson = xhttpExtraJson,
        fragmentJson = fragmentJson,
        obfs = obfs,
        obfsPassword = obfsPassword,
        portHopping = portHopping,
        hopInterval = hopInterval,
        brutalUp = brutalUp,
        brutalDown = brutalDown,
        balancerJson = balancerJson,
        rawXrayJson = rawXrayJson,
        nativeConfig = nativeConfig,
        nativeConfigFormat = nativeConfigFormat,
        rawUri = rawUri,
        sortOrder = sortOrder,
        pingMs = pingMs
    )

    companion object {
        fun fromDomain(server: ServerConfig) = ServerEntity(
            id = server.id,
            subscriptionId = server.subscriptionId,
            name = server.name,
            description = server.description,
            protocol = server.protocol,
            address = server.address,
            port = server.port,
            uuid = server.uuid,
            security = server.security,
            flow = server.flow,
            sni = server.sni,
            fingerprint = server.fingerprint,
            publicKey = server.publicKey,
            shortId = server.shortId,
            spiderX = server.spiderX,
            alpnCsv = server.alpn.joinToString(","),
            network = server.network,
            headerType = server.headerType,
            path = server.path,
            host = server.host,
            xhttpMode = server.xhttpMode,
            xhttpExtraJson = server.xhttpExtraJson,
            fragmentJson = server.fragmentJson,
            obfs = server.obfs,
            obfsPassword = server.obfsPassword,
            portHopping = server.portHopping,
            hopInterval = server.hopInterval,
            brutalUp = server.brutalUp,
            brutalDown = server.brutalDown,
            balancerJson = server.balancerJson,
            rawXrayJson = server.rawXrayJson,
            nativeConfig = server.nativeConfig,
            nativeConfigFormat = server.nativeConfigFormat,
            rawUri = server.rawUri,
            sortOrder = server.sortOrder,
            pingMs = server.pingMs
        )
    }
}
