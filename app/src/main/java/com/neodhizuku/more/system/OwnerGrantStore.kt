package com.neodhizuku.more.system

import android.content.Context
import android.util.Xml
import java.io.File
import java.io.StringWriter
import org.xmlpull.v1.XmlPullParser

const val SCOPE_ONCE = 1
const val SCOPE_OPERATION = 2
const val SCOPE_PERMANENT = 3
const val SERVICES_FOLLOW = "*"

data class OwnerGrant(
    val pkg: String,
    val uid: Int,
    val op: String,
    val time: Long,
    val admin: String = "",
    val label: String = "",
    val scope: Int = SCOPE_OPERATION,
    val services: String = SERVICES_FOLLOW,
    val admins: List<String> = emptyList(),
    val allowQuery: Boolean = true,
    val allowExec: Boolean = true
)

data class SystemPolicy(
    val querySpoof: Boolean = true,
    val execRedirect: Boolean = true,
    val services: String = "package,permissionmgr,appops"
)

/**
 * 接管授权与全局策略，落在应用私有目录的 XML 里。
 * 系统侧不直接读这个文件，由 SystemBridge.sync 把 snapshot 下发过去。
 */
object OwnerGrantStore {

    private const val FILE = "system_owner_grants.xml"
    private const val DEFAULT_SERVICES = "package,permissionmgr,appops"
    private val lock = Any()
    private lateinit var file: File
    private var cache: MutableList<OwnerGrant>? = null
    private var policyCache: SystemPolicy? = null

    fun init(context: Context) {
        if (!::file.isInitialized) file = File(context.applicationContext.filesDir, FILE)
    }

    fun has(pkg: String, op: String): Boolean = synchronized(lock) {
        load().any { it.pkg == pkg && (it.scope == SCOPE_PERMANENT || it.op == op) }
    }

    fun grant(
        pkg: String,
        uid: Int,
        op: String,
        admin: String,
        label: String,
        scope: Int,
        admins: List<String>
    ) {
        if (scope == SCOPE_ONCE) return
        synchronized(lock) {
            val list = load()
            if (scope == SCOPE_PERMANENT) list.removeAll { it.pkg == pkg }
            else list.removeAll { it.pkg == pkg && it.op == op }
            val merged = (admins + listOf(admin)).filter { it.isNotEmpty() }.distinct()
            list.add(
                OwnerGrant(
                    pkg = pkg, uid = uid, op = op, admin = admin, label = label,
                    scope = scope, admins = merged, time = System.currentTimeMillis()
                )
            )
            persist(list, policy())
            cache = list
            sync()
        }
    }

    fun adminsFor(uid: Int): List<String> = synchronized(lock) {
        load().filter { it.uid == uid }.flatMap { it.admins + listOf(it.admin) }
            .filter { it.isNotEmpty() }.distinct()
    }

    fun revoke(pkg: String) = revokeMany(setOf(pkg))

    fun revokeMany(pkgs: Set<String>) = synchronized(lock) {
        val list = load()
        list.removeAll { it.pkg in pkgs }
        persist(list, policy())
        cache = list
        sync()
    }

    fun setFlags(pkg: String, allowQuery: Boolean, allowExec: Boolean) = synchronized(lock) {
        val changed = load().map {
            if (it.pkg == pkg) it.copy(allowQuery = allowQuery, allowExec = allowExec) else it
        }.toMutableList()
        persist(changed, policy())
        cache = changed
        sync()
    }

    fun spoofOnly(pkg: String) = setFlags(pkg, true, false)

    fun setAppServices(pkg: String, services: String) = synchronized(lock) {
        val changed = load().map {
            if (it.pkg == pkg) it.copy(services = services) else it
        }.toMutableList()
        persist(changed, policy())
        cache = changed
        sync()
    }

    fun setAppScope(pkg: String, scope: Int) = synchronized(lock) {
        val changed = load().map {
            if (it.pkg == pkg) it.copy(scope = scope) else it
        }.toMutableList()
        persist(changed, policy())
        cache = changed
        sync()
    }

    fun setPolicy(value: SystemPolicy) = synchronized(lock) {
        policyCache = value
        persist(load(), value)
        sync()
    }

    fun policy(): SystemPolicy = synchronized(lock) {
        policyCache?.let { return it }
        load()
        policyCache ?: SystemPolicy()
    }

    fun list(): List<OwnerGrant> = synchronized(lock) { load().toList() }

    fun clear() = synchronized(lock) {
        cache = mutableListOf()
        persist(emptyList(), policy())
        sync()
    }

    fun export(): String = snapshot()

    fun importSnapshot(text: String): Boolean {
        return synchronized(lock) {
        val list = mutableListOf<OwnerGrant>()
        var p = SystemPolicy()
        var accepted = 0
        for (line in text.split('\n')) {
            val f = line.split('|')
            if (f.isEmpty()) continue
            if (f[0] == "P" && f.size >= 4) {
                val kv = f.drop(1).associate {
                    val eq = it.indexOf('=')
                    if (eq > 0) it.substring(0, eq) to it.substring(eq + 1) else "" to ""
                }
                p = SystemPolicy(
                    querySpoof = kv["querySpoof"] != "0",
                    execRedirect = kv["execRedirect"] != "0",
                    services = kv["services"] ?: DEFAULT_SERVICES
                )
                accepted++
            } else if (f[0] == "G" && f.size >= 8) {
                val uid = f[1].toIntOrNull() ?: continue
                val admins = if (f.size > 11) f[11].split(';').filter { it.isNotEmpty() } else emptyList()
                list.add(
                    OwnerGrant(
                        pkg = f[2], uid = uid, admin = f[3], op = f[4],
                        allowQuery = f[5] != "0", time = f[6].toLongOrNull() ?: 0L,
                        allowExec = f[7] != "0",
                        label = if (f.size > 8) f[8] else "",
                        scope = if (f.size > 9) f[9].toIntOrNull() ?: SCOPE_OPERATION else SCOPE_OPERATION,
                        services = if (f.size > 10 && f[10].isNotEmpty()) f[10] else SERVICES_FOLLOW,
                        admins = admins
                    )
                )
                accepted++
            }
        }
        if (accepted == 0) return@synchronized false
        policyCache = p
        cache = list
        persist(list, p)
        sync()
        true
        }
    }

