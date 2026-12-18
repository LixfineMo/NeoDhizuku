package com.neodhizuku.more.data.settings.repo

import kotlinx.coroutines.flow.Flow

/**
 * 白名单里的一条记录。
 * [signature] 是加入白名单那一刻采集的签名指纹，属于「固定且不可篡改」的信息：
 * 开启严格校验后它会一并参与比对，防止同一个包名被重新签名后冒用白名单。
 */
data class WhitelistEntry(
    val packageName: String,
    val signature: String? = null,
    val addedAt: Long = System.currentTimeMillis()
)

/**
 * 白名单存储。
 */
interface WhitelistRepo {
    fun flowAll(): Flow<List<WhitelistEntry>>

    fun snapshot(): List<WhitelistEntry>

    fun contains(packageName: String): Boolean

    /**
     * 判定某个调用方是否算白名单内。
     * @param packageName 调用方包名
     * @param signatures 调用方当前的全部签名指纹；为空时无法做严格比对，
     *                   这时只按包名判定（严格模式下降级为拒绝更安全，
     *                   但取不到签名多数是系统限制而非攻击，故仍放行并记日志）
     * @param strict 是否启用严格校验：true 时要求包名与签名都匹配
     */
    fun isWhitelisted(
        packageName: String,
        signatures: Set<String>,
        strict: Boolean
    ): Boolean

    suspend fun add(packageName: String, signature: String?)

    suspend fun remove(packageName: String)
}
