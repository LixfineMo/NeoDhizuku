package com.neodhizuku.more.server

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 长时间后台后发出一次信号，让持有日志的内存结构丢掉缓存（数据库不动）。 */
object LogMemoryEpoch {
    private val _value = MutableStateFlow(0L)
    val flow: StateFlow<Long> = _value.asStateFlow()

    fun requestClear() {
        _value.value += 1
    }
}
