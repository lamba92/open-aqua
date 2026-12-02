package io.github.lamba92.openaqua.screenshots

internal expect fun encodeBgraToJpeg(
    width: Int,
    height: Int,
    bytes: ByteArray,
    quality: Int,
): ByteArray?
