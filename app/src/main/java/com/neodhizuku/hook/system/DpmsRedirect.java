package com.neodhizuku.hook.system;

import android.content.ComponentName;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;

import com.neodhizuku.hook.HookLog;

import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * DpmsRedirect
 * ()
 * 接管 IDevicePolicyManager$Stub.onTransact 的设备策略事务
 * 判定类事务伪造 reply，其余转发给管理器执行器；未授权应用走系统原逻辑
 */
public final class DpmsRedirect {

    private static final String DESCRIPTOR = "android.app.admin.IDevicePolicyManager";
    private static final String SELF_PKG = "com.neodhizuku.more";
    /** 两个激活子命令归一到同一操作名，与 AIDL 路径共用授权记录。 */
    private static final String OWNER_OP = "setDeviceOwner";
    /**
     * dpm / cmd 命令走 Binder 的 shell 事务，不对应 AIDL 方法码，在本类统一处理。
     */
    private static final int SHELL_COMMAND_TRANSACTION = shellCommandTransaction();

    private DpmsRedirect() { }

    private static int shellCommandTransaction() {
        try {
            Field f = Binder.class.getDeclaredField("SHELL_COMMAND_TRANSACTION");
            f.setAccessible(true);
            return f.getInt(null);
        } catch (Throwable t) {
            return 0x5f434d44;
        }
    }

    public static boolean install(ClassLoader cl) {
        try {
            Class<?> stub = XposedHelpers.findClass(
                "android.app.admin.IDevicePolicyManager$Stub", cl);
            Class<?> iface = XposedHelpers.findClass(
                "android.app.admin.IDevicePolicyManager", cl);
            NeoSystemService.installOwnerCodes(stub, iface);

            Method onTransact = stub.getDeclaredMethod(
                "onTransact", int.class, Parcel.class, Parcel.class, int.class);
            XposedBridge.hookMethod(onTransact, new RedirectHook());
            NeoSystemService.setHookState("installed");
            HookLog.i("dpms onTransact hooked, ownerOps=" + NeoSystemService.ownerOpCount()
                + " queryOps=" + NeoSystemService.queryOpCount());
            return true;
        } catch (Throwable t) {
            NeoSystemService.setHookState("failed: " + t);
            HookLog.e("install dpms redirect", t);
            return false;
        }
    }

    private static final class RedirectHook extends XC_MethodHook {
        @Override protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
            super.beforeHookedMethod(param);
            if (param == null || param.args == null || param.args.length < 4) return;

            int uid = Binder.getCallingUid();

            int code = (Integer) param.args[0];
            Parcel data = (Parcel) param.args[1];
            Parcel reply = (Parcel) param.args[2];
            int flags = (Integer) param.args[3];

            // shell 事务必须排在 uid 判定之前：Shizuku 以 root 启动时
            // Binder.getCallingUid() == 0，按 uid 判定会直接放行给真 DPMS。
            if (code == SHELL_COMMAND_TRANSACTION) {
                handleShellCommand(param, data, reply, uid);
                return;
            }
            // 只排除 system_server 内部调用与管理器自身。shell(2000) / root(0)
            // 代发的激活申请必须继续往下走，否则整笔落到真 DPMS 撞「已有 DO」。
            if (NeoSystemService.systemCall(uid)) return;
            NeoSystemService.noteTx(code);
            if (!NeoSystemService.armed()) {
                NeoSystemService.notePass(uid, code, "disarmed");
                return;
            }

            // 资料管理员判定不接管，交回系统原逻辑。
            if (NeoSystemService.profileQueryOp(code) != null) return;

