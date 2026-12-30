package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AudioBackend
import com.example.data.model.DefaultTouchLayout
import com.example.data.model.LauncherSettings
import com.example.data.model.RendererBackend
import com.example.data.model.TouchControlButton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "kubelaunch_settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val GLOBAL_RENDERER = stringPreferencesKey("global_renderer")
        val RESOLUTION_SCALE = intPreferencesKey("resolution_scale")
        val MAX_FPS = intPreferencesKey("max_fps")
        val ALLOCATED_RAM_MB = intPreferencesKey("allocated_ram_mb")
        val AUDIO_BACKEND = stringPreferencesKey("audio_backend")
        val MOUSE_SENSITIVITY = floatPreferencesKey("mouse_sensitivity")
        val CONTROLS_OPACITY = floatPreferencesKey("controls_opacity")
        val PREFER_16KB_CHECK = booleanPreferencesKey("prefer_16kb_check")
        val ACTIVE_ACCOUNT_ID = longPreferencesKey("active_account_id")
        val ACTIVE_INSTANCE_ID = longPreferencesKey("active_instance_id")
        val TOUCH_LAYOUT_JSON = stringPreferencesKey("touch_layout_json")
    }

    val settingsFlow: Flow<LauncherSettings> = context.dataStore.data.map { prefs ->
        LauncherSettings(
            globalRendererId = prefs[Keys.GLOBAL_RENDERER] ?: RendererBackend.HOLY_GL4ES.id,
            resolutionScalePercent = prefs[Keys.RESOLUTION_SCALE] ?: 75,
            maxFps = prefs[Keys.MAX_FPS] ?: 60,
            allocatedRamMb = prefs[Keys.ALLOCATED_RAM_MB] ?: 2048,
            audioBackendId = prefs[Keys.AUDIO_BACKEND] ?: AudioBackend.OBOE.id,
            mouseSensitivity = prefs[Keys.MOUSE_SENSITIVITY] ?: 1.0f,
            controlsOpacity = prefs[Keys.CONTROLS_OPACITY] ?: 0.72f,
            prefer16KbCheck = prefs[Keys.PREFER_16KB_CHECK] ?: true,
            activeAccountId = prefs[Keys.ACTIVE_ACCOUNT_ID] ?: 0L,
            activeInstanceId = prefs[Keys.ACTIVE_INSTANCE_ID] ?: 0L
        )
    }

    val touchLayoutFlow: Flow<List<TouchControlButton>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.TOUCH_LAYOUT_JSON]
        if (raw.isNullOrBlank()) {
            DefaultTouchLayout.defaultButtons
        } else {
            runCatching { decodeLayout(raw) }.getOrDefault(DefaultTouchLayout.defaultButtons)
        }
    }

    suspend fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        context.dataStore.edit { prefs ->
            val current = LauncherSettings(
                globalRendererId = prefs[Keys.GLOBAL_RENDERER] ?: RendererBackend.HOLY_GL4ES.id,
                resolutionScalePercent = prefs[Keys.RESOLUTION_SCALE] ?: 75,
                maxFps = prefs[Keys.MAX_FPS] ?: 60,
                allocatedRamMb = prefs[Keys.ALLOCATED_RAM_MB] ?: 2048,
                audioBackendId = prefs[Keys.AUDIO_BACKEND] ?: AudioBackend.OBOE.id,
                mouseSensitivity = prefs[Keys.MOUSE_SENSITIVITY] ?: 1.0f,
                controlsOpacity = prefs[Keys.CONTROLS_OPACITY] ?: 0.72f,
                prefer16KbCheck = prefs[Keys.PREFER_16KB_CHECK] ?: true,
                activeAccountId = prefs[Keys.ACTIVE_ACCOUNT_ID] ?: 0L,
                activeInstanceId = prefs[Keys.ACTIVE_INSTANCE_ID] ?: 0L
            )
            val next = transform(current)
            prefs[Keys.GLOBAL_RENDERER] = next.globalRendererId
            prefs[Keys.RESOLUTION_SCALE] = next.resolutionScalePercent
            prefs[Keys.MAX_FPS] = next.maxFps
            prefs[Keys.ALLOCATED_RAM_MB] = next.allocatedRamMb
            prefs[Keys.AUDIO_BACKEND] = next.audioBackendId
            prefs[Keys.MOUSE_SENSITIVITY] = next.mouseSensitivity
            prefs[Keys.CONTROLS_OPACITY] = next.controlsOpacity
            prefs[Keys.PREFER_16KB_CHECK] = next.prefer16KbCheck
            prefs[Keys.ACTIVE_ACCOUNT_ID] = next.activeAccountId
            prefs[Keys.ACTIVE_INSTANCE_ID] = next.activeInstanceId
        }
    }

    suspend fun saveTouchLayout(buttons: List<TouchControlButton>) {
        val json = JSONArray().apply {
            buttons.forEach { b ->
                put(
                    JSONObject().apply {
                        put("id", b.id)
                        put("label", b.label)
                        put("glfwKey", b.glfwKey)
                        put("isMouse", b.isMouseButton)
                        put("x", b.xFraction.toDouble())
                        put("y", b.yFraction.toDouble())
                        put("size", b.sizeDp.toDouble())
                    }
                )
            }
        }.toString()
        context.dataStore.edit { it[Keys.TOUCH_LAYOUT_JSON] = json }
    }

    private fun decodeLayout(raw: String): List<TouchControlButton> {
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    TouchControlButton(
                        id = obj.getString("id"),
                        label = obj.getString("label"),
                        glfwKey = obj.getInt("glfwKey"),
                        isMouseButton = obj.optBoolean("isMouse", false),
                        xFraction = obj.getDouble("x").toFloat(),
                        yFraction = obj.getDouble("y").toFloat(),
                        sizeDp = obj.optDouble("size", 54.0).toFloat()
                    )
                )
            }
        }
    }
}
