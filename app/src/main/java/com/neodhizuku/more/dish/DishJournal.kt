package com.neodhizuku.more.dish

import com.neodhizuku.more.NeoLog
import com.neodhizuku.more.data.settings.repo.SettingsRepo
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * dish 命令的流水记录适配层。
 * 只记命令前几个词，不记参数值，也不记命令输出；命令本体与退出码进运行日志。
 */
object DishJournal : KoinComponent {
    private const val MAX_WORDS = 3
    private val settingsRepo: SettingsRepo by inject()

    /** 沿用完整运行日志口径。 */
    fun isActive(): Boolean = runCatching {
        settingsRepo.isExperimentalVerboseLog
    }.getOrDefault(false)

    fun summarize(args: List<String>, words: Int = MAX_WORDS): String {
        val head = args.take(words).joinToString(" ")
        return if (args.size > words) "$head ..." else head
    }

    fun command(uid: Int, text: String) {
        NeoLog.i(NeoLog.SERVER) { "dish command: uid=$uid $text" }
    }

    fun completed(uid: Int, text: String, code: Int) {
        NeoLog.i(NeoLog.SERVER) { "dish done: uid=$uid exit=$code $text" }
    }

    fun denied(uid: Int, text: String) {
        NeoLog.w(NeoLog.PERM) { "dish denied: uid=$uid $text" }
    }

    fun error(text: String, t: Throwable? = null) {
        NeoLog.e(NeoLog.SERVER, { text }, t)
    }
}
