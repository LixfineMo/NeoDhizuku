package com.neodhizuku.more.data.settings.repo

import kotlinx.coroutines.flow.Flow

/**
 * 一次单项接口判定的结果。
 * @param allowed 是否放行
 * @param fromApp true 表示取自该应用的单独配置，false 表示取自全局配置
 */
data class ApiDecision(val allowed: Boolean, val fromApp: Boolean)

/**
 * 单项接口策略存储。
 * 与拒绝服务（[DenyMode]）是两个维度：拒绝服务是整体开关，
 * 这里是「同一个应用能用到哪一步」。两者独立配置，但拒绝服务优先 ——
 * 首页停服时按拒绝模式统一处理，单项配置不参与（见调用处的判断）。
 * 判定规则：应用有单独配置就用应用的，否则跟随全局；
 * 全局也没有配置过就取该接口的默认值（高危默认关闭）。
 */
interface ApiPolicyRepo {
    fun flowGlobal(): Flow<Map<String, Boolean>>

    fun flowApps(): Flow<Map<String, Map<String, Boolean>>>

    fun globalSnapshot(): Map<String, Boolean>

    fun appSnapshot(packageName: String): Map<String, Boolean>

    fun decide(
        packageName: String?,
        apiId: String,
        defaultAllowed: Boolean
    ): ApiDecision

    suspend fun setGlobal(apiId: String, allowed: Boolean)

    suspend fun setApp(packageName: String, apiId: String, allowed: Boolean)

    suspend fun setAppAll(packageName: String, rules: Map<String, Boolean>)

    suspend fun clearApp(packageName: String, apiId: String)

    suspend fun clearAppAll(packageName: String)

    suspend fun resetGlobal()
}
