package com.sonoho.buffy.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sonoho.buffy.audio.VoiceMode
import com.sonoho.buffy.sim.BuffyEngine
import com.sonoho.buffy.sim.Constants
import com.sonoho.buffy.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.buffyDataStore: DataStore<Preferences> by preferencesDataStore(name = "buffy_preferences")

data class BuffySettings(
    val buffyPx: Int = Constants.DEFAULT_BUFFY_PX,
    val ballPct: Int = Constants.DEFAULT_BALL_PCT,
    val voiceMode: VoiceMode = VoiceMode.ECHO,
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val askedMicPermission: Boolean = false
)

class BuffyPreferences(private val context: Context) {

    private val keySizesJson = stringPreferencesKey(Constants.STORAGE_KEY_SIZES)
    private val keyVoiceMode = stringPreferencesKey("buffy_voice_mode_v1")
    private val keyThemeMode = stringPreferencesKey("buffy_theme_mode_v1")
    private val keyAskedMicPerm = booleanPreferencesKey("buffy_asked_mic_perm_v1")
    private val keySizeDefault200Migrated = booleanPreferencesKey("buffy_size_default_200_migrated_v1")

    val settingsFlow: Flow<BuffySettings> = context.buffyDataStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            val rawSizes = prefs[keySizesJson]
            var buffyPx = Constants.DEFAULT_BUFFY_PX
            var ballPct = Constants.DEFAULT_BALL_PCT
            if (!rawSizes.isNullOrBlank()) {
                runCatching {
                    val obj = JSONObject(rawSizes)
                    if (obj.has("bPx") && obj.has("bP")) {
                        buffyPx = BuffyEngine.clampInt(
                            obj.getInt("bPx"),
                            Constants.MIN_BUFFY_PX,
                            Constants.MAX_BUFFY_PX
                        )
                        ballPct = BuffyEngine.clampInt(
                            obj.getInt("bP"),
                            Constants.MIN_BALL_PCT,
                            Constants.MAX_BALL_PCT
                        )
                    }
                }
            }
            val voiceMode = when (prefs[keyVoiceMode]) {
                VoiceMode.SPEECH.name -> VoiceMode.SPEECH
                else -> VoiceMode.ECHO
            }
            val themeMode = when (prefs[keyThemeMode]) {
                ThemeMode.LIGHT.name -> ThemeMode.LIGHT
                ThemeMode.DARK.name -> ThemeMode.DARK
                else -> ThemeMode.AUTO
            }
            val askedMic = prefs[keyAskedMicPerm] ?: false
            BuffySettings(
                buffyPx = buffyPx,
                ballPct = ballPct,
                voiceMode = voiceMode,
                themeMode = themeMode,
                askedMicPermission = askedMic
            )
        }

    /**
     * One-time upgrade migration so installs updating from v1.0.0–v1.0.2 with the old 60px default
     * or >250px size seamlessly adopt the new 200px default and 250px cap.
     */
    suspend fun migrateIfNeeded() {
        context.buffyDataStore.edit { prefs ->
            if (prefs[keySizeDefault200Migrated] == true) return@edit
            val rawSizes = prefs[keySizesJson]
            if (!rawSizes.isNullOrBlank()) {
                runCatching {
                    val obj = JSONObject(rawSizes)
                    if (obj.has("bPx") && obj.has("bP")) {
                        val oldBuffyPx = obj.getInt("bPx")
                        val clampedBall = BuffyEngine.clampInt(
                            obj.getInt("bP"),
                            Constants.MIN_BALL_PCT,
                            Constants.MAX_BALL_PCT
                        )
                        val migratedBuffyPx = if (oldBuffyPx == Constants.LEGACY_DEFAULT_BUFFY_PX) {
                            Constants.DEFAULT_BUFFY_PX
                        } else {
                            BuffyEngine.clampInt(
                                oldBuffyPx,
                                Constants.MIN_BUFFY_PX,
                                Constants.MAX_BUFFY_PX
                            )
                        }
                        prefs[keySizesJson] = JSONObject().apply {
                            put("bPx", migratedBuffyPx)
                            put("bP", clampedBall)
                        }.toString()
                    }
                }
            }
            prefs[keySizeDefault200Migrated] = true
        }
    }

    suspend fun saveSizes(buffyPx: Int, ballPct: Int) {
        val clampedBuffy = BuffyEngine.clampInt(buffyPx, Constants.MIN_BUFFY_PX, Constants.MAX_BUFFY_PX)
        val clampedBall = BuffyEngine.clampInt(ballPct, Constants.MIN_BALL_PCT, Constants.MAX_BALL_PCT)
        val json = JSONObject().apply {
            put("bPx", clampedBuffy)
            put("bP", clampedBall)
        }.toString()
        context.buffyDataStore.edit { prefs ->
            prefs[keySizesJson] = json
        }
    }

    suspend fun saveVoiceMode(mode: VoiceMode) {
        context.buffyDataStore.edit { prefs ->
            prefs[keyVoiceMode] = mode.name
        }
    }

    suspend fun saveThemeMode(mode: ThemeMode) {
        context.buffyDataStore.edit { prefs ->
            prefs[keyThemeMode] = mode.name
        }
    }

    suspend fun saveAskedMicPermission(asked: Boolean) {
        context.buffyDataStore.edit { prefs ->
            prefs[keyAskedMicPerm] = asked
        }
    }
}
