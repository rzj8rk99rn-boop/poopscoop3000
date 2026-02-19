package de.schubladen.drawerdb

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import de.schubladen.drawerdb.data.DrawerEntity
import de.schubladen.drawerdb.model.CabinetSpec
import de.schubladen.drawerdb.settings.AppSettings
import de.schubladen.drawerdb.settings.HaSettings
import de.schubladen.drawerdb.settings.WledSettings
import de.schubladen.drawerdb.ui.theme.DrawerDbTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DrawerDbApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrawerDbApp(vm: DrawerViewModel = viewModel()) {
    DrawerDbTheme {
        val scope = rememberCoroutineScope()
        val cabinet by vm.currentCabinet.collectAsState()
        val drawers by vm.cabinetDrawers.collectAsState()
        val selected by vm.selected.collectAsState()
        val query by vm.searchQuery.collectAsState()
        val results by vm.searchResults.collectAsState()
        val settings by vm.settings.collectAsState()

        var zoom by remember { mutableStateOf(1.0f) }
        var editDrawer by remember { mutableStateOf<DrawerEntity?>(null) }
        var showSettings by remember { mutableStateOf(false) }
        var showResults by remember { mutableStateOf(false) }

        val snackbar = remember { SnackbarHostState() }

        val speech = rememberSpeechInput(
            onError = { msg -> scope.launch { snackbar.showSnackbar(msg) } }
        )

        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = { Text("DrawerDB") },
                    actions = {
                        IconButton(onClick = {
                            speech.start("Sag den Suchbegriff…") { text ->
                                vm.setSearchQuery(text)
                                showResults = true
                            }
                        }) { Icon(Icons.Default.Mic, contentDescription = "Suche Sprache") }

                        IconButton(onClick = { showResults = query.isNotBlank() }) {
                            Icon(Icons.Default.Search, contentDescription = "Suche")
                        }

                        IconButton(onClick = {
                            vm.syncDbToHomeAssistant()
                            scope.launch { snackbar.showSnackbar("Export nach Home Assistant gestartet.") }
                        }) { Icon(Icons.Default.CloudUpload, contentDescription = "Export HA") }

                        IconButton(onClick = {
                            vm.importDbFromHomeAssistant()
                            scope.launch { snackbar.showSnackbar("Import aus Home Assistant gestartet.") }
                        }) { Icon(Icons.Default.CloudDownload, contentDescription = "Import HA") }

                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings")
                        }
                    }
                )
            }
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {

                TabRow(selectedTabIndex = cabinet.ordinal) {
                    CabinetSpec.entries.forEachIndexed { idx, c ->
                        Tab(
                            selected = idx == cabinet.ordinal,
                            onClick = { vm.setCabinet(c) },
                            text = { Text("Schrank ${c.id}") }
                        )
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { vm.setSearchQuery(it) },
                    label = { Text("Suche (Inhalt/Tags/Notizen)") },
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    singleLine = true,
                    trailingIcon = {
                        Row {
                            IconButton(onClick = {
                                speech.start("Sag den Suchbegriff…") { text ->
                                    vm.setSearchQuery(text)
                                    showResults = true
                                }
                            }) { Icon(Icons.Default.Mic, contentDescription = "Sprache") }

                            IconButton(onClick = { showResults = query.isNotBlank() }) {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Treffer")
                            }
                        }
                    }
                )

                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Zoom", modifier = Modifier.width(60.dp))
                    Slider(
                        value = zoom,
                        onValueChange = { zoom = it },
                        valueRange = 0.6f..2.0f,
                        modifier = Modifier.weight(1f)
                    )
                    Text(String.format("%.1fx", zoom), modifier = Modifier.width(56.dp))
                }

                CabinetGrid(
                    cabinet = cabinet,
                    drawers = drawers,
                    selected = selected,
                    zoom = zoom,
                    onDrawerClick = { editDrawer = it },
                    onDrawerLongPress = { d ->
                        vm.selectDrawer(d)
                        vm.triggerLed(d)
                        scope.launch { snackbar.showSnackbar("LED: Schrank ${d.cabinet} • ${d.row}/${d.col}") }
                    }
                )
            }

            if (editDrawer != null) {
                EditDrawerDialog(
                    initial = editDrawer!!,
                    speech = speech,
                    onDismiss = { editDrawer = null },
                    onSave = {
                        vm.updateDrawer(it)
                        editDrawer = null
                    },
                    onLedTest = { d ->
                        vm.selectDrawer(d)
                        vm.triggerLed(d)
                        scope.launch { snackbar.showSnackbar("LED-Test gesendet.") }
                    }
                )
            }

            if (showResults) {
                ModalBottomSheet(onDismissRequest = { showResults = false }) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("Treffer (${results.size})", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))

                        if (results.isEmpty()) {
                            Text("Keine Treffer.")
                        } else {
                            results.forEach { d ->
                                ListItem(
                                    headlineContent = { Text(d.content.ifBlank { "(leer)" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = { Text("Schrank ${d.cabinet} • Reihe ${d.row} • Spalte ${d.col}") },
                                    leadingContent = { Icon(Icons.Default.Inventory2, contentDescription = null) },
                                    trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.medium)
                                        .clickable {
                                            vm.setCabinet(CabinetSpec.fromId(d.cabinet))
                                            vm.selectDrawer(d)
                                            editDrawer = d
                                            showResults = false
                                        }
                                )
                                Divider()
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Tipp: Long-Press im Raster für LED, oder im Dialog „LED-Test“.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { showResults = false }, modifier = Modifier.fillMaxWidth()) {
                            Text("Schließen")
                        }
                    }
                }
            }

            if (showSettings) {
                SettingsDialog(
                    initial = settings,
                    onDismiss = { showSettings = false },
                    onSave = { s ->
                        vm.saveSettings(s)
                        showSettings = false
                        scope.launch { snackbar.showSnackbar("Einstellungen gespeichert.") }
                    }
                )
            }
        }
    }
}

