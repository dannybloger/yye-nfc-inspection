package com.yye.inspection

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.util.Base64
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 把相機拍的照片縮小、轉正、壓上時間，存成約 200–400KB 的 JPEG */
object ImageUtil {

    fun compress(src: File, dest: File, stamp: String, maxSide: Int = 1280, quality: Int = 72): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(src.absolutePath, bounds)
        if (bounds.outWidth <= 0) return false
        var sample = 1
        while (bounds.outWidth / sample > maxSide * 2 || bounds.outHeight / sample > maxSide * 2) sample *= 2
        val raw = BitmapFactory.decodeFile(src.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return false

        val rotation = try {
            when (ExifInterface(src.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } catch (e: Exception) { 0f }

        val scale = minOf(1f, maxSide.toFloat() / maxOf(raw.width, raw.height))
        val m = Matrix().apply { postScale(scale, scale); postRotate(rotation) }
        val bmp = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).copy(Bitmap.Config.ARGB_8888, true)
        if (bmp != raw) raw.recycle()

        // 右下角壓上拍照時間
        val canvas = Canvas(bmp)
        val size = bmp.width / 28f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = size }
        val bg = Paint().apply { color = Color.argb(150, 0, 0, 0) }
        val w = paint.measureText(stamp)
        val pad = size / 2
        canvas.drawRect(bmp.width - w - pad * 3, bmp.height - size - pad * 3, bmp.width.toFloat(), bmp.height.toFloat(), bg)
        canvas.drawText(stamp, bmp.width - w - pad * 1.5f, bmp.height - pad * 1.8f, paint)

        dest.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        bmp.recycle()
        return true
    }

    fun toBase64(file: File): String = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)

    fun nowStamp(): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
}
