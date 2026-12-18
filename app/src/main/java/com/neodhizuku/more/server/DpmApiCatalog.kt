package com.neodhizuku.more.server

import android.content.Context
import android.os.Binder
import android.os.Parcel

object DpmApiCatalog {

    /** 目标接口描述符 */
    internal const val DPM_DESCRIPTOR = "android.app.admin.IDevicePolicyManager"

    private const val STUB_CLASS = "android.app.admin.IDevicePolicyManager\$Stub"

    private const val TRANSACTION_PREFIX = "TRANSACTION_"

    /** 事务码 -> 方法名，懒加载并缓存 */
    @Volatile
    private var codeToName: Map<Int, String>? = null

    /** 方法名 -> 事务码，用于反查（wipeData 拦截要用） */
    @Volatile
    private var nameToCode: Map<String, Int>? = null

    /**
     * 单个参数的类型。
     * DPM 的 AIDL 参数顺序并不统一：多数方法第一个参数是 ComponentName
     * （本应用自己），第二个才是真正的目标；且 ComponentName 在 Parcel 中的
     * 写入格式随版本有差异。因此这里不做精确定位，而是按顺序宽容扫描，
     * 见 [collectValues]。
     */
    private enum class ArgType { STRING, INT, BOOL, SENSITIVE }

    /**
     * 方法级描述规则。
     * [pattern] 支持一个 `%1` 占位符，按顺序填入读取到的参数值。
     */
    private data class MethodSpec(
        /** 一句话人话描述 */
        val pattern: String,
        /** 需要读取并展示的参数；为空则只显示固定描述 */
        val args: List<ArgType> = emptyList(),
        /** 是否为高危操作 */
        val dangerous: Boolean = false
    )

