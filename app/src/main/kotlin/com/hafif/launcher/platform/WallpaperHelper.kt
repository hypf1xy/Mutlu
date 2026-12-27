package com.hafif.launcher.platform

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.math.roundToInt

enum class WallpaperFitMode { Fill, Center, Parallax }
enum class WallpaperTarget { Home, Lock, Both }
enum class WallpaperGenStyle { Amoled, Solid, LinearVertical, Diagonal, Radial }

data class WallpaperPreset(
    val id: String,
    val name: String,
    val startColor: Int,
    val midColor: Int,
    val endColor: Int,
)

data class WallpaperCropSpec(
    val fitMode: WallpaperFitMode = WallpaperFitMode.Fill,
    val scale: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
)

object WallpaperHelper {
    val presets: List<WallpaperPreset> = listOf(
        WallpaperPreset("midnight", "Gece", 0xFF0A0F1E.toInt(), 0xFF132242.toInt(), 0xFF070A12.toInt()),
        WallpaperPreset("ocean", "Deniz", 0xFF041C24.toInt(), 0xFF0A4752.toInt(), 0xFF031015.toInt()),
        WallpaperPreset("emerald", "Zümrüt", 0xFF071F14.toInt(), 0xFF0F4A31.toInt(), 0xFF04120C.toInt()),
        WallpaperPreset("amber", "Kehribar", 0xFF241305.toInt(), 0xFF5A2E09.toInt(), 0xFF140B03.toInt()),
        WallpaperPreset("rose", "Gül", 0xFF240B16.toInt(), 0xFF571C35.toInt(), 0xFF12060B.toInt()),
        WallpaperPreset("violet", "Menekşe", 0xFF140C29.toInt(), 0xFF332061.toInt(), 0xFF090614.toInt()),
        WallpaperPreset("graphite", "Grafit", 0xFF15181C.toInt(), 0xFF2A313A.toInt(), 0xFF0C0E11.toInt()),
        WallpaperPreset("nord", "Buz", 0xFF1A2636.toInt(), 0xFF2F4B66.toInt(), 0xFF0E1520.toInt()),
    )

    fun targetFlags(target: WallpaperTarget): Int = when (target) {
        WallpaperTarget.Home -> WallpaperManager.FLAG_SYSTEM
        WallpaperTarget.Lock -> WallpaperManager.FLAG_LOCK
        WallpaperTarget.Both -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
    }

    fun outputDimensions(context: Context, parallax: Boolean): Pair<Int, Int> {
        val dm = context.resources.displayMetrics
        val rawW = max(dm.widthPixels, 720)
        val rawH = max(dm.heightPixels, 1280)
        val portraitW = minOf(rawW, rawH)
        val portraitH = maxOf(rawW, rawH)
        val scaleDown = minOf(1f, 2560f / portraitH.toFloat())
        val h = (portraitH * scaleDown).roundToInt().coerceIn(720, 2560)
        val baseW = (portraitW * scaleDown).roundToInt().coerceIn(480, 1920)
        val w = if (parallax) {
            (baseW * 1.45f).roundToInt().coerceAtMost(2880)
        } else {
            baseW
        }
        return w to h
    }

    private fun computeSampleSize(srcW: Int, srcH: Int, targetMaxDim: Int): Int {
        var sample = 1
        val maxSide = max(srcW, srcH)
        while (maxSide / (sample * 2) >= targetMaxDim) {
            sample *= 2
        }
        return sample
    }

    fun decodePreviewBitmap(context: Context, uri: Uri, maxSidePx: Int = 960): Bitmap? {
        return try {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val sample = computeSampleSize(info.size.width, info.size.height, maxSidePx)
                if (sample > 1) {
                    decoder.setTargetSampleSize(sample)
                }
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IllegalStateException) {
            null
        }
    }

    fun computeDrawRect(
        srcW: Float,
        srcH: Float,
        frameW: Float,
        frameH: Float,
        crop: WallpaperCropSpec,
    ): RectF {
        val safeW = max(srcW, 1f)
        val safeH = max(srcH, 1f)
        val baseScale = when (crop.fitMode) {
            WallpaperFitMode.Center -> minOf(frameW / safeW, frameH / safeH)
            WallpaperFitMode.Fill, WallpaperFitMode.Parallax -> max(frameW / safeW, frameH / safeH)
        }
        val effScale = baseScale * crop.scale.coerceIn(1f, 4f)
        val dw = safeW * effScale
        val dh = safeH * effScale
        val maxDx = max(0f, (dw - frameW) / 2f)
        val maxDy = max(0f, (dh - frameH) / 2f)
        val left = (frameW - dw) / 2f + crop.panX.coerceIn(-1f, 1f) * maxDx
        val top = (frameH - dh) / 2f + crop.panY.coerceIn(-1f, 1f) * maxDy
        return RectF(left, top, left + dw, top + dh)
    }

