package com.neodhizuku.more.dish

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.neodhizuku.more.NeoLog
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/** Writes the `dish` launcher into a folder picked by the user. The client classes live in the APK. */
object DishExporter {
    const val SCRIPT_NAME = "dish"
    private const val MIME = "application/octet-stream"
    private const val TAG = "DishExport"
    private val clock = SimpleDateFormat("HH:mm:ss", Locale.ROOT)

    private val history = ArrayDeque<String>()

    @Volatile
    var lastResult: String = ""
        private set

    @Synchronized
    private fun record(level: Char, step: String, text: String, tr: Throwable? = null) {
        val line = "${clock.format(Date())} $level $step: $text"
        when (level) {
            'E' -> {
                Log.e(TAG, "$step: $text", tr)
                NeoLog.e(NeoLog.UI, { "dish export $step: $text" }, tr)
            }
            'W' -> {
                Log.w(TAG, "$step: $text")
                NeoLog.w(NeoLog.UI) { "dish export $step: $text" }
            }
            'I' -> {
                Log.i(TAG, "$step: $text")
                NeoLog.i(NeoLog.UI) { "dish export $step: $text" }
            }
            else -> Log.d(TAG, "$step: $text")
        }
        history.addLast(line)
        while (history.size > 40) history.removeFirst()
        lastResult = line
    }

    fun note(step: String, text: String) = record('D', step, text)
    fun success(step: String, text: String) = record('I', step, text)
    fun warn(step: String, text: String) = record('W', step, text)
    fun failure(step: String, text: String, tr: Throwable? = null) = record('E', step, text, tr)

    @Synchronized
    fun history(): List<String> = history.toList()

    fun diagnose(context: Context): List<String> = buildList {
        add("SAF CreateDocument: ${canCreateDocument(context)}")
        add("externalFilesDir: ${context.getExternalFilesDir(null)?.absolutePath ?: "-"}")
        add("filesDir: ${context.filesDir.absolutePath}")
        add("package: ${context.packageName}")
        val assetResult = runCatching {
            context.assets.open(SCRIPT_NAME).bufferedReader().use { it.readText() }
        }
        val asset = assetResult.getOrNull()
        if (asset == null) {
            add("asset dish: cannot read (${assetResult.exceptionOrNull()?.message})")
            return@buildList
        }
        add("asset dish: ${asset.toByteArray().size} bytes, placeholder=${asset.contains("__PACKAGE__")}")
        val script = runCatching { scriptText(context) }.getOrDefault("")
        add("rendered dish: ${script.toByteArray().size} bytes, placeholder=${script.contains("__PACKAGE__")}")
        add("history: ${history().size} entries")
        addAll(history())
    }

    /** SAF 一步直出单文件：写字面量到用户选中的 Uri。 */
    @Throws(IOException::class)
    fun exportToUri(context: Context, uri: Uri) {
        try {
            val script = scriptText(context)
            note("exportToUri", "uri=$uri bytes=${script.toByteArray().size}")
            val resolver = context.contentResolver
            val stream = runCatching { resolver.openOutputStream(uri, "w") }
                .onFailure { warn("exportToUri", "mode w rejected (${it.message}), retry default") }
                .getOrNull() ?: resolver.openOutputStream(uri)
                ?: throw IOException("cannot open $uri")
            stream.use {
                it.write(script.toByteArray())
                it.flush()
            }
            success("exportToUri", "wrote $uri bytes=${script.toByteArray().size}")
        } catch (e: Exception) {
            failure("exportToUri", "uri=$uri: ${e.javaClass.simpleName}: ${e.message}", e)
            throw e
        }
    }

    /** 无 SAF 时写到用户填写的目录（默认本机存储）。 */
    @Throws(IOException::class)
    fun exportToDir(context: Context, path: String): java.io.File {
        try {
            val dir = java.io.File(path)
            note("exportToDir", "path=$path")
            if (!dir.isDirectory && !dir.mkdirs()) throw IOException("cannot create $dir")
            if (!dir.canWrite()) throw IOException("directory is not writable: $dir")
            val file = java.io.File(dir, SCRIPT_NAME)
            val script = scriptText(context)
            file.writeText(script)
            val size = file.length()
            if (size != script.toByteArray().size.toLong()) {
                throw IOException("size mismatch: wrote ${script.toByteArray().size}, read $size")
            }
            success("exportToDir", "wrote ${file.absolutePath} bytes=$size")
            return file
        } catch (e: Exception) {
            failure("exportToDir", "path=$path: ${e.javaClass.simpleName}: ${e.message}", e)
            throw e
        }
    }