/** Speech helper that works for search & edit fields */
@Composable
fun rememberSpeechInput(
    onError: (String) -> Unit
): SpeechInput {
    val context = LocalContext.current
    val activity = context as? Activity

    var pendingCallback by remember { mutableStateOf<(String) -> Unit>({}) }
    var pendingPrompt by remember { mutableStateOf("") }
    var shouldLaunchSpeech by remember { mutableStateOf(false) }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val text = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (text.isNotBlank()) pendingCallback(text)
        } else {
            onError("Spracheingabe abgebrochen.")
        }
    }

    fun launchSpeech(prompt: String) {
        if (activity == null) {
            onError("Kein Activity-Kontext gefunden.")
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
        }
        speechLauncher.launch(intent)
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            onError("Mikrofon-Berechtigung fehlt.")
        } else {
            shouldLaunchSpeech = true
        }
    }

    LaunchedEffect(shouldLaunchSpeech) {
        if (shouldLaunchSpeech) {
            shouldLaunchSpeech = false
            launchSpeech(pendingPrompt)
        }
    }

    return remember {
        SpeechInput(
            start = { prompt, onResult ->
                pendingCallback = onResult
                pendingPrompt = prompt

                val granted = ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED

                if (granted) {
                    launchSpeech(prompt)
                } else {
                    permLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                }
            }
        )
    }
}

class SpeechInput(val start: (prompt: String, onResult: (String) -> Unit) -> Unit)