    /**
     * 常见方法的对照表。
     * [MethodSpec.pattern] 支持 %1 / %2 占位符，按顺序填入扫描到的参数值；
     * [MethodSpec.args] 描述期望读到的参数类型，用于决定怎么解释读到的值。
     */
    private val CATALOG: Map<String, MethodSpec> = mapOf(
        "lockNow" to MethodSpec("立即锁定屏幕"),
        "lockNowWithOptions" to MethodSpec("立即锁定屏幕"),
        "resetPassword" to MethodSpec(
            "重置锁屏密码",
            args = listOf(ArgType.SENSITIVE),
            dangerous = true
        ),
        "setPasswordQuality" to MethodSpec(
            "把密码质量要求改为等级 %1",
            args = listOf(ArgType.INT)
        ),
        "getPasswordQuality" to MethodSpec("读取密码质量要求"),
        "setPasswordMinimumLength" to MethodSpec(
            "把密码最小长度改为 %1",
            args = listOf(ArgType.INT)
        ),
        "getPasswordMinimumLength" to MethodSpec("读取密码最小长度"),
        "setPasswordMinimumUpperCase" to MethodSpec(
            "把密码最少大写字母数改为 %1",
            args = listOf(ArgType.INT)
        ),
        "setPasswordMinimumLowerCase" to MethodSpec(
            "把密码最少小写字母数改为 %1",
            args = listOf(ArgType.INT)
        ),
        "setPasswordMinimumNumeric" to MethodSpec(
            "把密码最少数字数改为 %1",
            args = listOf(ArgType.INT)
        ),
        "setPasswordMinimumSymbols" to MethodSpec(
            "把密码最少符号数改为 %1",
            args = listOf(ArgType.INT)
        ),
        "setPasswordMinimumNonLetter" to MethodSpec(
            "把密码最少非字母字符数改为 %1",
            args = listOf(ArgType.INT)
        ),
        "setPasswordExpirationTimeout" to MethodSpec(
            "把密码有效期改为 %1 毫秒",
            args = listOf(ArgType.INT)
        ),
        "setMaximumTimeToLock" to MethodSpec(
            "把自动锁屏等待时间改为 %1 毫秒",
            args = listOf(ArgType.INT)
        ),
        "getMaximumTimeToLock" to MethodSpec("读取自动锁屏等待时间"),
        "setMaximumFailedPasswordsForWipe" to MethodSpec(
            "把「密码连续错误 %1 次后擦除设备」的阈值改为 %1",
            args = listOf(ArgType.INT),
            dangerous = true
        ),
        "getMaximumFailedPasswordsForWipe" to MethodSpec("读取密码错误擦除阈值"),
        "setKeyguardDisabledFeatures" to MethodSpec(
            "把锁屏上被禁用的功能改为 %1",
            args = listOf(ArgType.INT)
        ),
        "getKeyguardDisabledFeatures" to MethodSpec("读取锁屏禁用功能"),

        "setApplicationHidden" to MethodSpec(
            "把应用「%1」%2",
            args = listOf(ArgType.STRING, ArgType.BOOL)
        ),
        "isApplicationHidden" to MethodSpec(
            "查询应用「%1」是否被隐藏",
            args = listOf(ArgType.STRING)
        ),
        "setApplicationRestrictions" to MethodSpec(
            "修改应用「%1」的运行限制",
            args = listOf(ArgType.STRING)
        ),
        "getApplicationRestrictions" to MethodSpec(
            "读取应用「%1」的运行限制",
            args = listOf(ArgType.STRING)
        ),
        "setApplicationSuspended" to MethodSpec("暂停 / 恢复应用"),
        "isApplicationSuspended" to MethodSpec("查询应用是否被暂停"),
        "setPackagesSuspended" to MethodSpec("暂停 / 恢复应用"),
        "getMeteredDataDisabledPackages" to MethodSpec("读取按流量计费受限的应用名单"),
        "getUserControlDisabledPackages" to MethodSpec("读取用户控制受限的应用名单"),
        "setUninstallBlocked" to MethodSpec(
            "禁止 / 允许卸载应用「%1」",
            args = listOf(ArgType.STRING)
        ),
        "isUninstallBlocked" to MethodSpec("查询应用是否被禁止卸载"),
        "enableSystemApp" to MethodSpec("启用系统应用"),
        "installSystemUpdate" to MethodSpec("安装系统更新", dangerous = true),
        "clearApplicationUserData" to MethodSpec(
            "清除应用「%1」的数据",
            args = listOf(ArgType.STRING),
            dangerous = true
        ),

        "setPermissionGrantState" to MethodSpec(
            "修改应用「%1」的权限授予状态",
            args = listOf(ArgType.STRING)
        ),
        "getPermissionGrantState" to MethodSpec("读取应用权限授予状态"),
        "setPermittedInputMethods" to MethodSpec("限制可用的输入法"),
        "getPermittedInputMethods" to MethodSpec("读取可用输入法限制"),
        "setAccountManagementDisabled" to MethodSpec("禁止 / 允许某类账户的自动同步"),

        "setCameraDisabled" to MethodSpec(
            "把摄像头设为%1",
            args = listOf(ArgType.BOOL)
        ),
        "getCameraDisabled" to MethodSpec("读取摄像头禁用状态"),
        "setScreenCaptureDisabled" to MethodSpec(
            "把屏幕截图设为%1",
            args = listOf(ArgType.BOOL)
        ),
        "getScreenCaptureDisabled" to MethodSpec("读取截屏禁用状态"),
        "setStatusBarDisabled" to MethodSpec("禁用 / 启用状态栏"),
        "setAutoTimeRequired" to MethodSpec("强制 / 取消强制自动时间"),
        "addUserRestriction" to MethodSpec(
            "添加用户限制：%1",
            args = listOf(ArgType.STRING)
        ),
        "clearUserRestriction" to MethodSpec(
            "清除用户限制：%1",
            args = listOf(ArgType.STRING)
        ),
        "setUserRestriction" to MethodSpec(
            "把用户限制「%1」设为启用=%2",
            args = listOf(ArgType.STRING, ArgType.BOOL)
        ),
        "getUserRestrictions" to MethodSpec("读取用户限制列表"),

        "setStorageEncryption" to MethodSpec(
            "把「要求存储加密」设为%1",
            args = listOf(ArgType.BOOL),
            dangerous = true
        ),
        "getStorageEncryption" to MethodSpec("读取存储加密要求"),

        "createAndManageUser" to MethodSpec("创建并管理一个新用户", dangerous = true),
        "removeUser" to MethodSpec("删除用户", dangerous = true),
        "switchUser" to MethodSpec("切换当前用户", dangerous = true),
        "setProfileName" to MethodSpec("修改资料名称"),
        "setProfileEnabled" to MethodSpec("启用 / 停用工作资料"),
        "setProfileOwner" to MethodSpec("设置资料管理员", dangerous = true),
        "setDeviceOwner" to MethodSpec("设置设备所有者", dangerous = true),
        "transferOwnership" to MethodSpec("转移设备所有者", dangerous = true),
        "clearDeviceOwnerApp" to MethodSpec("清除设备所有者", dangerous = true),

        "reboot" to MethodSpec("重启设备", dangerous = true),
        "wipeData" to MethodSpec("擦除设备数据", dangerous = true),
        "wipeDataWithReason" to MethodSpec("擦除设备数据", dangerous = true),
        "setSystemUpdatePolicy" to MethodSpec("修改系统更新策略"),
        "getSystemUpdatePolicy" to MethodSpec("读取系统更新策略"),
        "setGlobalSetting" to MethodSpec(
            "修改系统全局设置「%1」",
            args = listOf(ArgType.STRING)
        ),
        "setSecureSetting" to MethodSpec(
            "修改系统安全设置「%1」",
            args = listOf(ArgType.STRING)
        ),
        "setOrganizationName" to MethodSpec("修改组织名称"),
        "getDeviceOwnerComponent" to MethodSpec("读取当前设备所有者"),
        "isDeviceOwnerApp" to MethodSpec("查询某个应用是否为设备所有者"),
        "isProfileOwnerApp" to MethodSpec("查询某个应用是否为资料管理员"),
        "isAdminActive" to MethodSpec("查询某个应用是否为设备管理员"),
        "getActiveAdmins" to MethodSpec("读取已激活的设备管理员列表"),

        "getDeviceOwnerComponentOnUser" to MethodSpec("读取指定用户的设备所有者"),
        "getProfileOwnerAsUser" to MethodSpec("读取指定用户的资料管理员"),
        "getDelegatePackages" to MethodSpec("读取已委派的应用列表"),
        "getDelegatedScopes" to MethodSpec("读取已委派的能力"),
        "isProvisioningAllowed" to MethodSpec("查询是否允许初始化设备"),
        "isCallingUserAffiliated" to MethodSpec("查询当前用户是否隶属于设备所有者")
    )

