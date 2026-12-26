package com.neodhizuku.more.server

import com.neodhizuku.more.NeoDhizuku
import com.neodhizuku.more.data.settings.model.room.entity.AppEntity
import com.neodhizuku.more.data.settings.repo.ApiPolicyRepo
import com.neodhizuku.more.data.settings.repo.AppRepo

/**
 * 删除授权记录时把该应用持有的全部授权一并收回，回到「新装应用」状态。
 * 应用详情页的单条删除与应用管理页的批量删除共用这一份口径。
 * appRepo.delete 内部已经清理委派范围，这里补齐完全体授权、单独接口配置，
 * 以及配置来源回落，并同步服务端权限缓存。
 */
object AuthorizationReset {

    suspend fun revoke(
        appRepo: AppRepo,
        apiPolicy: ApiPolicyRepo,
        entity: AppEntity,
        packages: Collection<String>
    ) {
        val uid = entity.uid
        FullAccessStore.revoke(uid)
        WipeGuard.revoke(uid)
        packages.forEach { pkg ->
            if (pkg.isEmpty()) return@forEach
            runCatching { apiPolicy.clearAppAll(pkg) }
            AppConfigStore.saveProfile(
                AppProfile(pkg, uid, AppConfigMode.FOLLOW_GLOBAL, "")
            )
        }
        appRepo.delete(entity)
        runCatching { PermissionCache.refreshOne(uid) }
    }

    suspend fun refreshCount(appRepo: AppRepo) {
        if (NeoDhizuku.on(NeoDhizuku.UseHomeStatusCard)) {
            runCatching {
                ServiceStatus.updateAuthorizedCount(
                    appRepo.all().count { it.allowApi && !it.blocked }
                )
            }
        }
    }
}
