package com.neodhizuku.more.data.settings.model.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

import com.neodhizuku.more.data.settings.model.room.entity.RuntimeLogEntity

import kotlinx.coroutines.flow.Flow

@Dao
interface RuntimeLogDao {
    @Insert
    suspend fun insert(entity: RuntimeLogEntity)

    @Insert
    suspend fun insertAll(entities: List<RuntimeLogEntity>)

    @Query("select * from runtime_log order by timestamp desc")
    fun flowAll(): Flow<List<RuntimeLogEntity>>

    /** 只取时间戳，按天分组用；完整行等展开时再读。 */
    @Query("select timestamp from runtime_log order by timestamp desc")
    fun flowTimestamps(): Flow<List<Long>>

    @Query(
        "select * from runtime_log where timestamp >= :from and timestamp < :until " +
            "order by timestamp desc limit :limit"
    )
    suspend fun between(from: Long, until: Long, limit: Int): List<RuntimeLogEntity>

    @Query("select * from runtime_log order by timestamp desc")
    suspend fun all(): List<RuntimeLogEntity>

    /** 当天已落库的条数：运行日志无应用维度，按全局每日上限判定。 */
    @Query("select count(*) from runtime_log where timestamp >= :from")
    suspend fun countSince(from: Long): Int

    /** 达到上限时先删掉当天最旧的 [count] 条，再写入新批次。 */
    @Query(
        """
        delete from runtime_log where id in (
            select id from runtime_log
            where timestamp >= :from
            order by timestamp asc, id asc
            limit :count
        )
        """
    )
    suspend fun deleteOldestSince(from: Long, count: Int)

    @Query("delete from runtime_log where timestamp < :before")
    suspend fun deleteBefore(before: Long)

    @Query("delete from runtime_log")
    suspend fun clear()
}
