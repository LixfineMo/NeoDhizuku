package com.neodhizuku.more.system

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class SystemDecision(val kind: Int, val payload: String)

/**
 * 系统侧在 Binder 线程里同步等待用户选择，这里用一次性闩锁把
 * 弹窗 Activity 的结果与决策负载送回那条线程。
 */
object OwnerDecisionBus {

    private class Decision {
        val latch = CountDownLatch(1)
        @Volatile var kind = 0
        @Volatile var payload = ""
    }

    private val pending = ConcurrentHashMap<Long, Decision>()

    fun create(id: Long) {
        pending[id] = Decision()
    }

    fun complete(id: Long, kind: Int, payload: String) {
        pending[id]?.let {
            it.kind = kind
            it.payload = payload
            it.latch.countDown()
        }
    }

    fun isPending(id: Long): Boolean = pending.containsKey(id)

    fun await(id: Long, timeoutMs: Long): SystemDecision {
        val d = pending[id] ?: return SystemDecision(0, "0||||")
        return try {
            d.latch.await(timeoutMs, TimeUnit.MILLISECONDS)
            SystemDecision(d.kind, d.payload)
        } finally {
            pending.remove(id)
        }
    }
}
