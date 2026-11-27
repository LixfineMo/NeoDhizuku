package com.neodhizuku.more.system

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import com.neodhizuku.more.R

/**
 * 系统侧捕获到设备所有者 / 资料管理员申请时弹出的确认页。
 * 页面本身不持有任何特权，只负责把选择写回决定总线与 XML。
 */
class SystemOwnerRequestActivity : Activity() {

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_PKG = "pkg"
        const val EXTRA_UID = "uid"
        const val EXTRA_OP = "op"
        const val EXTRA_ADMIN = "admin"
        const val EXTRA_LABEL = "label"
        const val EXTRA_ADMINS = "admins"
    }

    private var decided = false
    private var id = -1L
    private var pkg = ""
    private var uid = -1
    private var op = ""
    private var admin = ""
    private var label = ""
    private var admins = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        id = intent.getLongExtra(EXTRA_ID, -1L)
        pkg = intent.getStringExtra(EXTRA_PKG).orEmpty()
        uid = intent.getIntExtra(EXTRA_UID, -1)
        op = intent.getStringExtra(EXTRA_OP).orEmpty()
        admin = intent.getStringExtra(EXTRA_ADMIN).orEmpty()
        label = intent.getStringExtra(EXTRA_LABEL).orEmpty()
        admins = intent.getStringExtra(EXTRA_ADMINS).orEmpty()
        if (id < 0L) {
            finish()
            return
        }
        val items = arrayOf(
            getString(R.string.system_owner_once),
            getString(R.string.system_owner_operation),
            getString(R.string.system_owner_permanent),
            getString(R.string.system_owner_deny)
        )
        val kinds = intArrayOf(SCOPE_ONCE, SCOPE_OPERATION, SCOPE_PERMANENT, 0)
        AlertDialog.Builder(this)
            .setTitle("$pkg · $op")
            .setItems(items) { _, which -> decide(kinds[which]) }
            .setOnDismissListener { decide(0) }
            .show()
    }

    private fun decide(kind: Int) {
        if (decided) return
        decided = true
        if (kind != 0) {
            OwnerGrantStore.grant(
                pkg = pkg,
                uid = uid,
                op = op,
                admin = admin,
                label = label,
                scope = kind,
                admins = admins.split(';').filter { it.isNotEmpty() }
            )
        }
        OwnerDecisionBus.complete(id, kind, "")
        SystemDecisionNotifier.cancel(this, id)
        finish()
    }
}
