package com.neodhizuku.more.di

import com.neodhizuku.more.ui.page.settings.about.AboutViewModel
import com.neodhizuku.more.ui.page.settings.apipolicy.ApiPolicyViewModel
import com.neodhizuku.more.ui.page.settings.apptemplate.TemplateEditViewModel
import com.neodhizuku.more.ui.page.settings.apptemplate.TemplateManageViewModel
import com.neodhizuku.more.ui.page.settings.biometric.BiometricViewModel
import com.neodhizuku.more.ui.page.settings.activate.ActivateViewModel
import com.neodhizuku.more.ui.page.settings.app_management.AppManagementViewModel
import com.neodhizuku.more.ui.page.settings.app_management.AppDetailViewModel
import com.neodhizuku.more.ui.page.settings.blocklist.BlocklistViewModel
import com.neodhizuku.more.ui.page.settings.calllog.CallLogViewModel
import com.neodhizuku.more.ui.page.settings.debug.DebugViewModel
import com.neodhizuku.more.ui.page.settings.debug.RuntimeInfoViewModel
import com.neodhizuku.more.ui.page.settings.debug.RuntimeParamViewModel
import com.neodhizuku.more.ui.page.settings.debug.ServiceConfigViewModel
import com.neodhizuku.more.ui.page.settings.debug.ServiceFileEditViewModel
import com.neodhizuku.more.ui.page.settings.delegation.DelegationViewModel
import com.neodhizuku.more.ui.page.settings.experimental.ExperimentalViewModel
import com.neodhizuku.more.ui.page.settings.security.SecurityViewModel
import com.neodhizuku.more.ui.page.settings.system_management.SystemAppManagementViewModel
import com.neodhizuku.more.ui.page.settings.settings.SettingsViewModel
import com.neodhizuku.more.ui.page.settings.updatesettings.UpdateSettingsViewModel
import com.neodhizuku.more.ui.page.settings.whitelist.WhitelistViewModel

import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val viewModelModule = module {
    viewModel {
        AppManagementViewModel()
    }
    viewModel {
        AppDetailViewModel()
    }
    viewModel {
        ActivateViewModel()
    }
    viewModel {
        SettingsViewModel()
    }
    viewModel {
        BlocklistViewModel()
    }
    viewModel {
        CallLogViewModel()
    }
    viewModel {
        SecurityViewModel()
    }
    viewModel {
        ExperimentalViewModel()
    }
    viewModel {
        SystemAppManagementViewModel()
    }
    viewModel {
        DelegationViewModel()
    }
    viewModel {
        AboutViewModel()
    }
    viewModel {
        DebugViewModel()
    }
    viewModel {
        WhitelistViewModel()
    }
    viewModel {
        UpdateSettingsViewModel()
    }
    viewModel {
        ApiPolicyViewModel()
    }
    viewModel {
        TemplateManageViewModel()
    }
    viewModel {
        TemplateEditViewModel()
    }
    viewModel {
        BiometricViewModel()
    }
    viewModel {
        RuntimeParamViewModel()
    }
    viewModel {
        RuntimeInfoViewModel()
    }
    viewModel {
        ServiceConfigViewModel()
    }
    viewModel {
        ServiceFileEditViewModel()
    }
}