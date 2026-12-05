package com.neodhizuku.more.server

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 未授权应用「单次执行」的进程内闸门。
 * 服务端在权限判定处登记请求并等待确认页的结果，确认通过后本次调用继续执行。
 * 同 uid 的并发请求共用一个闸门，一次确认只放行一次调用。
 */
object SingleExecutionStore {

    /** 等待用户决定的上限；确认页倒计时更短，这里只覆盖弹窗未拉起的情形 */
    const val TIMEOUT_MS = 30_000L

    /** 同时挂起的上限，避免占满 binder 线程池 */
    private const val MAX_PENDING = 3

    class Request(
        val uid: Int,
        val func: String?,
        write: Boolean,
        verify: Boolean,
        val createdAt: Long = System.currentTimeMillis()
    ) {
        @Volatile var writeOperation: Boolean = write
        @Volatile var needVerify: Boolean = verify
        val latch = CountDownLatch(1)
        val granted = AtomicBoolean(false)
        val consumed = AtomicBoolean(false)

        /** 同 uid 的后续请求按更严格的一方合并，避免验证要求被旧请求覆盖 */
        fun escalate(write: Boolean, verify: Boolean) {
            if (write) writeOperation = true
            if (verify) needVerify = true
        }
    }

    private val pending = ConcurrentHashMap<Int, Request>()

    fun begin(
        uid: Int,
        func: String?,
        writeOperation: Boolean,
        needVerify: Boolean
    ): Request? {
        val existing = pending[uid]
        if (existing != null) {
            existing.escalate(writeOperation, needVerify)
            return existing
        }
        if (pending.size >= MAX_PENDING) return null
        val req = Request(uid, func, writeOperation, needVerify)
        return pending.putIfAbsent(uid, req) ?: req
    }

    fun current(uid: Int): Request? = pending[uid]

    fun activeCount(): Int = pending.size

    /** 确认页给出结果；先摘除再唤醒，等待方读到的是最终值 */
    fun resolve(uid: Int, granted: Boolean) {
        val req = pending.remove(uid) ?: return
        req.granted.set(granted)
        req.latch.countDown()
    }

    /** 等待确认结果；超时按拒绝处理并回收登记 */
    fun await(req: Request): Boolean {
        val finished = runCatching {
            req.latch.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        }.getOrDefault(false)
        if (!finished) {
            pending.remove(req.uid, req)
            return false
        }
        return req.granted.get() && req.consumed.compareAndSet(false, true)
    }

    fun clear() {
        val all = pending.values.toList()
        pending.clear()
        all.forEach {
            it.granted.set(false)
            it.latch.countDown()
        }
    }
}
