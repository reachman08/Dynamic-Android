package com.jihoon.dynamicisland

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable

/** dp → px (Int) */
fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

/** dp → px (Float) */
fun Context.dpF(value: Float): Float = value * resources.displayMetrics.density

/** Drawable(앱 아이콘 등)을 Bitmap으로 변환합니다. */
fun drawableToBitmap(drawable: Drawable?, sizePx: Int): Bitmap? {
    if (drawable == null || sizePx <= 0) return null
    if (drawable is BitmapDrawable) {
        val b = drawable.bitmap ?: return null
        return try {
            Bitmap.createScaledBitmap(b, sizePx, sizePx, true)
        } catch (_: Exception) {
            b
        }
    }
    return try {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        bmp
    } catch (_: Exception) {
        null
    }
}

/** 큰 앨범 아트를 표시용으로 적당히 줄입니다. */
fun Bitmap.scaledDown(maxSizePx: Int = 320): Bitmap {
    val maxDim = maxOf(width, height)
    if (maxDim <= maxSizePx) return this
    val ratio = maxSizePx.toFloat() / maxDim.toFloat()
    val w = (width * ratio).toInt().coerceAtLeast(1)
    val h = (height * ratio).toInt().coerceAtLeast(1)
    return try {
        Bitmap.createScaledBitmap(this, w, h, true)
    } catch (_: Exception) {
        this
    }
}
