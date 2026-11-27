package com.neodhizuku.hook.system;

import android.content.ComponentName;
import android.os.Binder;

import com.neodhizuku.hook.HookLog;

import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * dpm shell 命令路径的所有者申请接管。
 *
 * Shizuku 一键激活执行的是 `dpm set-device-owner <component>`，它走
 * IDevicePolicyManager$Stub.onTransact 的 SHELL_COMMAND_TRANSACTION，
 * 由 DevicePolicyManagerService.onShellCommand 进入 ShellCommand.exec，
 * 不会命中任何 TRANSACTION_setDeviceOwner 常量。DpmsRedirect 只按事务码
 * 拦截，因此这条链会落到真 DPMS 的 enforceCanSetDeviceOwnerLocked，
 * 因设备已有 DO 而抛 IllegalStateException。
 *
 * 这里直接挂在 ShellCommand 的 onCommand 上：识别子命令与目标 ComponentName，
 * 走同一套弹窗 / 授权决策，同意后写成功输出并返回 0，不执行也不重放原命令
 * （重放同样会撞真 DO 检查）。
 */
public final class ShellCommandRedirect {

    private static final String CMD_CLASS =
        "com.android.server.devicepolicy.DevicePolicyManagerServiceShellCommand";
    private static final String SELF_PKG = "com.neodhizuku.more";
    /** 两个子命令归到同一操作名，与 AIDL 路径的 setDeviceOwner 共用授权记录。 */
    private static final String OWNER_OP = "setDeviceOwner";

    private ShellCommandRedirect() { }

    public static boolean install(ClassLoader cl) {
        try {
            Class<?> cmd = XposedHelpers.findClass(CMD_CLASS, cl);
            Method onCommand = cmd.getDeclaredMethod("onCommand", String.class);
            XposedBridge.hookMethod(onCommand, new OwnerCommandHook(onCommand.getReturnType()));
            HookLog.i("dpm shell command hooked, returnType=" + onCommand.getReturnType());
            return true;
        } catch (Throwable t) {
            HookLog.e("install dpm shell command redirect", t);
            return false;
        }
    }

    private static final class OwnerCommandHook extends XC_MethodHook {
        private final Class<?> returnType;

        OwnerCommandHook(Class<?> returnType) {
            this.returnType = returnType;
        }

        @Override protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
            super.beforeHookedMethod(param);
            if (param == null || param.args == null || param.args.length < 1) return;
            if (!NeoSystemService.armed()) return;

            String command = param.args[0] instanceof String ? (String) param.args[0] : "";
            boolean deviceOwner = "set-device-owner".equals(command);
            boolean activeAdmin = "set-active-admin".equals(command);
            if (!deviceOwner && !activeAdmin) return;

            int uid = Binder.getCallingUid();
            if (!NeoSystemService.externalUid(uid)) return;

            ComponentName who = readComponent(param.thisObject);
            if (who == null) return;
            String pkg = who.getPackageName();
            if (pkg == null || pkg.isEmpty() || SELF_PKG.equals(pkg)) return;

            String admin = who.getClassName();
            long id = NeoSystemService.nextId();
            NeoSystemService.Decision decision =
                NeoSystemService.ask(id, 0, pkg, OWNER_OP, admin);
            if (decision == null) {
                NeoSystemService.noteEvent("shell-deny", uid, command + " pkg=" + pkg);
                param.setThrowable(new SecurityException("NeoDhizuku denied: " + command));
                return;
            }

            NeoSystemService.noteEvent("shell-ok", uid,
                command + " pkg=" + pkg + " kind=" + decision.kind);
            try {
                Method out = findNoArgMethod(param.thisObject.getClass(), "getOutPrintWriter");
                if (out != null) {
                    Object pw = out.invoke(param.thisObject);
                    if (pw instanceof PrintWriter) {
                        ((PrintWriter) pw).println(
                            "Success: " + command + " -> " + who.flattenToShortString());
                    }
                }
            } catch (Throwable ignored) { }
            param.setResult(returnType == void.class ? null : 0);
        }
    }

    private static ComponentName readComponent(Object shellCommand) {
        try {
            Field argsField = findFieldOfType(shellCommand.getClass(), String[].class);
            if (argsField == null) {
                HookLog.w("read dpm component: args field not found");
                return null;
            }
            String[] args = (String[]) argsField.get(shellCommand);
            if (args == null) return null;
            // 子命令名、--user 0 等自然跳过；只认能 unflatten 的 ComponentName。
            for (String s : args) {
                if (s == null || s.startsWith("--")) continue;
                ComponentName cn = ComponentName.unflattenFromString(s);
                if (cn != null && cn.getPackageName() != null) return cn;
            }
        } catch (Throwable t) {
            HookLog.w("read dpm component: " + t);
        }
        return null;
    }

    private static Field findFieldOfType(Class<?> type, Class<?> fieldType) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (fieldType.equals(f.getType())) {
                    f.setAccessible(true);
                    return f;
                }
            }
        }
        return null;
    }

    private static Method findNoArgMethod(Class<?> type, String name) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) { }
        }
        return null;
    }
}
