package com.neodhizuku.more.data.settings.repo

import com.neodhizuku.more.data.settings.model.room.entity.AuditEntity
import com.neodhizuku.more.data.settings.model.room.entity.AuditIndex
import com.neodhizuku.more.data.settings.model.room.entity.RuntimeLogEntity

import kotlinx.coroutines.flow.Flow

/** 调用记录与运行日志的仓储接口。 */
interface LogRepo {
    fun flowAudit(): Flow<List<AuditEntity>>
    fun flowRuntimeLog(): Flow<List<RuntimeLogEntity>>

    /** 轻量索引：不含日志片段 */
    fun flowAuditIndex(): Flow<List<AuditIndex>>

    fun flowRuntimeTimestamps(): Flow<List<Long>>

    /** 展开某天时按需读取；[limit] 防止一次读入过多 */
    suspend fun auditDay(pkg: String, from: Long, until: Long, limit: Int): List<AuditEntity>

    suspend fun runtimeDay(from: Long, until: Long, limit: Int): List<RuntimeLogEntity>

    /** 仅供导出等一次性操作读取全表 */
    suspend fun allAudit(): List<AuditEntity>

    suspend fun allRuntime(): List<RuntimeLogEntity>

    suspend fun insertAudit(entity: AuditEntity)

    suspend fun trim(retentionMillis: Long)

    suspend fun clearAudit()

    suspend fun clearRuntimeLog()
}
