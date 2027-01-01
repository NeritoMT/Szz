package com.example.game

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.BuiltInSongLibrary
import com.example.audio.RhythmAudioEngine
import com.example.chart.ChartParser
import com.example.chart.MidiParser
import com.example.chart.SongImporter
import com.example.data.BackgroundImageStore
import com.example.data.CloneHeroThemeImporter
import com.example.data.LocalPreferencesStore
import com.example.model.ChartFormat
import com.example.model.CloneHeroTheme
import com.example.model.Difficulty
import com.example.model.GameResult
import com.example.model.GameSettings
import com.example.model.Judgment
import com.example.model.PlayMode
import com.example.model.SongBestRecord
import com.example.model.SongEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class AppScreen {
    MENU,
    SETLIST,
    PLAYING,
    RESULTS,
    SETTINGS
}

data class HudSnapshot(
    val score: Int = 0,
    val combo: Int = 0,
    val multiplier: Int = 1,
    val rockMeter: Float = 0.62f,
    val starPower: Float = 0f,
    val isStarPowerActive: Boolean = false,
    val progress: Float = 0f,
    val accuracy: Float = 100f,
    val sectionName: String = "",
    val showSection: Boolean = false,
    val lastJudgment: Judgment? = null,
    val judgmentAlpha: Float = 0f,
    val judgmentSeq: Int = 0
)

