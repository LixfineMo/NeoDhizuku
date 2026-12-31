package com.neodhizuku.more.data.settings.model.room.impl

import com.neodhizuku.more.data.settings.model.room.DhizukuRoom
import com.neodhizuku.more.data.settings.model.room.entity.AuditEntity
import com.neodhizuku.more.data.settings.model.room.entity.AuditIndex
import com.neodhizuku.more.data.settings.model.room.entity.RuntimeLogEntity
import com.neodhizuku.more.data.settings.repo.LogRepo
import com.neodhizuku.more.data.settings.repo.SettingsRepo

import kotlinx.coroutines.flow.Flow

import java.util.Calendar

import org.koin.core.component.KoinComponent
import org.koin.core.component.get

class LogRepoImpl : LogRepo, KoinComponent {
    private val room: DhizukuRoom by lazy { get() }
    private val settingsRepo: SettingsRepo by lazy { get() }

    override fun flowAudit(): Flow<List<AuditEntity>> = room.auditDao.flowAll()

    override fun flowRuntimeLog(): Flow<List<RuntimeLogEntity>> = room.runtimeLogDao.flowAll()

    override fun flowAuditIndex(): Flow<List<AuditIndex>> = room.auditDao.flowIndex()

    override fun flowRuntimeTimestamps(): Flow<List<Long>> = room.runtimeLogDao.flowTimestamps()

    override suspend fun auditDay(
        pkg: String,
        from: Long,
        until: Long,
        limit: Int
    ): List<AuditEntity> = room.auditDao.betweenForPackage(from, until, pkg, limit)

    override suspend fun runtimeDay(
        from: Long,
        until: Long,
        limit: Int
    ): List<RuntimeLogEntity> = room.runtimeLogDao.between(from, until, limit)

    override suspend fun allAudit(): List<AuditEntity> = room.auditDao.all()

    override suspend fun allRuntime(): List<RuntimeLogEntity> = room.runtimeLogDao.all()

    override suspend fun insertAudit(entity: AuditEntity) {
        // 单日上限按 uid（应用）统计，本地日历日 0 点起算。
        // 0 = 关闭调用记录日志功能，直接不落库；运行日志不走这里，不受影响。
        val limit = settingsRepo.appDailyLogLimit
        if (limit == 0) return
        if (limit > 0) {
            val from = startOfToday()
            val count = runCatching {
                room.auditDao.countSince(entity.uid, from)
            }.getOrDefault(0)
            // 达到上限时先删掉最旧的，再写入新的：新的永远留得下，
            // 库里始终保留该应用当天最近 limit 条。
            val overflow = count - limit + 1
            if (overflow > 0) {
                runCatching { room.auditDao.deleteOldestSince(entity.uid, from, overflow) }
            }
        }
        room.auditDao.insert(entity)
    }

    private fun startOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    override suspend fun trim(retentionMillis: Long) {
        room.trimLogs(retentionMillis)
    }

    override suspend fun clearAudit() {
        room.auditDao.clear()
    }

    override suspend fun clearRuntimeLog() {
        room.runtimeLogDao.clear()
    }
}
