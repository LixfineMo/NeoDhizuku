package com.neodhizuku.more.ui.page.settings.system_management

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.neodhizuku.more.system.OwnerGrant
import com.neodhizuku.more.system.OwnerGrantStore
import com.neodhizuku.more.system.SystemBridge
import com.neodhizuku.more.system.SystemPolicy

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 系统接管管理页的状态源。只读系统侧摘要、审计流水与私有目录授权表，
 * 所有策略变更都通过 OwnerGrantStore 落库并同步到 system_server。
 */
class SystemAppManagementViewModel : ViewModel() {

    var stateText by mutableStateOf("")
        private set
    var online by mutableStateOf(false)
        private set
    var grants by mutableStateOf(emptyList<OwnerGrant>())
        private set
    var policy by mutableStateOf(SystemPolicy())
        private set
    var search by mutableStateOf("")
        private set
    var events by mutableStateOf("")
        private set
    var selection by mutableStateOf(emptySet<String>())
        private set

    init {
        // 系统侧流水在后台产生，只进页面刷一次会看不到刚发生的查询。
        // 只轮询状态与事件，不动授权表，避免打断正在编辑的开关与选择。
        viewModelScope.launch {
            while (isActive) {
                delay(2000L)
                val s = withContext(Dispatchers.IO) { SystemBridge.state() }
                val e = withContext(Dispatchers.IO) { SystemBridge.events() }
                stateText = s
                events = e
            }
        }
    }

    fun refresh() {
        online = SystemBridge.available()
        stateText = SystemBridge.state()
        events = SystemBridge.events()
        grants = OwnerGrantStore.list()
        policy = OwnerGrantStore.policy()
        selection = selection.filterTo(mutableSetOf()) { pkg -> grants.any { it.pkg == pkg } }
    }

    fun updateSearch(value: String) {
        search = value
    }

    fun revoke(pkg: String) {
        OwnerGrantStore.revoke(pkg)
        refresh()
    }

    fun toggleSelection(pkg: String) {
        val next = selection.toMutableSet()
        if (!next.add(pkg)) next.remove(pkg)
        selection = next
    }

    fun revokeSelected() {
        if (selection.isEmpty()) return
        OwnerGrantStore.revokeMany(selection)
        selection = emptySet()
        refresh()
    }

    fun setAppFlags(pkg: String, allowQuery: Boolean, allowExec: Boolean) {
        OwnerGrantStore.setFlags(pkg, allowQuery, allowExec)
        refresh()
    }

    fun spoofOnly(pkg: String) {
        OwnerGrantStore.spoofOnly(pkg)
        refresh()
    }

    fun setAppServices(pkg: String, services: String) {
        OwnerGrantStore.setAppServices(pkg, services)
        refresh()
    }

    fun setAppScope(pkg: String, scope: Int) {
        OwnerGrantStore.setAppScope(pkg, scope)
        refresh()
    }

    fun updatePolicy(value: SystemPolicy) {
        OwnerGrantStore.setPolicy(value)
        refresh()
    }

    fun clear() {
        OwnerGrantStore.clear()
        selection = emptySet()
        refresh()
    }

    fun toggleService(name: String, enabled: Boolean) {
        val set = policy.services.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
        if (enabled) set.add(name) else set.remove(name)
        updatePolicy(policy.copy(services = set.sorted().joinToString(",")))
    }

    fun toggleAppService(grant: OwnerGrant, name: String, enabled: Boolean) {
        val base = if (grant.services == "*") {
            policy.services.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            grant.services.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        }.toMutableSet()
        if (enabled) base.add(name) else base.remove(name)
        setAppServices(grant.pkg, if (base.isEmpty()) "" else base.sorted().joinToString(","))
    }

    fun exportText(): String = OwnerGrantStore.export()

    fun importText(text: String): Boolean {
        val ok = OwnerGrantStore.importSnapshot(text)
        if (ok) refresh()
        return ok
    }
}
