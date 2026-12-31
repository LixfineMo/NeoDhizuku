package com.neodhizuku.more.server

import com.neodhizuku.more.NeoLog
import com.neodhizuku.more.data.settings.model.room.entity.AppEntity
import com.neodhizuku.more.data.settings.repo.AppRepo
import kotlinx.coroutines.runBlocking
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 单次执行的临时授权。部分客户端在初始化时先做权限探测，未授权就直接失败，
 * 不会等到真正调用才走确认页，因此确认通过后先写一条授权记录。
 * 首次符合条件的调用放行后立即恢复原记录，权限不会长期留在应用身上。
 */
object SingleExecutionGrant : KoinComponent {
    private val appRepo by inject<AppRepo>()

    private class Grant(
        val previous: AppEntity?,
        val skipOnce: AtomicBoolean = AtomicBoolean(true)
    )

    /** uid -> 授权前的记录快照；存在即表示临时授权生效中 */
    private val active = ConcurrentHashMap<Int, Grant>()

    fun isActive(uid: Int): Boolean = active.containsKey(uid)

    /** 确认页验证通过后调用；必须先于 [SingleExecutionStore.resolve] 完成 */
    fun grant(uid: Int, signature: String?) {
        val previous = runCatching { runBlocking { appRepo.findByUID(uid) } }.getOrNull()
        val entity = previous?.copy(
            allowApi = true,
            blocked = false,
            signature = signature?.takeIf { it.isNotBlank() } ?: previous.signature
        ) ?: AppEntity(uid = uid, signature = signature.orEmpty(), allowApi = true)
        runCatching { runBlocking { appRepo.upsert(entity) } }
            .onFailure {
                NeoLog.w(NeoLog.PERM) { "单次执行临时授权写入失败 uid=$uid ${it.message}" }
                return
            }
        PermissionCache.put(entity)
        active[uid] = Grant(previous)
        NeoLog.i(NeoLog.PERM) {
            "单次执行临时授权 uid=$uid 原有记录=${previous?.allowApi ?: "无"}"
        }
    }

    /**
     * 本次调用已放行时结算。触发确认的那次调用只清跳过标记、不收回；
     * 之后按「仅对写入操作进行验证」决定收回时机：开启时等首次写入操作，
     * 关闭时首次读取/执行即收回。权限探测（func=null）不参与结算。
     */
    fun consumeIf(uid: Int, func: String?, writeOperation: Boolean, writeOnly: Boolean) {
        val grant = active[uid] ?: return
        if (func == null) return
        if (grant.skipOnce.compareAndSet(true, false)) return
        if (writeOnly && !writeOperation) return
        revoke(uid, func, writeOperation, writeOnly)
    }

    private fun revoke(uid: Int, func: String?, writeOperation: Boolean, writeOnly: Boolean) {
        val grant = active.remove(uid) ?: return
        val previous = grant.previous
        runCatching {
            runBlocking {
                if (previous == null) {
                    val current = appRepo.findByUID(uid)
                    if (current != null) appRepo.delete(current)
                } else {
                    appRepo.update(previous)
                }
            }
        }.onFailure {
            NeoLog.w(NeoLog.PERM) { "单次执行临时授权收回失败 uid=$uid ${it.message}" }
        }
        if (previous == null) PermissionCache.remove(uid) else PermissionCache.put(previous)
        NeoLog.i(NeoLog.PERM) {
            "单次执行临时授权已收回 uid=$uid func=$func write=$writeOperation writeOnly=$writeOnly"
        }
    }
}
