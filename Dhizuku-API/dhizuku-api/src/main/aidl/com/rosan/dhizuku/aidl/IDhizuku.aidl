package com.rosan.dhizuku.aidl;

import android.os.Bundle;

import com.rosan.dhizuku.aidl.IDhizukuRemoteProcess;
import com.rosan.dhizuku.aidl.IDhizukuRequestPermissionListener;
import com.rosan.dhizuku.aidl.IDhizukuUserServiceConnection;

interface IDhizuku {
    int getVersionCode() = 0;

    String getVersionName() = 1;

    boolean isPermissionGranted() = 2;

    // remote binder transact: 10

    IDhizukuRemoteProcess remoteProcess(in String[] cmd, in String[] env, in String dir) = 11;

    void bindUserService(in IDhizukuUserServiceConnection connection, in Bundle bundle) = 12;

    void unbindUserService(in Bundle bundle) = 13;

    void unbindUserServiceByConnection(in IDhizukuUserServiceConnection connection, in Bundle bundle) = 14;

    String[] getDelegatedScopes(String packageName) = 15;

    void setDelegatedScopes(String packageName,in String[] scopes) = 16;

    // D-01 加固：由服务端通过 Binder.getCallingUid() 获取调用方身份后弹出授权界面，
    // 取代原先"客户端通过 Intent 自报 uid"的方式。旧客户端不受影响（仍走 Activity action）。
    void requestPermission(in IDhizukuRequestPermissionListener listener) = 17;
}