package io.github.lamba92.openaqua.app.platform

internal expect fun initGraphicsEnvironment()

internal expect fun ensureSdlVideoInitialized(): Boolean

internal expect fun getPlatformDisplayScale(): Float
