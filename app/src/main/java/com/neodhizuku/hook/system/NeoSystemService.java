package com.neodhizuku.hook.system;

import android.os.Binder;
import android.os.IBinder;
import android.os.ServiceManager;
import android.util.Base64;

import com.neodhizuku.hook.HookLog;
import com.neodhizuku.more.system.INeoSystem;
import com.neodhizuku.more.system.INeoSystemCallback;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 系统框架作用域内的唯一入口。由 SystemHook 在 system_server 进程里 publish，
 * 应用层通道（HookConfigProvider / AndroidM）完全不经过这里。
 *
 * armed 的语义：executor + callback 都由管理器进程在激活后 attach 进来，
 * 在此之前所有 hook 保持 no-op，系统行为与普通设备一致。
 *
 * 授权表与全局策略由管理器进程通过 applyPolicy 下发，这里只持只读副本，
 * 不直接读写应用私有目录。
 */
public final class NeoSystemService {

    public static final String NAME = "neodhizuku.system";
    public static final String SERVICE_DPM = "device_policy";
    public static final String[] EXTRA_SERVICES = { "package", "permissionmgr", "appops" };
    /** 逐应用服务白名单里表示「跟随全局策略」。 */
    public static final String SERVICES_FOLLOW = "*";

    public static final int DENY = 0;
    public static final int ONCE = 1;
    public static final int OPERATION = 2;
    public static final int PERMANENT = 3;

    private static volatile boolean enabled = false;
    private static volatile IBinder executor = null;
    private static volatile INeoSystemCallback callback = null;
    private static volatile int ownerUid = -1;
    private static volatile String hookState = "no-hook";
    private static volatile String hookInstalled = "";
    private static volatile String hookMissing = "";
    private static final AtomicLong REDIRECTS = new AtomicLong(0);
    private static final AtomicLong QUERIES = new AtomicLong(0);
    private static final AtomicLong POLICY_VERSION = new AtomicLong(0);
    private static final AtomicLong PASSES = new AtomicLong(0);

    /** AIDL 生成类里的全部事务码：code -> 方法名。 */
    private static final Map<Integer, String> ALL_CODES = new HashMap<>();
    /** 放行事件按 code + 原因去重记录。 */
    private static final java.util.Set<String> NOTED = new java.util.HashSet<>();
    private static volatile int txFieldCount = 0;
    private static volatile int lastTxCode = -1;
    private static volatile String lastTxName = "";

    private static volatile boolean querySpoof = true;
    private static volatile boolean execRedirect = true;
    private static volatile String services = "package,permissionmgr,appops";

    private static final AtomicLong SEQ = new AtomicLong(1);
    private static final Map<String, Integer> OWNER_CODES = new HashMap<>();
    private static final Map<String, Integer> QUERY_CODES = new HashMap<>();
    private static final Map<String, Integer> PROFILE_CODES = new HashMap<>();
    /** 资料管理员判定类事务：不接管、不伪造、不转发，直接交回系统原逻辑。 */
    private static final Map<String, Integer> PROFILE_QUERY_CODES = new HashMap<>();
    private static final Map<Integer, Grant> GRANTS = new HashMap<>();
    private static final Map<String, IBinder> EXECUTORS = new HashMap<>();
    private static final ArrayDeque<String> EVENTS = new ArrayDeque<>();
    private static final int MAX_EVENTS = 60;

    private NeoSystemService() { }

    public static void publish() {
        ServiceManager.addService(NAME, new Stub());
        HookLog.i("system service published: " + NAME);
    }

