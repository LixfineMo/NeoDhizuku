package com.rosan.dhizuku.server_api;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

import com.rosan.dhizuku.aidl.IDhizuku;
import com.rosan.dhizuku.aidl.IDhizukuClient;
import com.rosan.dhizuku.aidl.IDhizukuRemoteProcess;
import com.rosan.dhizuku.aidl.IDhizukuRequestPermissionListener;
import com.rosan.dhizuku.aidl.IDhizukuUserServiceConnection;
import com.rosan.dhizuku.api.DhizukuUserServiceArgs;
import com.rosan.dhizuku.shared.DhizukuVariables;

import java.util.Arrays;
import java.util.LinkedHashMap;

@SuppressWarnings("RedundantThrows")
public abstract class DhizukuService extends IDhizuku.Stub {
    protected Context mContext;

    protected DevicePolicyManager mManager;

    protected ComponentName mAdmin;

    protected IDhizukuClient mClient;

    public DhizukuService(@NonNull Context context, ComponentName admin, IDhizukuClient client) {
        mContext = context;
        mManager = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        mAdmin = admin;
        mClient = client;
    }

    @Override
    public int getVersionCode() {
        return Variables.SERVICE_VERSION_CODE;
    }

    public boolean isPermissionGranted() {
        try {
            enforceCallingPermission(null);
            return true;
        } catch (SecurityException ignored) {
            return false;
        }
    }

    public abstract boolean checkCallingPermission(String func, int callingUid, int callingPid);

    public final void enforceCallingPermission(String func) {
        int callingUid = Binder.getCallingUid();
        int callingPid = Binder.getCallingPid();

        if (callingUid == android.os.Process.myUid()) return;

        if (checkCallingPermission(func, callingUid, callingPid)) return;

        throw new SecurityException("Permission Denial: " + func
                + " is not allowed from pid="
                + callingPid + ", uid=" + callingUid);
    }

    public boolean onRemoteTransact(IBinder binder, int code, Parcel data, Parcel reply, int flags) {
        enforceCallingPermission("remote_transact");
        return DhizukuProcess.get().remoteTransact(binder, code, data, reply, flags);
    }

