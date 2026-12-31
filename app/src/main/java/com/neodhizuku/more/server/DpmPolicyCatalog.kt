package com.neodhizuku.more.server

import android.content.Context

/**
 * 可被第三方调用的系统接口（设备策略接口）清单。
 * 与 [ApiPolicyCatalog] 的分工：
 * - [ApiPolicyCatalog] 是 Dhizuku 自身的 17 个 AIDL 事务（读版本、执行命令…），
 *   （禁用摄像头、锁屏、隐藏应用、清除数据、擦除设备…）。
 * 清单来源：设备策略接口的 AIDL 定义，方法名与运行时反射出的
 * `onRemoteTransact` 里解析出方法名后可直接命中这里的配置项。
 */
object DpmPolicyCatalog {

    /** 分组，界面按此分节 */
    enum class Group(val key: String) {
        LOCK("dpm_group_lock"),
        APP("dpm_group_app"),
        PERM("dpm_group_perm"),
        RESTRICT("dpm_group_restrict"),
        STORAGE("dpm_group_storage"),
        USER("dpm_group_user"),
        SYSTEM("dpm_group_system")
    }

    /**
     * 一个可单独配置的系统接口。
     * @param id 设备策略接口的方法名，同时是配置键
     * @param group 分组
     * @param dangerous 高危：默认不勾选
     */
    data class DpmDef(
        val id: String,
        val group: Group,
        val dangerous: Boolean = false
    ) {
        /** 未配置时的默认取值：高危一律不允许 */
        val defaultAllowed: Boolean get() = !dangerous

        val nameKey: String get() = "dpm_$id"
        val descKey: String get() = "dpm_${id}_d"
    }

