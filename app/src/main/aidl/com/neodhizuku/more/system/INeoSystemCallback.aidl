package com.neodhizuku.more.system;

interface INeoSystemCallback {
    /**
     * 返回 kind|b64(pkg)|b64(admin)|b64(label)|b64(admins)，kind:
     * 0 拒绝 / 1 仅本次 / 2 仅该操作 / 3 永久。
     * admin 是申请 Parcel 里解析出的 DeviceAdminReceiver 类名，可为空。
     */
    String requestOwnerDecision(long id, int uid, String pkg, String op, String admin);
}
