package com.hafif.launcher.cache

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import com.hafif.launcher.bridge.IconShape
import com.hafif.launcher.platform.LoadedIconPack
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val LEGACY_NEUTRAL_BG = 0xFFF2F4F7.toInt()

/**
 * Legacy (AdaptiveIconDrawable olmayan) ikon bitmap'inin köşe/kenar noktalarında
 * şeffaflık olup olmadığını denetler. Tam opak kare ikonlar (ör. ADB) false döner.
 */
internal fun hasTransparentBorderPixels(
    pixels: IntArray,
    width: Int,
    height: Int,
    alphaThreshold: Int = 240,
): Boolean {
    if (width <= 0 || height <= 0 || pixels.size < width * height) return false
    val insetX = (width / 16).coerceIn(1, (width - 1) / 2)
    val insetY = (height / 16).coerceIn(1, (height - 1) / 2)
    val samplePoints = arrayOf(
        insetX to insetY,
        (width - 1 - insetX) to insetY,
        insetX to (height - 1 - insetY),
        (width - 1 - insetX) to (height - 1 - insetY),
        (width / 2) to insetY,
        (width / 2) to (height - 1 - insetY),
        insetX to (height / 2),
        (width - 1 - insetX) to (height / 2),
    )
    for ((x, y) in samplePoints) {
        val alpha = (pixels[y * width + x] ushr 24) and 0xFF
        if (alpha < alphaThreshold) return true
    }
    return false
}

/**
 * Computes how much of an icon's outer ring is transparent (0f = fully opaque square, 1f = fully transparent edge).
 */
internal fun computeTransparentBorderRatio(
    pixels: IntArray,
    width: Int,
    height: Int,
    alphaThreshold: Int = 240,
): Float {
    if (width <= 0 || height <= 0 || pixels.size < width * height) return 0f
    var transparent = 0
    var total = 0
    for (x in 0 until width) {
        total += 2
        if (((pixels[x] ushr 24) and 0xFF) < alphaThreshold) transparent++
        if (((pixels[(height - 1) * width + x] ushr 24) and 0xFF) < alphaThreshold) transparent++
    }
    for (y in 1 until (height - 1)) {
        total += 2
        if (((pixels[y * width] ushr 24) and 0xFF) < alphaThreshold) transparent++
        if (((pixels[y * width + (width - 1)] ushr 24) and 0xFF) < alphaThreshold) transparent++
    }
    return if (total == 0) 0f else transparent.toFloat() / total.toFloat()
}

/**
 * Returns safe-area inset fraction to apply inside an adaptive background.
 * Avoids over-insetting icons that already have generous transparent margins.
 */
internal fun computeAdaptiveInsetFraction(
    normalizeEnabled: Boolean,
    hasTransparentBorder: Boolean,
    transparentBorderRatio: Float,
): Float {
    if (!normalizeEnabled || !hasTransparentBorder) return 0f
    return when {
        transparentBorderRatio >= 0.85f -> 0.06f
        transparentBorderRatio >= 0.45f -> 0.11f
        else -> 0.15f
    }
}

private class CachedIcon(val image: ImageBitmap, val bytes: Int)

data class IconRenderConfig(
    val shape: IconShape = IconShape.System,
    val themedIcons: Boolean = false,
    val themedOverPack: Boolean = false,
    val themedBgColor: Int = 0xFFD3E3FD.toInt(),
    val themedFgColor: Int = 0xFF041E49.toInt(),
    val adaptiveNormalizeIcons: Boolean = true,
    val iconPackPkg: String? = null,
) {
    val signature: String
        get() = "s${shape.ordinal}_t${if (themedIcons) 1 else 0}_o${if (themedOverPack) 1 else 0}_" +
            "n${if (adaptiveNormalizeIcons) 1 else 0}_" +
            "${themedBgColor.toUInt().toString(16)}_${themedFgColor.toUInt().toString(16)}_" +
            (iconPackPkg?.hashCode() ?: 0).toUInt().toString(16)
}

