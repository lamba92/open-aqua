package io.github.lamba92.openaqua.screenshots

import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

internal actual fun encodeBgraToJpeg(
    width: Int,
    height: Int,
    bytes: ByteArray,
    quality: Int,
): ByteArray? {
    val imageInfo =
        ImageInfo(
            width = width,
            height = height,
            colorType = ColorType.BGRA_8888,
            alphaType = ColorAlphaType.PREMUL,
        )
    val skiaImage = Image.makeRaster(imageInfo, bytes, width * 4)
    return skiaImage.encodeToData(EncodedImageFormat.JPEG, quality)?.bytes
}
