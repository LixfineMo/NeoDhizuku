package com.neodhizuku.more.ui.activity

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

class OwnerTransferConfirmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching {
            startActivity(
                Intent(this, SettingsActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        finish()
    }
}
