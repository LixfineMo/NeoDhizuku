package com.rosan.neodhizuku.server_api;

import android.os.RemoteException;

import com.rosan.dhizuku.aidl.IDhizukuRequestPermissionListener;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * D-01 加固：授权请求的一次性令牌。
 *
 * 背景：原先的授权入口是一个 exported Activity，uid 直接由客户端塞进 Intent，
 * 服务端（Binder 侧）从未校验过调用者身份。
 * 改造后由 DhizukuService.requestPermission() 用 Binder.getCallingUid() 拿到真实 uid，
 * 生成 token 随 Intent 下发；RequestPermissionActivity 只有校验 token 通过后才认可该 uid。
 * 无 token 或 token 无效的 Intent（例如第三方 App 伪造的）一律被拒绝且不回写数据库。
 */
public final class RequestPermissionToken {
    /** token 有效期：60 秒 */
    private static final long TTL_MILLIS = 60_000L;

    private static final class Record {
        final int uid;
        final long issuedAt;
        IDhizukuRequestPermissionListener listener;

        Record(int uid, IDhizukuRequestPermissionListener listener) {
            this.uid = uid;
            this.issuedAt = System.currentTimeMillis();
            this.listener = listener;
        }
    }

    private static final Map<String, Record> TOKENS = new ConcurrentHashMap<>();

    private RequestPermissionToken() {
    }

    public static String issue(int uid, IDhizukuRequestPermissionListener listener) {
        String token = UUID.randomUUID().toString();
        TOKENS.put(token, new Record(uid, listener));
        return token;
    }

    /**
     * 校验并消费 token（单次有效）。
     *
     * @return token 对应的 uid；无效或未开启加固时返回 -1。
     */
    public static int consume(String token) {
        if (token == null || token.isEmpty()) return -1;
        Record record = TOKENS.remove(token);
        if (record == null) return -1;
        if (System.currentTimeMillis() - record.issuedAt > TTL_MILLIS) return -1;
        return record.uid;
    }

    public static void revoke(String token) {
        if (token == null) return;
        TOKENS.remove(token);
    }

    /**
     * 取出并移除与 token 绑定的回调，用于把授权结果回传给客户端。
     */
    public static IDhizukuRequestPermissionListener takeListener(String token) {
        Record record = TOKENS.get(token);
        return record == null ? null : record.listener;
    }

    public static void dispatchResult(String token, int grantResult) {
        IDhizukuRequestPermissionListener listener = takeListener(token);
        revoke(token);
        if (listener == null) return;
        try {
            listener.onRequestPermission(grantResult);
        } catch (RemoteException ignored) {
        }
    }
}
