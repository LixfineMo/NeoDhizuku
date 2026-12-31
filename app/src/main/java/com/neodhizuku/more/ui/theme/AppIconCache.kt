package com.neodhizuku.more.ui.theme

import android.app.admin.DeviceAdminInfo
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import com.neodhizuku.more.NeoDhizuku

import androidx.collection.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.math.roundToInt

object AppIconCache : KoinComponent {
    private val context by inject<Context>()

    /** 图标统一解码到 48dp 见方，避免把自适应图标的原始分辨率常驻内存。 */
    private const val ICON_DP = 48

    private const val PREFS_NAME = "app_icon_cache"
    private const val KEY_LAST_USE = "last_use_ms"

    /** 连续这么久没进过管理页、也没有新授权就丢掉全部图标。 */
    private const val IDLE_CLEAR_MS = 24 * 3600 * 1000L

    private val defaultImageBitMap by lazy {
        ContextCompat.getDrawable(context, android.R.drawable.sym_def_app_icon)!!
            .toBitmap(iconPx(), iconPx())
            .asImageBitmap()
    }

    @Volatile
    private var memoryOptimize = false

    private fun iconPx(): Int =
        (ICON_DP * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(24)

    private fun maxCacheKb(): Int {
        val maxMemory = Runtime.getRuntime().maxMemory() / 1024
        // 低分辨率图标后 1/8 堆过大；优化开关开启时压到 1/32。
        val divisor = if (memoryOptimize) 32 else 8
        return (maxMemory / divisor).toInt()
    }

    private val lruCache by lazy {
        object : LruCache<String, Bitmap>(maxCacheKb()) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024

            override fun entryRemoved(
                evicted: Boolean,
                key: String,
                oldValue: Bitmap,
                newValue: Bitmap?
            ) {
                if (evicted) oldValue.recycle()
            }
        }
    }

    private fun prefs() = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 开关变化时立即收缩缓存额度，不必等下次进程启动。 */
    fun setMemoryOptimize(enabled: Boolean) {
        memoryOptimize = enabled
        if (NeoDhizuku.on(NeoDhizuku.FixAppIconCache)) {
            runCatching { lruCache.resize(maxCacheKb()) }
        }
        if (enabled) maybeClearIfStale()
    }

    /** 进入应用管理页或产生新授权时调用，刷新「最近使用」时间。 */
    fun markUsed() {
        prefs().edit().putLong(KEY_LAST_USE, System.currentTimeMillis()).apply()
    }

    /** 优化开关开启时，闲置超过一天就清空图标缓存。 */
    fun maybeClearIfStale() {
        if (!memoryOptimize) return
        val last = prefs().getLong(KEY_LAST_USE, 0L)
        if (last == 0L || System.currentTimeMillis() - last > IDLE_CLEAR_MS) clear()
    }

    fun clear() {
        runCatching { lruCache.evictAll() }
    }

    @Composable
    fun rememberImageBitmapState(applicationInfo: ApplicationInfo): MutableState<ImageBitmap> {
        val key = "${applicationInfo.packageName}_${applicationInfo.uid}"
        val state = remember(key) { mutableStateOf(defaultImageBitMap) }

        LaunchedEffect(key) {
            val bitmap = withContext(Dispatchers.IO) {
                lruCache[key] ?: applicationInfo.loadIcon(context.packageManager)
                    ?.toBitmap(iconPx(), iconPx())
                    ?.also { lruCache.put(key, it) }
            }
            bitmap?.let {
                state.value = it.asImageBitmap()
            }
        }

        return state
    }

    @Composable
    fun rememberImageBitmapState(admin: DeviceAdminInfo): MutableState<ImageBitmap> {
        val key = "${admin.component.flattenToShortString()}_${admin.activityInfo.applicationInfo.uid}"
        val state = remember(key) { mutableStateOf(defaultImageBitMap) }

        LaunchedEffect(key) {
            val bitmap = withContext(Dispatchers.IO) {
                lruCache[key] ?: admin.loadIcon(context.packageManager)
                    ?.toBitmap(iconPx(), iconPx())
                    ?.also { lruCache.put(key, it) }
            }
            bitmap?.let {
                state.value = it.asImageBitmap()
            }
        }

        return state
    }
}
