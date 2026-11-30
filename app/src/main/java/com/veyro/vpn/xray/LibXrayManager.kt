package com.veyro.vpn.xray

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import libXray.DialerController
import libXray.LibXray

object LibXrayManager {

    private const val API_VERSION = 3L
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Serializable
    private data class InvokeRequest(
        val apiVersion: Long = API_VERSION,
        val method: String,
        val payload: JsonElement? = null
    )

    @Serializable
    private data class PingBatchItem(
        val xrayJson: String,
        val outboundTag: String = "proxy"
    )

    @Serializable
    private data class PingBatchPayload(
        val configs: List<PingBatchItem>,
        val timeout: Int,
        val url: String,
        val warm: Boolean = false
    )

    fun registerDialer(protectFn: (Int) -> Boolean): DialerController {
        val controller = DialerController { fd -> protectFn(fd.toInt()) }
        LibXray.registerDialerController(controller)
        return controller
    }

    fun unregisterDialer() {
        runCatching {
            LibXray.registerDialerController(DialerController { true })
        }
    }

    fun setDns(controller: DialerController, dnsServer: String = "1.1.1.1:53") {
        runCatching {
            LibXray.setDNS(controller, dnsServer)
        }
    }

    fun resetDns() {
        runCatching {
            LibXray.resetDNS()
        }
    }

    fun getXrayVersion(): String {
        return runCatching {
            val data = invoke("xrayVersion")
            val version = data?.get("version")?.jsonPrimitive?.content ?: "26.11.9"
            "Xray-core $version"
        }.getOrElse { "Xray-core 26.11.9" }
    }

    fun runXray(xrayJson: String) {
        val payload = buildJsonObject {
            put("xrayJson", xrayJson)
        }
        invoke("runXray", payload)
    }

    fun stopXray() {
        runCatching {
            invoke("stopXray")
        }
    }

    fun isRunning(): Boolean {
        return runCatching {
            val data = invoke("getXrayState")
            data?.get("running")?.jsonPrimitive?.booleanOrNull ?: false
        }.getOrDefault(false)
    }

    fun pingBatch(
        xrayConfigs: List<String>,
        timeoutMs: Int,
        url: String
    ): List<Long> {
        if (xrayConfigs.isEmpty()) return emptyList()
        val timeoutSeconds = ((timeoutMs + 999) / 1000).coerceIn(1, 30)
        val payloadObj = json.encodeToJsonElement(
            PingBatchPayload.serializer(),
            PingBatchPayload(
                configs = xrayConfigs.map { PingBatchItem(xrayJson = it, outboundTag = "proxy") },
                timeout = timeoutSeconds,
                url = url.ifBlank { "https://www.gstatic.com/generate_204" }
            )
        )
        return runCatching {
            val data = invoke("pingBatch", payloadObj)
            val results = data?.get("results")?.jsonArray ?: return emptyList()
            results.map { elem ->
                val obj = elem.jsonObject
                val ok = obj["success"]?.jsonPrimitive?.booleanOrNull ?: false
                val delay = obj["delay"]?.jsonPrimitive?.longOrNull ?: -1L
                if (ok && delay >= 0L) delay.coerceAtLeast(1L) else -1L
            }
        }.getOrElse { emptyList() }
    }

    private fun invoke(method: String, payload: JsonElement? = null): JsonObject? {
        val reqJson = json.encodeToString(
            InvokeRequest(
                apiVersion = API_VERSION,
                method = method,
                payload = payload
            )
        )
        val rawResp = LibXray.invoke(reqJson)
        val root = json.parseToJsonElement(rawResp).jsonObject
        val success = root["success"]?.jsonPrimitive?.booleanOrNull ?: false
        if (!success) {
            val err = root["error"]?.jsonPrimitive?.content ?: "LibXray invoke failed ($method)"
            throw IllegalStateException(err)
        }
        return root["data"] as? JsonObject
    }
}