    fun applyPhotoWallpaper(
        context: Context,
        uri: Uri,
        crop: WallpaperCropSpec,
        target: WallpaperTarget,
    ): Result<Unit> = runCatching {
        val (outW, outH) = outputDimensions(context, parallax = crop.fitMode == WallpaperFitMode.Parallax)
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val targetMax = (max(outW, outH) * 1.25f).roundToInt()
            val sample = computeSampleSize(info.size.width, info.size.height, targetMax)
            if (sample > 1) {
                decoder.setTargetSampleSize(sample)
            }
        }

        val rendered = createBitmap(outW, outH)
        val tmpFile = File.createTempFile("hf_wp_", ".jpg", context.cacheDir)
        try {
            val canvas = Canvas(rendered)
            canvas.drawColor(Color.BLACK)
            val dst = computeDrawRect(
                srcW = decoded.width.toFloat(),
                srcH = decoded.height.toFloat(),
                frameW = outW.toFloat(),
                frameH = outH.toFloat(),
                crop = crop,
            )
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
            canvas.drawBitmap(decoded, null, dst, paint)

            FileOutputStream(tmpFile).use { fos ->
                val ok = rendered.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                check(ok) { "Görsel sıkıştırılamadı" }
            }

            val wm = WallpaperManager.getInstance(context)
            FileInputStream(tmpFile).use { fis ->
                val _ = wm.setStream(fis, null, true, targetFlags(target))
            }
        } finally {
            decoded.recycle()
            rendered.recycle()
            tmpFile.delete()
        }
    }.onFailure { if (it is CancellationException) throw it }

    fun generateWallpaperBitmap(
        width: Int,
        height: Int,
        style: WallpaperGenStyle,
        preset: WallpaperPreset,
    ): Bitmap {
        val bmp = createBitmap(width, height)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        val wf = width.toFloat()
        val hf = height.toFloat()
        when (style) {
            WallpaperGenStyle.Amoled -> canvas.drawColor(Color.BLACK)
            WallpaperGenStyle.Solid -> canvas.drawColor(preset.startColor)
            WallpaperGenStyle.LinearVertical -> {
                paint.shader = LinearGradient(
                    0f, 0f, 0f, hf,
                    intArrayOf(preset.startColor, preset.midColor, preset.endColor),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, wf, hf, paint)
            }
            WallpaperGenStyle.Diagonal -> {
                paint.shader = LinearGradient(
                    0f, 0f, wf, hf,
                    intArrayOf(preset.startColor, preset.midColor, preset.endColor),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, wf, hf, paint)
            }
            WallpaperGenStyle.Radial -> {
                paint.shader = RadialGradient(
                    wf * 0.5f, hf * 0.36f, max(wf, hf) * 0.78f,
                    intArrayOf(preset.midColor, preset.startColor, preset.endColor),
                    floatArrayOf(0f, 0.58f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, wf, hf, paint)
            }
        }
        return bmp
    }

    fun applyGeneratedWallpaper(
        context: Context,
        style: WallpaperGenStyle,
        preset: WallpaperPreset,
        target: WallpaperTarget,
    ): Result<Unit> = runCatching {
        val (outW, outH) = outputDimensions(context, parallax = false)
        val bmp = generateWallpaperBitmap(outW, outH, style, preset)
        val usePng = style == WallpaperGenStyle.Amoled || style == WallpaperGenStyle.Solid
        val tmpFile = File.createTempFile("hf_gen_", if (usePng) ".png" else ".jpg", context.cacheDir)
        try {
            FileOutputStream(tmpFile).use { fos ->
                val format = if (usePng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                val quality = if (usePng) 100 else 95
                val ok = bmp.compress(format, quality, fos)
                check(ok) { "Duvar kâğıdı kaydedilemedi" }
            }
            val wm = WallpaperManager.getInstance(context)
            FileInputStream(tmpFile).use { fis ->
                val _ = wm.setStream(fis, null, true, targetFlags(target))
            }
        } finally {
            bmp.recycle()
            tmpFile.delete()
        }
    }.onFailure { if (it is CancellationException) throw it }

    fun openLiveWallpaperChooser(context: Context): Boolean = try {
        val intent = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    fun openSystemWallpaperPicker(context: Context): Boolean = try {
        val intent = Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), null)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