    /** 清单外的常见方法：给一句人话，避免日志只显示裸方法名。 */
    private val EXTRA_LABELS: Map<String, String> = mapOf(
        "getMeteredDataDisabledPackages" to "读取按流量计费受限的应用名单",
        "getUserControlDisabledPackages" to "读取用户控制受限的应用名单",
        "isPackageSuspended" to "查询应用是否被暂停",
        "setPackagesSuspended" to "暂停 / 恢复应用"
    )

    /** 参数读不到时用的完整句子，避免留下半截话或「?」。 */
    private val BARE_OVERRIDE: Map<String, String> = mapOf(
        "把密码质量要求改为等级 %1" to "修改密码质量要求",
        "把密码最小长度改为 %1" to "修改密码最小长度",
        "把密码最少大写字母数改为 %1" to "修改密码最少大写字母数",
        "把密码最少小写字母数改为 %1" to "修改密码最少小写字母数",
        "把密码最少数字数改为 %1" to "修改密码最少数字数",
        "把密码最少符号数改为 %1" to "修改密码最少符号数",
        "把密码最少非字母字符数改为 %1" to "修改密码最少非字母字符数",
        "把密码有效期改为 %1 毫秒" to "修改密码有效期",
        "把自动锁屏等待时间改为 %1 毫秒" to "修改自动锁屏等待时间",
        "把「密码连续错误 %1 次后擦除设备」的阈值改为 %1" to "修改密码错误擦除阈值",
        "把锁屏上被禁用的功能改为 %1" to "修改锁屏禁用功能",
        "把应用「%1」%2" to "修改应用的启用状态",
        "查询应用「%1」是否被隐藏" to "查询应用是否被隐藏",
        "修改应用「%1」的运行限制" to "修改应用的运行限制",
        "读取应用「%1」的运行限制" to "读取应用的运行限制",
        "禁止 / 允许卸载应用「%1」" to "修改应用的卸载限制",
        "清除应用「%1」的数据" to "清除应用数据",
        "修改应用「%1」的权限授予状态" to "修改应用的权限授予状态",
        "把摄像头设为%1" to "修改摄像头禁用状态",
        "把屏幕截图设为%1" to "修改截屏禁用状态",
        "添加用户限制：%1" to "添加用户限制",
        "清除用户限制：%1" to "清除用户限制",
        "把用户限制「%1」设为启用=%2" to "修改用户限制",
        "把「要求存储加密」设为%1" to "修改存储加密要求",
        "修改系统全局设置「%1」" to "修改系统全局设置",
        "修改系统安全设置「%1」" to "修改系统安全设置"
    )

