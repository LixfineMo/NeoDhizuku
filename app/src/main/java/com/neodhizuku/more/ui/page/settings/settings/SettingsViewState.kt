package com.neodhizuku.more.ui.page.settings.settings

data class SettingsViewState(
    val whitelistMode: Boolean = false,
    val dhizukuEnabled: Boolean = true,
    val appDailyLogLimit: Int = 1000,
)
