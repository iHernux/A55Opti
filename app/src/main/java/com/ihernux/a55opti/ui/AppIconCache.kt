package com.ihernux.a55opti.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.DisplayMetrics
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ihernux.a55opti.ui.theme.LocalOptiDarkTheme
import com.ihernux.a55opti.ui.theme.LocalOptiPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object AppIconCache {
    private val cache = LruCache<String, ImageBitmap>(160)

    suspend fun load(context: Context, packageName: String, sizePx: Int = 128): ImageBitmap? {
        cache.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val drawable = loadUnthemedDrawable(context, packageName) ?: return@withContext null
                val image = renderDrawable(drawable, sizePx).asImageBitmap()
                cache.put(packageName, image)
                image
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun loadUnthemedDrawable(context: Context, packageName: String): Drawable? {
        val pm = context.packageManager
        val appInfo = runCatching { pm.getApplicationInfo(packageName, 0) }.getOrNull()
            ?: return runCatching { pm.getApplicationIcon(packageName) }.getOrNull()

        // Prefer the enabled launcher activity/alias icon (e.g. X/Twitter custom alias), then app icon.
        val launcherIconRes = runCatching {
            val component = pm.getLaunchIntentForPackage(packageName)?.component ?: return@runCatching 0
            pm.getActivityInfo(component, 0).icon
        }.getOrDefault(0)
        val iconRes = if (launcherIconRes != 0) launcherIconRes else appInfo.icon

        if (iconRes != 0) {
            val direct = runCatching {
                val res = pm.getResourcesForApplication(appInfo)
                res.getDrawableForDensity(iconRes, DisplayMetrics.DENSITY_XXHIGH, null)
                    ?: res.getDrawable(iconRes, null)
            }.getOrNull()
            if (direct != null) return direct
        }

        return runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
    }

    private fun renderDrawable(drawable: Drawable, sizePx: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (drawable is AdaptiveIconDrawable) {
            // Draw background and foreground layers directly to bypass Samsung's icon-tray mask.
            // AdaptiveIconDrawable layers occupy 108dp around the 72dp viewport -> 18/72 = 0.25 bleed each side.
            val bleed = (sizePx * 0.25f).toInt()
            drawable.background?.let { bg ->
                bg.setBounds(-bleed, -bleed, sizePx + bleed, sizePx + bleed)
                bg.draw(canvas)
            }
            drawable.foreground?.let { fg ->
                fg.setBounds(-bleed, -bleed, sizePx + bleed, sizePx + bleed)
                fg.draw(canvas)
            }
            return bitmap
        }

        val iw = drawable.intrinsicWidth
        val ih = drawable.intrinsicHeight
        if (iw > 0 && ih > 0) {
            val scale = minOf(sizePx.toFloat() / iw.toFloat(), sizePx.toFloat() / ih.toFloat())
            val dw = (iw * scale).toInt().coerceAtLeast(1)
            val dh = (ih * scale).toInt().coerceAtLeast(1)
            val left = (sizePx - dw) / 2
            val top = (sizePx - dh) / 2
            drawable.setBounds(left, top, left + dw, top + dh)
        } else {
            drawable.setBounds(0, 0, sizePx, sizePx)
        }
        drawable.draw(canvas)
        return bitmap
    }
}

@Composable
fun OriginalAppIcon(
    packageName: String,
    label: String,
    size: Dp = 42.dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalOptiPalette.current
    val darkTheme = LocalOptiDarkTheme.current
    var icon by remember(packageName) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(packageName) {
        icon = AppIconCache.load(context, packageName)
    }

    val shape = RoundedCornerShape(cornerRadius)
    val rimColor = if (darkTheme) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.07f)

    if (icon != null) {
        Image(
            bitmap = icon!!,
            contentDescription = label,
            modifier = modifier
                .size(size)
                .clip(shape)
                .border(0.5.dp, rimColor, shape)
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(palette.surfaceSubtle)
                .border(0.5.dp, rimColor, shape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label.trim().take(1).uppercase().ifEmpty { "A" },
                color = palette.inkSecondary,
                fontSize = (size.value * 0.40f).sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
