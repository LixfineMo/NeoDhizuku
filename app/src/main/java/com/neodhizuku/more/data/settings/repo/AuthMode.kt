package com.neodhizuku.more.data.settings.repo

/** 何时要求锁屏凭据（PIN / 图案 / 密码、指纹、面容）。 */
enum class AuthMode {
    /** 从不（默认）。 */
    Off,

    /** 敏感操作前：授权应用、启用危险命令、激活等。 */
    Confirm,

    /** 打开应用时（以及短暂退到后台后）。 */
    Entry,

    /** 两者都要。 */
    Both;

    val onConfirm: Boolean get() = this == Confirm || this == Both
    val onEntry: Boolean get() = this == Entry || this == Both

    companion object {
        fun of(name: String?): AuthMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: Off
    }
}