    /**
     * 导出一份外部可访问的副本并置可执行位。
     * 共享存储通常 noexec，这一步不能让脚本就地执行，但免去用户自己找文件：
     * 复制到 Termux 的 $PREFIX/bin/ 后 chmod +x 即可直接 dish help。
     */
    @Throws(IOException::class)
    fun exportExecutable(context: Context): java.io.File {
        try {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            val file = java.io.File(dir, SCRIPT_NAME)
            note("exportExecutable", "target=${file.absolutePath}")
            val script = scriptText(context)
            file.writeText(script)
            val size = file.length()
            if (size != script.toByteArray().size.toLong()) {
                throw IOException("size mismatch: wrote ${script.toByteArray().size}, read $size")
            }
            val flagged = file.setExecutable(true, false)
            if (!flagged) {
                val rc = runCatching {
                    java.lang.Runtime.getRuntime().exec("chmod 755 ${file.absolutePath}").waitFor()
                }.getOrDefault(-1)
                warn("exportExecutable", "setExecutable failed, chmod rc=$rc")
            }
            if (!file.canExecute()) {
                warn("exportExecutable", "noexec filesystem, copy to \$PREFIX/bin before chmod +x")
            }
            success("exportExecutable", "wrote ${file.absolutePath} bytes=$size executable=${file.canExecute()}")
            return file
        } catch (e: Exception) {
            failure("exportExecutable", "${e.javaClass.simpleName}: ${e.message}", e)
            throw e
        }
    }

    /** 系统里是否有能处理 ACTION_CREATE_DOCUMENT 的应用（SAF 或文件管理器）。 */
    fun canCreateDocument(context: Context): Boolean {
        val value = runCatching {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = MIME
                putExtra(Intent.EXTRA_TITLE, SCRIPT_NAME)
            }
            intent.resolveActivity(context.packageManager) != null
        }.getOrDefault(false)
        Log.d(TAG, "canCreateDocument: $value")
        return value
    }

    private fun scriptText(context: Context): String {
        val raw = context.assets.open(SCRIPT_NAME).bufferedReader().use { it.readText() }
        if (!raw.contains("__PACKAGE__")) {
            warn("scriptText", "asset has no __PACKAGE__ placeholder")
        }
        return raw.replace("__PACKAGE__", context.packageName)
    }

    /**
     * Fallback for devices without a folder picker (many Android TV boxes): writes the script to
     * the app's own folder (Android/data/<package>/files/dish), reachable with `adb pull` / `adb shell`.
     * Returns the folder.
     */
    @Throws(IOException::class)
    fun exportToAppFolder(context: Context): java.io.File {
        try {
            val dir = java.io.File(context.getExternalFilesDir(null) ?: context.filesDir, "dish")
            if (!dir.isDirectory && !dir.mkdirs()) throw IOException("cannot create $dir")
            java.io.File(dir, SCRIPT_NAME).writeText(scriptText(context))
            success("exportToAppFolder", "wrote ${dir.absolutePath}")
            return dir
        } catch (e: Exception) {
            failure("exportToAppFolder", "${e.javaClass.simpleName}: ${e.message}", e)
            throw e
        }
    }

    @Throws(IOException::class)
    fun export(context: Context, tree: Uri) {
        try {
            val treeId = DocumentsContract.getTreeDocumentId(tree)
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, treeId)
            val script = scriptText(context)
            note("export", "tree=$tree bytes=${script.toByteArray().size}")
            write(context, tree, treeId, parent, SCRIPT_NAME) { it.write(script.toByteArray()) }
            success("export", "wrote tree=$tree bytes=${script.toByteArray().size}")
        } catch (e: Exception) {
            failure("export", "tree=$tree: ${e.javaClass.simpleName}: ${e.message}", e)
            throw e
        }
    }

    private fun write(
        context: Context,
        tree: Uri,
        treeId: String,
        parent: Uri,
        name: String,
        block: (OutputStream) -> Unit
    ) {
        val resolver = context.contentResolver
        findChild(context, tree, treeId, name)?.let {
            DocumentsContract.deleteDocument(resolver, it)
        }
        val doc = DocumentsContract.createDocument(resolver, parent, MIME, name)
            ?: throw IOException("cannot create $name")
        val stream = resolver.openOutputStream(doc, "w")
            ?: resolver.openOutputStream(doc)
            ?: throw IOException("cannot open $name")
        stream.use(block)
    }

    private fun findChild(context: Context, tree: Uri, treeId: String, name: String): Uri? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId)
        context.contentResolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null, null, null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.getString(1) == name) {
                    return DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0))
                }
            }
        }
        return null
    }
}
