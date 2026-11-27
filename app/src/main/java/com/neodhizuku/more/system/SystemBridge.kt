package com.neodhizuku.more.system

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.util.Base64
import android.util.Log

/**
 * 管理器进程一侧的系统通道。激活后把执行器与确认回调 attach 给
 * system_server，并把授权表快照下发过去；未激活时整条链路保持静默。
 */
@SuppressLint("StaticFieldLeak")
object SystemBridge {

    private const val TAG = "NeoSystem"
    private const val SERVICE = "neodhizuku.system"
    private const val DECISION_TIMEOUT_MS = 30_000L
    private const val RETRY_DELAY_MS = 3000L
    private const val MAX_RETRY = 20

    private val SERVICE_NAMES = arrayOf("package", "permissionmgr", "appops")
    private val SERVICE_CANDIDATES: Map<String, List<String>> = mapOf(
        "package" to listOf("package"),
        "permissionmgr" to listOf("permissionmgr", "permission"),
        "appops" to listOf("appops")
    )

    // 仅保存 applicationContext，不持有 Activity。
    @SuppressLint("StaticFieldLeak")
    private lateinit var app: Context
    private val main: Handler by lazy { Handler(Looper.getMainLooper()) }
    @Volatile private var attached = false
    /** 最近一次身份同步结果，用于重挂与管理页打开时补挂。 */
    @Volatile private var ownerActive = false
    /** 最近一次 getService 失败原因，仅用于诊断，不参与逻辑。 */
    @Volatile private var lastServiceError: String? = null

