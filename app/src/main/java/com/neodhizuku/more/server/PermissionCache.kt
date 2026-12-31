package com.neodhizuku.more.server

import com.neodhizuku.more.data.settings.model.room.entity.AppEntity
import com.neodhizuku.more.data.settings.repo.AppRepo
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.ConcurrentHashMap

object PermissionCache : KoinComponent {
    private val appRepo by inject<AppRepo>()

    private val cache = ConcurrentHashMap<Int, AppEntity>()

    private val mutex = Mutex()

    @Volatile
    var ready: Boolean = false
        private set

    fun get(uid: Int): AppEntity? = cache[uid]

    fun put(entity: AppEntity) {
        cache[entity.uid] = entity
    }

    fun remove(uid: Int) {
        cache.remove(uid)
    }

    suspend fun refresh() {
        mutex.withLock {
            val all = runCatching { appRepo.all() }.getOrNull()
            if (all == null) {
                ready = false
            } else {
                cache.clear()
                all.forEach { cache[it.uid] = it }
                ready = true
            }
        }
    }

    suspend fun refreshOne(uid: Int) {
        mutex.withLock {
            val entity = runCatching { appRepo.findByUID(uid) }.getOrNull()
            if (entity == null) cache.remove(uid) else cache[uid] = entity
        }
    }
}
