package de.schubladen.drawerdb.settings

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import de.schubladen.drawerdb.model.LedMapping
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "drawerdb_settings")

data class HaSettings(
    val baseUrl: String = "",
    val token: String = "",
    val haDbEntityId: String = "sensor.drawerdb"
)

data class WledSettings(
    val baseUrl: String = "",
    val segmentId: Int = 0,
    val brightness: Int = 255,
    val highlightColorHex: String = "FFAA00",
    val highlightDurationMs: Long = 8000L,
    val unfreezeAfter: Boolean = true
)

data class AppSettings(
    val ha: HaSettings = HaSettings(),
    val wled: WledSettings = WledSettings(),
    val mapping: LedMapping = LedMapping()
)

class SettingsStore(private val context: Context) {

    private val KEY_HA_BASE_URL = stringPreferencesKey("ha_base_url")
    private val KEY_HA_TOKEN = stringPreferencesKey("ha_token")
    private val KEY_HA_DB_ENTITY = stringPreferencesKey("ha_db_entity")

    private val KEY_WLED_URL = stringPreferencesKey("wled_url")
    private val KEY_WLED_SEG = intPreferencesKey("wled_segment")
    private val KEY_WLED_BRI = intPreferencesKey("wled_brightness")
    private val KEY_WLED_COLOR = stringPreferencesKey("wled_color_hex")
    private val KEY_WLED_DUR = longPreferencesKey("wled_duration_ms")
    private val KEY_WLED_UNFREEZE = booleanPreferencesKey("wled_unfreeze")

    private val KEY_OFF_A = intPreferencesKey("map_offset_a")
    private val KEY_OFF_B = intPreferencesKey("map_offset_b")
    private val KEY_OFF_C = intPreferencesKey("map_offset_c")

    private val KEY_START_RIGHT_A = booleanPreferencesKey("map_start_right_a")
    private val KEY_START_RIGHT_B = booleanPreferencesKey("map_start_right_b")
    private val KEY_START_RIGHT_C = booleanPreferencesKey("map_start_right_c")

    private val KEY_REV_ROWS = booleanPreferencesKey("map_rev_rows")
    private val KEY_REV_COLS = booleanPreferencesKey("map_rev_cols")
    private val KEY_SERP = booleanPreferencesKey("map_serpentine")

    val flow: Flow<AppSettings> = context.dataStore.data.map { p ->
        val ha = HaSettings(
            baseUrl = (p[KEY_HA_BASE_URL] ?: "").trim().removeSuffix("/"),
            token = (p[KEY_HA_TOKEN] ?: "").trim(),
            haDbEntityId = (p[KEY_HA_DB_ENTITY] ?: "sensor.drawerdb").trim()
        )
        val wled = WledSettings(
            baseUrl = (p[KEY_WLED_URL] ?: "").trim().removeSuffix("/"),
            segmentId = p[KEY_WLED_SEG] ?: 0,
            brightness = p[KEY_WLED_BRI] ?: 255,
            highlightColorHex = (p[KEY_WLED_COLOR] ?: "FFAA00").trim().replace("#", "").uppercase(),
            highlightDurationMs = p[KEY_WLED_DUR] ?: 8000L,
            unfreezeAfter = p[KEY_WLED_UNFREEZE] ?: true
        )

        val mapping = LedMapping(
            // Defaults passend zu: A 12x8=96; B 11x8=88; C 11x16=176
            offsetA = p[KEY_OFF_A] ?: 0,
            offsetB = p[KEY_OFF_B] ?: 96,
            offsetC = p[KEY_OFF_C] ?: 184,

            // Start LED: A unten rechts; B/C unten links
            startRightA = p[KEY_START_RIGHT_A] ?: true,
            startRightB = p[KEY_START_RIGHT_B] ?: false,
            startRightC = p[KEY_START_RIGHT_C] ?: false,

            reverseRows = p[KEY_REV_ROWS] ?: false,
            reverseCols = p[KEY_REV_COLS] ?: false,
            serpentine = p[KEY_SERP] ?: true
        )

        AppSettings(ha = ha, wled = wled, mapping = mapping)
    }

    suspend fun save(settings: AppSettings) {
        context.dataStore.edit { p ->
            p[KEY_HA_BASE_URL] = settings.ha.baseUrl.trim().removeSuffix("/")
            p[KEY_HA_TOKEN] = settings.ha.token.trim()
            p[KEY_HA_DB_ENTITY] = settings.ha.haDbEntityId.trim()

            p[KEY_WLED_URL] = settings.wled.baseUrl.trim().removeSuffix("/")
            p[KEY_WLED_SEG] = settings.wled.segmentId
            p[KEY_WLED_BRI] = settings.wled.brightness.coerceIn(1, 255)
            p[KEY_WLED_COLOR] = settings.wled.highlightColorHex.trim().replace("#", "").uppercase()
            p[KEY_WLED_DUR] = settings.wled.highlightDurationMs.coerceAtLeast(200L)
            p[KEY_WLED_UNFREEZE] = settings.wled.unfreezeAfter

            p[KEY_OFF_A] = settings.mapping.offsetA
            p[KEY_OFF_B] = settings.mapping.offsetB
            p[KEY_OFF_C] = settings.mapping.offsetC

            p[KEY_START_RIGHT_A] = settings.mapping.startRightA
            p[KEY_START_RIGHT_B] = settings.mapping.startRightB
            p[KEY_START_RIGHT_C] = settings.mapping.startRightC

            p[KEY_REV_ROWS] = settings.mapping.reverseRows
            p[KEY_REV_COLS] = settings.mapping.reverseCols
            p[KEY_SERP] = settings.mapping.serpentine
        }
    }
}
