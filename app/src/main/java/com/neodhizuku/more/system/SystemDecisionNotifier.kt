package com.neodhizuku.more.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.neodhizuku.more.R

/**
 * 后台启动确认页被系统拦下时的全屏通知通道。
 * 与直接启动 Activity 共用同一个 SystemOwnerRequestActivity 和同一套 extras，
 * 用户无论从哪条路径点进来都只会 decide 一次。
 */
object SystemDecisionNotifier {

    private const val CHANNEL = "system_owner_decision"
    private const val GROUP = "system_owner_decision"

    fun init(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL, "Owner request", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Device owner takeover confirmation"
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun notify(
        context: Context,
        id: Long,
        pkg: String,
        uid: Int,
        op: String,
        admin: String,
        label: String,
        admins: String
    ) {
        runCatching {
            val intent = Intent(context, SystemOwnerRequestActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(SystemOwnerRequestActivity.EXTRA_ID, id)
                putExtra(SystemOwnerRequestActivity.EXTRA_PKG, pkg)
                putExtra(SystemOwnerRequestActivity.EXTRA_UID, uid)
                putExtra(SystemOwnerRequestActivity.EXTRA_OP, op)
                putExtra(SystemOwnerRequestActivity.EXTRA_ADMIN, admin)
                putExtra(SystemOwnerRequestActivity.EXTRA_LABEL, label)
                putExtra(SystemOwnerRequestActivity.EXTRA_ADMINS, admins)
            }
            val pi = PendingIntent.getActivity(
                context, id.toInt(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(context, CHANNEL)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(context)
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                builder.setPriority(Notification.PRIORITY_MAX)
            }
            val n = builder
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(context.getString(R.string.system_owner_request_title))
                .setContentText("$pkg\n$op")
                .setCategory(Notification.CATEGORY_CALL)
                .setAutoCancel(true)
                .setFullScreenIntent(pi, true)
                .setContentIntent(pi)
                .setGroup(GROUP)
                .build()
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(id.toInt(), n)
        }
    }

    fun cancel(context: Context, id: Long) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(id.toInt())
        }
    }
}
