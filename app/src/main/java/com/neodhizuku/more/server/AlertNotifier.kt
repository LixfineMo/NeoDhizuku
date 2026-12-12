package com.neodhizuku.more.server

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

import com.neodhizuku.more.R
import com.neodhizuku.more.ui.activity.SingleExecutionConfirmActivity
import com.neodhizuku.more.ui.activity.WipeConfirmActivity
import com.neodhizuku.more.ui.activity.SettingsActivity

/**
 * 安全警示通知。
 * 与守护服务那条常驻通知分开：本渠道是 IMPORTANCE_HIGH，
 * 用于设备所有者转移这类高风险事件，必须能立刻引起注意。
 */
object AlertNotifier {

    const val CHANNEL_ID = "neo_security_alert"

    /**
     * CHANNEL_NAME_RES
     * ()
     * 安全警示通知的渠道名资源
     * 运行期读取；不用 const val，避免资源 ID 编译期内联后与 res 不同步
     */
    private val CHANNEL_NAME_RES = R.string.notifier_channel_security

    /** 资源缺失时的兜底渠道名，保证通知渠道一定能建起来。 */
    private const val CHANNEL_NAME_FALLBACK = "NeoDhizuku 安全警示"

    private fun str(context: Context, res: Int, fallback: String, vararg args: Any): String =
        runCatching {
            if (args.isEmpty()) context.getString(res) else context.getString(res, *args)
        }.getOrDefault(fallback)

    /** 转移被拦截 */
    private const val ID_TRANSFER_BLOCKED = 2001

    /** 授权请求（弹窗未出现时的兜底入口） */
    private const val ID_PERMISSION_REQUEST = 2100
    private const val ID_WIPE_BLOCKED = 2200

    /** 未授权应用「单次执行」确认请求 */
    private const val ID_SINGLE_EXECUTION = 2500

    /** 守卫降级（反射失效，进入保守拦截） */
    private const val ID_GUARD_DEGRADED = 2300

    /** 单项接口策略拒绝 */
    private const val ID_API_DENIED = 2400