            String op = NeoSystemService.ownerOp(code);
            NeoSystemService.Decision decision = null;
            if (op != null) {
                ComponentName who = readAdminComponent(data);
                String admin = who == null ? "" : who.getClassName();
                // 调用方可能是 Shizuku 服务进程，按 uid 反查不到目标应用；
                // 必须以申请里的 ComponentName 包名作为授权表主键。
                String targetPkg = who == null ? "" : who.getPackageName();
                HookLog.i("NHook com.neodhizuku.more owner tx uid=" + uid
                    + " op=" + op + " pkg=" + targetPkg + " admin=" + admin);
                long id = NeoSystemService.nextId();
                decision = NeoSystemService.ask(id, uid, targetPkg, op, admin);
                if (decision == null) {
                    NeoSystemService.noteEvent("deny", uid, op);
                    param.setThrowable(new SecurityException("NeoDhizuku denied: " + op));
                    return;
                }
                NeoSystemService.noteEvent("allow", uid, op + " kind=" + decision.kind);
                // 资料管理员申请：同意后交回系统原逻辑，不接管。
                if (NeoSystemService.isProfileOwnerOp(op)) return;
                // 所有者申请本身不重放真 DPM：直接回成功，应用据此认为自己已完成激活。
                if (reply != null) {
                    try {
                        reply.setDataPosition(0);
                        reply.writeNoException();
                        // setActiveAdmin / transferOwnership / clearDeviceOwnerApp 返回 void，
                        // 多写一个 int 会让客户端的 Parcel 读指针错位。
                        if (returnsBoolean(op)) reply.writeInt(1);
                        param.setResult(true);
                        NeoSystemService.noteEvent("owner-ok", uid, op);
                        return;
                    } catch (Throwable t) {
                        reply.setDataPosition(0);
                    }
                }
            }

            NeoSystemService.Grant grant = NeoSystemService.grantFor(uid);
            if (grant == null && decision != null) grant = decision.grant(uid);
            // uid 反查失败、或事务自带包名与 key 不一致时，按包名再找一次。
            if (grant == null) grant = NeoSystemService.grantForPackage(readStringArg(data));
            // getDeviceOwnerComponent 之类不带包名，单接管应用时用唯一授权兜底。
            if (grant == null) grant = NeoSystemService.soleGrant();

            String query = NeoSystemService.queryOp(code);
            boolean spoofable = query != null && NeoSystemService.querySpoofOn()
                && (grant == null || grant.allowQuery);
            if (spoofable) {
                // 接管生效后判定伪造不依赖授权表；未记录的应用按 uid 反查包名构造临时授权，
                // 临时授权仅含查询权，不放开执行器重定向。
                NeoSystemService.Grant effective = grant;
                if (effective == null) {
                    String pkg = resolveProbePkg(uid, data);
                    effective = NeoSystemService.probeGrant(uid, pkg, pkg);
                }
                if (fakeQuery(query, data, reply, effective, uid)) {
                    HookLog.i("NHook com.neodhizuku.more query uid=" + uid
                        + " op=" + query + " pkg=" + effective.pkg
                        + (grant == null ? " probe" : " granted"));
                    param.setResult(true);
                    NeoSystemService.noteQuery();
                    NeoSystemService.noteEvent("query", uid, query + " pkg="
                        + effective.pkg + (grant == null ? " probe" : ""));
                    return;
                }
                NeoSystemService.notePass(uid, code, "query-unsupported op=" + query);
            }

            if (grant == null) {
                NeoSystemService.notePass(uid, code, "no-grant");
                return;
            }
            if (!grant.allowExec || !NeoSystemService.execRedirectOn()) {
                NeoSystemService.notePass(uid, code, "exec-off");
                return;
            }
            IBinder executor = NeoSystemService.executor();
            if (executor == null) {
                NeoSystemService.notePass(uid, code, "no-executor");
                return;
            }

