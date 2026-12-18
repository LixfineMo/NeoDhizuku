package com.neodhizuku.more.ui.page.settings.app_management

/** 软件管理的标签页。黑名单已拆到独立页面，不在这里。 */
enum class AppTab {
    /** 已授权：allowApi = true 且未拉黑 */
    Authorized,

    /** 未授权：有记录但 allowApi = false，或从未请求过（已声明权限） */
    Unauthorized
}

data class AppManagementViewState(
    val loading: Boolean = true,
    val data: List<AppManagementViewData> = emptyList(),
    /** 当前选中的标签 */
    val tab: AppTab = AppTab.Authorized,
    /** 列出所有声明使用 API 的应用，含未入库的 */
    val showDeclared: Boolean = false
)

/**
 * 从设置页跳转到应用管理时，指定默认标签。
 * 用进程内临时变量传递，不改动 NavHost 的 composable(route=...) 签名。
 */
data object AppManagementStartTab {
    @Volatile
    var tab: AppTab = AppTab.Authorized
}
