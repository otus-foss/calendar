package com.otusfoss.calendar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.otusfoss.core.avatar.AvatarImage
import com.otusfoss.core.avatar.AvatarStyle
import com.otusfoss.core.avatar.ResolvedAvatar
import com.otusfoss.core.avatar.generatedAvatar
import com.otusfoss.core.avatar.toShared
import java.io.ByteArrayOutputStream

private const val PHOTO_SIZE = 96

/** What Mail hands over for an account with a [photo] or a [style]. */
internal fun sharedPicture(
    photo: ByteArray? = null,
    style: AvatarStyle? = null,
): ByteArray =
    checkNotNull(ResolvedAvatar(generatedAvatar("", ""), photo?.let(::AvatarImage), style = style).toShared())

/** A stand-in for a photo: an evening sky as a PNG. */
internal fun demoPhoto(): ByteArray {
    val size = PHOTO_SIZE.toFloat()
    val sky =
        Paint().apply {
            shader =
                LinearGradient(0f, 0f, 0f, size, Color.MAGENTA, Color.YELLOW, Shader.TileMode.CLAMP)
        }
    val photo = Bitmap.createBitmap(PHOTO_SIZE, PHOTO_SIZE, Bitmap.Config.ARGB_8888)
    Canvas(photo).drawRect(0f, 0f, size, size, sky)
    return ByteArrayOutputStream().also { photo.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}
