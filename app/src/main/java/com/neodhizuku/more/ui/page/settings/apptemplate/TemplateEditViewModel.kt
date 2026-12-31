package com.neodhizuku.more.ui.page.settings.apptemplate

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.neodhizuku.more.data.settings.repo.ApiPolicyRepo
import com.neodhizuku.more.server.AppConfigStore
import com.neodhizuku.more.server.AppTemplate
import com.neodhizuku.more.server.DpmApiCatalog
import com.neodhizuku.more.server.DpmPolicyCatalog

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * 单套自定义模板的编辑状态。
 */
data class TemplateEditState(
    val loaded: Boolean = false,
    val missing: Boolean = false,
    val id: String = "",
    val name: String = "",
    val fullAccess: Boolean = false,
    val allowApi: Boolean = true,
    val blocked: Boolean = false,
    val rules: Map<String, Boolean> = emptyMap()
)

/**
 * 自定义 APP 配置模板的逐项编辑。
 * 保存时同步引用该模板的应用已展开的接口规则，服务端判定逻辑不变。
 */
class TemplateEditViewModel : ViewModel(), KoinComponent {

    private val apiPolicy: ApiPolicyRepo by inject()

    var state by mutableStateOf(TemplateEditState())
        private set

    var saved by mutableStateOf(false)
        private set

    fun load(id: String) {
        if (state.loaded && state.id == id) return
        viewModelScope.launch(Dispatchers.IO) {
            val tpl = AppConfigStore.template(id)
            val next = if (tpl == null || tpl.builtIn) {
                TemplateEditState(loaded = true, missing = true, id = id)
            } else {
                completeRules(tpl)
            }
            withContext(Dispatchers.Main) { state = next }
        }
    }

    private fun completeRules(tpl: AppTemplate): TemplateEditState {
        val rules = DpmPolicyCatalog.ALL.associate { def ->
            def.id to (tpl.rules[def.id] ?: def.defaultAllowed)
        }.toMutableMap().apply {
            tpl.rules.forEach { (key, value) ->
                if (DpmApiCatalog.txnRuleCode(key) != null) put(key, value)
            }
        }
        return TemplateEditState(
            loaded = true,
            id = tpl.id,
            name = tpl.name.orEmpty(),
            fullAccess = tpl.fullAccess,
            allowApi = tpl.allowApi,
            blocked = tpl.blocked,
            rules = rules
        )
    }

    fun setName(value: String) {
        state = state.copy(name = value)
    }

    fun setFullAccess(value: Boolean) {
        state = state.copy(fullAccess = value)
    }

    fun setAllowApi(value: Boolean) {
        state = state.copy(allowApi = value)
    }

    fun setBlocked(value: Boolean) {
        state = state.copy(blocked = value)
    }

    fun setRule(apiId: String, allowed: Boolean) {
        val next = state.rules.toMutableMap().apply { put(apiId, allowed) }
        state = state.copy(rules = next)
    }

    fun setAllRules(allowed: Boolean) {
        state = state.copy(rules = state.rules.mapValues { allowed })
    }

    fun save() {
        val snapshot = state
        if (snapshot.missing || snapshot.id.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val affected = AppConfigStore.updateTemplate(
                id = snapshot.id,
                name = snapshot.name,
                fullAccess = snapshot.fullAccess,
                allowApi = snapshot.allowApi,
                blocked = snapshot.blocked,
                rules = snapshot.rules
            )
            for (pkg in affected) {
                runCatching { apiPolicy.setAppAll(pkg, snapshot.rules) }
            }
            withContext(Dispatchers.Main) { saved = true }
        }
    }
}
