package com.rosan.dhizuku.server_api;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.NonNull;

import com.rosan.app_process.AppProcess;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class DhizukuProcess extends AppProcess.None {
    private static final String TAG = "DhizukuProcess";

    private boolean legacyPrepared = false;

    private DhizukuProcess() {
        init();
    }

    public Context getContext() {
        return this.mContext;
    }

    /**
     * Android 8.0 / 8.1 上 ActivityManagerNative.getDefault() 被移除，
     * 进程库初始化时可能拿不到 IActivityManager，导致 isolatedServiceBinder
     * 返回空。这里从 ServiceManager 取回 binder 并写回库内部字段。
     * 字段匹配不到时记录日志并跳过，不影响其它版本的启动流程。
     */
    public synchronized void prepareForLegacy() {
        if (legacyPrepared) return;
        legacyPrepared = true;
        if (Build.VERSION.SDK_INT != Build.VERSION_CODES.O &&
            Build.VERSION.SDK_INT != Build.VERSION_CODES.O_MR1) return;
        try {
            Class<?> serviceManager = Class.forName("android.os.ServiceManager");
            Method getService = serviceManager.getDeclaredMethod("getService", String.class);
            IBinder binder = (IBinder) getService.invoke(null, Context.ACTIVITY_SERVICE);
            if (binder == null) {
                Log.w(TAG, "activity service binder unavailable on Android 8.x");
                return;
            }
            Class<?> stub = Class.forName("android.app.IActivityManager$Stub");
            Method asInterface = stub.getDeclaredMethod("asInterface", IBinder.class);
            Object manager = asInterface.invoke(null, binder);

            boolean patched = false;
            Class<?> type = getClass();
            while (type != null && type != Object.class) {
                for (Field field : type.getDeclaredFields()) {
                    Class<?> fieldType = field.getType();
                    String name = field.getName().toLowerCase();
                    boolean isBinder = IBinder.class.isAssignableFrom(fieldType);
                    boolean isManager = fieldType.getName().contains("IActivityManager");
                    if (!isBinder && !isManager) continue;
                    if (!name.contains("activity") && !name.contains("am")) continue;
                    field.setAccessible(true);
                    field.set(this, isBinder ? binder : manager);
                    patched = true;
                }
                type = type.getSuperclass();
            }
            Log.i(TAG, patched
                ? "IActivityManager rebound for Android 8.x"
                : "no matching IActivityManager field to rebind");
        } catch (Throwable t) {
            Log.w(TAG, "legacy IActivityManager rebind skipped", t);
        }
    }

    @SuppressLint("StaticFieldLeak")
    private static final DhizukuProcess mInstance = new DhizukuProcess();

    public static @NonNull DhizukuProcess get() {
        return mInstance;
    }
}
