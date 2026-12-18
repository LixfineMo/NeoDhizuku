/**
 * Removing the warning is not possible for compatibility reasons.
 */
@file:Suppress("DEPRECATION")

package com.neodhizuku.more.data.common.util

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build

fun PackageManager.getPackageNameForUid(uid: Int): String? =
    getPackagesForUid(uid)?.first()

fun PackageManager.getPackageInfoForUid(
    uid: Int,
    flags: Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
    else PackageManager.GET_SIGNATURES
): PackageInfo? = kotlin.runCatching {
    getPackageInfo(getPackageNameForUid(uid) ?: return null, flags)
}.getOrNull()

@OptIn(ExperimentalStdlibApi::class)
val PackageInfo.signature: String?
    get() = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) signingInfo?.apkContentsSigners
    else signatures)?.firstOrNull()?.toByteArray()?.digest("sha256")
        ?.toHexString(HexFormat.UpperCase)

/**
 * 只取首个签名者是不够的：
 * - v3 签名轮换后首签名者可能变化 → 已授权 App 静默失效；
 * - 多签名（hasMultipleSigners）时只校验一个 → 其余签名被替换也无法察觉。
 */
@OptIn(ExperimentalStdlibApi::class)
fun getSignaturesForUid(packageManager: PackageManager, uid: Int): Set<String> {
    val packages = packageManager.getPackagesForUid(uid) ?: return emptySet()
    val result = LinkedHashSet<String>()
    packages.forEach { pkg ->
        val info = kotlin.runCatching {
            packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
        }.getOrNull() ?: return@forEach
        val signers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return@forEach
            if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
            else signingInfo.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        signers?.forEach { cert ->
            val digest = kotlin.runCatching {
                cert.toByteArray().digest("sha256").toHexString(HexFormat.UpperCase)
            }.getOrNull() ?: return@forEach
            result.add(digest)
        }
    }
    return result
}
