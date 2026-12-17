package com.rosan.dhizuku.server_api;

import androidx.annotation.NonNull;

import com.rosan.dhizuku.aidl.IDhizukuUserServiceConnection;
import com.rosan.dhizuku.api.DhizukuUserServiceArgs;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public final class UserServiceConnections {
    static final Map<String, UserServiceConnection> CACHE = Collections.synchronizedMap(new HashMap<>());

    static String requireToken(int uid, int pid, DhizukuUserServiceArgs args) {
        return uid + ":" + pid + "{" + args.flattenToShortString() + "}";
    }

    static void bind(int uid, int pid, @NonNull DhizukuUserServiceArgs args, @NonNull IDhizukuUserServiceConnection connection) {
        synchronized (CACHE) {
            if (Variables.on(Variables.FixUserServiceBindArgs)) {
                // 构造签名为 (int uid, int pid, ...)，参数顺序写反会导致绑定到错误进程，
                // 使得后续 checkShutdownService() 用 mUid/mPid 反查 token 时命中不了缓存条目 → 条目与线程池泄漏。
                CACHE.computeIfAbsent(requireToken(uid, pid, args), (token) -> new UserServiceConnection(uid, pid, args))
                        .bind(connection);
            } else {
                CACHE.computeIfAbsent(requireToken(uid, pid, args), (token) -> new UserServiceConnection(pid, uid, args))
                        .bind(connection);
            }
        }
    }

    static void unbind(int uid, int pid, @NonNull DhizukuUserServiceArgs args) {
        synchronized (CACHE) {
            CACHE.computeIfPresent(requireToken(uid, pid, args), (token, userServiceConnection) -> {
                userServiceConnection.unbindAll();
                return null;
            });
        }
    }

    static void unbind(int uid, int pid, @NonNull DhizukuUserServiceArgs args, @NonNull IDhizukuUserServiceConnection connection) {
        synchronized (CACHE) {
            CACHE.computeIfPresent(requireToken(uid, pid, args), (token, userServiceConnection) -> {
                userServiceConnection.unbind(connection);
                return userServiceConnection;
            });
        }
    }

    static void start(int uid, int pid, @NonNull DhizukuUserServiceArgs args) {
        synchronized (CACHE) {
            CACHE.computeIfAbsent(requireToken(uid, pid, args), (token) -> new UserServiceConnection(uid, pid, args))
                    .start();
        }
    }

    static void stop(int uid, int pid, @NonNull DhizukuUserServiceArgs args) {
        synchronized (CACHE) {
            CACHE.computeIfPresent(requireToken(uid, pid, args), (token, userServiceConnection) -> {
                userServiceConnection.stop();
                return userServiceConnection;
            });
        }
    }

    /**
     * 客户端进程死亡（未主动 unbind）时会永久残留缓存条目
     * 以及 UserServiceConnection 内部持有的单线程池。
     * 由 DhizukuService 在 client binder 的 linkToDeath 回调中调用。
     */
    static void onClientDied(int uid) {
        if (!Variables.on(Variables.FixUserServiceLifecycle)) return;
        synchronized (CACHE) {
            String prefix = uid + ":";
            java.util.Iterator<Map.Entry<String, UserServiceConnection>> iterator = CACHE.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<String, UserServiceConnection> entry = iterator.next();
                if (!entry.getKey().startsWith(prefix)) continue;
                iterator.remove();
                try {
                    entry.getValue().unbindAll();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