    /**
     * 按 [MethodSpec.args] 的顺序从 Parcel 里取值并填入占位符。
     * 两个必须守住的点：
     * DPM 多数方法第一个参数是 ComponentName（本应用自己），写入格式随版本有
     * 差异，无法精确定位。因此这里只按类型顺序读取并过滤掉本应用包名，
     * 取到的第一个"像目标"的值作为填充内容。
     */
    private fun fillPattern(spec: MethodSpec, data: Parcel): String {
        if (spec.args.isEmpty()) return spec.pattern

        val saved = data.dataPosition()
        val values = try {
            data.setDataPosition(0)
            runCatching { data.enforceInterface(DPM_DESCRIPTOR) }
            data.setDataPosition(saved)
            val strings = candidateStrings(data, saved)
            var cursor = 0
            spec.args.map { type ->
                when (type) {
                    ArgType.STRING -> strings.getOrNull(cursor)?.also { cursor++ }
                    ArgType.BOOL -> lastBoolean(data, saved)
                    ArgType.SENSITIVE -> "<已隐藏>"
                    ArgType.INT -> null
                }
            }
        } catch (_: Throwable) {
            null
        } finally {
            // 扫描会反复移动读取位置，无论成败都复位，避免影响紧接着的真正调用
            runCatching { data.setDataPosition(saved) }
        }
        if (values == null || values.any { it == null }) return barePattern(spec.pattern)

        var out = spec.pattern
        values.forEachIndexed { index, value ->
            out = out.replace("%${index + 1}", value!!)
        }
        if (out.contains('%')) return barePattern(spec.pattern)
        return out
    }