            Parcel forward = Parcel.obtain();
            try {
                forward.appendFrom(data, 0, data.dataSize());
                boolean ok = executor.transact(code, forward, reply, flags);
                param.setResult(ok);
                NeoSystemService.noteRedirect();
                NeoSystemService.noteEvent("redirect", uid, "code=" + code + " pkg=" + grant.pkg);
            } catch (Throwable t) {
                HookLog.e("redirect transaction " + code, t);
                NeoSystemService.noteEvent("redirect-fail", uid, "code=" + code);
                param.setThrowable(new SecurityException("NeoDhizuku redirect failed"));
            } finally {
                forward.recycle();
            }
        }
    }

    private static boolean fakeQuery(String op, Parcel data, Parcel reply,
                                     NeoSystemService.Grant grant, int uid) {
        if (reply == null) return false;
        try {
            reply.setDataPosition(0);
            reply.writeNoException();
            if (op.startsWith("isDeviceOwnerApp") || "isDeviceOwner".equals(op)) {
                String arg = readStringArg(data);
                reply.writeInt(arg == null || arg.isEmpty() || arg.equals(grant.pkg) ? 1 : 0);
            } else if (op.startsWith("isDeviceManaged") || op.startsWith("isAdminActive")) {
                reply.writeInt(1);
            } else if (op.startsWith("getDeviceOwnerName")) {
                reply.writeString(grant.label.isEmpty() ? grant.pkg : grant.label);
            } else if (op.startsWith("getDeviceOwnerComponent")) {
                reply.writeInt(1);
                firstComponent(grant).writeToParcel(
                    reply, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
            } else if (op.startsWith("getActiveAdmins")) {
                reply.writeTypedList(componentsOf(grant));
            } else if (op.startsWith("getDeviceOwnerUser")) {
                reply.writeInt(uid / 100000);
            } else {
                // 名字命中但不属于可伪造集合：必须把 reply 复位，
                // 否则残留的 writeNoException 会让后续原方法的 reply 错位。
                reply.setDataPosition(0);
                return false;
            }
            return true;
        } catch (Throwable t) {
            HookLog.e("fake query " + op, t);
            reply.setDataPosition(0);
            return false;
        }
    }

    private static ComponentName firstComponent(NeoSystemService.Grant grant) {
        List<String> admins = grant.adminList();
        String cls = admins.isEmpty() ? ".DeviceAdminReceiver" : admins.get(0);
        if (cls.startsWith(".")) cls = grant.pkg + cls;
        if (!cls.contains("/") && !cls.contains(".")) cls = grant.pkg + "." + cls;
        return new ComponentName(grant.pkg, cls);
    }

    private static List<ComponentName> componentsOf(NeoSystemService.Grant grant) {
        List<ComponentName> out = new ArrayList<>();
        List<String> admins = grant.adminList();
        if (admins.isEmpty()) {
            admins = new ArrayList<>(java.util.Collections.singletonList(".DeviceAdminReceiver"));
        }
        for (String raw : admins) {
            String cls = raw;
            if (cls.startsWith(".")) cls = grant.pkg + cls;
            if (!cls.contains("/") && !cls.contains(".")) cls = grant.pkg + "." + cls;
            ComponentName cn = new ComponentName(grant.pkg, cls);
            if (!out.contains(cn)) out.add(cn);
        }
        if (out.isEmpty()) out.add(new ComponentName(grant.pkg, grant.pkg + ".DeviceAdminReceiver"));
        return out;
    }

    /**
     * system_server 内按 uid 反查包名。判定伪造要返回「调用方自己的
     * ComponentName」，没有授权记录时只能靠这里拿到真实包名。
     * 两条路都走系统内部接口，不需要应用进程参与。
     */
    private static String pkgForUid(int uid) {
        try {
            Class<?> ag = Class.forName("android.app.AppGlobals");
            Object ctx = ag.getMethod("getInitialApplication").invoke(null);
            if (ctx instanceof android.content.Context) {
                String[] pkgs = ((android.content.Context) ctx).getPackageManager()
                    .getPackagesForUid(uid);
                if (pkgs != null && pkgs.length > 0 && !pkgs[0].isEmpty()) return pkgs[0];
            }
        } catch (Throwable ignored) { }
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder b = (IBinder) sm.getMethod("getService", String.class)
                .invoke(null, "package");
            if (b == null) return "";
            Class<?> stub = Class.forName("android.content.pm.IPackageManager$Stub");
            Object pm = stub.getMethod("asInterface", IBinder.class).invoke(null, b);
            Class<?> iface = Class.forName("android.content.pm.IPackageManager");
            String[] pkgs = (String[]) iface.getMethod("getPackagesForUid", int.class)
                .invoke(pm, uid);
            if (pkgs != null && pkgs.length > 0 && !pkgs[0].isEmpty()) return pkgs[0];
        } catch (Throwable ignored) { }
        return "";
    }

    private static String readStringArg(Parcel data) {
        Parcel p = Parcel.obtain();
        try {
            p.appendFrom(data, 0, data.dataSize());
            p.setDataPosition(0);
            p.enforceInterface(DESCRIPTOR);
            return p.readString();
        } catch (Throwable t) {
            return null;
        } finally {
            p.recycle();
        }
    }

    /**
     * 从申请事务里解析目标 ComponentName。返回 pkg + cls 才能同时用于
     * 授权表主键与 Receiver 回显；只取 className 会在 shell 代发时丢包名。
     */
    private static ComponentName readAdminComponent(Parcel data) {
        Parcel p = Parcel.obtain();
        try {
            p.appendFrom(data, 0, data.dataSize());
            p.setDataPosition(0);
            p.enforceInterface(DESCRIPTOR);
            int start = p.dataPosition();
            // 布局一：int present + ComponentName
            try {
                int present = p.readInt();
                if (present != 0) {
                    ComponentName cn = ComponentName.CREATOR.createFromParcel(p);
                    if (validAdmin(cn)) return cn;
                }
            } catch (Throwable ignored) { }
            // 布局二：开头直接是 ComponentName
            p.setDataPosition(start);
            try {
                ComponentName cn = ComponentName.CREATOR.createFromParcel(p);
                if (validAdmin(cn)) return cn;
            } catch (Throwable ignored) { }
            // 布局三：带 userId 或多个 ComponentName，逐 4 字节滑窗扫描
            int limit = Math.min(start + 128, p.dataSize());
            for (int at = start; at < limit; at += 4) {
                p.setDataPosition(at);
                try {
                    ComponentName cn = ComponentName.CREATOR.createFromParcel(p);
                    if (validAdmin(cn)) return cn;
                } catch (Throwable ignored) { }
            }
            return null;
        } catch (Throwable t) {
            return null;
        } finally {
            p.recycle();
        }
    }

    private static boolean validAdmin(ComponentName cn) {
        return cn != null && cn.getPackageName() != null
            && !cn.getPackageName().isEmpty()
            && cn.getClassName() != null && !cn.getClassName().isEmpty();
    }

    /**
     * 判定伪造要回答「设备所有者是这个调用方自己」。按 uid 反查最准；
     * Shizuku 服务代发时 uid 是 shell/root，反查不到，依次回退到事务里
     * 自带的包名参数、唯一授权记录，最后才用 uid 占位。
     */
    private static String resolveProbePkg(int uid, Parcel data) {
        String pkg = pkgForUid(uid);
        if (!pkg.isEmpty()) return pkg;
        String arg = readStringArg(data);
        if (arg != null && arg.indexOf('.') > 0 && !arg.startsWith("android.")) return arg;
        NeoSystemService.Grant sole = NeoSystemService.soleGrant();
        if (sole != null && !sole.pkg.isEmpty()) return sole.pkg;
        return "uid:" + uid;
    }


    private static void handleShellCommand(XC_MethodHook.MethodHookParam param,
                                           Parcel data, Parcel reply, int callerUid) {
        // 进入函数即留诊断行；shell 事务 Parcel 布局因 ROM 而异，
        // 按原始字节扫描其中的 UTF-16 字符串。
        List<String> strings;
        try {
            strings = parcelStrings(data);
        } catch (Throwable t) {
            HookLog.w("NHook com.neodhizuku.more shell scan: " + t);
            return;
        }
        HookLog.i("NHook com.neodhizuku.more shell tx uid=" + callerUid
            + " size=" + (data == null ? -1 : data.dataSize())
            + " strs=" + preview(strings));

        // 同意后直接回成功，不落到真 DPMS。
        // 资料管理员命令交回系统原逻辑。
        String command = null;
        String ownerOp = null;
        for (String s : strings) {
            if ("set-device-owner".equals(s) || "set-active-admin".equals(s)) {
                command = s;
                ownerOp = OWNER_OP;
                break;
            }
            if ("remove-active-admin".equals(s)) {
                command = s;
                ownerOp = "removeActiveAdmin";
                break;
            }
        }
        if (command == null) return;   // 其它 dpm 子命令原样放行

        ComponentName who = null;
        for (String s : strings) {
            ComponentName cn = ComponentName.unflattenFromString(s);
            if (cn != null && cn.getPackageName() != null
                    && !cn.getPackageName().isEmpty()) {
                who = cn;
                break;
            }
        }
        String pkg = who == null ? "" : who.getPackageName();
        boolean armed = NeoSystemService.armed();
        HookLog.i("NHook com.neodhizuku.more shell cmd=" + command + " pkg=" + pkg
            + " admin=" + (who == null ? "" : who.getClassName())
            + " armed=" + armed + " callerUid=" + callerUid);
        if (!armed || who == null || pkg.isEmpty() || SELF_PKG.equals(pkg)) return;

        long id = NeoSystemService.nextId();
        NeoSystemService.Decision decision = NeoSystemService.ask(
            id, 0, pkg, ownerOp, who.getClassName());
        if (decision == null) {
            NeoSystemService.noteEvent("shell-deny", callerUid, command + " pkg=" + pkg);
            param.setThrowable(new SecurityException("NeoDhizuku denied: " + command));
            return;
        }
        NeoSystemService.noteEvent("shell-ok", callerUid,
            command + " pkg=" + pkg + " kind=" + decision.kind);

        // stdout 的 Success 不保证写入：不同 ROM 的 fd 位置不同；
        // 命令成功与否由 setResult(true) 决定，不依赖 stdout。
        ParcelFileDescriptor out = readOutFd(data);
        try {
            writeShellSuccess(out, command, who);
        } finally {
            closeQuietly(out);
        }
        // shell 事务只写 NoException，不能多写一个 int（客户端不读会错位）。
        if (reply != null) {
            try {
                reply.setDataPosition(0);
                reply.writeNoException();
            } catch (Throwable t) {
                HookLog.w("NHook com.neodhizuku.more shell reply: " + t);
                return;
            }
        }
        param.setResult(true);
        HookLog.i("NHook com.neodhizuku.more shell accepted pkg=" + pkg);
    }

    /** 只有这几个所有者事务返回 boolean，其余为 void。 */
    private static boolean returnsBoolean(String op) {
        return "setDeviceOwner".equals(op)
            || "setDeviceOwnerWithUserId".equals(op)
            || "setProfileOwner".equals(op);
    }

    private static List<String> parcelStrings(Parcel data) {
        List<String> out = new ArrayList<>();
        if (data == null) return out;
        byte[] b = data.marshall();
        for (int i = 0; i + 4 <= b.length; i += 4) {
            int len = (b[i] & 0xff) | ((b[i + 1] & 0xff) << 8)
                | ((b[i + 2] & 0xff) << 16) | ((b[i + 3] & 0xff) << 24);
            if (len <= 0 || len > 256) continue;
            int end = i + 4 + len * 2;
            if (end > b.length) continue;
            StringBuilder sb = new StringBuilder(len);
            boolean printable = true;
            for (int j = 0; j < len; j++) {
                int c = (b[i + 4 + j * 2] & 0xff)
                    | ((b[i + 4 + j * 2 + 1] & 0xff) << 8);
                if (c < 0x20 || c > 0x7e) { printable = false; break; }
                sb.append((char) c);
            }
            if (printable) out.add(sb.toString());
        }
        return out;
    }

    private static String preview(List<String> strings) {
        StringBuilder sb = new StringBuilder();
        int n = Math.min(strings.size(), 16);
        for (int i = 0; i < n; i++) {
            if (i > 0) sb.append('|');
            sb.append(strings.get(i));
            if (sb.length() > 320) break;
        }
        String s = sb.toString();
        return s.length() > 320 ? s.substring(0, 320) : s;
    }

    private static ParcelFileDescriptor readOutFd(Parcel data) {
        if (data == null) return null;
        Parcel p = Parcel.obtain();
        try {
            p.appendFrom(data, 0, data.dataSize());
            p.setDataPosition(0);
            ParcelFileDescriptor in = p.readFileDescriptor();
            ParcelFileDescriptor out = p.readFileDescriptor();
            ParcelFileDescriptor err = p.readFileDescriptor();
            closeQuietly(in);
            closeQuietly(err);
            return out;
        } catch (Throwable t) {
            return null;
        } finally {
            p.recycle();
        }
    }

    private static void closeQuietly(ParcelFileDescriptor fd) {
        if (fd == null) return;
        try { fd.close(); } catch (Throwable ignored) { }
    }

    private static void writeShellSuccess(ParcelFileDescriptor out,
                                          String command, ComponentName who) {
        if (out == null) return;
        try {
            FileOutputStream fos = new FileOutputStream(out.getFileDescriptor());
            fos.write(("Success: " + command + " -> " + who.flattenToShortString() + "\n")
                .getBytes(StandardCharsets.UTF_8));
            fos.flush();
        } catch (Throwable t) {
            HookLog.w("NHook com.neodhizuku.more shell stdout: " + t);
        }
    }
}