    private val executor = object : android.os.Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            val real = getService("device_policy") ?: return false
            val forward = Parcel.obtain()
            return try {
                forward.appendFrom(data, 0, data.dataSize())
                real.transact(code, forward, reply, flags)
            } finally {
                forward.recycle()
            }
        }
    }

    private val serviceExecutors = SERVICE_NAMES.associateWith { name ->
        val candidates = SERVICE_CANDIDATES[name].orEmpty()
        object : android.os.Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                val real = candidates.firstNotNullOfOrNull { getService(it) } ?: return false
                val forward = Parcel.obtain()
                return try {
                    forward.appendFrom(data, 0, data.dataSize())
                    real.transact(code, forward, reply, flags)
                } finally {
                    forward.recycle()
                }
            }
        }
    }

    private val callback = object : INeoSystemCallback.Stub() {
        override fun requestOwnerDecision(
            id: Long, uid: Int, pkgName: String?, op: String?, admin: String?
        ): String {
            val operation = op.orEmpty()
            // dpm shell 命令的 callingUid 是 shell / Shizuku，不是目标应用；
            // 这类申请由系统侧把目标包名传进来，uid 传 0 作为哨兵。
            val pkg = pkgName.orEmpty().ifEmpty { packageForUid(uid) }
            // 授权表以包名为主键，调用方 uid 可能只是 Shizuku 服务进程
            // （shell 2000 / root 0）。始终优先用包名反查应用真实 uid，
            // 否则记录按 shell uid 落库，之后应用进程查询就匹配不上。
            val resolved = uidForPackage(pkg)
            val realUid = if (resolved > 0) resolved else uid
            val label = labelFor(pkg)
            val rawAdmin = admin.orEmpty().ifEmpty { resolveAdmin(pkg) }
            val admins = (OwnerGrantStore.adminsFor(realUid) + listOf(rawAdmin))
                .filter { it.isNotEmpty() }.distinct().joinToString(";")
            log("decision request id=$id callerUid=$uid pkg=$pkg realUid=$realUid op=$operation admin=$rawAdmin")

            if (OwnerGrantStore.has(pkg, operation)) {
                log("decision existing grant id=$id pkg=$pkg")
                return payload(SCOPE_OPERATION, pkg, rawAdmin, label, admins)
            }

            OwnerDecisionBus.create(id)
            val ctx = app
            val intent = Intent(ctx, SystemOwnerRequestActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(SystemOwnerRequestActivity.EXTRA_ID, id)
                putExtra(SystemOwnerRequestActivity.EXTRA_PKG, pkg)
                putExtra(SystemOwnerRequestActivity.EXTRA_UID, realUid)
                putExtra(SystemOwnerRequestActivity.EXTRA_OP, operation)
                putExtra(SystemOwnerRequestActivity.EXTRA_ADMIN, rawAdmin)
                putExtra(SystemOwnerRequestActivity.EXTRA_LABEL, label)
                putExtra(SystemOwnerRequestActivity.EXTRA_ADMINS, admins)
            }
            main.post {
                val started = runCatching<Unit> { ctx.startActivity(intent) }.isSuccess
                if (!started) {
                    SystemDecisionNotifier.notify(ctx, id, pkg, realUid, operation, rawAdmin, label, admins)
                }
            }
            main.postDelayed({
                if (OwnerDecisionBus.isPending(id)) {
                    SystemDecisionNotifier.notify(ctx, id, pkg, realUid, operation, rawAdmin, label, admins)
                }
            }, 1200L)

            val decision = OwnerDecisionBus.await(id, DECISION_TIMEOUT_MS)
            SystemDecisionNotifier.cancel(ctx, id)
            log("decision result id=$id kind=${decision.kind} pkg=$pkg realUid=$realUid")
            if (decision.kind == 0) return "0||||"
            return payload(decision.kind, pkg, rawAdmin, label, admins)
        }
    }

    private fun log(msg: String) {
        Log.i(TAG, "com.neodhizuku.more $msg")
    }

    fun init(context: Context) {
        if (!::app.isInitialized) {
            app = context.applicationContext
            OwnerGrantStore.init(app)
            SystemDecisionNotifier.init(app)
        }
    }

    fun onOwnerChanged(isOwner: Boolean) {
        if (!::app.isInitialized) return
        ownerActive = isOwner
        attached = attachNow(isOwner)
        log("onOwnerChanged isOwner=$isOwner attached=$attached")
        if (isOwner && !attached) scheduleRetry(0)
    }

    private fun ensureAttached() {
        if (attached || !ownerActive || !::app.isInitialized) return
        attached = attachNow(true)
        log("ensureAttached attached=$attached")
    }

    private fun attachNow(isOwner: Boolean): Boolean {
        val binder = getService(SERVICE)
        if (binder == null) {
            log("attach: service '$SERVICE' not found; lastError=$lastServiceError")
            return false
        }
        val result = runCatching<Boolean> {
            val svc = INeoSystem.Stub.asInterface(binder)
            if (!svc.ping()) return@runCatching false
            svc.attach(executor, callback, isOwner)
            SERVICE_NAMES.forEach { name ->
                serviceExecutors[name]?.let { svc.attachExecutor(name, it) }
            }
            svc.applyPolicy(OwnerGrantStore.snapshot())
            true
        }
        result.onFailure { log("attach: binder call failed: $it") }
        return result.getOrDefault(false)
    }

    private fun scheduleRetry(attempt: Int) {
        if (attempt >= MAX_RETRY) return
        main.postDelayed({
            if (attached) return@postDelayed
            log("attach retry #${attempt + 1}")
            attached = attachNow(true)
            if (!attached) scheduleRetry(attempt + 1)
        }, RETRY_DELAY_MS)
    }

    fun sync() {
        if (!::app.isInitialized) return
        val binder = getService(SERVICE) ?: return
        runCatching<Unit> {
            INeoSystem.Stub.asInterface(binder).applyPolicy(OwnerGrantStore.snapshot())
        }
    }

    fun state(): String {
        val binder = getService(SERVICE) ?: return "unavailable"
        ensureAttached()
        val text = runCatching<String> { INeoSystem.Stub.asInterface(binder).state() }
            .getOrDefault("unavailable")
        // 系统侧解挂时，打开管理页补挂一次。
        if ("armed=false" in text && ownerActive) {
            attached = attachNow(true)
            log("state: armed=false -> reattach=$attached")
        }
        return text
    }

    fun events(): String {
        val binder = getService(SERVICE) ?: return ""
        ensureAttached()
        return runCatching<String> { INeoSystem.Stub.asInterface(binder).events() }
            .getOrDefault("")
    }

    fun available(): Boolean {
        val binder = getService(SERVICE) ?: return false
        ensureAttached()
        return runCatching<Boolean> { INeoSystem.Stub.asInterface(binder).ping() }.getOrDefault(false)
    }

    fun getService(name: String): IBinder? {
        val r = runCatching<IBinder?> {
            val cl = Class.forName("android.os.ServiceManager")
            cl.getMethod("getService", String::class.java).invoke(null, name) as? IBinder
        }
        r.onFailure { if (name == SERVICE) lastServiceError = it.toString() }
        return r.getOrNull()
    }

    private fun packageForUid(uid: Int): String =
        runCatching { app.packageManager.getPackagesForUid(uid)?.firstOrNull() }
            .getOrNull().orEmpty()

    private fun uidForPackage(pkg: String): Int = runCatching {
        app.packageManager.getApplicationInfo(pkg, 0).uid
    }.getOrDefault(0)

    private fun labelFor(pkg: String): String = runCatching {
        app.packageManager.getApplicationInfo(pkg, 0)
            .loadLabel(app.packageManager).toString()
    }.getOrDefault(pkg)

    private fun resolveAdmin(pkg: String): String = runCatching {
        val intent = Intent("android.app.action.DEVICE_ADMIN_ENABLED").setPackage(pkg)
        app.packageManager.queryBroadcastReceivers(intent, 0)
            .firstOrNull()?.activityInfo?.name.orEmpty()
    }.getOrDefault("")

    private fun payload(kind: Int, pkg: String, admin: String, label: String, admins: String): String {
        fun enc(s: String) = Base64.encodeToString(s.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        return "$kind|${enc(pkg)}|${enc(admin)}|${enc(label)}|${enc(admins)}"
    }
}
