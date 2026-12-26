package com.neodhizuku.more.data.settings.repo

import kotlinx.coroutines.flow.Flow

interface SettingsRepo {
    fun flowWhitelistMode(): Flow<Boolean>
    fun flowDhizukuEnabled(): Flow<Boolean>
    fun flowDonateButtonHidden(): Flow<Boolean>
    fun flowAllowOwnerTransfer(): Flow<Boolean>
    fun flowServiceStoppedByUser(): Flow<Boolean>
    fun flowDenyMode(): Flow<String>
    fun flowStrictServiceCheck(): Flow<Boolean>

    fun flowUseLegacyVersion(): Flow<Boolean>

    fun flowExperimentalQuickActivateFix(): Flow<Boolean>

    fun flowExperimentalDelegationCleanup(): Flow<Boolean>

    fun flowExperimentalVerboseLog(): Flow<Boolean>

    fun flowDaemonNotificationHidden(): Flow<Boolean>

    fun flowApiDeniedNotificationEnabled(): Flow<Boolean>

    /** 单个应用每天最多落库的调用记录条数；-1 表示不限 */
    fun flowAppDailyLogLimit(): Flow<Int>

    /** 设备认证时机，见 [AuthMode] */
    fun flowAuthMode(): Flow<String>

    fun flowBiometricEnabled(): Flow<Boolean>

    fun flowBiometricScopes(): Flow<String>

    fun flowBiometricOnceMode(): Flow<String>

    fun flowBiometricOnceWriteOnly(): Flow<Boolean>

    fun flowExperimentalAllowUnauthorizedOnce(): Flow<Boolean>

    fun flowExperimentalTransparentPermissionSheet(): Flow<Boolean>

    fun flowUpdateAllowPreRelease(): Flow<Boolean>

    fun flowStartupUpdateCheck(): Flow<Boolean>

    fun flowUpdateSource(): Flow<String>

    fun flowUpdateAllowInsecure(): Flow<Boolean>

    fun flowUpdateCustomUrl(): Flow<String>

    fun flowDebugOfficialBase(): Flow<String>

    fun flowDebugBuildIndex(): Flow<String>

    fun flowDebugTimeoutMs(): Flow<Int>

    /** 服务拒绝模式，见 [DenyMode] */
    var denyMode: String

    /** 能力不足时的处理模式，见 [InsufficientMode] */
    var insufficientMode: String
    var isWhitelistMode: Boolean
    var isDhizukuEnabled: Boolean
    var isDonateButtonHidden: Boolean
    /**
     * 是否允许第三方应用主动转移设备所有者，默认关闭。
     * 只作用于第三方经共享服务发起的请求；本应用内发起的转移不受此开关影响。
     */
    var isAllowOwnerTransfer: Boolean

    /** 用户主动停止了守护服务；为 true 时服务被系统重建会立即再次停止 */
    var isServiceStoppedByUser: Boolean

    /** 向客户端返回上游 Dhizuku 的版本号，默认开启 */
    var isUseLegacyVersion: Boolean

    /** 实验性：免删账号激活缺陷修复。默认关闭，关闭时走原逻辑 */
    var isExperimentalQuickActivateFix: Boolean

    /** 实验性：权限委派残留清理。默认关闭，关闭时走原逻辑 */
    var isExperimentalDelegationCleanup: Boolean

    /** 完整运行日志。默认关闭，关闭时只记录权限与激活相关日志 */
    var isExperimentalVerboseLog: Boolean

    fun flowExperimentalStrictWhitelist(): Flow<Boolean>

    /** 检测更新时把非正式版本也算作可更新，默认关闭 */
    var isUpdateAllowPreRelease: Boolean

    /** 每次打开应用时按所选更新来源检查更新，默认开启 */
    var isStartupUpdateCheck: Boolean

    /** 更新拉取来源。见 [flowUpdateSource] */
    var updateSource: String

    /** 允许明文 HTTP 的更新地址。见 [flowUpdateAllowInsecure] */
    var isUpdateAllowInsecure: Boolean

    /** 自定义来源的版本清单地址。见 [flowUpdateCustomUrl] */
    var updateCustomUrl: String

    /** 调试：官方服务器地址 */
    var debugOfficialBase: String

    /** 调试：官方服务器 Build 索引地址，留空时由官方地址推导 */
    var debugBuildIndex: String

    /** 调试：网络超时（毫秒） */
    var debugTimeoutMs: Int

    /** 实验性：使用更严格的白名单校验，默认关闭。见 [flowExperimentalStrictWhitelist] */
    var isExperimentalStrictWhitelist: Boolean

    /**
     * 更严格的服务校验，默认关闭。见 [flowStrictServiceCheck]。
     */
    var isStrictServiceCheck: Boolean

    /** 隐藏守护进程的常驻通知，默认关闭 */
    var isDaemonNotificationHidden: Boolean

    /** 单项接口被拒绝时发送提示通知，默认开启 */
    var isApiDeniedNotificationEnabled: Boolean

    /** 单个应用每天最多落库的调用记录条数，默认 1000，-1 表示不限 */
    var appDailyLogLimit: Int

    /** 设备认证时机，默认关闭（AuthMode.Off.name） */
    var authMode: String

    /** 生物识别保护总开关，默认关闭 */
    var isBiometricEnabled: Boolean

    /** 需要验证的操作，逗号分隔。见 [com.neodhizuku.more.data.common.util.BiometricScope] */
    var biometricScopes: String

    /** 单次执行的验证模式，见 [com.neodhizuku.more.data.common.util.BiometricOnceMode] */
    var biometricOnceMode: String

    /** 单次执行时仅对写入操作验证，默认开启 */
    var isBiometricOnceWriteOnly: Boolean

    /** 实验性：允许未授权应用识别后单次执行，默认关闭 */
    var isExperimentalAllowUnauthorizedOnce: Boolean

    /** 实验性：授权弹窗底色半透明，默认关闭 */
    var isExperimentalTransparentPermissionSheet: Boolean
}