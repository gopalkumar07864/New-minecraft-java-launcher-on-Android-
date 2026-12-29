package com.example.storage

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.AuthAccountState
import com.example.core.LauncherSettingsState
import com.example.core.LoaderType
import com.example.core.PerformancePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.gopalDataStore by preferencesDataStore(name = "gopal_launcher_prefs")

class LauncherPreferences(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val LANGUAGE = stringPreferencesKey("language")
        val SHOW_FPS = booleanPreferencesKey("show_fps")
        val ENABLE_NOTIFICATIONS = booleanPreferencesKey("enable_notifications")
        val AUTO_UPDATES = booleanPreferencesKey("auto_updates")
        val DEBUG_MODE = booleanPreferencesKey("debug_mode")
        val BOOSTER_ENABLED = booleanPreferencesKey("booster_enabled")
        val JAVA_ENABLED = booleanPreferencesKey("java_enabled")
        val SELECTED_VERSION = stringPreferencesKey("selected_version")
        val SELECTED_LOADER = stringPreferencesKey("selected_loader")
        val SELECTED_JAVA = intPreferencesKey("selected_java")
        val RAM_MB = intPreferencesKey("ram_mb")
        val JVM_ARGS = stringPreferencesKey("jvm_args")
        val RENDERER_ID = stringPreferencesKey("renderer_id")
        val SHADER_NAME = stringPreferencesKey("shader_name")
        val PRESET = stringPreferencesKey("preset")
        val RENDER_DIST = intPreferencesKey("render_dist")
        val SIM_DIST = intPreferencesKey("sim_dist")
        val MAX_FPS = intPreferencesKey("max_fps")
        val RES_SCALE = intPreferencesKey("res_scale")
        val GRAPHICS_QUALITY = stringPreferencesKey("graphics_quality")
        val PARTICLES = stringPreferencesKey("particles")
        val MIPMAPS = stringPreferencesKey("mipmaps")
        val ANTI_ALIASING = stringPreferencesKey("anti_aliasing")
        val VSYNC = booleanPreferencesKey("vsync")
        val DYNAMIC_RES = booleanPreferencesKey("dynamic_res")
        val BATTERY_SAVER = booleanPreferencesKey("battery_saver")
        val FORCE_64BIT = booleanPreferencesKey("force_64bit")
        val NATIVE_LIBS = booleanPreferencesKey("native_libs")
        val EXPERIMENTAL_FLAGS = booleanPreferencesKey("experimental_flags")
        val TOUCH_SIZE = intPreferencesKey("touch_size")
        val TOUCH_OPACITY = intPreferencesKey("touch_opacity")
        val TOUCH_LAYOUT = stringPreferencesKey("touch_layout")
        val ENABLE_KB_MOUSE = booleanPreferencesKey("enable_kb_mouse")
        val ENABLE_GAMEPAD = booleanPreferencesKey("enable_gamepad")
        val AZURE_CLIENT_ID = stringPreferencesKey("azure_client_id")
        val OFFLINE_PLAYER_NAME = stringPreferencesKey("offline_player_name")
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
        val MAX_CONCURRENT_DOWNLOADS = intPreferencesKey("max_concurrent_downloads")
        val AUTH_PLAYER_NAME = stringPreferencesKey("auth_player_name")
        val AUTH_UUID = stringPreferencesKey("auth_uuid")
        val AUTH_TYPE = stringPreferencesKey("auth_type")
    }

    val settingsFlow: Flow<LauncherSettingsState> = context.gopalDataStore.data.map { p ->
        val loader = runCatching {
            LoaderType.valueOf(p[Keys.SELECTED_LOADER] ?: LoaderType.VANILLA.name)
        }.getOrDefault(LoaderType.VANILLA)
        val preset = runCatching {
            PerformancePreset.valueOf(p[Keys.PRESET] ?: PerformancePreset.LOW_RAM_4GB.name)
        }.getOrDefault(PerformancePreset.LOW_RAM_4GB)
        LauncherSettingsState(
            darkTheme = p[Keys.DARK_THEME] ?: true,
            language = p[Keys.LANGUAGE] ?: "English",
            showFpsOverlay = p[Keys.SHOW_FPS] ?: true,
            enableNotifications = p[Keys.ENABLE_NOTIFICATIONS] ?: true,
            autoUpdates = p[Keys.AUTO_UPDATES] ?: true,
            debugMode = p[Keys.DEBUG_MODE] ?: false,
            performanceBoosterEnabled = p[Keys.BOOSTER_ENABLED] ?: true,
            javaSettingsEnabled = p[Keys.JAVA_ENABLED] ?: true,
            selectedVersionId = p[Keys.SELECTED_VERSION] ?: "1.21.4",
            selectedLoader = loader,
            selectedJavaMajor = p[Keys.SELECTED_JAVA] ?: 21,
            ramAllocationMb = p[Keys.RAM_MB] ?: 1536,
            jvmArgs = p[Keys.JVM_ARGS] ?: "",
            selectedRendererId = p[Keys.RENDERER_ID] ?: "gl4es",
            selectedShaderName = p[Keys.SHADER_NAME] ?: "None",
            activePreset = preset,
            renderDistance = p[Keys.RENDER_DIST] ?: preset.renderDistance,
            simulationDistance = p[Keys.SIM_DIST] ?: preset.simulationDistance,
            maxFramerate = p[Keys.MAX_FPS] ?: preset.maxFps,
            resolutionScale = p[Keys.RES_SCALE] ?: preset.resolutionScale,
            graphicsQuality = p[Keys.GRAPHICS_QUALITY] ?: preset.graphicsQuality,
            particles = p[Keys.PARTICLES] ?: preset.particles,
            mipmaps = p[Keys.MIPMAPS] ?: preset.mipmaps,
            antiAliasing = p[Keys.ANTI_ALIASING] ?: preset.antiAliasing,
            vsync = p[Keys.VSYNC] ?: preset.vsync,
            dynamicResolution = p[Keys.DYNAMIC_RES] ?: preset.dynamicResolution,
            batterySaver = p[Keys.BATTERY_SAVER] ?: preset.batterySaver,
            force64Bit = p[Keys.FORCE_64BIT] ?: true,
            enableNativeLibs = p[Keys.NATIVE_LIBS] ?: true,
            experimentalFlags = p[Keys.EXPERIMENTAL_FLAGS] ?: false,
            touchButtonSize = p[Keys.TOUCH_SIZE] ?: 100,
            touchOpacity = p[Keys.TOUCH_OPACITY] ?: 88,
            touchLayoutName = p[Keys.TOUCH_LAYOUT] ?: "Custom",
            enableKeyboardMouse = p[Keys.ENABLE_KB_MOUSE] ?: true,
            enableGamepad = p[Keys.ENABLE_GAMEPAD] ?: true,
            azureClientId = p[Keys.AZURE_CLIENT_ID] ?: "",
            offlinePlayerName = p[Keys.OFFLINE_PLAYER_NAME] ?: "",
            activeProfileId = p[Keys.ACTIVE_PROFILE_ID] ?: "default",
            maxConcurrentDownloads = (p[Keys.MAX_CONCURRENT_DOWNLOADS] ?: 4).coerceIn(1, 8)
        )
    }

    val authFlow: Flow<AuthAccountState> = context.gopalDataStore.data.map { p ->
        val type = p[Keys.AUTH_TYPE] ?: "none"
        val name = p[Keys.AUTH_PLAYER_NAME] ?: "Not Signed In"
        val uuid = p[Keys.AUTH_UUID] ?: ""
        AuthAccountState(
            isSignedIn = type != "none" && name.isNotBlank() && name != "Not Signed In",
            playerName = name,
            uuid = uuid,
            accountType = type
        )
    }

    suspend fun update(transform: (LauncherSettingsState) -> LauncherSettingsState) {
        context.gopalDataStore.edit { p ->
            val current = LauncherSettingsState(
                darkTheme = p[Keys.DARK_THEME] ?: true,
                language = p[Keys.LANGUAGE] ?: "English",
                showFpsOverlay = p[Keys.SHOW_FPS] ?: true,
                enableNotifications = p[Keys.ENABLE_NOTIFICATIONS] ?: true,
                autoUpdates = p[Keys.AUTO_UPDATES] ?: true,
                debugMode = p[Keys.DEBUG_MODE] ?: false,
                performanceBoosterEnabled = p[Keys.BOOSTER_ENABLED] ?: true,
                javaSettingsEnabled = p[Keys.JAVA_ENABLED] ?: true,
                selectedVersionId = p[Keys.SELECTED_VERSION] ?: "1.21.4",
                selectedLoader = runCatching { LoaderType.valueOf(p[Keys.SELECTED_LOADER] ?: LoaderType.VANILLA.name) }.getOrDefault(LoaderType.VANILLA),
                selectedJavaMajor = p[Keys.SELECTED_JAVA] ?: 21,
                ramAllocationMb = p[Keys.RAM_MB] ?: 1536,
                jvmArgs = p[Keys.JVM_ARGS] ?: "",
                selectedRendererId = p[Keys.RENDERER_ID] ?: "gl4es",
                selectedShaderName = p[Keys.SHADER_NAME] ?: "None",
                activePreset = runCatching { PerformancePreset.valueOf(p[Keys.PRESET] ?: PerformancePreset.LOW_RAM_4GB.name) }.getOrDefault(PerformancePreset.LOW_RAM_4GB),
                renderDistance = p[Keys.RENDER_DIST] ?: 8,
                simulationDistance = p[Keys.SIM_DIST] ?: 6,
                maxFramerate = p[Keys.MAX_FPS] ?: 120,
                resolutionScale = p[Keys.RES_SCALE] ?: 75,
                graphicsQuality = p[Keys.GRAPHICS_QUALITY] ?: "Fast",
                particles = p[Keys.PARTICLES] ?: "Minimal",
                mipmaps = p[Keys.MIPMAPS] ?: "Off",
                antiAliasing = p[Keys.ANTI_ALIASING] ?: "Off",
                vsync = p[Keys.VSYNC] ?: false,
                dynamicResolution = p[Keys.DYNAMIC_RES] ?: true,
                batterySaver = p[Keys.BATTERY_SAVER] ?: false,
                force64Bit = p[Keys.FORCE_64BIT] ?: true,
                enableNativeLibs = p[Keys.NATIVE_LIBS] ?: true,
                experimentalFlags = p[Keys.EXPERIMENTAL_FLAGS] ?: false,
                touchButtonSize = p[Keys.TOUCH_SIZE] ?: 100,
                touchOpacity = p[Keys.TOUCH_OPACITY] ?: 88,
                touchLayoutName = p[Keys.TOUCH_LAYOUT] ?: "Custom",
                enableKeyboardMouse = p[Keys.ENABLE_KB_MOUSE] ?: true,
                enableGamepad = p[Keys.ENABLE_GAMEPAD] ?: true,
                azureClientId = p[Keys.AZURE_CLIENT_ID] ?: "",
                offlinePlayerName = p[Keys.OFFLINE_PLAYER_NAME] ?: "",
                activeProfileId = p[Keys.ACTIVE_PROFILE_ID] ?: "default",
                maxConcurrentDownloads = (p[Keys.MAX_CONCURRENT_DOWNLOADS] ?: 4).coerceIn(1, 8)
            )
            val updated = transform(current)
            p[Keys.DARK_THEME] = updated.darkTheme
            p[Keys.LANGUAGE] = updated.language
            p[Keys.SHOW_FPS] = updated.showFpsOverlay
            p[Keys.ENABLE_NOTIFICATIONS] = updated.enableNotifications
            p[Keys.AUTO_UPDATES] = updated.autoUpdates
            p[Keys.DEBUG_MODE] = updated.debugMode
            p[Keys.BOOSTER_ENABLED] = updated.performanceBoosterEnabled
            p[Keys.JAVA_ENABLED] = updated.javaSettingsEnabled
            p[Keys.SELECTED_VERSION] = updated.selectedVersionId
            p[Keys.SELECTED_LOADER] = updated.selectedLoader.name
            p[Keys.SELECTED_JAVA] = updated.selectedJavaMajor
            p[Keys.RAM_MB] = updated.ramAllocationMb
            p[Keys.JVM_ARGS] = updated.jvmArgs
            p[Keys.RENDERER_ID] = updated.selectedRendererId
            p[Keys.SHADER_NAME] = updated.selectedShaderName
            p[Keys.PRESET] = updated.activePreset.name
            p[Keys.RENDER_DIST] = updated.renderDistance
            p[Keys.SIM_DIST] = updated.simulationDistance
            p[Keys.MAX_FPS] = updated.maxFramerate
            p[Keys.RES_SCALE] = updated.resolutionScale
            p[Keys.GRAPHICS_QUALITY] = updated.graphicsQuality
            p[Keys.PARTICLES] = updated.particles
            p[Keys.MIPMAPS] = updated.mipmaps
            p[Keys.ANTI_ALIASING] = updated.antiAliasing
            p[Keys.VSYNC] = updated.vsync
            p[Keys.DYNAMIC_RES] = updated.dynamicResolution
            p[Keys.BATTERY_SAVER] = updated.batterySaver
            p[Keys.FORCE_64BIT] = updated.force64Bit
            p[Keys.NATIVE_LIBS] = updated.enableNativeLibs
            p[Keys.EXPERIMENTAL_FLAGS] = updated.experimentalFlags
            p[Keys.TOUCH_SIZE] = updated.touchButtonSize
            p[Keys.TOUCH_OPACITY] = updated.touchOpacity
            p[Keys.TOUCH_LAYOUT] = updated.touchLayoutName
            p[Keys.ENABLE_KB_MOUSE] = updated.enableKeyboardMouse
            p[Keys.ENABLE_GAMEPAD] = updated.enableGamepad
            p[Keys.AZURE_CLIENT_ID] = updated.azureClientId
            p[Keys.OFFLINE_PLAYER_NAME] = updated.offlinePlayerName
            p[Keys.ACTIVE_PROFILE_ID] = updated.activeProfileId
            p[Keys.MAX_CONCURRENT_DOWNLOADS] = updated.maxConcurrentDownloads.coerceIn(1, 8)
        }
    }

    suspend fun saveAccount(playerName: String, uuid: String, accountType: String) {
        context.gopalDataStore.edit { p ->
            p[Keys.AUTH_PLAYER_NAME] = playerName
            p[Keys.AUTH_UUID] = uuid
            p[Keys.AUTH_TYPE] = accountType
        }
    }

    suspend fun signOut() {
        context.gopalDataStore.edit { p ->
            p[Keys.AUTH_PLAYER_NAME] = "Not Signed In"
            p[Keys.AUTH_UUID] = ""
            p[Keys.AUTH_TYPE] = "none"
        }
    }
}