/** IconCache ve Ayarlar önizlemeleri için tek kaynak şekil yolu. */
fun buildIconShapePath(shape: IconShape, s: Float): Path {
    val p = Path()
    val rect = RectF(0f, 0f, s, s)
    when (shape) {
        IconShape.Circle -> p.addOval(rect, Path.Direction.CW)
        IconShape.RoundedSquare, IconShape.System -> {
            val r = s * 0.24f
            p.addRoundRect(rect, r, r, Path.Direction.CW)
        }
        IconShape.Squircle -> {
            val m = s / 2f
            val k = s * 0.08f
            p.moveTo(m, 0f)
            p.cubicTo(s - k, 0f, s, k, s, m)
            p.cubicTo(s, s - k, s - k, s, m, s)
            p.cubicTo(k, s, 0f, s - k, 0f, m)
            p.cubicTo(0f, k, k, 0f, m, 0f)
            p.close()
        }
        IconShape.Teardrop -> {
            val r = s / 2f
            val corner = s * 0.14f
            val radii = floatArrayOf(r, r, r, r, corner, corner, r, r)
            p.addRoundRect(rect, radii, Path.Direction.CW)
        }
        IconShape.Hexagon -> {
            val cx = s / 2f
            val cy = s / 2f
            val rad = s * 0.49f
            val cornerFrac = 0.22f
            val vx = FloatArray(6) { i ->
                val a = (i * 60.0 - 90.0) * PI / 180.0
                cx + (rad * cos(a)).toFloat()
            }
            val vy = FloatArray(6) { i ->
                val a = (i * 60.0 - 90.0) * PI / 180.0
                cy + (rad * sin(a)).toFloat()
            }
            for (i in 0 until 6) {
                val prev = (i + 5) % 6
                val next = (i + 1) % 6
                val sx = vx[i] + (vx[prev] - vx[i]) * cornerFrac
                val sy = vy[i] + (vy[prev] - vy[i]) * cornerFrac
                val ex = vx[i] + (vx[next] - vx[i]) * cornerFrac
                val ey = vy[i] + (vy[next] - vy[i]) * cornerFrac
                if (i == 0) p.moveTo(sx, sy) else p.lineTo(sx, sy)
                p.quadTo(vx[i], vy[i], ex, ey)
            }
            p.close()
        }
        IconShape.Cookie -> {
            val cx = s / 2f
            val cy = s / 2f
            val baseR = s * 0.435f
            val amp = s * 0.062f
            val steps = 72
            for (i in 0 until steps) {
                val theta = (i.toDouble() / steps) * (2.0 * PI)
                val r = baseR + amp * cos(4.0 * (theta - PI / 4.0)).toFloat()
                val x = cx + (r * cos(theta)).toFloat()
                val y = cy + (r * sin(theta)).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
        }
        IconShape.Flower -> {
            val cx = s / 2f
            val cy = s / 2f
            val baseR = s * 0.445f
            val amp = s * 0.052f
            val steps = 96
            for (i in 0 until steps) {
                val theta = (i.toDouble() / steps) * (2.0 * PI)
                val r = baseR + amp * cos(8.0 * theta).toFloat()
                val x = cx + (r * cos(theta)).toFloat()
                val y = cy + (r * sin(theta)).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
        }
        IconShape.Shield -> {
            p.moveTo(s * 0.50f, s * 0.03f)
            p.cubicTo(s * 0.72f, s * 0.03f, s * 0.88f, s * 0.09f, s * 0.92f, s * 0.16f)
            p.cubicTo(s * 0.95f, s * 0.46f, s * 0.86f, s * 0.78f, s * 0.50f, s * 0.97f)
            p.cubicTo(s * 0.14f, s * 0.78f, s * 0.05f, s * 0.46f, s * 0.08f, s * 0.16f)
            p.cubicTo(s * 0.12f, s * 0.09f, s * 0.28f, s * 0.03f, s * 0.50f, s * 0.03f)
            p.close()
        }
        IconShape.PillSquare -> {
            val r = s * 0.36f
            p.addRoundRect(rect, r, r, Path.Direction.CW)
        }
    }
    return p
}

class IconCache(context: Context) {
    private val diskDir = File(context.cacheDir, "icons").apply { mkdirs() }
    private val sigFile = File(diskDir, ".style_sig")
    private val diskCount = AtomicInteger(
        diskDir.list { _, name -> name.endsWith(".img") }?.size ?: 0,
    )
    private val maxCacheBytes = minOf(
        12 * 1024 * 1024,
        (Runtime.getRuntime().maxMemory() / 12L).toInt(),
    ).coerceAtLeast(4 * 1024 * 1024)
    private val inFlightLocks = ConcurrentHashMap<String, Any>()

    private val memoryCache = object : LruCache<String, CachedIcon>(maxCacheBytes) {
        override fun sizeOf(key: String, value: CachedIcon): Int = value.bytes
    }

    private val iconPx = 108
    private val maxDiskFiles = 280

    @Volatile
    var renderConfig: IconRenderConfig = IconRenderConfig()
        private set

    @Volatile
    private var activePack: LoadedIconPack? = null

    fun updateStyle(config: IconRenderConfig, pack: LoadedIconPack?) {
        val nextSig = config.signature
        val prevSig = try {
            if (sigFile.exists()) sigFile.readText().trim() else null
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
        renderConfig = config
        activePack = pack
        memoryCache.evictAll()
        if (prevSig != null && prevSig != nextSig) {
            diskDir.listFiles { _, name -> name.endsWith(".img") }?.forEach { it.delete() }
            diskCount.set(0)
        }
        try {
            sigFile.writeText(nextSig)
        } catch (_: IOException) {
            // Disk salt okunur olsa da RAM önbelleği çalışmaya devam eder.
        } catch (_: SecurityException) {
            // Disk salt okunur olsa da RAM önbelleği çalışmaya devam eder.
        }
    }

    fun getFromMemory(cacheKey: String): ImageBitmap? = memoryCache.get(cacheKey)?.image

    fun putIfAbsent(
        cacheKey: String,
        isArchived: Boolean,
        systemDrawable: Drawable?,
        packDrawable: Drawable?,
        saveToDisk: Boolean = false,
    ): ImageBitmap? {
        memoryCache.get(cacheKey)?.let { return it.image }
        if (systemDrawable == null && packDrawable == null) return null
        val rendered = renderBitmap(systemDrawable, packDrawable, isArchived, renderConfig, activePack)
        val cached = CachedIcon(rendered.asImageBitmap(), rendered.allocationByteCount)
        memoryCache.put(cacheKey, cached)
        if (saveToDisk) {
            writeDiskQuietly(File(diskDir, "${sanitizeFileName(cacheKey)}.img"), rendered)
        }
        return cached.image
    }

    fun loadOrRender(
        cacheKey: String,
        isArchived: Boolean,
        systemLoader: () -> Drawable?,
        packLoader: () -> Drawable?,
    ): ImageBitmap? {
        memoryCache.get(cacheKey)?.let { return it.image }
        val lock = inFlightLocks.computeIfAbsent(cacheKey) { Any() }
        try {
            synchronized(lock) {
                memoryCache.get(cacheKey)?.let { return it.image }

                val diskFile = File(diskDir, "${sanitizeFileName(cacheKey)}.img")
                if (diskFile.exists()) {
                    val decoded = BitmapFactory.decodeFile(diskFile.absolutePath)
                    if (decoded != null) {
                        val cached = CachedIcon(decoded.asImageBitmap(), decoded.allocationByteCount)
                        memoryCache.put(cacheKey, cached)
                        return cached.image
                    }
                }

                val needSystemForThemed = renderConfig.themedIcons &&
                    renderConfig.themedOverPack &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                val packDrawable = packLoader()
                val sysDrawable = if (packDrawable == null || needSystemForThemed) systemLoader() else null
                if (sysDrawable == null && packDrawable == null) return null
                return putIfAbsent(
                    cacheKey = cacheKey,
                    isArchived = isArchived,
                    systemDrawable = sysDrawable,
                    packDrawable = packDrawable,
                    saveToDisk = true,
                )
            }
        } finally {
            inFlightLocks.remove(cacheKey, lock)
        }
    }

    fun invalidatePackage(packageName: String) {
        val prefix = "$packageName/"
        memoryCache.snapshot().keys.filter { it.startsWith(prefix) }.forEach { memoryCache.remove(it) }
        val diskPrefix = sanitizeFileName(prefix)
        diskDir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".img") && file.name.startsWith(diskPrefix) && file.delete()) {
                diskCount.decrementAndGet()
            }
        }
    }

    fun trimToHalf() {
        memoryCache.trimToSize(maxCacheBytes / 2)
    }

    fun trimAll() {
        memoryCache.evictAll()
    }

    private fun renderBitmap(
        systemDrawable: Drawable?,
        packDrawable: Drawable?,
        isArchived: Boolean,
        config: IconRenderConfig,
        pack: LoadedIconPack?,
    ): Bitmap {
        val adaptive = systemDrawable as? AdaptiveIconDrawable
        val useMono = if (config.themedIcons && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            adaptive?.monochrome
        } else {
            null
        }

        // 1. Kullanıcı "ikon paketinden bağımsız temalı" seçtiyse monochrome öncelikli
        if (config.themedOverPack && useMono != null) {
            return renderMonochrome(useMono, config, isArchived)
        }

        // 2. Doğrudan 3. parti ikon paketi eşleşmesi
        if (packDrawable != null) {
            return if (config.adaptiveNormalizeIcons) {
                normalizeLegacyDrawable(packDrawable, config, isArchived)
            } else {
                drawSimpleDrawable(packDrawable, isArchived)
            }
        }

        // 3. Android 13+ monochrome temalı ikon
        if (useMono != null) {
            return renderMonochrome(useMono, config, isArchived)
        }

        // 4. İkon paketinde iconback/iconmask/iconupon varsa paketin stilinde sar
        if (pack != null && systemDrawable != null && (pack.iconBackNames.isNotEmpty() || pack.iconMaskName != null)) {
            return renderWithPackMask(systemDrawable, pack, isArchived)
        }

        // 5. Standart AdaptiveIcon + seçili simge şekli
        if (adaptive != null) {
            val src = createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
            val srcCanvas = Canvas(src)
            val pad = (iconPx * 0.22f).toInt()
            adaptive.background?.let { bg ->
                bg.setBounds(-pad, -pad, iconPx + pad, iconPx + pad)
                bg.draw(srcCanvas)
            }
            adaptive.foreground?.let { fg ->
                fg.setBounds(-pad, -pad, iconPx + pad, iconPx + pad)
                fg.draw(srcCanvas)
            }
            val out = applyShapeMask(src, config.shape, isArchived)
            src.recycle()
            return out
        }

        val fallback = systemDrawable ?: packDrawable
        return if (fallback != null) {
            normalizeLegacyDrawable(fallback, config, isArchived)
        } else {
            createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
        }
    }

    private fun normalizeLegacyDrawable(
        drawable: Drawable,
        config: IconRenderConfig,
        isArchived: Boolean,
    ): Bitmap {
        val raw = drawSimpleDrawable(drawable, isArchived = false)
        val w = raw.width
        val h = raw.height
        val pixels = if (w > 0 && h > 0) IntArray(w * h).also { raw.getPixels(it, 0, w, 0, 0, w, h) } else IntArray(0)
        val hasBorder = hasTransparentBorderPixels(pixels, w, h)
        val borderRatio = computeTransparentBorderRatio(pixels, w, h)
        val insetFrac = computeAdaptiveInsetFraction(
            normalizeEnabled = config.adaptiveNormalizeIcons,
            hasTransparentBorder = hasBorder,
            transparentBorderRatio = borderRatio,
        )
        val framed = if (config.adaptiveNormalizeIcons && hasBorder) {
            val bg = createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
            val bgCanvas = Canvas(bg)
            bgCanvas.drawColor(if (config.themedIcons) config.themedBgColor else LEGACY_NEUTRAL_BG)
            val pad = iconPx * insetFrac
            val dst = RectF(pad, pad, iconPx - pad, iconPx - pad)
            bgCanvas.drawBitmap(raw, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            raw.recycle()
            bg
        } else {
            raw
        }
        val masked = if (config.adaptiveNormalizeIcons) {
            applyShapeMask(framed, config.shape, isArchived)
        } else {
            applyShapeMask(framed, config.shape, isArchived)
        }
        framed.recycle()
        return masked
    }

    private fun renderMonochrome(mono: Drawable, config: IconRenderConfig, isArchived: Boolean): Bitmap {
        val src = createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
        val c = Canvas(src)
        c.drawColor(config.themedBgColor)
        val pad = (iconPx * 0.22f).toInt()
        val copy = mono.constantState?.newDrawable()?.mutate() ?: mono
        copy.setTint(config.themedFgColor)
        copy.setBounds(-pad, -pad, iconPx + pad, iconPx + pad)
        copy.draw(c)
        val out = applyShapeMask(src, config.shape, isArchived)
        src.recycle()
        return out
    }

    private fun renderWithPackMask(drawable: Drawable, pack: LoadedIconPack, isArchived: Boolean): Bitmap {
        val (back, mask, upon) = pack.loadMaskLayers()
        val out = createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        back?.let {
            it.setBounds(0, 0, iconPx, iconPx)
            it.draw(canvas)
        }

        val scale = pack.scale.coerceIn(0.45f, 1.0f)
        val inset = ((1f - scale) * iconPx / 2f).toInt()
        val fgBitmap = createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
        val fgCanvas = Canvas(fgBitmap)
        drawable.setBounds(inset, inset, iconPx - inset, iconPx - inset)
        drawable.draw(fgCanvas)

        if (mask != null) {
            val maskBitmap = createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
            val maskCanvas = Canvas(maskBitmap)
            mask.setBounds(0, 0, iconPx, iconPx)
            mask.draw(maskCanvas)
            val xfer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            }
            fgCanvas.drawBitmap(maskBitmap, 0f, 0f, xfer)
            maskBitmap.recycle()
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            if (isArchived) {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.2f) })
                alpha = 200
            }
        }
        canvas.drawBitmap(fgBitmap, 0f, 0f, paint)
        fgBitmap.recycle()

        upon?.let {
            it.setBounds(0, 0, iconPx, iconPx)
            it.draw(canvas)
        }
        return out
    }

    private fun applyShapeMask(src: Bitmap, shape: IconShape, isArchived: Boolean): Bitmap {
        val out = createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            if (isArchived) {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.2f) })
                alpha = 200
            }
        }
        val path = buildIconShapePath(shape, iconPx.toFloat())
        canvas.drawPath(path, paint)
        return out
    }

    private fun drawSimpleDrawable(drawable: Drawable, isArchived: Boolean): Bitmap {
        val out = createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawable.setBounds(0, 0, iconPx, iconPx)
        drawable.alpha = if (isArchived) 185 else 255
        drawable.draw(canvas)
        return out
    }

    private fun writeDiskQuietly(file: File, bitmap: Bitmap) {
        if (diskCount.get() >= maxDiskFiles) return
        try {
            val isNew = !file.exists()
            val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                Bitmap.CompressFormat.PNG
            }
            FileOutputStream(file).use { out -> bitmap.compress(fmt, 80, out) }
            if (isNew) diskCount.incrementAndGet()
        } catch (_: IOException) {
            // RAM cache yeterli.
        } catch (_: SecurityException) {
            // RAM cache yeterli.
        }
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
}