    @Override
    public boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
        if (code == DhizukuVariables.TRANSACT_CODE_REMOTE_BINDER) {
            Parcel remoteData = Parcel.obtain();
            try {
                data.enforceInterface(DhizukuVariables.BINDER_DESCRIPTOR);
                IBinder binder = data.readStrongBinder();
                int remoteCode = data.readInt();
                int remoteFlags = data.readInt();
                remoteData.appendFrom(data, data.dataPosition(), data.dataAvail());
                return onRemoteTransact(binder, remoteCode, remoteData, reply, remoteFlags);
            } finally {
                remoteData.recycle();
            }
        }
        return super.onTransact(code, data, reply, flags);
    }

    @Override
    public IDhizukuRemoteProcess remoteProcess(String[] cmd, String[] env, String dir) throws RemoteException {
        enforceCallingPermission("remote_process");
        if (Variables.on(Variables.HardenRemoteProcessAudit)) {
            // D-03 加固：原先对 DeviceOwner 级命令执行没有任何记录。
            // 这里至少把调用方与命令落到日志，并回调给宿主实现（可覆写 onAudit 落库/展示）。
            int auditUid = Binder.getCallingUid();
            String summary = cmd == null ? "" : Arrays.toString(cmd);
            Log.i("Dhizuku", "remote_process uid=" + auditUid + " dir=" + dir + " cmd=" + summary);
            onAudit(auditUid, "remote_process", summary);
        }
        LinkedHashMap<String, String> environment = new LinkedHashMap<>();
        if (env != null) for (String envstring : env) {
            if (envstring.indexOf('\u0000') != -1)
                envstring = envstring.replaceFirst("\u0000.*", "");
            int sign =
                    envstring.indexOf('=');
            if (sign != -1)
                environment.put(envstring.substring(0, sign),
                        envstring.substring(sign + 1));
        }
        RemoteProcess process = new RemoteProcess(DhizukuProcess.get().remoteProcess(Arrays.asList(cmd), environment, dir));
        mClient.asBinder().linkToDeath(() -> {
            try {
                if (process.alive()) process.destroy();
            } catch (Throwable ignored) {
            }
        }, 0);
        return process;
    }

    @Override
    public void bindUserService(IDhizukuUserServiceConnection connection, Bundle bundle) throws RemoteException {
        enforceCallingPermission("bind_user_service");
        if (connection == null || bundle == null) return;
        int uid = Binder.getCallingUid();
        int pid = Binder.getCallingPid();
        DhizukuUserServiceArgs args = new DhizukuUserServiceArgs(bundle);
        if (Variables.on(Variables.FixUserServiceLifecycle)) {
            // 客户端进程死亡时清理其残留的 UserService 缓存条目与线程池
            try {
                connection.asBinder().linkToDeath(() -> UserServiceConnections.onClientDied(uid), 0);
            } catch (RemoteException ignored) {
                UserServiceConnections.onClientDied(uid);
            }
        }
        UserServiceConnections.bind(uid, pid, args, connection);
    }

    @Override
    public void unbindUserService(Bundle bundle) throws RemoteException {
        enforceCallingPermission("unbind_user_service");
        if (bundle == null) return;
        int uid = Binder.getCallingUid();
        int pid = Binder.getCallingPid();
        DhizukuUserServiceArgs args = new DhizukuUserServiceArgs(bundle);
        UserServiceConnections.unbind(uid, pid, args);
    }

    @Override
    public void unbindUserServiceByConnection(IDhizukuUserServiceConnection connection, Bundle bundle) throws RemoteException {
        enforceCallingPermission("unbind_user_service");
        if (bundle == null) return;
        int uid = Binder.getCallingUid();
        int pid = Binder.getCallingPid();
        DhizukuUserServiceArgs args = new DhizukuUserServiceArgs(bundle);
        UserServiceConnections.unbind(uid, pid, args, connection);
    }

    @RequiresApi(Build.VERSION_CODES.O)
    @Override
    public String[] getDelegatedScopes(String packageName) throws RemoteException {
        enforceCallingPermission("get_delegated_scopes");
        return mManager.getDelegatedScopes(mAdmin, packageName).toArray(new String[0]);
    }

    @RequiresApi(Build.VERSION_CODES.O)
    @Override
    public void setDelegatedScopes(String packageName, String[] scopes) throws RemoteException {
        enforceCallingPermission("set_delegated_scopes");
        mManager.setDelegatedScopes(mAdmin, packageName, Arrays.asList(scopes));
    }

    /**
     * D-01 加固：服务端发起的授权请求（事务码 17）。
     *
     * 说明：真正的 token 签发由 app 模块的 MyDhizukuService.onTransact() 拦截完成
     * （原因见 com.rosan.dhizuku.server.RequestPermissionToken 的注释：
     *  app 可能在 Maven 模式下编译，不能依赖本模块新增的类）。
     * 这里只作为 AIDL 接口的默认实现存在，保证接口完整性；
     * 若 app 未拦截，则退化成"用服务端真实 uid 拉起授权页"的行为。
     */
    @Override
    public void requestPermission(IDhizukuRequestPermissionListener listener) throws RemoteException {
        if (listener == null) return;
        if (!Variables.on(Variables.HardenPermissionEntry)) {
            try {
                listener.onRequestPermission(PackageManager.PERMISSION_DENIED);
            } catch (RemoteException ignored) {
            }
            return;
        }
        int uid = Binder.getCallingUid();
        Intent intent = new Intent(DhizukuVariables.getActionRequestPermission(mContext.getPackageName()))
                .setPackage(mContext.getPackageName())
                .putExtra(DhizukuVariables.PARAM_CLIENT_UID, uid)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            mContext.startActivity(intent);
        } catch (Throwable e) {
            try {
                listener.onRequestPermission(PackageManager.PERMISSION_DENIED);
            } catch (RemoteException ignored) {
            }
        }
    }

    /**
     * D-03 加固：审计回调。宿主实现（MyDhizukuService）可覆写此方法落库或展示；
     * 默认实现为空，仅依赖上面的 Log。
     */
    protected void onAudit(int callingUid, String api, String detail) {
    }
}
