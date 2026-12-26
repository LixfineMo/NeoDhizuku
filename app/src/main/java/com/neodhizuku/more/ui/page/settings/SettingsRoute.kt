package com.neodhizuku.more.ui.page.settings

sealed class SettingsRoute(val route: String) {
    /** 底部四页的容器：内部用 HorizontalPager 承载，支持左右拖动切换 */
    data object Tabs : SettingsRoute("tabs")

    data object Home : SettingsRoute("home")
    data object AppManagement : SettingsRoute("app_management")
    /** 应用详细配置：uid 用于查授权记录，pkg 用于查接口配置与模板 */
    data object AppDetail : SettingsRoute("app_detail/{uid}/{pkg}") {
        fun route(uid: Int, pkg: String) = "app_detail/$uid/$pkg"
    }
    data object Blocklist : SettingsRoute("blocklist")
    data object CallLog : SettingsRoute("call_log")
    data object Settings : SettingsRoute("settings")
    data object Security : SettingsRoute("security")
    /** 设备认证（含生物识别保护）：从设置页「服务」板块进入 */
    data object DeviceAuth : SettingsRoute("device_auth")
    data object Whitelist : SettingsRoute("whitelist")
    /** 单项接口配置：逐个接口决定每个应用能用到哪一步 */
    data object ApiPolicy : SettingsRoute("api_policy")
    /** 全局 APP 配置模板：共享服务页进入 */
    data object AppConfigTemplate : SettingsRoute("app_config_template")
    /** 自定义模板编辑：逐项接口规则与三项总开关 */
    data object AppConfigTemplateEdit : SettingsRoute("app_config_template_edit/{id}") {
        fun route(id: String) = "app_config_template_edit/$id"
    }
    /** DAX 化 Xposed 模块：作用域与行为配置 */
    data object HookConfig : SettingsRoute("hook_config")
    /** 系统框架接管后的应用管理 */
    data object SystemAppManagement : SettingsRoute("system_app_management")
    data object Experimental : SettingsRoute("experimental")
    data object Delegation : SettingsRoute("delegation")
    data object Theme : SettingsRoute("theme")
    /** 首页卡片编排：显示、顺序与大小 */
    data object LayoutModify : SettingsRoute("layout_modify")
    data object About : SettingsRoute("about")
    /** 本应用与所用开源组件的许可清单 */
    data object OssLicenses : SettingsRoute("oss_licenses")
    /** 设备身份：动态包名的移除 / 转移 */
    data object OwnerIdentity : SettingsRoute("owner_identity")
    data object UpdateSettings : SettingsRoute("update_settings")
    data object Debug : SettingsRoute("debug")
    data object DebugUpdateConfig : SettingsRoute("debug_update_config")
    data object DebugRuntimeParams : SettingsRoute("debug_runtime_params")
    data object DebugRuntimeInfo : SettingsRoute("debug_runtime_info")
    data object DebugServiceFiles : SettingsRoute("debug_service_files")
    /** [key] 是私有文件相对路径的 URL-safe Base64，不含斜杠 */
    data object DebugServiceFileEdit : SettingsRoute("debug_service_file/{key}") {
        fun route(key: String) = "debug_service_file/$key"
    }
    /** 账户认证器管理：经 Shizuku 列账户、冻结/解冻认证器 */
    data object AccountManager : SettingsRoute("account_manager")
    /** 多用户管理：经 Shizuku 列用户、移除次要用户 */
    data object UserManager : SettingsRoute("user_manager")
    /** 应用内终端：直接执行 dish 指令 */
    data object Terminal : SettingsRoute("terminal")
    /** 导出页：脚本与可执行副本，供其他终端应用使用 */
    data object Dish : SettingsRoute("dish")
    /** 通过所有者权限开启本机 ADB TCP 端口 */
    data object AdbTcp : SettingsRoute("adb_tcp")
    data object QuickActivate : SettingsRoute("quick_activate")
    data object Activate : SettingsRoute("activate/{mode}") {
        enum class Mode {
            Dhizuku,
            Shizuku;
        }

        fun route(mode: Mode) = "activate/${mode.name}"
    }
}
