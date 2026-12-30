package com.example.nativebridge

import android.view.Surface
import com.example.BuildConfig

interface NativeLogCallback {
    fun onNativeLog(level: String, message: String)
}

sealed interface NativeLoadStatus {
    data class Loaded(val pageSizeBytes: Long, val eglInfo: String) : NativeLoadStatus
    data class Unavailable(val reason: String, val compiledInBuild: Boolean) : NativeLoadStatus
}

/**
 * Puente Kotlin <-> C (app/src/main/cpp/launcher_jni.c, glfw_bridge.c, awt_bridge.c).
 * No simula la ejecución: si libkubelaunch.so no fue compilada con NDK en este APK,
 * reporta exactamente NativeLoadStatus.Unavailable.
 */
object NativeLauncherBridge {

    val status: NativeLoadStatus by lazy {
        try {
            System.loadLibrary("kubelaunch")
            val pageSize = nativeGetPageSize()
            val egl = runCatching { nativeProbeEglInfo() }.getOrDefault("EGL desconocido")
            NativeLoadStatus.Loaded(pageSizeBytes = pageSize, eglInfo = egl)
        } catch (err: UnsatisfiedLinkError) {
            NativeLoadStatus.Unavailable(
                reason = err.message ?: "libkubelaunch.so no está empaquetada en este APK",
                compiledInBuild = BuildConfig.NATIVE_BRIDGE_COMPILED
            )
        }
    }

    val isAvailable: Boolean get() = status is NativeLoadStatus.Loaded

    fun initLogger(logPath: String, callback: NativeLogCallback): Boolean =
        if (isAvailable) nativeInitLogger(logPath, callback) else false

    fun setEnv(key: String, value: String): Int =
        if (isAvailable) nativeSetEnv(key, value) else -1

    fun setSurface(surface: Surface?, width: Int, height: Int) {
        if (isAvailable) nativeSetSurface(surface, width, height)
    }

    fun sendKey(glfwKey: Int, action: Int, mods: Int = 0) {
        if (isAvailable) nativeSendKey(glfwKey, action, mods)
    }

    fun sendMouseButton(button: Int, action: Int) {
        if (isAvailable) nativeSendMouseButton(button, action)
    }

    fun sendCursorDelta(dx: Double, dy: Double) {
        if (isAvailable) nativeSendCursorDelta(dx, dy)
    }

    fun launchJvm(
        javaHome: String,
        gameDir: String,
        rendererLib: String,
        args: Array<String>
    ): Int {
        if (!isAvailable) return -100
        return nativeLaunchJvm(javaHome, gameDir, rendererLib, args)
    }

    // Métodos JNI declarados en launcher_jni.c, glfw_bridge.c y awt_bridge.c
    private external fun nativeInitLogger(logPath: String, callback: NativeLogCallback): Boolean
    private external fun nativeSetEnv(key: String, value: String): Int
    private external fun nativeGetPageSize(): Long
    private external fun nativeProbeEglInfo(): String
    private external fun nativeLaunchJvm(
        javaHome: String,
        gameDir: String,
        rendererLib: String,
        args: Array<String>
    ): Int

    private external fun nativeSetSurface(surface: Surface?, width: Int, height: Int)
    private external fun nativeSendKey(glfwKey: Int, action: Int, mods: Int)
    private external fun nativeSendMouseButton(button: Int, action: Int)
    private external fun nativeSendCursorDelta(dx: Double, dy: Double)
    external fun nativeAwtResize(width: Int, height: Int)
    external fun nativeAwtGetFrame(): IntArray?
}
