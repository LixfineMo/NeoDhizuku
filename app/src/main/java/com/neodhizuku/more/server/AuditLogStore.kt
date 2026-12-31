package com.neodhizuku.more.server

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 调用记录（授权审计）。
 * - 上限 200 条，超出滚动丢弃最旧的；
 * - 展示文案全部映射为中文短句，不暴露 API 名称（见 [describe]）。
 * 数据来源：MyDhizukuService.onAudit()。
 */
object AuditLogStore {

    @Volatile
    private var maxEntries = 200

    /** 开启内存占用优化时收紧内存审计条目上限。 */
    fun setCompact(enabled: Boolean) {
        maxEntries = if (enabled) 50 else 200
        val current = _entries.value
        if (current.size > maxEntries) _entries.value = current.take(maxEntries)
    }

    data class Entry(
        val uid: Int,
        val packageName: String,
        val api: String,
        val detail: String,
        val timestamp: Long = System.currentTimeMillis()
    )

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    fun record(uid: Int, packageName: String, api: String, detail: String) {
        val next = ArrayList<Entry>(_entries.value)
        next.add(0, Entry(uid, packageName, api, detail))
        while (next.size > maxEntries) next.removeAt(next.lastIndex)
        _entries.value = next
    }

    fun clear() {
        _entries.value = emptyList()
    }

    fun describe(api: String): String = when (api) {
        "remote_process" -> "执行了一条系统命令"
        "remote_transact" -> "调用了系统内部接口"
        "bind_user_service" -> "启动了一个后台服务"
        "unbind_user_service" -> "停止了一个后台服务"
        "get_delegated_scopes" -> "读取了设备策略授权范围"
        "set_delegated_scopes" -> "修改了设备策略授权范围"
        else -> "调用了一项受保护的能力"
    }
}
