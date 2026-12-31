package com.neodhizuku.more.server

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context

/**
 * 能力等级。
 * 本应用有三种"被系统授予"的身份，能力依次递增：
 * [DhizukuState.State.isOwner] 只涵盖后两者，设备管理员另由
 * [DhizukuState.State.isActive] 判断。只拥有设备管理员的用户也能开启服务
 * 对无法成为所有者的设备（如 Android 11 且不愿清账号）尤其重要。
 */
enum class CapabilityLevel(
    /** 数值越大能力越强，用于比较 */
    val rank: Int
) {
    /** 未激活 */
    NONE(0),

    /** 设备管理员 */
    DEVICE_ADMIN(1),

    /** 资料管理员 */
    PROFILE_OWNER(2),

    /** 设备所有者 */
    DEVICE_OWNER(3);

    /** 是否为"完全激活"（拥有所有者权限） */
    val isOwner: Boolean
        get() = this == PROFILE_OWNER || this == DEVICE_OWNER

    /** 是否至少具备某种身份、可以开启服务 */
    val isActive: Boolean
        get() = this != NONE

    companion object {

        /**
         * 设备管理员可用的设备策略方法白名单。
         * Device Admin 被激活后，DPM 允许调用的方法是有限且明确的，
         * 宁可误拒，也不能因为漏判造成权限提升。
          * 这里列出的是"管理员身份下系统本就允许"的方法。
         * [DevicePolicyManager.wipeData] 虽然管理员也能执行，但因不可逆
         */
        private val ADMIN_ALLOWED_METHODS: Set<String> = setOf(
            // 锁屏
            "lockNow",
            "lockNowWithOptions",
            "setMaximumTimeToLock",
            "getMaximumTimeToLock",
            // 密码策略
            "resetPassword",
            "setPasswordQuality",
            "getPasswordQuality",
            "setPasswordMinimumLength",
            "getPasswordMinimumLength",
            "setPasswordMinimumUpperCase",
            "setPasswordMinimumLowerCase",
            "setPasswordMinimumNumeric",
            "setPasswordMinimumSymbols",
            "setPasswordMinimumNonLetter",
            "setPasswordExpirationTimeout",
            "getPasswordExpirationTimeout",
            "setPasswordHistoryLength",
            "getPasswordHistoryLength",
            "setMaximumFailedPasswordsForWipe",
            "getMaximumFailedPasswordsForWipe",
            // 锁屏功能限制
            "setKeyguardDisabledFeatures",
            "getKeyguardDisabledFeatures",
            // 设备功能开关
            "setCameraDisabled",
            "getCameraDisabled",
            // 存储加密
            "setStorageEncryption",
            "getStorageEncryption",
            "setRequireStorageCardEncryption",
            "getRequireStorageCardEncryption",
            "isAdminActive",
            "getActiveAdmins"
        )

        fun resolve(
            isDeviceOwner: Boolean,
            isProfileOwner: Boolean,
            isDeviceAdmin: Boolean
        ): CapabilityLevel = when {
            isDeviceOwner -> DEVICE_OWNER
            isProfileOwner -> PROFILE_OWNER
            isDeviceAdmin -> DEVICE_ADMIN
            else -> NONE
        }

        fun isAdminActive(context: Context, admin: ComponentName): Boolean {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
                as? DevicePolicyManager ?: return false
            return runCatching { dpm.isAdminActive(admin) }.getOrDefault(false)
        }

        /**
         * 某方法所需的最低等级。
         * @param method 方法名；为 null（无法识别）时按最严格要求处理
         */
        /**
         * 资料所有者同样能调用的方法。
         * AOSP 的 transferOwnership 走 enforceProfileOrDeviceOwner：
         * 资料所有者只能转移到新的资料所有者，设备所有者只能转移到新的设备所有者，
         * 因此该方法不该按 DEVICE_OWNER 门槛一刀切。
         */
        private val PROFILE_OWNER_ALLOWED_METHODS: Set<String> = setOf(
            "transferOwnership"
        )

        fun requiredLevel(method: String?): CapabilityLevel {
            if (method == null) return DEVICE_OWNER
            return when {
                method in ADMIN_ALLOWED_METHODS -> DEVICE_ADMIN
                method in PROFILE_OWNER_ALLOWED_METHODS -> PROFILE_OWNER
                else -> DEVICE_OWNER
            }
        }

        fun canExecute(level: CapabilityLevel, method: String?): Boolean =
            level.rank >= requiredLevel(method).rank
    }
}
