package com.rosan.dhizuku.server_api;

public class Variables {
    public static int SERVICE_VERSION_CODE = 7;

    /**
     * 服务版本名，用作版本号兼容模式下返回给客户端的值，
     * 取上游 Dhizuku 的发布版本名：部分客户端会校验版本，
     * 返回本项目自身的版本名可能被判定为不兼容。
     *
      * 对齐上游 Dhizuku 2.13.0（versionCode=20）。
     * MyDhizukuService.getVersionName() 与首页状态卡显示都读本常量。
     * 注意 SERVICE_VERSION_CODE 是 server_api 的 AIDL 服务版本码，
     * 与上游 app 的 versionCode 不是同一个量，保持 7 不变。
     */
    public static String SERVICE_VERSION_NAME = "2.13.0";

    /**
     * NeoDhizuku 总开关（server_api / Java 侧）。
     * 应用层 com.rosan.dhizuku.NeoDhizuku.UseNeoDhizuku 会在 App.onCreate 中同步到这里，
     * 因此只需修改应用层那一个常量即可全局启停；单独编译本模块时以此处默认值为准。
     * 置为 false 时，本模块所有改动点回退到改造前的原始实现。
     */
    public static boolean UseNeoDhizuku = true;

    /** 分项开关（仅当 UseNeoDhizuku 为 true 时生效） */
    public static boolean FixUserServiceBindArgs = true;
    public static boolean FixUserServiceLifecycle = true;
    public static boolean FixApiVersionName = true;
    public static boolean HardenProviderAuth = true;
    public static boolean HardenRemoteProcessAudit = true;
    public static boolean HardenPermissionEntry = true;

    public static boolean on(boolean feature) {
        return UseNeoDhizuku && feature;
    }
}