@Composable
fun CabinetGrid(
    cabinet: CabinetSpec,
    drawers: List<DrawerEntity>,
    selected: DrawerKey?,
    zoom: Float,
    onDrawerClick: (DrawerEntity) -> Unit,
    onDrawerLongPress: (DrawerEntity) -> Unit
) {
    val map = remember(drawers) { drawers.associateBy { it.row to it.col } }

    val cellWidth = (72.dp * zoom)
    val totalWidth = cellWidth * cabinet.cols
    val hScroll = rememberScrollState()

    val listState = rememberLazyListState()
    LaunchedEffect(selected, cabinet) {
        val row = selected?.takeIf { it.cabinet == cabinet.id }?.row ?: return@LaunchedEffect
        val idx = (row - 1).coerceIn(0, cabinet.rows - 1)
        listState.animateScrollToItem(idx)
    }

    Column(
        Modifier.fillMaxSize()
            .horizontalScroll(hScroll)
            .width(totalWidth)
            .padding(8.dp)
    ) {
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(cabinet.rows) { rIndex ->
                val r = rIndex + 1
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (c in 1..cabinet.cols) {
                        val d = map[r to c] ?: DrawerEntity(cabinet = cabinet.id, row = r, col = c)
                        DrawerCell(
                            drawer = d,
                            isSelected = selected?.let { it.cabinet == d.cabinet && it.row == d.row && it.col == d.col } == true,
                            width = cellWidth,
                            onClick = { onDrawerClick(d) },
                            onLongPress = { onDrawerLongPress(d) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DrawerCell(
    drawer: DrawerEntity,
    isSelected: Boolean,
    width: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

    ElevatedCard(
        modifier = Modifier
            .width(width)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress
            ),
        border = border
    ) {
        // H:W = 1:4 => aspectRatio(width/height)=4
        Box(
            Modifier.fillMaxWidth().aspectRatio(4f).padding(4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            val title = drawer.content.ifBlank { "${drawer.row}/${drawer.col}" }
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun EditDrawerDialog(
    initial: DrawerEntity,
    speech: SpeechInput,
    onDismiss: () -> Unit,
    onSave: (DrawerEntity) -> Unit,
    onLedTest: (DrawerEntity) -> Unit
) {
    var content by remember { mutableStateOf(initial.content) }
    var notes by remember { mutableStateOf(initial.notes) }
    var tags by remember { mutableStateOf(initial.tags) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schrank ${initial.cabinet} • Reihe ${initial.row} • Spalte ${initial.col}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Inhalt") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        IconButton(onClick = {
                            speech.start("Sag den Inhalt…") { content = it }
                        }) { Icon(Icons.Default.Mic, contentDescription = "Inhalt sprechen") }
                    }
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Attribute / Notizen") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    trailingIcon = {
                        IconButton(onClick = {
                            speech.start("Sag die Notizen…") { notes = it }
                        }) { Icon(Icons.Default.Mic, contentDescription = "Notizen sprechen") }
                    }
                )

                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags (Komma-getrennt)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    trailingIcon = {
                        IconButton(onClick = {
                            speech.start("Sag Tags…") { tags = it }
                        }) { Icon(Icons.Default.Mic, contentDescription = "Tags sprechen") }
                    }
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            onLedTest(initial.copy(content = content, notes = notes, tags = tags))
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("LED-Test") }

                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) { Text("Abbrechen") }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(initial.copy(content = content, notes = notes, tags = tags))
            }) { Text("Speichern") }
        }
    )
}

