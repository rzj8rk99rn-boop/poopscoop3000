package de.schubladen.drawerdb

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.schubladen.drawerdb.data.AppDatabase
import de.schubladen.drawerdb.data.DrawerEntity
import de.schubladen.drawerdb.ha.HomeAssistantClient
import de.schubladen.drawerdb.model.CabinetSpec
import de.schubladen.drawerdb.model.LedMapping
import de.schubladen.drawerdb.settings.AppSettings
import de.schubladen.drawerdb.settings.SettingsStore
import de.schubladen.drawerdb.wled.WledClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class DrawerKey(val cabinet: String, val row: Int, val col: Int)

class DrawerViewModel(app: Application) : AndroidViewModel(app) {

    private val db = AppDatabase.get(app)
    private val dao = db.drawerDao()

    private val settingsStore = SettingsStore(app)
    val settings: StateFlow<AppSettings> =
        settingsStore.flow.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val ha = HomeAssistantClient()
    private val wled = WledClient()

    private val _currentCabinet = MutableStateFlow(CabinetSpec.A)
    val currentCabinet: StateFlow<CabinetSpec> = _currentCabinet.asStateFlow()

    val cabinetDrawers: StateFlow<List<DrawerEntity>> =
        _currentCabinet.flatMapLatest { cab -> dao.observeCabinet(cab.id) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allDrawers: StateFlow<List<DrawerEntity>> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selected = MutableStateFlow<DrawerKey?>(null)
    val selected: StateFlow<DrawerKey?> = _selected.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val searchResults: StateFlow<List<DrawerEntity>> =
        combine(_searchQuery, allDrawers) { q, drawers ->
            val query = q.trim()
            if (query.isEmpty()) return@combine emptyList()
            drawers.filter {
                it.content.contains(query, ignoreCase = true) ||
                it.tags.contains(query, ignoreCase = true) ||
                it.notes.contains(query, ignoreCase = true)
            }.take(80)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setCabinet(c: CabinetSpec) {
        _currentCabinet.value = c
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun selectDrawer(item: DrawerEntity) {
        _selected.value = DrawerKey(item.cabinet, item.row, item.col)
    }

    fun updateDrawer(updated: DrawerEntity) {
        viewModelScope.launch {
            dao.update(updated.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    fun saveSettings(newSettings: AppSettings) {
        viewModelScope.launch {
            settingsStore.save(newSettings)
        }
    }

    fun triggerLed(item: DrawerEntity) {
        viewModelScope.launch {
            val s = settings.value
            val w = s.wled
            if (w.baseUrl.isBlank()) return@launch

            val cab = CabinetSpec.fromId(item.cabinet)
            val (left, right) = s.mapping.indicesForDrawer(cab, item.row, item.col)

            try {
                wled.ensureOn(w.baseUrl, w.brightness)
                wled.setPixels(
                    baseUrl = w.baseUrl,
                    segmentId = w.segmentId,
                    pixelColorPairs = listOf(left to w.highlightColorHex, right to w.highlightColorHex)
                )
                delay(w.highlightDurationMs.coerceAtLeast(200L))
                wled.setPixels(
                    baseUrl = w.baseUrl,
                    segmentId = w.segmentId,
                    pixelColorPairs = listOf(left to "000000", right to "000000")
                )
                if (w.unfreezeAfter) {
                    wled.unfreezeSegment(w.baseUrl, w.segmentId)
                }
            } catch (_: Exception) {
                // UI zeigt Fehler über Snackbar (im UI gefangen)
            }
        }
    }

    fun syncDbToHomeAssistant() {
        viewModelScope.launch {
            val s = settings.value.ha
            if (s.baseUrl.isBlank() || s.token.isBlank() || s.haDbEntityId.isBlank()) return@launch

            val drawers = allDrawers.value
            val arr = JSONArray()
            drawers.forEach { d ->
                arr.put(
                    JSONObject()
                        .put("cabinet", d.cabinet)
                        .put("row", d.row)
                        .put("col", d.col)
                        .put("content", d.content)
                        .put("notes", d.notes)
                        .put("tags", d.tags)
                        .put("updatedAt", d.updatedAt)
                )
            }

            val attrs = JSONObject()
                .put("schema", 1)
                .put("drawer_count", drawers.size)
                .put("drawers", arr)

            ha.setEntityState(
                baseUrl = s.baseUrl,
                token = s.token,
                entityId = s.haDbEntityId,
                state = "ok",
                attributes = attrs
            )
        }
    }

    fun importDbFromHomeAssistant() {
        viewModelScope.launch {
            val s = settings.value.ha
            if (s.baseUrl.isBlank() || s.token.isBlank() || s.haDbEntityId.isBlank()) return@launch

            val obj = ha.getEntityState(s.baseUrl, s.token, s.haDbEntityId)
            val attrs = obj.optJSONObject("attributes") ?: return@launch
            val arr = attrs.optJSONArray("drawers") ?: return@launch

            for (i in 0 until arr.length()) {
                val d = arr.getJSONObject(i)
                dao.update(
                    DrawerEntity(
                        cabinet = d.getString("cabinet"),
                        row = d.getInt("row"),
                        col = d.getInt("col"),
                        content = d.optString("content", ""),
                        notes = d.optString("notes", ""),
                        tags = d.optString("tags", ""),
                        updatedAt = d.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }
        }
    }
}
