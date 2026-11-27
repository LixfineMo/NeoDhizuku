package com.neodhizuku.more.ui.page.settings.apptemplate

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.neodhizuku.more.data.settings.repo.ApiPolicyRepo
import com.neodhizuku.more.server.AppConfigStore
import com.neodhizuku.more.server.AppTemplate
import com.neodhizuku.more.server.DpmPolicyCatalog

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** 共享服务里的全局模板管理；不涉及任何单个应用。 */
class TemplateManageViewModel : ViewModel(), KoinComponent {

    private val apiPolicy: ApiPolicyRepo by inject()

    var templates by mutableStateOf(emptyList<AppTemplate>())
        private set

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch(Dispatchers.IO) {
            val list = AppConfigStore.templates()
            withContext(Dispatchers.Main) { templates = list }
        }
    }

    /** 新建模板以全局默认规则为种子，之后在应用详情页选它即可展开。 */
    fun add(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val seed = AppTemplate(
                id = "",
                name = null,
                builtIn = false,
                fullAccess = false,
                allowApi = true,
                blocked = false,
                rules = DpmPolicyCatalog.ALL.associate { it.id to it.defaultAllowed }
            )
            AppConfigStore.addTemplate(name, seed)
            reload()
        }
    }

    /** 删除后把原先引用它的应用已展开规则清掉，回落到全局配置。 */
    fun remove(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val affected = AppConfigStore.removeTemplate(id)
            for (pkg in affected) {
                runCatching { apiPolicy.clearAppAll(pkg) }
            }
            reload()
        }
    }
}
