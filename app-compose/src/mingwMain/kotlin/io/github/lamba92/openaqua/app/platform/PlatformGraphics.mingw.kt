@file:OptIn(ExperimentalForeignApi::class)

package io.github.lamba92.openaqua.app.platform

import kotlinx.cinterop.ExperimentalForeignApi
import sdl3.SDL_GetDisplayContentScale
import sdl3.SDL_GetPrimaryDisplay
import sdl3.SDL_INIT_VIDEO
import sdl3.SDL_Init
import sdl3.SDL_WasInit

internal actual fun initGraphicsEnvironment() {
    // Windows uses WGL on an SDL OpenGL context, which is supported by Skia natively.
}

internal actual fun ensureSdlVideoInitialized(): Boolean {
    if ((SDL_WasInit(SDL_INIT_VIDEO) and SDL_INIT_VIDEO) != 0u) return true
    return SDL_Init(SDL_INIT_VIDEO)
}

internal actual fun getPlatformDisplayScale(): Float {
    val display = SDL_GetPrimaryDisplay()
    val scale = if (display != 0u) SDL_GetDisplayContentScale(display) else 1f
    return if (scale > 0f) scale else 1f
}