    public static void installOwnerCodes(Class<?> stub, Class<?> iface) {
        // 事务码来自 AIDL 生成类的 TRANSACTION_* 常量；扫描全部静态 int 常量
        // 建 code -> 方法名 全表后按前缀归类，覆盖 ROM 变体。
        int fields = 0;
        synchronized (ALL_CODES) {
            ALL_CODES.clear();
            for (Class<?> c : new Class<?>[] { stub, iface }) {
                if (c == null) continue;
                java.lang.reflect.Field[] fs;
                try { fs = c.getDeclaredFields(); }
                catch (Throwable t) { continue; }
                for (java.lang.reflect.Field f : fs) {
                    String n = f.getName();
                    if (!n.startsWith("TRANSACTION_")) continue;
                    if (f.getType() != int.class
                        || !java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    try {
                        f.setAccessible(true);
                        int code = f.getInt(null);
                        if (code <= 0) continue;
                        fields++;
                        String op = n.substring("TRANSACTION_".length());
                        String prev = ALL_CODES.get(code);
                        // 同一 code 的别名取较短名称。
                        if (prev == null || op.length() < prev.length()) {
                            ALL_CODES.put(code, op);
                        }
                    } catch (Throwable ignored) { }
                }
            }
        }
        txFieldCount = fields;

        OWNER_CODES.clear();
        QUERY_CODES.clear();
        PROFILE_QUERY_CODES.clear();
        PROFILE_CODES.clear();
        for (Map.Entry<Integer, String> e : ALL_CODES.entrySet()) {
            int code = e.getKey();
            String op = e.getValue();
            if (isOwnerOp(op)) OWNER_CODES.put(op, code);
            else if (isProfileQueryOp(op)) PROFILE_QUERY_CODES.put(op, code);
            else if (isQueryOp(op)) QUERY_CODES.put(op, code);
        }
        // 常量被内联、一个字段都扫不到时，退回按名反射。
        if (OWNER_CODES.isEmpty()) {
            for (String op : new String[] { "setDeviceOwner", "setProfileOwner",
                    "setActiveAdmin", "transferOwnership", "clearDeviceOwnerApp",
                    "setDeviceOwnerWithUserId" }) putCode(OWNER_CODES, stub, iface, op);
        }
        if (QUERY_CODES.isEmpty()) {
            for (String op : new String[] { "isDeviceOwnerApp", "isDeviceManaged",
                    "isAdminActive", "isDeviceOwner", "getDeviceOwnerComponent",
                    "getDeviceOwnerName", "getActiveAdmins", "getDeviceOwnerUserId" })
                putCode(QUERY_CODES, stub, iface, op);
        }
        if (PROFILE_QUERY_CODES.isEmpty()) {
            for (String op : new String[] { "isProfileOwnerApp", "getProfileOwner",
                    "isProfileOwner" }) putCode(PROFILE_QUERY_CODES, stub, iface, op);
        }
        for (Map.Entry<String, Integer> e : OWNER_CODES.entrySet()) {
            if (e.getKey().startsWith("setProfileOwner")) {
                PROFILE_CODES.put(e.getKey(), e.getValue());
            }
        }
        HookLog.i("NHook com.neodhizuku.more tx fields=" + fields
            + " ownerOps=" + OWNER_CODES.size() + " queryOps=" + QUERY_CODES.size()
            + " profileQueries=" + PROFILE_QUERY_CODES.size());
    }

    private static boolean isOwnerOp(String op) {
        return op.startsWith("setDeviceOwner") || op.startsWith("setProfileOwner")
            || op.startsWith("setActiveAdmin") || op.startsWith("transferOwnership")
            || op.startsWith("clearDeviceOwnerApp");
    }

    private static boolean isQueryOp(String op) {
        return op.startsWith("isDeviceOwnerApp") || op.startsWith("isDeviceManaged")
            || op.startsWith("isAdminActive") || "isDeviceOwner".equals(op)
            || op.startsWith("getDeviceOwnerComponent")
            || op.startsWith("getDeviceOwnerName")
            || op.startsWith("getActiveAdmins")
            || op.startsWith("getDeviceOwnerUser");
    }

    private static boolean isProfileQueryOp(String op) {
        return op.startsWith("isProfileOwner") || op.startsWith("getProfileOwner");
    }

    public static String nameOf(int code) {
        synchronized (ALL_CODES) {
            String s = ALL_CODES.get(code);
            return s == null ? "?" : s;
        }
    }

    public static void noteTx(int code) {
        lastTxCode = code;
        lastTxName = nameOf(code);
    }

    private static void putCode(Map<String, Integer> target, Class<?> stub, Class<?> iface, String op) {
        int code = transaction(stub, iface, op);
        if (code > 0) target.put(op, code);
    }

    private static int transaction(Class<?> stub, Class<?> iface, String op) {
        String key = "TRANSACTION_" + op;
        for (Class<?> c : new Class<?>[] { stub, iface }) {
            if (c == null) continue;
            try {
                java.lang.reflect.Field f = c.getDeclaredField(key);
                f.setAccessible(true);
                return f.getInt(null);
            } catch (Throwable ignored) { }
        }
        return -1;
    }

    public static String ownerOp(int code) {
        return findByCode(OWNER_CODES, code);
    }

    public static String queryOp(int code) {
        return findByCode(QUERY_CODES, code);
    }

    public static String profileQueryOp(int code) {
        return findByCode(PROFILE_QUERY_CODES, code);
    }

    private static String findByCode(Map<String, Integer> map, int code) {
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (e.getValue() == code) return e.getKey();
        }
        return null;
    }