@Composable
fun SettingsDialog(
    initial: AppSettings,
    onDismiss: () -> Unit,
    onSave: (AppSettings) -> Unit
) {
    var haUrl by remember { mutableStateOf(initial.ha.baseUrl) }
    var haToken by remember { mutableStateOf(initial.ha.token) }
    var haEntity by remember { mutableStateOf(initial.ha.haDbEntityId) }

    var wledUrl by remember { mutableStateOf(initial.wled.baseUrl) }
    var wledSeg by remember { mutableStateOf(initial.wled.segmentId.toString()) }
    var wledBri by remember { mutableStateOf(initial.wled.brightness.toString()) }
    var wledColor by remember { mutableStateOf(initial.wled.highlightColorHex) }
    var wledDur by remember { mutableStateOf(initial.wled.highlightDurationMs.toString()) }
    var wledUnfreeze by remember { mutableStateOf(initial.wled.unfreezeAfter) }

    // Offsets: A 12x8=96, B 11x8=88, C 11x16=176
    var offA by remember { mutableStateOf(initial.mapping.offsetA.toString()) }
    var offB by remember { mutableStateOf(initial.mapping.offsetB.toString()) }
    var offC by remember { mutableStateOf(initial.mapping.offsetC.toString()) }

    // Start-Ecke: A unten rechts; B/C unten links (StartRight = true bei Start rechts)
    var startRightA by remember { mutableStateOf(initial.mapping.startRightA) }
    var startRightB by remember { mutableStateOf(initial.mapping.startRightB) }
    var startRightC by remember { mutableStateOf(initial.mapping.startRightC) }

    var revRows by remember { mutableStateOf(initial.mapping.reverseRows) }
    var revCols by remember { mutableStateOf(initial.mapping.reverseCols) }
    var serp by remember { mutableStateOf(initial.mapping.serpentine) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Einstellungen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("WLED", style = MaterialTheme.typography.titleSmall)

                OutlinedTextField(
                    value = wledUrl,
                    onValueChange = { wledUrl = it },
                    label = { Text("WLED Base URL (z.B. http://wled.local)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = wledSeg,
                        onValueChange = { wledSeg = it },
                        label = { Text("Segment ID") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = wledBri,
                        onValueChange = { wledBri = it },
                        label = { Text("Brightness 1-255") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = wledColor,
                        onValueChange = { wledColor = it },
                        label = { Text("Farbe HEX (z.B. FFAA00)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = wledDur,
                        onValueChange = { wledDur = it },
                        label = { Text("Dauer ms") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = wledUnfreeze, onCheckedChange = { wledUnfreeze = it })
                    Text("Nach Highlight Segment „unfreeze“")
                }

                Divider()

                Text("LED-Mapping (Boundary-Spalten)", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Pro Schrank: LED-Spalten = Schubladen-Spalten + 1 (links/rechts). Verdrahtung: vertikale Serpentine.",
                    style = MaterialTheme.typography.bodySmall
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = offA,
                        onValueChange = { offA = it },
                        label = { Text("Offset A") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = offB,
                        onValueChange = { offB = it },
                        label = { Text("Offset B") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = offC,
                        onValueChange = { offC = it },
                        label = { Text("Offset C") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }

                Text("Startspalte (erste LED ist immer unten):", style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = startRightA, onCheckedChange = { startRightA = it })
                    Text("A startet rechts (unten rechts)")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = startRightB, onCheckedChange = { startRightB = it })
                    Text("B startet rechts (sonst unten links)")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = startRightC, onCheckedChange = { startRightC = it })
                    Text("C startet rechts (sonst unten links)")
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = serp, onCheckedChange = { serp = it })
                    Text("Vertikale Serpentine aktiv")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = revRows, onCheckedChange = { revRows = it })
                    Text("Reverse Rows (oben/unten tauschen)")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = revCols, onCheckedChange = { revCols = it })
                    Text("Reverse Cols (links/rechts tauschen)")
                }

                Divider()

                Text("Home Assistant (optional)", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = haUrl,
                    onValueChange = { haUrl = it },
                    label = { Text("HA Base URL (z.B. http://homeassistant.local:8123)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = haToken,
                    onValueChange = { haToken = it },
                    label = { Text("HA Long-Lived Token") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = haEntity,
                    onValueChange = { haEntity = it },
                    label = { Text("HA Entity ID (z.B. sensor.drawerdb)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val seg = wledSeg.toIntOrNull() ?: 0
                val bri = (wledBri.toIntOrNull() ?: 255).coerceIn(1, 255)
                val dur = (wledDur.toLongOrNull() ?: 8000L).coerceAtLeast(200L)
                val cleanHex = wledColor.trim().replace("#", "").uppercase().take(6).padStart(6, '0')

                onSave(
                    AppSettings(
                        ha = HaSettings(
                            baseUrl = haUrl.trim().removeSuffix("/"),
                            token = haToken.trim(),
                            haDbEntityId = haEntity.trim()
                        ),
                        wled = WledSettings(
                            baseUrl = wledUrl.trim().removeSuffix("/"),
                            segmentId = seg,
                            brightness = bri,
                            highlightColorHex = cleanHex,
                            highlightDurationMs = dur,
                            unfreezeAfter = wledUnfreeze
                        ),
                        mapping = de.schubladen.drawerdb.model.LedMapping(
                            offsetA = offA.toIntOrNull() ?: 0,
                            offsetB = offB.toIntOrNull() ?: 96,
                            offsetC = offC.toIntOrNull() ?: 184,
                            startRightA = startRightA,
                            startRightB = startRightB,
                            startRightC = startRightC,
                            reverseRows = revRows,
                            reverseCols = revCols,
                            serpentine = serp
                        )
                    )
                )
            }) { Text("Speichern") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Schließen") }
        }
    )
}
