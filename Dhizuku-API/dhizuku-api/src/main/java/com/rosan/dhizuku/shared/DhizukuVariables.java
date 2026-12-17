package com.rosan.dhizuku.shared;

import android.content.ComponentName;
import android.os.Binder;

import androidx.annotation.NonNull;

import java.util.Objects;

public class DhizukuVariables {
    public static final String OFFICIAL_PACKAGE_NAME = "com.rosan.dhizuku";

    /**
     * NeoDhizuku 总开关（client api 侧）。
     * 应用层 com.rosan.dhizuku.NeoDhizuku.UseNeoDhizuku 会在 App.onCreate 中同步到这里。
     * 置为 false 时，客户端所有改动点回退到改造前的原始行为。
     */
    public static boolean UseNeoDhizuku = true;

    /** 分项开关（仅当 UseNeoDhizuku 为 true 时生效） */
    public static boolean HardenPermissionEntry = true;

    /**
     * 分项开关：init() 时向服务端上报本客户端 API 的版本号。
     *
     * 关闭后服务端识别不到版本，会把本客户端当作"原版 API"（old）处理。
     */
    public static boolean ReportClientApiVersion = true;

    public static boolean on(boolean feature) {
        return UseNeoDhizuku && feature;
    }

    public static final String PACKAGE_NAME = OFFICIAL_PACKAGE_NAME;

    public static final ComponentName OFFICIAL_COMPONENT_NAME = new ComponentName(OFFICIAL_PACKAGE_NAME, OFFICIAL_PACKAGE_NAME + ".server.DhizukuDAReceiver");

    public static final ComponentName COMPONENT_NAME = OFFICIAL_COMPONENT_NAME;

    public static final String OFFICIAL_PERMISSION_API = OFFICIAL_PACKAGE_NAME + ".permission.API";

    public static final String PERMISSION_API = OFFICIAL_PERMISSION_API;

    public static @NonNull String getProviderAuthorityName(String packageName) {
        if (Objects.equals(packageName, OFFICIAL_PACKAGE_NAME))
            return OFFICIAL_PACKAGE_NAME + ".server.provider";
        else return packageName + ".dhizuku_server.provider";
    }

    public static @NonNull String getActionRequestPermission(String packageName) {
        if (Objects.equals(packageName, OFFICIAL_PACKAGE_NAME))
            return OFFICIAL_PACKAGE_NAME + ".action.request.permission";
        else return packageName + ".action.REQUEST_DHIZUKU_PERMISSION";
    }

    public static final String BINDER_DESCRIPTOR = OFFICIAL_PACKAGE_NAME + ".server";

    public static final String PROVIDER_METHOD_CLIENT = "client";

    public static final String EXTRA_CLIENT = "client";

    public static final String PARAM_DHIZUKU_BINDER = "dhizuku_binder";

    public static final String PARAM_CLIENT_UID = "uid";

    public static final String PARAM_CLIENT_REQUEST_PERMISSION_BINDER = "request_permission_binder";

    /**
     * init() 时随 extras 一起发出的客户端 API 版本号，键名固定，
     * 服务端据此区分"原版 API"（读不到该字段）与"新版 API"（modern-N）。
     *
     * 该字段必须由发起方自行填写，服务端不信任调用方的任何自报身份，
     * 仅把它当作一次版本协商；真正的身份仍以 Binder.getCallingUid() 为准。
     */
    public static final String PARAM_CLIENT_API_VERSION = "client_api_version";

    /**
     * 本客户端 API 的版本号。
     *
     * 与服务端协商用的整数，每次有客户端侧的行为变更（新增事务码、
     * 变更权限名协商方式等）都应 +1，让服务端能据此决定是否启用新逻辑。
     * 从 1 开始编号，0 保留给"原版 API / 未上报"。
     */
    public static final int CLIENT_API_VERSION = 2;

    /**
     * D-01 加固：服务端下发的一次性 token，用于校验授权请求确实由 Dhizuku 服务端发起，
     * 从而避免第三方 App 直接 startActivity 并自报 uid。
     */
    public static final String PARAM_SERVER_TOKEN = "server_token";

    public static final String PARAM_CLIENT_REQUEST_PERMISSIONS = "request_permissions";

    public static final String PARAM_COMPONENT = "component";

    public static final int TRANSACT_CODE_REMOTE_BINDER = Binder.FIRST_CALL_TRANSACTION + 10;

    /** IDhizuku 的 Binder 描述符，手写事务时需要与服务端 enforceInterface 一致。 */
    public static final String IDHIZUKU_DESCRIPTOR = "com.rosan.dhizuku.aidl.IDhizuku";

    /**
     * 完全体状态查询事务码。
     * AIDL 已占用编号 0..17（对应绝对 code 1..18），这里取下一个空闲编号。
     * 手写事务而非 AIDL 方法，避免改动生成的接口。
     */
    public static final int TRANSACT_QUERY_FULL_ACCESS = Binder.FIRST_CALL_TRANSACTION + 18;

    /** 查询事务的载荷魔数，用于与旧版请求事务及偶然撞码区分。 */
    public static final int FULL_ACCESS_QUERY_MAGIC = 0x4E465132; // "NFQ2"
}
