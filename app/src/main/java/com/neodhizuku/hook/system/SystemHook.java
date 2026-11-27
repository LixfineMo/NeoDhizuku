package com.neodhizuku.hook.system;

import android.text.TextUtils;

import com.neodhizuku.hook.HookLog;

import java.util.ArrayList;
import java.util.List;

/**
 * LSPosed 勾选「系统框架」时的独立分支。与应用层接管互不引用：
 * 这里只发布系统服务并挂事务转发，不加载 Application.attach 那条链。
 */
public final class SystemHook {

    private SystemHook() { }

    public static void install(ClassLoader cl) {
        List<String> installed = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        try {
            NeoSystemService.publish();
            installed.add("service");
        } catch (Throwable t) {
            HookLog.e("publish system service", t);
            missing.add("service");
        }
        if (DpmsRedirect.install(cl)) {
            installed.add("device_policy");
            // dpm / cmd 的 shell 命令事务与 AIDL 事务同在 Stub.onTransact 里处理，
            // shell 命令由 Stub.onTransact 钩子统一处理。
            installed.add("dpm_shell");
        } else {
            missing.add("device_policy");
            missing.add("dpm_shell");
        }
        List<String> services = ServiceRedirect.install(cl);
        installed.addAll(services);
        for (String name : ServiceRedirect.availableTargets()) {
            if (!services.contains(name)) missing.add(name);
        }
        NeoSystemService.setHookReport(
            TextUtils.join(",", installed), TextUtils.join(",", missing));
        HookLog.i("system framework hook installed=" + installed + " missing=" + missing);
    }
}