    fun snapshot(): String = synchronized(lock) {
        val p = policy()
        val sb = StringBuilder()
        sb.append("P|querySpoof=").append(if (p.querySpoof) 1 else 0)
            .append("|execRedirect=").append(if (p.execRedirect) 1 else 0)
            .append("|services=").append(p.services).append('\n')
        load().forEach { g ->
            sb.append("G|").append(g.uid).append('|').append(g.pkg).append('|')
                .append(g.admin).append('|').append(g.op).append('|')
                .append(if (g.allowQuery) 1 else 0).append('|').append(g.time)
                .append('|').append(if (g.allowExec) 1 else 0).append('|')
                .append(g.label.replace('|', ' ').replace('\n', ' ').replace(';', ','))
                .append('|').append(g.scope).append('|')
                .append(g.services).append('|').append(g.admins.joinToString(";"))
                .append('\n')
        }
        sb.toString()
    }

    private fun sync() {
        runCatching { SystemBridge.sync() }
    }

    private fun load(): MutableList<OwnerGrant> {
        cache?.let { return it }
        val out = mutableListOf<OwnerGrant>()
        if (!::file.isInitialized || !file.exists()) {
            cache = out
            policyCache = SystemPolicy()
            return out
        }
        runCatching {
            val parser = Xml.newPullParser()
            file.inputStream().use { input ->
                parser.setInput(input, "UTF-8")
                var type = parser.eventType
                while (type != XmlPullParser.END_DOCUMENT) {
                    if (type == XmlPullParser.START_TAG) {
                        when (parser.name) {
                            "grants" -> {
                                policyCache = SystemPolicy(
                                    querySpoof = parser.attr("querySpoof", "1") != "0",
                                    execRedirect = parser.attr("execRedirect", "1") != "0",
                                    services = parser.attr("services", DEFAULT_SERVICES)
                                )
                            }
                            "grant" -> {
                                val admin = parser.attr("admin", "")
                                out.add(
                                    OwnerGrant(
                                        pkg = parser.attr("pkg", ""),
                                        uid = parser.attr("uid", "-1").toIntOrNull() ?: -1,
                                        op = parser.attr("op", ""),
                                        time = parser.attr("time", "0").toLongOrNull() ?: 0L,
                                        admin = admin,
                                        label = parser.attr("label", ""),
                                        scope = parser.attr("scope", SCOPE_OPERATION.toString())
                                            .toIntOrNull() ?: SCOPE_OPERATION,
                                        services = parser.attr("services", SERVICES_FOLLOW),
                                        admins = parser.attr("admins", admin)
                                            .split(';').filter { it.isNotEmpty() },
                                        allowQuery = parser.attr("aq", "1") != "0",
                                        allowExec = parser.attr("ae", "1") != "0"
                                    )
                                )
                            }
                        }
                    }
                    type = parser.next()
                }
            }
        }
        if (policyCache == null) policyCache = SystemPolicy()
        cache = out
        return out
    }

    private fun XmlPullParser.attr(name: String, fallback: String): String =
        getAttributeValue(null, name) ?: fallback

    private fun persist(list: List<OwnerGrant>, value: SystemPolicy) {
        if (!::file.isInitialized) return
        runCatching {
            val writer = StringWriter()
            val serializer = Xml.newSerializer()
            serializer.setOutput(writer)
            serializer.startDocument("UTF-8", true)
            serializer.startTag(null, "grants")
            serializer.attribute(null, "version", "3")
            serializer.attribute(null, "querySpoof", if (value.querySpoof) "1" else "0")
            serializer.attribute(null, "execRedirect", if (value.execRedirect) "1" else "0")
            serializer.attribute(null, "services", value.services)
            list.forEach { g ->
                serializer.startTag(null, "grant")
                serializer.attribute(null, "pkg", g.pkg)
                serializer.attribute(null, "uid", g.uid.toString())
                serializer.attribute(null, "op", g.op)
                serializer.attribute(null, "admin", g.admin)
                serializer.attribute(null, "label", g.label)
                serializer.attribute(null, "time", g.time.toString())
                serializer.attribute(null, "aq", if (g.allowQuery) "1" else "0")
                serializer.attribute(null, "ae", if (g.allowExec) "1" else "0")
                serializer.attribute(null, "scope", g.scope.toString())
                serializer.attribute(null, "services", g.services)
                serializer.attribute(null, "admins", g.admins.joinToString(";"))
                serializer.endTag(null, "grant")
            }
            serializer.endTag(null, "grants")
            serializer.endDocument()
            file.writeText(writer.toString())
        }
    }
}
