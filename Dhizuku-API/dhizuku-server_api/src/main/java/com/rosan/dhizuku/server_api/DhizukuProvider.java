package com.rosan.dhizuku.server_api;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.rosan.dhizuku.aidl.IDhizukuClient;
import com.rosan.dhizuku.shared.DhizukuVariables;

import java.util.Map;

public abstract class DhizukuProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        return true;
    }

    @Nullable
    @Override
    public Cursor query(@NonNull Uri uri, @Nullable String[] projection, @Nullable String selection, @Nullable String[] selectionArgs, @Nullable String sortOrder) {
        return null;
    }

    @Nullable
    @Override
    public String getType(@NonNull Uri uri) {
        return null;
    }

    @Nullable
    @Override
    public Uri insert(@NonNull Uri uri, @Nullable ContentValues values) {
        return null;
    }

    @Override
    public int delete(@NonNull Uri uri, @Nullable String selection, @Nullable String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(@NonNull Uri uri, @Nullable ContentValues values, @Nullable String selection, @Nullable String[] selectionArgs) {
        return 0;
    }

    public abstract DhizukuService onCreateService(IDhizukuClient client);

    @Nullable
    @Override
    public Bundle call(@NonNull String method, @Nullable String arg, @Nullable Bundle extras) {
        if (!method.equals(DhizukuVariables.PROVIDER_METHOD_CLIENT)
                || extras == null)
            return null;
        if (Variables.on(Variables.HardenProviderAuth)) {
            // D-02 加固：原先任意 App 都能 call() 拿到 IDhizuku，从而探测
            // Dhizuku 是否安装、当前 App 是否已被授权。这里记录调用方并做简单限流。
            int callingUid = Binder.getCallingUid();
            Log.i("Dhizuku", "provider call from uid=" + callingUid);
            if (!acquireQuota(callingUid)) {
                Log.w("Dhizuku", "provider call quota exceeded, uid=" + callingUid);
                return null;
            }
        }
        IBinder binder = extras.getBinder(DhizukuVariables.EXTRA_CLIENT);
        if (binder == null) return null;
        IDhizukuClient client = IDhizukuClient.Stub.asInterface(binder);
        Bundle bundle = new Bundle();
        bundle.putBinder(DhizukuVariables.PARAM_DHIZUKU_BINDER, onCreateService(client));
        return bundle;
    }

    // ---- D-02：极简限流（每个 uid 每秒最多 20 次 call） ----
    private static final Map<Integer, long[]> QUOTA = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean acquireQuota(int uid) {
        long now = System.currentTimeMillis();
        long[] slot = QUOTA.get(uid);
        if (slot == null) {
            QUOTA.put(uid, new long[]{now, 1L});
            return true;
        }
        synchronized (slot) {
            if (now - slot[0] > 1000L) {
                slot[0] = now;
                slot[1] = 1L;
                return true;
            }
            if (slot[1] >= 20L) return false;
            slot[1] = slot[1] + 1L;
            return true;
        }
    }
}
