package com.neodhizuku.hook.system;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;

import com.neodhizuku.hook.HookLog;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 设备策略之外的执行器接管。对 package / permissionmgr / appops 的
 * Stub.onTransact 挂同一套钩子：只有授权表里的应用、且该服务在它自己的
 * 白名单（或全局白名单）内，才把整笔事务转给对应执行器重放。
 */
public final class ServiceRedirect {

    private static final String[][] TARGETS = {
        { "package", "android.content.pm.IPackageManager$Stub" },
        { "permissionmgr", "android.permission.IPermissionManager$Stub" },
        { "appops", "com.android.internal.app.IAppOpsService$Stub" }
    };

    private ServiceRedirect() { }

    public static List<String> install(ClassLoader cl) {
        List<String> installed = new ArrayList<>();
        for (String[] target : TARGETS) {
            try {
                Class<?> stub = XposedHelpers.findClass(target[1], cl);
                Method onTransact = stub.getDeclaredMethod(
                    "onTransact", int.class, Parcel.class, Parcel.class, int.class);
                XposedBridge.hookMethod(onTransact, new RedirectHook(target[0]));
                installed.add(target[0]);
            } catch (Throwable t) {
                HookLog.w("skip service redirect " + target[0] + ": " + t);
            }
        }
        HookLog.i("service redirect installed " + installed.size() + "/" + TARGETS.length);
        return installed;
    }

    public static List<String> availableTargets() {
        List<String> out = new ArrayList<>();
        for (String[] t : TARGETS) out.add(t[0]);
        return out;
    }

    private static final class RedirectHook extends XC_MethodHook {
        private final String name;

        RedirectHook(String name) {
            this.name = name;
        }

        @Override protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
            super.beforeHookedMethod(param);
            if (param == null || param.args == null || param.args.length < 4) return;
            if (!NeoSystemService.armed()) return;

            int uid = Binder.getCallingUid();
            if (!NeoSystemService.externalUid(uid)) return;

            NeoSystemService.Grant grant = NeoSystemService.grantFor(uid);
            if (grant == null || !grant.allowExec || !NeoSystemService.execRedirectOn()) return;
            if (!NeoSystemService.serviceEnabled(name, grant)) return;

            IBinder executor = NeoSystemService.executorFor(name);
            if (executor == null) return;

            int code = (Integer) param.args[0];
            Parcel data = (Parcel) param.args[1];
            Parcel reply = (Parcel) param.args[2];
            int flags = (Integer) param.args[3];
            Parcel forward = Parcel.obtain();
            try {
                forward.appendFrom(data, 0, data.dataSize());
                boolean ok = executor.transact(code, forward, reply, flags);
                param.setResult(ok);
                NeoSystemService.noteRedirect();
                NeoSystemService.noteEvent("redirect", uid,
                    name + " code=" + code + " pkg=" + grant.pkg);
            } catch (Throwable t) {
                HookLog.e("redirect " + name + " transaction " + code, t);
                NeoSystemService.noteEvent("redirect-fail", uid, name + " code=" + code);
                param.setThrowable(new SecurityException("NeoDhizuku redirect failed"));
            } finally {
                forward.recycle();
            }
        }
    }
}
