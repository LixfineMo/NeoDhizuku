package com.neodhizuku.more.system;

import com.neodhizuku.more.system.INeoSystemCallback;

interface INeoSystem {
    boolean ping();
    void attach(IBinder executor, INeoSystemCallback callback, boolean enabled);
    /** 按服务名注册额外的执行器，供 package / permission / appops 事务重放。 */
    void attachExecutor(String name, IBinder binder);
    /** 下发授权表与全局策略快照，系统侧只持只读内存副本。 */
    void applyPolicy(String snapshot);
    void setEnabled(boolean enabled);
    String state();
    /** 最近的系统侧事务审计流水，逐行文本。 */
    String events();
}