    /** 去掉占位符，返回一句完整的人话。 */
    private fun barePattern(pattern: String): String {
        BARE_OVERRIDE[pattern]?.let { return it }
        return pattern
            .replace(Regex("「%\\d+」"), "")
            .replace(Regex("%\\d+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifEmpty { "调用系统接口" }
    }

    /**
     * 从 Parcel 开头逐 4 字节扫描字符串字段。
     * DPM 多数方法第一个参数是 ComponentName，用 writeParcelable 写入，
     * 直接 readString 会把长度 int 当字符串读；逐位扫描能覆盖任意对齐的字符串。
     * 全程只移动读取位置，由 [fillPattern] 统一复位。
     */
    private fun scanStrings(data: Parcel, start: Int): List<String> {
        val out = ArrayList<String>()
        val end = minOf(data.dataSize(), start + 256)
        var pos = start
        while (pos + 4 <= end) {
            data.setDataPosition(pos)
            val len = runCatching { data.readInt() }.getOrElse { break }
            if (len in 1..96) {
                data.setDataPosition(pos)
                val s = runCatching { data.readString() }.getOrNull()
                if (s != null && s.length == len && s.all { it.code in 32..126 }) out.add(s)
            }
            pos += 4
        }
        return out
    }

    /** 过滤掉接口描述符与本应用自己的 ComponentName，剩下的才是目标参数。 */
    private fun candidateStrings(data: Parcel, start: Int): List<String> {
        val self = com.neodhizuku.more.BuildConfig.APPLICATION_ID
        return scanStrings(data, start).filter { s ->
            s != DPM_DESCRIPTOR &&
                s != self &&
                !s.startsWith("$self/") &&
                !s.startsWith("$self.") &&
                !s.startsWith("android.") &&
                !s.contains('/') &&
                !s.contains(' ')
        }
    }

    /** boolean 参数通常在末尾，取最后一个 0 / 1 的 int 字段。 */
    private fun lastBoolean(data: Parcel, start: Int): String? {
        val end = minOf(data.dataSize(), start + 256)
        var found: String? = null
        var pos = start
        while (pos + 4 <= end) {
            data.setDataPosition(pos)
            val v = runCatching { data.readInt() }.getOrElse { break }
            if (v == 0 || v == 1) found = if (v != 0) "启用" else "停用"
            pos += 4
        }
        return found
    }

    private fun Map<Int, String>?.orElseLoadCodeToName(): Map<Int, String> {
        this?.let { return it }
        val loaded = loadCodeMap()
        codeToName = loaded
        nameToCode = loaded.entries.associate { it.value to it.key }
        return loaded
    }

    private fun Map<String, Int>?.orElseLoadNameToCode(): Map<String, Int> {
        nameToCode?.let { return it }
        val loaded = loadCodeMap()
        codeToName = loaded
        nameToCode = loaded.entries.associate { it.value to it.key }
        return nameToCode!!
    }

    private fun loadCodeMap(): Map<Int, String> {
        val result = LinkedHashMap<Int, String>()
        runCatching {
            HiddenApiExempt.once()
            val clazz = Class.forName(STUB_CLASS)
            clazz.declaredFields.forEach { field ->
                if (!field.name.startsWith(TRANSACTION_PREFIX)) return@forEach
                if (field.type != Int::class.javaPrimitiveType &&
                    field.type != Integer.TYPE
                ) return@forEach
                field.isAccessible = true
                val value = field.getInt(null)
                val name = field.name.removePrefix(TRANSACTION_PREFIX)
                // 同一事务码可能被多个常量引用，保留先遇到的
                if (!result.containsKey(value)) result[value] = name
            }
        }
        com.neodhizuku.more.NeoLog.i(com.neodhizuku.more.NeoLog.SERVER) {
            "[DpmCatalog] 载入设备策略方法对照 ${result.size} 条"
        }
        return result
    }

    fun methodName(code: Int): String? = codeToName.orElseLoadCodeToName()[code]

    /**
     * 一句人话描述。
     * @param descriptor 目标 binder 的接口描述符；不是设备策略接口时直接回退
     * @param code 事务码
     * @param data 调用参数，可为空；为空时只显示固定描述，不带实参
     */
    fun describe(
        descriptor: String?,
        code: Int,
        data: Parcel? = null,
        context: Context? = null
    ): String {
        if (descriptor != DPM_DESCRIPTOR) {
            return "调用 ${targetLabel(descriptor)} 的事务 $code"
        }
        val name = methodName(code)
            ?: return "调用设备策略接口的事务 $code"
        val spec = CATALOG[name]
        if (spec == null) {
            // 未写进参数对照表的方法，先用清单里的本地化名称，再用补充名称表
            val human = context?.let { DpmPolicyStrings.name(it, name) } ?: name
            return if (human != name) human
            else EXTRA_LABELS[name] ?: "调用系统接口「$name」"
        }
        return if (data == null) barePattern(spec.pattern)
        else fillPattern(spec, data)
    }

    fun targetLabel(descriptor: String?): String = when {
        descriptor == null -> "未知接口"
        descriptor == DPM_DESCRIPTOR -> "设备策略接口"
        else -> descriptor.substringAfterLast('.')
    }

    fun interfaceLabel(context: Context, descriptor: String?, code: Int): String {
        if (descriptor != DPM_DESCRIPTOR) {
            return "${targetLabel(descriptor)}（事务 $code）"
        }
        val name = methodName(code)
            ?: return "设备策略接口（事务 $code）"
        val label = DpmPolicyStrings.readable(context, name)
        if (label != name) return label
        val spec = CATALOG[name]
        return if (spec != null) barePattern(spec.pattern)
        else EXTRA_LABELS[name] ?: "系统接口「$name」"
    }

    /**
     * 供外部判定：某次调用是否为擦除设备数据。
     * 反射一旦失效（Android 版本差异 / hidden API 豁免失败 / 方法改名），
     * 代价是反射失效期间设备策略调用需要逐次确认，用户可关闭擦除守卫恢复。
     */
    fun isWipe(binder: android.os.IBinder?, code: Int): Boolean {
        val descriptor = runCatching { binder?.interfaceDescriptor }.getOrNull()
        if (descriptor != DPM_DESCRIPTOR) return false
        val method = methodName(code) ?: return true
        return method == "wipeData" || method == "wipeDataWithReason"
    }

    /**
     * 反射出的对照表是否可用。
     */
    fun invalidateCache() {
        codeToName = null
        nameToCode = null
    }

    fun isCatalogLoaded(): Boolean = codeToName.orElseLoadCodeToName().isNotEmpty()
}
