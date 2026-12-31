package com.neodhizuku.more.data.settings.model.room.entity

import androidx.room.ColumnInfo

/** 调用记录索引：只有时间与包名，避免把 log_excerpt 常驻内存。 */
data class AuditIndex(
    @ColumnInfo(name = "timestamp") val timestamp: Long,
    @ColumnInfo(name = "package_name") val packageName: String
)