data class UiState(
    val screen: AppScreen = AppScreen.MENU,
    val settings: GameSettings = GameSettings(),
    val songs: List<SongEntry> = emptyList(),
    val selectedSongId: String? = null,
    val selectedDifficulty: Difficulty = Difficulty.MEDIUM,
    val bestRecords: Map<String, SongBestRecord> = emptyMap(),
    val isLoading: Boolean = false,
    val loadingMessage: String = "",
    val loadingCurrent: Int = 0,
    val loadingTotal: Int = 0,
    val canCancelLoading: Boolean = false,
    val statusMessage: String? = null,
    val isPaused: Boolean = false,
    val hud: HudSnapshot = HudSnapshot(),
    val lastResult: GameResult? = null,
    val settingsInitialTab: Int = 0,
    val importedThemes: List<CloneHeroTheme> = emptyList()
) {
    val activeCustomTheme: CloneHeroTheme?
        get() = settings.activeCustomThemeId?.let { id -> importedThemes.firstOrNull { it.id == id } }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = LocalPreferencesStore(application)
    val audioEngine = RhythmAudioEngine()

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _activeSession = MutableStateFlow<GameplaySession?>(null)
    val activeSession: StateFlow<GameplaySession?> = _activeSession.asStateFlow()

    @Volatile
    private var importCancelRequested = false

    init {
        val loadedSettings = prefs.loadSettings()
        val records = prefs.loadBestRecords()
        val themes = CloneHeroThemeImporter.loadAllImported(application)
        val validThemeId = loadedSettings.activeCustomThemeId?.takeIf { id -> themes.any { it.id == id } }
        val normalizedSettings = if (validThemeId != loadedSettings.activeCustomThemeId) {
            loadedSettings.copy(activeCustomThemeId = validThemeId)
        } else loadedSettings
        _uiState.value = _uiState.value.copy(
            settings = normalizedSettings,
            selectedDifficulty = normalizedSettings.selectedDifficulty,
            bestRecords = records,
            importedThemes = themes
        )
        refreshSongs()
    }

    fun refreshSongs() {
        viewModelScope.launch {
            val builtIns = withContext(Dispatchers.Default) { BuiltInSongLibrary.entries() }
            val imported = withContext(Dispatchers.IO) { SongImporter.scanAllImported(getApplication()) }
            val all = builtIns + imported
            val prevId = _uiState.value.selectedSongId
            val chosen = all.firstOrNull { it.id == prevId } ?: all.firstOrNull()
            val chosenDiff = chosen?.let { pickValidDifficulty(it, _uiState.value.selectedDifficulty) }
                ?: _uiState.value.selectedDifficulty
            _uiState.value = _uiState.value.copy(
                songs = all,
                selectedSongId = chosen?.id,
                selectedDifficulty = chosenDiff
            )
        }
    }

    private fun pickValidDifficulty(song: SongEntry, preferred: Difficulty): Difficulty {
        if (preferred in song.availableDifficulties) return preferred
        return song.availableDifficulties.lastOrNull() ?: Difficulty.MEDIUM
    }

    fun navigateTo(screen: AppScreen, settingsTab: Int = 0) {
        if (screen != AppScreen.PLAYING) {
            audioEngine.pause()
        }
        _uiState.value = _uiState.value.copy(
            screen = screen,
            isPaused = false,
            settingsInitialTab = settingsTab
        )
    }

    fun selectSong(song: SongEntry) {
        val diff = pickValidDifficulty(song, _uiState.value.selectedDifficulty)
        _uiState.value = _uiState.value.copy(
            selectedSongId = song.id,
            selectedDifficulty = diff
        )
    }

    fun selectDifficulty(diff: Difficulty) {
        _uiState.value = _uiState.value.copy(selectedDifficulty = diff)
        updateSettings { it.copy(selectedDifficulty = diff) }
    }

    fun togglePlayMode(mode: PlayMode) {
        updateSettings { it.copy(playMode = mode) }
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings) {
        val updated = transform(_uiState.value.settings)
        prefs.saveSettings(updated)
        audioEngine.updateSettings(updated)
        _activeSession.value?.applyLiveSettings(updated)
        _uiState.value = _uiState.value.copy(settings = updated)
    }

    fun clearStatusMessage() {
        _uiState.value = _uiState.value.copy(statusMessage = null)
    }

    fun setCustomBackground(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                loadingMessage = "Guardando fondo personalizado...",
                loadingCurrent = 0,
                loadingTotal = 0,
                canCancelLoading = false
            )
            val savedPath = withContext(Dispatchers.IO) {
                BackgroundImageStore.saveFromUri(getApplication(), uri)
            }
            if (savedPath != null) {
                updateSettings { it.copy(customBackgroundPath = savedPath) }
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    statusMessage = "Fondo personalizado aplicado"
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    statusMessage = "No se pudo cargar esa imagen"
                )
            }
        }
    }

    fun clearCustomBackground() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                BackgroundImageStore.clear(getApplication())
            }
            updateSettings { it.copy(customBackgroundPath = null) }
            _uiState.value = _uiState.value.copy(statusMessage = "Fondo por defecto restaurado")
        }
    }

    fun importThemeDocument(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                loadingMessage = "Importando tema Clone Hero...",
                loadingCurrent = 0,
                loadingTotal = 0,
                canCancelLoading = false
            )
            val result = withContext(Dispatchers.IO) {
                CloneHeroThemeImporter.importFromDocument(getApplication(), uri)
            }
            handleThemeImportResult(result)
        }
    }

    fun importThemeFolder(treeUri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                loadingMessage = "Escaneando carpeta de temas...",
                loadingCurrent = 0,
                loadingTotal = 0,
                canCancelLoading = false
            )
            val result = withContext(Dispatchers.IO) {
                CloneHeroThemeImporter.importFromFolder(getApplication(), treeUri)
            }
            handleThemeImportResult(result)
        }
    }

    private fun handleThemeImportResult(result: CloneHeroThemeImporter.ImportResult) {
        when (result) {
            is CloneHeroThemeImporter.ImportResult.Success -> {
                val allThemes = CloneHeroThemeImporter.loadAllImported(getApplication())
                val activate = result.imported.firstOrNull()
                if (activate != null) {
                    val updatedSettings = _uiState.value.settings.copy(
                        activeCustomThemeId = activate.id,
                        gemStyle = activate.preferredGemStyle ?: _uiState.value.settings.gemStyle
                    )
                    prefs.saveSettings(updatedSettings)
                    _activeSession.value?.applyLiveSettings(updatedSettings)
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        importedThemes = allThemes,
                        settings = updatedSettings,
                        statusMessage = result.messageEs
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        importedThemes = allThemes,
                        statusMessage = result.messageEs
                    )
                }
            }
            is CloneHeroThemeImporter.ImportResult.Error -> {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    statusMessage = result.messageEs
                )
            }
        }
    }

    fun selectCustomTheme(themeId: String?) {
        val target = themeId?.let { id -> _uiState.value.importedThemes.firstOrNull { it.id == id } }
        updateSettings { s ->
            s.copy(
                activeCustomThemeId = target?.id,
                gemStyle = target?.preferredGemStyle ?: s.gemStyle
            )
        }
        val msg = if (target != null) {
            val feats = target.visualFeatureLabelsEs()
            if (feats.isNotEmpty()) {
                "Tema aplicado: ${target.name} (${feats.joinToString(", ")})"
            } else {
                "Tema '${target.name}' sin texturas ni colores compatibles"
            }
        } else {
            "Tema integrado restaurado"
        }
        _uiState.value = _uiState.value.copy(statusMessage = msg)
    }

    fun deleteCustomTheme(themeId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                CloneHeroThemeImporter.deleteTheme(getApplication(), themeId)
            }
            val remaining = _uiState.value.importedThemes.filterNot { it.id == themeId }
            val clearedActive = if (_uiState.value.settings.activeCustomThemeId == themeId) {
                val updated = _uiState.value.settings.copy(activeCustomThemeId = null)
                prefs.saveSettings(updated)
                _activeSession.value?.applyLiveSettings(updated)
                updated
            } else {
                _uiState.value.settings
            }
            _uiState.value = _uiState.value.copy(
                importedThemes = remaining,
                settings = clearedActive,
                statusMessage = "Tema eliminado"
            )
        }
    }

    fun cancelImport() {
        importCancelRequested = true
        _uiState.value = _uiState.value.copy(loadingMessage = "Cancelando importación...")
    }

    fun importZip(uri: Uri) {
        importCancelRequested = false
        val opts = SongImporter.ImportOptions.fromSettings(_uiState.value.settings)
        val snapshot = _uiState.value.songs
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                loadingMessage = "Extrayendo paquete .zip...",
                loadingCurrent = 0,
                loadingTotal = 0,
                canCancelLoading = true
            )
            val result = withContext(Dispatchers.IO) {
                SongImporter.importZip(
                    context = getApplication(),
                    uri = uri,
                    options = opts,
                    existingSongs = snapshot,
                    isCancelled = { importCancelRequested },
                    onProgress = { p ->
                        _uiState.value = _uiState.value.copy(
                            loadingMessage = p.messageEs,
                            loadingCurrent = p.current,
                            loadingTotal = p.total
                        )
                    }
                )
            }
            handleBatchImportResult(result)
        }
    }

    fun importFolder(treeUri: Uri) {
        importCancelRequested = false
        val opts = SongImporter.ImportOptions.fromSettings(_uiState.value.settings)
        val snapshot = _uiState.value.songs
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                loadingMessage = if (opts.scanSubfolders) "Buscando canciones en subcarpetas..." else "Leyendo carpeta Clone Hero...",
                loadingCurrent = 0,
                loadingTotal = 0,
                canCancelLoading = true
            )
            val result = withContext(Dispatchers.IO) {
                SongImporter.importFolder(
                    context = getApplication(),
                    treeUri = treeUri,
                    options = opts,
                    existingSongs = snapshot,
                    isCancelled = { importCancelRequested },
                    onProgress = { p ->
                        _uiState.value = _uiState.value.copy(
                            loadingMessage = p.messageEs,
                            loadingCurrent = p.current,
                            loadingTotal = p.total
                        )
                    }
                )
            }
            handleBatchImportResult(result)
        }
    }

    private fun handleBatchImportResult(result: SongImporter.BatchImportResult) {
        when (result) {
            is SongImporter.BatchImportResult.Success -> {
                val builtIns = _uiState.value.songs.filter { it.isBuiltIn }
                val importedById = _uiState.value.songs
                    .filter { !it.isBuiltIn }
                    .associateBy { it.id }
                    .toMutableMap()
                for (s in result.imported) {
                    importedById[s.id] = s
                }
                val all = builtIns + importedById.values.sortedBy { it.name.lowercase() }
                val targetSong = result.imported.firstOrNull()
                    ?: all.firstOrNull { it.id == _uiState.value.selectedSongId }
                    ?: all.firstOrNull()

                val parts = mutableListOf<String>()
                if (result.imported.isNotEmpty()) parts.add("Importadas: ${result.imported.size}")
                if (result.skippedCount > 0) parts.add("Omitidas: ${result.skippedCount}")
                if (result.failedCount > 0) parts.add("Errores: ${result.failedCount}")
                val prefix = if (result.cancelled) "Cancelado · " else ""
                val msg = prefix + parts.joinToString(" · ").ifEmpty { "Sin cambios en la biblioteca" }

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    loadingCurrent = 0,
                    loadingTotal = 0,
                    canCancelLoading = false,
                    songs = all,
                    selectedSongId = targetSong?.id,
                    selectedDifficulty = targetSong?.let { pickValidDifficulty(it, _uiState.value.selectedDifficulty) }
                        ?: _uiState.value.selectedDifficulty,
                    screen = AppScreen.SETLIST,
                    statusMessage = msg
                )
            }
            is SongImporter.BatchImportResult.Error -> {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    loadingCurrent = 0,
                    loadingTotal = 0,
                    canCancelLoading = false,
                    statusMessage = result.messageEs
                )
            }
        }
    }

    fun deleteSong(song: SongEntry) {
        if (song.isBuiltIn) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { SongImporter.deleteSong(song) }
            val remaining = _uiState.value.songs.filterNot { it.id == song.id }
            val next = remaining.firstOrNull()
            _uiState.value = _uiState.value.copy(
                songs = remaining,
                selectedSongId = next?.id,
                selectedDifficulty = next?.let { pickValidDifficulty(it, _uiState.value.selectedDifficulty) }
                    ?: _uiState.value.selectedDifficulty,
                statusMessage = "Canción eliminada"
            )
        }
    }

    fun clearImportedSongs() {
        viewModelScope.launch {
            val removed = withContext(Dispatchers.IO) { SongImporter.deleteAllImported(getApplication()) }
            val builtIns = _uiState.value.songs.filter { it.isBuiltIn }
            val next = builtIns.firstOrNull()
            _uiState.value = _uiState.value.copy(
                songs = builtIns,
                selectedSongId = next?.id,
                selectedDifficulty = next?.let { pickValidDifficulty(it, _uiState.value.selectedDifficulty) }
                    ?: _uiState.value.selectedDifficulty,
                statusMessage = if (removed > 0) "Se eliminaron $removed canciones importadas" else "No hay canciones importadas"
            )
        }
    }

    fun startSelectedSong() {
        val song = _uiState.value.songs.firstOrNull { it.id == _uiState.value.selectedSongId } ?: return
        val diff = pickValidDifficulty(song, _uiState.value.selectedDifficulty)
        startSong(song, diff)
    }

    fun startSong(song: SongEntry, difficulty: Difficulty) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                loadingMessage = "Preparando ${song.name}..."
            )
            val currentSettings = _uiState.value.settings
            val prepared = withContext(Dispatchers.Default) {
                if (song.isBuiltIn && song.synthTrackId != null) {
                    val chart = BuiltInSongLibrary.getChart(song.synthTrackId) ?: return@withContext null
                    val stems = BuiltInSongLibrary.synthesizeStems(song.synthTrackId) ?: return@withContext null
                    Triple(chart, stems, true)
                } else {
                    val file = song.chartFilePath?.let { File(it) } ?: return@withContext null
                    val chart = if (song.format == ChartFormat.CHART) {
                        ChartParser.parse(file.readText(Charsets.UTF_8))
                    } else {
                        MidiParser.parse(file.readBytes())
                    }
                    Triple(chart, null, false)
                }
            }

            if (prepared == null) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    statusMessage = "No se pudo cargar la pista de notas."
                )
                return@launch
            }

            val (chart, synthStems, isBuiltIn) = prepared
            val notes = chart.tracks[difficulty] ?: chart.tracks.values.firstOrNull() ?: emptyList()

            withContext(Dispatchers.IO) {
                if (isBuiltIn && synthStems != null) {
                    audioEngine.loadBuiltIn(synthStems, chart.durationSec, currentSettings)
                } else {
                    audioEngine.loadImported(song, chart.durationSec, currentSettings)
                }
            }

            val session = GameplaySession(
                song = song,
                chart = chart,
                difficulty = difficulty,
                rawNotes = notes,
                settings = currentSettings
            )
            session.durationSec = maxOf(chart.durationSec, audioEngine.getDurationSeconds())
            _activeSession.value = session
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                isPaused = false,
                screen = AppScreen.PLAYING,
                selectedSongId = song.id,
                selectedDifficulty = difficulty,
                hud = HudSnapshot()
            )
            audioEngine.start()
        }
    }

    fun pauseGame() {
        val s = _activeSession.value ?: return
        if (_uiState.value.screen != AppScreen.PLAYING || s.isPaused) return
        s.isPaused = true
        audioEngine.pause()
        _uiState.value = _uiState.value.copy(isPaused = true)
    }

    fun resumeGame() {
        val s = _activeSession.value ?: return
        if (_uiState.value.screen != AppScreen.PLAYING || !s.isPaused) return
        s.isPaused = false
        audioEngine.start()
        _uiState.value = _uiState.value.copy(isPaused = false)
    }

    fun restartGame() {
        val s = _activeSession.value ?: return
        s.reset(_uiState.value.settings)
        audioEngine.restart()
        _uiState.value = _uiState.value.copy(
            isPaused = false,
            screen = AppScreen.PLAYING,
            hud = HudSnapshot()
        )
        audioEngine.start()
    }

    fun exitToSetlist() {
        audioEngine.pause()
        audioEngine.release()
        _activeSession.value = null
        _uiState.value = _uiState.value.copy(
            isPaused = false,
            screen = AppScreen.SETLIST
        )
    }

    fun updateHudSnapshot(session: GameplaySession) {
        val progress = if (session.durationSec > 0.0) {
            (session.songTimeSec / session.durationSec).toFloat().coerceIn(0f, 1f)
        } else 0f
        val showSec = session.currentSectionName.isNotEmpty() &&
            (session.chartTimeSec - session.sectionBannerTimeSec) in 0.0..2.2
        val jAge = session.chartTimeSec - session.lastJudgmentTimeSec
        val jAlpha = if (session.lastJudgment != null && jAge in 0.0..0.55) {
            (1f - (jAge / 0.55f).toFloat()).coerceIn(0f, 1f)
        } else 0f
        _uiState.value = _uiState.value.copy(
            hud = HudSnapshot(
                score = session.score,
                combo = session.combo,
                multiplier = session.effectiveMultiplier,
                rockMeter = session.rockMeter,
                starPower = session.starPower,
                isStarPowerActive = session.isStarPowerActive,
                progress = progress,
                accuracy = session.accuracy,
                sectionName = session.currentSectionName,
                showSection = showSec,
                lastJudgment = if (jAlpha > 0f) session.lastJudgment else null,
                judgmentAlpha = jAlpha,
                judgmentSeq = session.judgmentSeq
            )
        )
    }

    fun finishCurrentSong(session: GameplaySession) {
        if (session.isFinished) return
        session.isFinished = true
        audioEngine.pause()
        audioEngine.release()

        val tempRes = session.buildResult(isNewHighScore = false)
        val isNewBest = if (!tempRes.failed && !tempRes.cheatsUsed) {
            prefs.saveBestRecord(
                SongBestRecord(
                    songId = session.song.id,
                    difficulty = session.difficulty,
                    highScore = tempRes.score,
                    bestAccuracy = tempRes.accuracy,
                    bestCombo = tempRes.maxCombo,
                    stars = tempRes.stars,
                    fullCombo = tempRes.fullCombo
                )
            )
        } else {
            false
        }

        _uiState.value = _uiState.value.copy(
            screen = AppScreen.RESULTS,
            isPaused = false,
            lastResult = tempRes.copy(isNewHighScore = isNewBest),
            bestRecords = prefs.loadBestRecords()
        )
    }

    fun bestRecordFor(songId: String, difficulty: Difficulty): SongBestRecord? =
        _uiState.value.bestRecords["${songId}__${difficulty.name}"]

    override fun onCleared() {
        super.onCleared()
        audioEngine.release()
    }
}