    val ALL: List<DpmDef> = listOf(
        DpmDef("lockNow", Group.LOCK),
        DpmDef("lockNowWithOptions", Group.LOCK),
        DpmDef("resetPassword", Group.LOCK, dangerous = true),
        DpmDef("setPasswordQuality", Group.LOCK),
        DpmDef("getPasswordQuality", Group.LOCK),
        DpmDef("setPasswordMinimumLength", Group.LOCK),
        DpmDef("getPasswordMinimumLength", Group.LOCK),
        DpmDef("setPasswordMinimumUpperCase", Group.LOCK),
        DpmDef("setPasswordMinimumLowerCase", Group.LOCK),
        DpmDef("setPasswordMinimumNumeric", Group.LOCK),
        DpmDef("setPasswordMinimumSymbols", Group.LOCK),
        DpmDef("setPasswordMinimumNonLetter", Group.LOCK),
        DpmDef("setPasswordExpirationTimeout", Group.LOCK),
        DpmDef("setMaximumTimeToLock", Group.LOCK),
        DpmDef("getMaximumTimeToLock", Group.LOCK),
        DpmDef("setMaximumFailedPasswordsForWipe", Group.LOCK, dangerous = true),
        DpmDef("getMaximumFailedPasswordsForWipe", Group.LOCK),
        DpmDef("setKeyguardDisabledFeatures", Group.LOCK),
        DpmDef("getKeyguardDisabledFeatures", Group.LOCK),
        DpmDef("setRequiredStrongAuthTimeout", Group.LOCK),
        DpmDef("requestKeyguardDismiss", Group.LOCK),

        DpmDef("setApplicationHidden", Group.APP),
        DpmDef("isApplicationHidden", Group.APP),
        DpmDef("setApplicationRestrictions", Group.APP),
        DpmDef("getApplicationRestrictions", Group.APP),
        DpmDef("setApplicationSuspended", Group.APP),
        DpmDef("isApplicationSuspended", Group.APP),
        DpmDef("setUninstallBlocked", Group.APP),
        DpmDef("isUninstallBlocked", Group.APP),
        DpmDef("enableSystemApp", Group.APP),
        DpmDef("installSystemUpdate", Group.APP, dangerous = true),
        DpmDef("clearApplicationUserData", Group.APP, dangerous = true),
        DpmDef("installExistingPackage", Group.APP),
        DpmDef("setKeepUninstalledPackages", Group.APP),
        DpmDef("getKeepUninstalledPackages", Group.APP),

        DpmDef("setPermissionGrantState", Group.PERM),
        DpmDef("getPermissionGrantState", Group.PERM),
        DpmDef("setPermissionPolicy", Group.PERM),
        DpmDef("getPermissionPolicy", Group.PERM),
        DpmDef("setPermittedInputMethods", Group.PERM),
        DpmDef("getPermittedInputMethods", Group.PERM),
        DpmDef("setAccountManagementDisabled", Group.PERM),
        DpmDef("getAccountTypesWithManagementDisabled", Group.PERM),

        DpmDef("setCameraDisabled", Group.RESTRICT),
        DpmDef("getCameraDisabled", Group.RESTRICT),
        DpmDef("setScreenCaptureDisabled", Group.RESTRICT),
        DpmDef("getScreenCaptureDisabled", Group.RESTRICT),
        DpmDef("setStatusBarDisabled", Group.RESTRICT),
        DpmDef("setAutoTimeRequired", Group.RESTRICT),
        DpmDef("addUserRestriction", Group.RESTRICT),
        DpmDef("clearUserRestriction", Group.RESTRICT),
        DpmDef("setUserRestriction", Group.RESTRICT),
        DpmDef("getUserRestrictions", Group.RESTRICT),
        DpmDef("setNetworkLoggingEnabled", Group.RESTRICT),
        DpmDef("retrieveNetworkLogs", Group.RESTRICT),

        DpmDef("setStorageEncryption", Group.STORAGE, dangerous = true),
        DpmDef("getStorageEncryption", Group.STORAGE),
        DpmDef("getStorageEncryptionStatus", Group.STORAGE),
        DpmDef("installCaCert", Group.STORAGE, dangerous = true),
        DpmDef("uninstallCaCert", Group.STORAGE, dangerous = true),
        DpmDef("getInstalledCaCerts", Group.STORAGE),

        DpmDef("createAndManageUser", Group.USER, dangerous = true),
        DpmDef("removeUser", Group.USER, dangerous = true),
        DpmDef("switchUser", Group.USER, dangerous = true),
        DpmDef("setProfileName", Group.USER),
        DpmDef("setProfileEnabled", Group.USER),
        DpmDef("setProfileOwner", Group.USER, dangerous = true),
        DpmDef("setDeviceOwner", Group.USER, dangerous = true),
        DpmDef("transferOwnership", Group.USER, dangerous = true),
        DpmDef("clearDeviceOwnerApp", Group.USER, dangerous = true),
        DpmDef("setActiveAdmin", Group.USER, dangerous = true),
        DpmDef("removeActiveAdmin", Group.USER, dangerous = true),

        DpmDef("reboot", Group.SYSTEM, dangerous = true),
        DpmDef("wipeData", Group.SYSTEM, dangerous = true),
        DpmDef("wipeDataWithReason", Group.SYSTEM, dangerous = true),
        DpmDef("setGlobalSetting", Group.SYSTEM),
        DpmDef("setSecureSetting", Group.SYSTEM),
        DpmDef("setSystemUpdatePolicy", Group.SYSTEM),
        DpmDef("getSystemUpdatePolicy", Group.SYSTEM),
        DpmDef("setOrganizationName", Group.SYSTEM),
        DpmDef("getDeviceOwnerComponent", Group.SYSTEM),
        DpmDef("isDeviceOwnerApp", Group.SYSTEM),
        DpmDef("isProfileOwnerApp", Group.SYSTEM),
        DpmDef("isAdminActive", Group.SYSTEM),
        DpmDef("getActiveAdmins", Group.SYSTEM),
        DpmDef("setDeviceOwnerLockScreenInfo", Group.SYSTEM),

        DpmDef("resetPasswordWithToken", Group.LOCK, dangerous = true),
        DpmDef("setResetPasswordToken", Group.LOCK, dangerous = true),
        DpmDef("clearResetPasswordToken", Group.LOCK, dangerous = true),
        DpmDef("isResetPasswordTokenActive", Group.LOCK),
        DpmDef("getPasswordExpirationTimeout", Group.LOCK),
        DpmDef("getPasswordHistoryLength", Group.LOCK),
        DpmDef("setPasswordHistoryLength", Group.LOCK),
        DpmDef("getRequiredStrongAuthTimeout", Group.LOCK),
        DpmDef("setKeyguardDisabled", Group.LOCK, dangerous = true),
        DpmDef("isUsingUnifiedPassword", Group.LOCK),
        DpmDef("setPackagesSuspended", Group.APP, dangerous = true),
        DpmDef("isPackageSuspended", Group.APP),
        DpmDef("setMeteredDataDisabledPackages", Group.APP, dangerous = true),
        DpmDef("getMeteredDataDisabledPackages", Group.APP),
        DpmDef("setUserControlDisabledPackages", Group.APP, dangerous = true),
        DpmDef("getUserControlDisabledPackages", Group.APP),
        DpmDef("addCrossProfileIntentFilter", Group.APP),
        DpmDef("clearCrossProfileIntentFilters", Group.APP),
        DpmDef("addCrossProfileWidgetProvider", Group.APP),
        DpmDef("removeCrossProfileWidgetProvider", Group.APP),
        DpmDef("getCrossProfileWidgetProviders", Group.APP),
        DpmDef("setCrossProfilePackages", Group.APP),
        DpmDef("getCrossProfilePackages", Group.APP),
        DpmDef("setPersonalAppsSuspended", Group.APP, dangerous = true),
        DpmDef("getPersonalAppsSuspendedReasons", Group.APP),
        DpmDef("setDefaultDialerApplication", Group.APP, dangerous = true),
        DpmDef("setDelegatedScopes", Group.APP, dangerous = true),
        DpmDef("getDelegatePackages", Group.APP),
        DpmDef("setUserIcon", Group.APP, dangerous = true),
        DpmDef("setPermittedAccessibilityServices", Group.PERM, dangerous = true),
        DpmDef("getPermittedAccessibilityServices", Group.PERM),
        DpmDef("setLockTaskFeatures", Group.RESTRICT, dangerous = true),
        DpmDef("getLockTaskFeatures", Group.RESTRICT),
        DpmDef("setLockTaskPackages", Group.RESTRICT, dangerous = true),
        DpmDef("getLockTaskPackages", Group.RESTRICT),
        DpmDef("isLockTaskPermitted", Group.RESTRICT),
        DpmDef("isNetworkLoggingEnabled", Group.RESTRICT),
        DpmDef("setSecurityLoggingEnabled", Group.RESTRICT, dangerous = true),
        DpmDef("isSecurityLoggingEnabled", Group.RESTRICT),
        DpmDef("setAutoTimeEnabled", Group.RESTRICT, dangerous = true),
        DpmDef("getAutoTimeEnabled", Group.RESTRICT),
        DpmDef("setAutoTimeZoneEnabled", Group.RESTRICT, dangerous = true),
        DpmDef("getAutoTimeZoneEnabled", Group.RESTRICT),
        DpmDef("setMasterVolumeMuted", Group.RESTRICT, dangerous = true),
        DpmDef("isMasterVolumeMuted", Group.RESTRICT),
        DpmDef("setBluetoothContactSharingDisabled", Group.RESTRICT, dangerous = true),
        DpmDef("getBluetoothContactSharingDisabled", Group.RESTRICT),
        DpmDef("setCommonCriteriaModeEnabled", Group.RESTRICT, dangerous = true),
        DpmDef("isCommonCriteriaModeEnabled", Group.RESTRICT),
        DpmDef("setContentProtectionPolicy", Group.RESTRICT, dangerous = true),
        DpmDef("getContentProtectionPolicy", Group.RESTRICT),
        DpmDef("canUsbDataSignalingBeDisabled", Group.RESTRICT),
        DpmDef("uninstallAllUserCaCerts", Group.STORAGE, dangerous = true),
        DpmDef("setFactoryResetProtectionPolicy", Group.STORAGE, dangerous = true),
        DpmDef("getFactoryResetProtectionPolicy", Group.STORAGE),
        DpmDef("setAffiliationIds", Group.USER, dangerous = true),
        DpmDef("getAffiliationIds", Group.USER),
        DpmDef("setManagedProfileMaximumTimeOff", Group.USER),
        DpmDef("getManagedProfileMaximumTimeOff", Group.USER),
        DpmDef("setEndUserSessionMessage", Group.USER),
        DpmDef("getEndUserSessionMessage", Group.USER),
        DpmDef("setStartUserSessionMessage", Group.USER),
        DpmDef("getStartUserSessionMessage", Group.USER),
        DpmDef("setLongSupportMessage", Group.USER),
        DpmDef("getLongSupportMessage", Group.USER),
        DpmDef("setShortSupportMessage", Group.USER),
        DpmDef("getShortSupportMessage", Group.USER),
        DpmDef("setOrganizationId", Group.USER, dangerous = true),
        DpmDef("setTime", Group.USER, dangerous = true),
        DpmDef("setTimeZone", Group.USER, dangerous = true),
        DpmDef("setGlobalPrivateDns", Group.USER, dangerous = true),
        DpmDef("getGlobalPrivateDnsMode", Group.USER),
        DpmDef("getGlobalPrivateDnsHost", Group.USER),
        DpmDef("setRecommendedGlobalProxy", Group.USER, dangerous = true),
        DpmDef("setAlwaysOnVpnPackage", Group.USER, dangerous = true),
        DpmDef("getAlwaysOnVpnPackage", Group.USER),
        DpmDef("isAlwaysOnVpnLockdownEnabled", Group.USER),
        DpmDef("setConfiguredNetworksLockdownState", Group.USER, dangerous = true),
        DpmDef("hasLockdownAdminConfiguredNetworks", Group.USER),
        DpmDef("setOverrideApnsEnabled", Group.USER, dangerous = true),
        DpmDef("isOverrideApnEnabled", Group.USER),
        DpmDef("addOverrideApn", Group.USER, dangerous = true),
        DpmDef("removeOverrideApn", Group.USER, dangerous = true),
        DpmDef("updateOverrideApn", Group.USER, dangerous = true),
        DpmDef("getOverrideApns", Group.USER),
        DpmDef("startUserInBackground", Group.USER, dangerous = true),
        DpmDef("stopUser", Group.USER, dangerous = true),
        DpmDef("logoutUser", Group.USER, dangerous = true),
        DpmDef("setLogoutEnabled", Group.USER),
        DpmDef("isEphemeralUser", Group.USER),
        DpmDef("isManagedProfile", Group.USER),
        DpmDef("getSecondaryUsers", Group.USER),
        DpmDef("wipeDevice", Group.SYSTEM, dangerous = true),
        DpmDef("requestBugreport", Group.SYSTEM, dangerous = true),
        DpmDef("forceUpdateUserSetupComplete", Group.SYSTEM, dangerous = true),
        DpmDef("getPendingSystemUpdate", Group.SYSTEM),
        DpmDef("getWifiMacAddress", Group.SYSTEM),
        DpmDef("getOrganizationName", Group.SYSTEM),
        DpmDef("isBackupServiceEnabled", Group.SYSTEM),
        DpmDef("setBackupServiceEnabled", Group.SYSTEM, dangerous = true),
    )

    private val BY_ID: Map<String, DpmDef> = ALL.associateBy { it.id }

    fun byId(id: String): DpmDef? = BY_ID[id]

    fun defaultAllowed(id: String): Boolean = BY_ID[id]?.defaultAllowed ?: true

    fun byGroup(group: Group): List<DpmDef> =
        ALL.filter { it.group == group }.sortedBy { if (it.dangerous) 1 else 0 }

    fun label(context: Context, id: String): String = DpmPolicyStrings.name(context, id)

    fun desc(context: Context, id: String): String = DpmPolicyStrings.desc(context, id)

    fun groupLabel(context: Context, group: Group): String =
        DpmPolicyStrings.group(context, group.key)
}
