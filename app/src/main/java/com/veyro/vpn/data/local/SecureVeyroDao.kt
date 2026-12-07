package com.veyro.vpn.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SimpleSQLiteQuery
import com.veyro.vpn.data.local.dao.VeyroDao
import com.veyro.vpn.data.local.entity.ServerEntity
import com.veyro.vpn.data.local.entity.SubscriptionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.net.URI

internal class SecureVeyroDao(private val raw: VeyroDao) : VeyroDao by raw {
    override fun observeSubscriptions() =
        raw.observeSubscriptions().map { rows -> rows.map { it.protect(false) } }.flowOn(Dispatchers.IO)
    override fun observeServers() =
        raw.observeServers().map { rows -> rows.map { it.protect(false) } }.flowOn(Dispatchers.IO)
    override suspend fun getAllSubscriptions() = raw.getAllSubscriptions().map { it.protect(false) }
    override suspend fun getSubscriptionById(id: String) = raw.getSubscriptionById(id)?.protect(false)
    override suspend fun getAllServers() = raw.getAllServers().map { it.protect(false) }
    override suspend fun getServersBySubscription(subscriptionId: String) =
        raw.getServersBySubscription(subscriptionId).map { it.protect(false) }
    override suspend fun getServerById(id: String) = raw.getServerById(id)?.protect(false)
    override suspend fun insertSubscription(subscription: SubscriptionEntity) = raw.insertSubscription(subscription.protect(true))
    override suspend fun updateSubscription(subscription: SubscriptionEntity) = raw.updateSubscription(subscription.protect(true))
    override suspend fun insertServers(servers: List<ServerEntity>) = raw.insertServers(servers.map { it.protect(true) })
    override suspend fun replaceSubscriptionServers(subscription: SubscriptionEntity, servers: List<ServerEntity>) =
        raw.replaceSubscriptionServers(subscription.protect(true), servers.map { it.protect(true) })
}

private fun transform(value: String, table: String, column: String, id: String, encrypt: Boolean): String {
    val context = "$table/$column/$id"
    val crypto = CredentialKeys.database
    return if (encrypt) crypto.encrypt(value, context) else crypto.decrypt(value, context)
}

private fun ServerEntity.protect(encrypt: Boolean): ServerEntity {
    fun apply(column: String, value: String?) = value?.let { transform(it, "servers", column, id, encrypt) }
    return copy(
        uuid = checkNotNull(apply("uuid", uuid)),
        rawUri = checkNotNull(apply("rawUri", rawUri)),
        rawXrayJson = apply("rawXrayJson", rawXrayJson),
        nativeConfig = apply("nativeConfig", nativeConfig),
        obfsPassword = apply("obfsPassword", obfsPassword),
        shortId = apply("shortId", shortId),
        path = apply("path", path),
        spiderX = apply("spiderX", spiderX),
        xhttpExtraJson = apply("xhttpExtraJson", xhttpExtraJson),
        balancerJson = apply("balancerJson", balancerJson)
    )
}

private fun SubscriptionEntity.protect(encrypt: Boolean): SubscriptionEntity {
    fun apply(column: String, value: String?) = value?.let { transform(it, "subscriptions", column, id, encrypt) }
    return copy(
        url = checkNotNull(apply("url", url)),
        profileWebPageUrl = apply("profileWebPageUrl", profileWebPageUrl),
        supportUrl = apply("supportUrl", supportUrl)
    )
}

internal fun subscriptionDisplayHost(url: String): String =
    runCatching { URI(url).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Subscription"

internal fun checkpointCredentialWal(database: SupportSQLiteDatabase): Boolean =
    database.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() && it.getInt(0) == 0 }

/** Invoked by Room inside its schema upgrade transaction. */
internal fun migrateCredentials(database: SupportSQLiteDatabase) {
    CredentialKeys.prepareDatabaseKey()
    database.query("PRAGMA secure_delete=ON").use { it.moveToFirst() }
    val fieldsByTable = mapOf(
        "servers" to listOf("uuid", "rawUri", "rawXrayJson", "obfsPassword", "shortId", "path", "spiderX", "xhttpExtraJson", "balancerJson"),
        "subscriptions" to listOf("url", "profileWebPageUrl", "supportUrl")
    )
    for ((table, fields) in fieldsByTable) {
        var afterId: String? = null
        while (true) {
            val filter = if (afterId == null) "" else "WHERE id > ?"
            val query = SimpleSQLiteQuery("SELECT id, ${fields.joinToString()} FROM $table $filter ORDER BY id LIMIT 16",
                afterId?.let { arrayOf(it) } ?: emptyArray())
            val rows = database.query(query).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(cursor.getString(0) to fields.indices.map { index ->
                            if (cursor.isNull(index + 1)) null else cursor.getString(index + 1)
                        })
                    }
                }
            }
            if (rows.isEmpty()) break
            for ((id, plaintext) in rows) {
                val encoded = fields.zip(plaintext).map { (column, value) ->
                    value?.let {
                        transform(it, table, column, id, true).also { ciphertext ->
                            check(transform(ciphertext, table, column, id, false) == it) {
                                "Credential migration verification failed"
                            }
                        }
                    }
                }
                val assignments = fields.joinToString { "$it = ?" }
                if (table == "subscriptions") {
                    val url = checkNotNull(plaintext.first())
                    if (url.isNotBlank()) {
                        database.execSQL("UPDATE subscriptions SET name = ? WHERE id = ? AND name = ?",
                            arrayOf(subscriptionDisplayHost(url), id, url))
                    }
                }
                database.execSQL("UPDATE $table SET $assignments WHERE id = ?", (encoded + id).toTypedArray())
            }
            afterId = rows.last().first
        }
    }
}