    public static boolean isProfileOwnerOp(String op) {
        return PROFILE_CODES.containsKey(op);
    }

    public static int ownerOpCount() {
        return OWNER_CODES.size();
    }

    public static int queryOpCount() {
        return QUERY_CODES.size();
    }

    public static boolean armed() {
        return enabled && executor != null && callback != null && executor.isBinderAlive();
    }

    public static boolean internalUid(int uid) {
        return uid == android.os.Process.SYSTEM_UID || uid == 0 || uid == ownerUid;
    }

    /**
     * 只接管第三方应用进程。系统服务进程（uid &lt; 10000）一律放行，
     * 用于执行器重定向：package / permission / appops 不给 shell 或系统进程代理。
     */
    public static boolean externalUid(int uid) {
        return uid >= 10000 && !internalUid(uid);
    }

    /**
     * systemCall
     * (uid)
     * 判断设备策略事务是否属于系统内部调用
     * shell / root 代发的激活申请不算内部调用；系统界面状态不经 Binder.onTransact 读取
     */
    public static boolean systemCall(int uid) {
        return uid == android.os.Process.SYSTEM_UID || uid == ownerUid;
    }

    /** 未入授权表的应用也允许判定伪造，但不允许执行器重定向。 */
    public static Grant probeGrant(int uid, String pkg, String label) {
        return new Grant(uid, pkg, "", "", true, false, label, SERVICES_FOLLOW, "");
    }

    /** 放行也留痕，按 code 去重。 */
    public static void notePass(int uid, int code, String reason) {
        PASSES.incrementAndGet();
        synchronized (NOTED) {
            if (!NOTED.add(code + ":" + reason)) return;
        }
        noteEvent("pass", uid, "code=" + code + " op=" + nameOf(code) + " " + reason);
    }

    public static IBinder executor() {
        return executor;
    }

    public static IBinder executorFor(String name) {
        if (SERVICE_DPM.equals(name)) return executor;
        synchronized (EXECUTORS) {
            return EXECUTORS.get(name);
        }
    }

    public static boolean serviceEnabled(String name, Grant grant) {
        String s = services;
        if (grant != null && grant.services != null && !grant.services.isEmpty()
                && !SERVICES_FOLLOW.equals(grant.services)) {
            s = grant.services;
        }
        if (s == null || s.isEmpty()) return false;
        for (String part : s.split(",")) {
            if (part.trim().equals(name)) return true;
        }
        return false;
    }

    public static boolean querySpoofOn() {
        return querySpoof;
    }

    public static boolean execRedirectOn() {
        return execRedirect;
    }

    public static Grant grantFor(int uid) {
        synchronized (GRANTS) {
            return GRANTS.get(uid);
        }
    }