    fun ensureChannel(context: Context) {
        // 通知是辅助功能，任何一步失败都只记录、不外抛
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                str(context, CHANNEL_NAME_RES, CHANNEL_NAME_FALLBACK),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = str(context, R.string.notifier_channel_security_desc, "")
            }
            manager.createNotificationChannel(channel)
        }.onFailure {
            android.util.Log.w("Dhizuku", "[Alert] 创建通知渠道失败：${it.message}")
        }
    }

    private fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun post(
        context: Context,
        id: Int,
        title: String,
        text: String,
        contentIntent: PendingIntent? = null
    ) {
        if (!canPost(context)) {
            android.util.Log.w("Dhizuku", "[Alert] 无通知权限，跳过：$title")
            return
        }
        runCatching {
            ensureChannel(context)
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.round_hourglass_empty_black_24)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
            if (contentIntent != null) builder.setContentIntent(contentIntent)
            NotificationManagerCompat.from(context).notify(id, builder.build())
        }.onFailure {
            android.util.Log.w("Dhizuku", "[Alert] 发送通知失败：${it.message}")
        }
    }

    fun permissionRequest(context: Context, uid: Int, token: String?) {
        val label = runCatching {
            val pm = context.packageManager
            val name = pm.getNameForUid(uid)
            if (name.isNullOrBlank()) uid.toString()
            else pm.getApplicationLabel(pm.getApplicationInfo(name, 0)).toString()
        }.getOrNull() ?: uid.toString()

        val intent = Intent(
            com.rosan.dhizuku.shared.DhizukuVariables.getActionRequestPermission(
                context.packageName
            )
        )
            .setPackage(context.packageName)
            .putExtra(com.rosan.dhizuku.shared.DhizukuVariables.PARAM_CLIENT_UID, uid)
            .putExtra(RequestPermissionToken.PARAM_SERVER_TOKEN, token)
            .putExtra(RequestPermissionToken.PARAM_SELF_LAUNCH, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        val pending = runCatching {
            PendingIntent.getActivity(context, ID_PERMISSION_REQUEST, intent, flags)
        }.getOrNull()

        post(
            context,
            ID_PERMISSION_REQUEST,
            str(context, R.string.alert_permission_request_title, "授权请求"),
            str(context, R.string.alert_permission_request_text, "$label 请求授权", label),
            pending
        )
    }

    /** 未授权应用请求单次执行：通知是后台启动被拦时的兜底入口 */
    fun singleExecutionRequest(context: Context, uid: Int) {
        val label = runCatching {
            val pm = context.packageManager
            val name = pm.getNameForUid(uid)
            if (name.isNullOrBlank()) uid.toString()
            else pm.getApplicationLabel(pm.getApplicationInfo(name, 0)).toString()
        }.getOrNull() ?: uid.toString()

        val intent = Intent(context, SingleExecutionConfirmActivity::class.java)
            .putExtra(
                com.rosan.dhizuku.shared.DhizukuVariables.PARAM_CLIENT_UID,
                uid
            )
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        val pending = runCatching {
            PendingIntent.getActivity(context, ID_SINGLE_EXECUTION, intent, flags)
        }.getOrNull()

        post(
            context,
            ID_SINGLE_EXECUTION,
            str(context, R.string.single_exec_notice_title, "单次执行请求"),
            str(context, R.string.single_exec_notice_text, "$label 请求执行一次操作", label),
            pending
        )
    }

    fun cancelSingleExecution(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(ID_SINGLE_EXECUTION)
        }
    }

    fun transferBlocked(context: Context, appLabel: String) {
        val intent = Intent(context, SettingsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        val pending = runCatching {
            PendingIntent.getActivity(context, ID_TRANSFER_BLOCKED, intent, flags)
        }.getOrNull()

        post(
            context,
            ID_TRANSFER_BLOCKED,
            str(context, R.string.alert_transfer_blocked_title, "已拦截转移请求"),
            str(
                context,
                R.string.alert_transfer_blocked_text,
                "Blocked %1\$s from transferring device owner. Enable the switch in settings first.",
                appLabel
            ),
            pending
        )
    }

    fun wipeBlocked(context: Context, appLabel: String) {
        val uid = WipeGuard.lastRejectedUid
        val intent = Intent(context, WipeConfirmActivity::class.java)
            .putExtra(WipeConfirmActivity.EXTRA_UID, uid)
            .putExtra(WipeConfirmActivity.EXTRA_LABEL, appLabel)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        val pending = runCatching {
            PendingIntent.getActivity(context, ID_WIPE_BLOCKED, intent, flags)
        }.getOrNull()

        post(
            context,
            ID_WIPE_BLOCKED,
            str(context, R.string.alert_wipe_blocked_title, "已拦截擦除请求"),
            str(
                context, R.string.alert_wipe_blocked_text,
                "已拦截 $appLabel 擦除设备数据的请求", appLabel
            ),
            pending
        )
    }

    fun guardDegraded(context: Context) {
        post(
            context,
            ID_GUARD_DEGRADED,
            str(context, R.string.alert_guard_degraded_title, "安全守卫已降级"),
            str(
                context, R.string.alert_guard_degraded_text,
                "无法载入设备策略方法对照表，当前所有设备策略调用都会被拦截"
            )
        )
    }

    /**
     * 某个接口被单项策略拒绝。
     * 不携带 PendingIntent：被拒的是第三方的一次调用，通知仅用于告知结果。
     * @param pkg 调用方包名，取不到时传 null
     * @param apiLabel 被拒接口的人话名称
     */
    fun apiDenied(context: Context, pkg: String?, apiLabel: String) {
        val who = pkg?.takeIf { it.isNotBlank() }?.let { name ->
            runCatching {
                @Suppress("DEPRECATION")
                val info = context.packageManager.getApplicationInfo(name, 0)
                context.packageManager.getApplicationLabel(info).toString()
            }.getOrDefault(name)
        } ?: "未知应用"
        post(
            context,
            ID_API_DENIED,
            str(context, R.string.alert_api_denied_title, "不被允许的操作"),
            str(
                context, R.string.alert_api_denied_text,
                "%1\$s使用了不被允许的操作：%2\$s", who, apiLabel
            )
        )
    }

}
