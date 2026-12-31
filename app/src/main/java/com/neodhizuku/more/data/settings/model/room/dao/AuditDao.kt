package com.neodhizuku.more.data.settings.model.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

import com.neodhizuku.more.data.settings.model.room.entity.AuditEntity
import com.neodhizuku.more.data.settings.model.room.entity.AuditIndex

import kotlinx.coroutines.flow.Flow

@Dao
interface AuditDao {
    @Insert
    suspend fun insert(entity: AuditEntity)

    @Insert
    suspend fun insertAll(entities: List<AuditEntity>)

    @Query("select * from audit order by timestamp desc")
    fun flowAll(): Flow<List<AuditEntity>>

    @Query("select * from audit where timestamp >= :from order by timestamp desc")
    fun flowSince(from: Long): Flow<List<AuditEntity>>

    /** 只取时间与包名，用于按天/按应用建索引，不把日志片段读进内存。 */
    @Query("select timestamp, package_name from audit order by timestamp desc")
    fun flowIndex(): Flow<List<AuditIndex>>

    /** 展开某一天时再读该天的完整记录，带上限防止一次灌满内存。 */
    @Query(
        "select * from audit where timestamp >= :from and timestamp < :until " +
            "and package_name = :pkg order by timestamp desc limit :limit"
    )
    suspend fun betweenForPackage(from: Long, until: Long, pkg: String, limit: Int): List<AuditEntity>

    @Query("select * from audit order by timestamp desc")
    suspend fun all(): List<AuditEntity>

    /** 某个应用当天已落库的条数，用于单日上限判定（uid 上有索引）。 */
    @Query("select count(*) from audit where uid = :uid and timestamp >= :from")
    suspend fun countSince(uid: Int, from: Long): Int

    /** 删除该应用当天最旧的 [count] 条；达到上限时先腾位置再写新记录。 */
    @Query(
        """
        delete from audit where id in (
            select id from audit
            where uid = :uid and timestamp >= :from
            order by timestamp asc, id asc
            limit :count
        )
        """
    )
    suspend fun deleteOldestSince(uid: Int, from: Long, count: Int)

    @Query("delete from audit where timestamp < :before")
    suspend fun deleteBefore(before: Long)

    @Query("delete from audit")
    suspend fun clear()
}