    public static Grant grantForPackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        synchronized (GRANTS) {
            for (Grant g : GRANTS.values()) {
                if (pkg.equals(g.pkg)) return g;
            }
        }
        return null;
    }

    public static Grant soleGrant() {
        synchronized (GRANTS) {
            return GRANTS.size() == 1 ? GRANTS.values().iterator().next() : null;
        }
    }

    public static void noteRedirect() {
        REDIRECTS.incrementAndGet();
    }

    public static void noteQuery() {
        QUERIES.incrementAndGet();
    }

    public static void noteEvent(String type, int uid, String detail) {
        String line = android.text.format.DateFormat.format("HH:mm:ss", System.currentTimeMillis())
            + " " + type + " uid=" + uid + (detail == null ? "" : " " + detail);
        synchronized (EVENTS) {
            if (EVENTS.size() >= MAX_EVENTS) EVENTS.removeFirst();
            EVENTS.addLast(line);
        }
    }

    public static String events() {
        synchronized (EVENTS) {
            StringBuilder sb = new StringBuilder();
            for (String s : EVENTS) sb.append(s).append('\n');
            return sb.toString();
        }
    }

    public static long nextId() {
        return SEQ.getAndIncrement();
    }

    public static Decision ask(long id, int uid, String pkg, String op, String admin) {
        INeoSystemCallback cb = callback;
        if (cb == null) return null;
        try {
            return Decision.parse(cb.requestOwnerDecision(id, uid, pkg, op, admin));
        } catch (Throwable t) {
            HookLog.e("owner decision callback", t);
            noteEvent("callback-fail", 0, String.valueOf(t));
            // 仅在回调 Binder 失活时解除挂载。
            try {
                if (cb != null && !cb.asBinder().isBinderAlive()) disarm();
            } catch (Throwable ignored) { }
            return null;
        }
    }

    public static void setHookState(String s) {
        hookState = s;
    }

    public static void setHookReport(String installed, String missing) {
        hookInstalled = installed == null ? "" : installed;
        hookMissing = missing == null ? "" : missing;
    }

    public static void applyPolicy(String snapshot) {
        if (snapshot == null) return;
        Map<Integer, Grant> next = new HashMap<>();
        boolean qs = true;
        boolean er = true;
        String svc = "package,permissionmgr,appops";
        for (String line : snapshot.split("\n")) {
            if (line == null || line.isEmpty()) continue;
            String[] f = line.split("\\|", -1);
            if (f.length == 0) continue;
            if ("P".equals(f[0])) {
                for (int i = 1; i < f.length; i++) {
                    int eq = f[i].indexOf('=');
                    if (eq <= 0) continue;
                    String k = f[i].substring(0, eq);
                    String v = f[i].substring(eq + 1);
                    if ("querySpoof".equals(k)) qs = "1".equals(v);
                    else if ("execRedirect".equals(k)) er = "1".equals(v);
                    else if ("services".equals(k)) svc = v;
                }
            } else if ("G".equals(f[0]) && f.length >= 8) {
                try {
                    int uid = Integer.parseInt(f[1]);
                    boolean aq = !"0".equals(f[5]);
                    boolean ae = !"0".equals(f[7]);
                    String label = f.length > 8 ? f[8] : "";
                    String sv = f.length > 10 && !f[10].isEmpty() ? f[10] : SERVICES_FOLLOW;
                    String admins = f.length > 11 ? f[11] : "";
                    next.put(uid, new Grant(uid, f[2], f[3], f[4], aq, ae, label, sv, admins));
                } catch (Throwable ignored) { }
            }
        }
        synchronized (GRANTS) {
            GRANTS.clear();
            GRANTS.putAll(next);
        }
        querySpoof = qs;
        execRedirect = er;
        services = svc;
        POLICY_VERSION.incrementAndGet();
        HookLog.i("policy v" + POLICY_VERSION.get() + " grants=" + next.size()
            + " querySpoof=" + qs + " execRedirect=" + er);
    }

    private static void disarm() {
        enabled = false;
        executor = null;
        callback = null;
    }

    public static final class Decision {
        public final int kind;
        public final String pkg;
        public final String admin;
        public final String label;
        public final String admins;

        private Decision(int kind, String pkg, String admin, String label, String admins) {
            this.kind = kind;
            this.pkg = pkg == null ? "" : pkg;
            this.admin = admin == null ? "" : admin;
            this.label = label == null ? "" : label;
            this.admins = admins == null ? "" : admins;
        }

        public Grant grant(int uid) {
            return new Grant(uid, pkg.isEmpty() ? "uid:" + uid : pkg, admin, "",
                true, true, label, SERVICES_FOLLOW, admins);
        }

        public static Decision parse(String raw) {
            if (raw == null || raw.isEmpty()) return null;
            String[] f = raw.split("\\|", -1);
            int kind;
            try { kind = Integer.parseInt(f[0]); }
            catch (Throwable t) { return null; }
            if (kind <= 0) return null;
            return new Decision(kind, dec(f, 1), dec(f, 2), dec(f, 3), dec(f, 4));
        }

        private static String dec(String[] f, int index) {
            if (f.length <= index || f[index].isEmpty()) return "";
            try {
                return new String(Base64.decode(f[index], Base64.DEFAULT), "UTF-8");
            } catch (Throwable t) {
                return "";
            }
        }
    }

    public static final class Grant {
        public final int uid;
        public final String pkg;
        public final String admin;
        public final String op;
        public final boolean allowQuery;
        public final boolean allowExec;
        public final String label;
        public final String services;
        public final String admins;

        Grant(int uid, String pkg, String admin, String op, boolean allowQuery,
              boolean allowExec, String label, String services, String admins) {
            this.uid = uid;
            this.pkg = pkg == null ? "" : pkg;
            this.admin = admin == null ? "" : admin;
            this.op = op == null ? "" : op;
            this.allowQuery = allowQuery;
            this.allowExec = allowExec;
            this.label = label == null ? "" : label;
            this.services = services == null || services.isEmpty() ? SERVICES_FOLLOW : services;
            this.admins = admins == null ? "" : admins;
        }

        public List<String> adminList() {
            List<String> out = new ArrayList<>();
            if (!admins.isEmpty()) {
                for (String s : admins.split(";")) {
                    if (!s.trim().isEmpty()) out.add(s.trim());
                }
            }
            if (out.isEmpty() && !admin.isEmpty()) out.add(admin);
            return out;
        }
    }

    private static final class Stub extends INeoSystem.Stub {
        @Override public boolean ping() {
            return true;
        }

        @Override public void attach(IBinder executor, INeoSystemCallback callback, boolean enabled) {
            NeoSystemService.ownerUid = Binder.getCallingUid();
            NeoSystemService.executor = executor;
            NeoSystemService.callback = callback;
            NeoSystemService.enabled = enabled;
            HookLog.i("system attach uid=" + NeoSystemService.ownerUid + " enabled=" + enabled);
        }

        @Override public void attachExecutor(String name, IBinder binder) {
            synchronized (EXECUTORS) {
                if (binder == null) EXECUTORS.remove(name);
                else EXECUTORS.put(name, binder);
            }
        }

        @Override public void applyPolicy(String snapshot) {
            NeoSystemService.applyPolicy(snapshot);
        }

        @Override public void setEnabled(boolean enabled) {
            NeoSystemService.enabled = enabled;
        }

        @Override public String state() {
            int grants;
            synchronized (GRANTS) { grants = GRANTS.size(); }
            int ex;
            synchronized (EXECUTORS) { ex = EXECUTORS.size(); }
            int ev;
            synchronized (EVENTS) { ev = EVENTS.size(); }
            return "hook=" + hookState
                + "\ninstalled=" + hookInstalled
                + "\nmissing=" + hookMissing
                + "\narmed=" + armed() + " ownerUid=" + ownerUid
                + " callbackAlive=" + (callback != null && callback.asBinder().isBinderAlive())
                + " executorAlive=" + (executor != null && executor.isBinderAlive())
                + "\nredirects=" + REDIRECTS.get() + " queries=" + QUERIES.get()
                + " passes=" + PASSES.get()
                + "\ntxFields=" + txFieldCount
                + " ownerOps=" + OWNER_CODES.size() + " queryOps=" + QUERY_CODES.size()
                + " profileQueries=" + PROFILE_QUERY_CODES.size()
                + "\nlastTx=" + lastTxCode + "/" + lastTxName
                + "\ngrants=" + grants + " executors=" + ex + " services=" + services
                + "\npolicy=v" + POLICY_VERSION.get() + " events=" + ev;
        }

        @Override public String events() {
            return NeoSystemService.events();
        }
    }
}
