package com.example

import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.AppScreen
import com.example.game.MainViewModel
import com.example.model.PlayMode
import com.example.ui.screens.GameplayScreen
import com.example.ui.screens.MenuScreen
import com.example.ui.screens.ResultsScreen
import com.example.ui.screens.SetlistScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.FretPulseTheme
import com.example.ui.theme.LocalVisualTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        applyImmersiveMode(enabled = viewModel.uiState.value.settings.immersiveFullscreen)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
            FretPulseTheme(
                visualThemeId = uiState.settings.visualTheme,
                activeCustomTheme = uiState.activeCustomTheme
            ) {
                val palette = LocalVisualTheme.current
                val snackbarHostState = remember { SnackbarHostState() }

                val zipPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) viewModel.importZip(uri)
                }

                val folderPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree()
                ) { uri ->
                    if (uri != null) viewModel.importFolder(uri)
                }

                val backgroundPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) viewModel.setCustomBackground(uri)
                }

                val themeFilePicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) viewModel.importThemeDocument(uri)
                }

                val themeFolderPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree()
                ) { uri ->
                    if (uri != null) viewModel.importThemeFolder(uri)
                }

                LaunchedEffect(uiState.statusMessage) {
                    val msg = uiState.statusMessage ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearStatusMessage()
                }

                LaunchedEffect(uiState.settings.immersiveFullscreen) {
                    applyImmersiveMode(uiState.settings.immersiveFullscreen)
                }

                // Back button handling across screens
                BackHandler(enabled = uiState.screen != AppScreen.MENU) {
                    when (uiState.screen) {
                        AppScreen.SETLIST -> viewModel.navigateTo(AppScreen.MENU)
                        AppScreen.SETTINGS -> viewModel.navigateTo(AppScreen.MENU)
                        AppScreen.RESULTS -> viewModel.navigateTo(AppScreen.SETLIST)
                        AppScreen.PLAYING -> {
                            if (uiState.isPaused) viewModel.resumeGame() else viewModel.pauseGame()
                        }
                        AppScreen.MENU -> Unit
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = palette.background,
                    contentWindowInsets = WindowInsets(0),
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        when (uiState.screen) {
                            AppScreen.MENU -> MenuScreen(
                                songCount = uiState.songs.size,
                                playMode = uiState.settings.playMode,
                                isFullscreen = uiState.settings.immersiveFullscreen,
                                customBackgroundPath = uiState.settings.customBackgroundPath,
                                backgroundDim = uiState.settings.backgroundDim,
                                applyBgToMenu = uiState.settings.applyBgToMenu,
                                onPlayClick = { viewModel.navigateTo(AppScreen.SETLIST) },
                                onImportZipClick = {
                                    zipPicker.launch(arrayOf("*/*"))
                                },
                                onImportFolderClick = { folderPicker.launch(null) },
                                onCalibrateClick = { viewModel.navigateTo(AppScreen.SETTINGS, settingsTab = 3) },
                                onSettingsClick = { viewModel.navigateTo(AppScreen.SETTINGS, settingsTab = 0) },
                                onToggleFullscreen = {
                                    val next = !uiState.settings.immersiveFullscreen
                                    viewModel.updateSettings { it.copy(immersiveFullscreen = next) }
                                    applyImmersiveMode(next)
                                },
                                onTogglePlayMode = {
                                    val next = if (uiState.settings.playMode == PlayMode.TOUCH) PlayMode.CLASSIC else PlayMode.TOUCH
                                    viewModel.togglePlayMode(next)
                                }
                            )

                            AppScreen.SETLIST -> {
                                val selectedSong = uiState.songs.firstOrNull { it.id == uiState.selectedSongId }
                                SetlistScreen(
                                    songs = uiState.songs,
                                    selectedSong = selectedSong,
                                    selectedDifficulty = uiState.selectedDifficulty,
                                    playMode = uiState.settings.playMode,
                                    settings = uiState.settings,
                                    bestRecordLookup = { id, diff -> viewModel.bestRecordFor(id, diff) },
                                    onBack = { viewModel.navigateTo(AppScreen.MENU) },
                                    onSelectSong = viewModel::selectSong,
                                    onSelectDifficulty = viewModel::selectDifficulty,
                                    onSelectMode = viewModel::togglePlayMode,
                                    onUpdateSettings = viewModel::updateSettings,
                                    onImportZip = {
                                        zipPicker.launch(arrayOf("*/*"))
                                    },
                                    onImportFolder = { folderPicker.launch(null) },
                                    onDeleteSong = viewModel::deleteSong,
                                    onStartSong = viewModel::startSelectedSong
                                )
                            }

                            AppScreen.PLAYING -> {
                                val session = activeSession
                                if (session != null) {
                                    GameplayScreen(
                                        session = session,
                                        audioEngine = viewModel.audioEngine,
                                        hud = uiState.hud,
                                        settings = uiState.settings,
                                        isPaused = uiState.isPaused,
                                        onUpdateHud = viewModel::updateHudSnapshot,
                                        onFinishSong = viewModel::finishCurrentSong,
                                        onPause = viewModel::pauseGame,
                                        onResume = viewModel::resumeGame,
                                        onRestart = viewModel::restartGame,
                                        onExitToSetlist = viewModel::exitToSetlist,
                                        onUpdateSettings = viewModel::updateSettings
                                    )
                                }
                            }

                            AppScreen.RESULTS -> {
                                val res = uiState.lastResult
                                if (res != null) {
                                    ResultsScreen(
                                        result = res,
                                        onRetry = { viewModel.startSong(res.song, res.difficulty) },
                                        onChooseSong = { viewModel.navigateTo(AppScreen.SETLIST) }
                                    )
                                } else {
                                    viewModel.navigateTo(AppScreen.SETLIST)
                                }
                            }

                            AppScreen.SETTINGS -> SettingsScreen(
                                settings = uiState.settings,
                                importedSongCount = uiState.songs.count { !it.isBuiltIn },
                                importedThemes = uiState.importedThemes,
                                initialTab = uiState.settingsInitialTab,
                                onBack = { viewModel.navigateTo(AppScreen.MENU) },
                                onUpdateSettings = viewModel::updateSettings,
                                onApplyFullscreen = { applyImmersiveMode(it) },
                                onImportFolder = { folderPicker.launch(null) },
                                onImportZip = { zipPicker.launch(arrayOf("*/*")) },
                                onClearImported = viewModel::clearImportedSongs,
                                onPickBackground = {
                                    backgroundPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onClearBackground = viewModel::clearCustomBackground,
                                onImportThemeFile = { themeFilePicker.launch(arrayOf("*/*")) },
                                onImportThemeFolder = { themeFolderPicker.launch(null) },
                                onSelectCustomTheme = viewModel::selectCustomTheme,
                                onDeleteCustomTheme = viewModel::deleteCustomTheme
                            )
                        }

                        if (uiState.isLoading) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xC005060D)),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = palette.surface,
                                    tonalElevation = 6.dp,
                                    modifier = Modifier.width(380.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        if (uiState.loadingTotal > 0) {
                                            val frac = (uiState.loadingCurrent.toFloat() / uiState.loadingTotal.toFloat()).coerceIn(0f, 1f)
                                            LinearProgressIndicator(
                                                progress = { frac },
                                                color = palette.accent,
                                                trackColor = Color.White.copy(alpha = 0.14f),
                                                modifier = Modifier.fillMaxWidth().height(8.dp)
                                            )
                                        } else {
                                            CircularProgressIndicator(color = palette.accent)
                                        }
                                        Spacer(Modifier.height(14.dp))
                                        Text(
                                            text = uiState.loadingMessage.ifEmpty { "Cargando..." },
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (uiState.canCancelLoading) {
                                            Spacer(Modifier.height(8.dp))
                                            TextButton(
                                                onClick = viewModel::cancelImport,
                                                modifier = Modifier.height(48.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.btn_cancel),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = palette.accent
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        // Always pause gameplay & audio when moving to background
        if (viewModel.uiState.value.screen == AppScreen.PLAYING) {
            viewModel.pauseGame()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && viewModel.uiState.value.settings.immersiveFullscreen) {
            applyImmersiveMode(true)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val state = viewModel.uiState.value
        val session = viewModel.activeSession.value
        if (state.screen == AppScreen.PLAYING && session != null && event?.repeatCount == 0) {
            val kb = state.settings.keyBindings
            val fretIdx = kb.fretCodes.indexOf(keyCode)
            if (fretIdx in 0..4) {
                session.onLaneDown(fretIdx, session.lastCenterX, session.lastHitY, session.lastLaneWidthAtHit)
                return true
            }
            if (keyCode == kb.strumUpCode || keyCode == kb.strumDownCode || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_J || keyCode == KeyEvent.KEYCODE_K) {
                session.onStrum(session.lastCenterX, session.lastHitY, session.lastLaneWidthAtHit)
                return true
            }
            if (keyCode == kb.starPowerCode) {
                session.activateStarPower()
                return true
            }
            if (keyCode == kb.pauseCode || keyCode == KeyEvent.KEYCODE_ESCAPE) {
                if (state.isPaused) viewModel.resumeGame() else viewModel.pauseGame()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        val session = viewModel.activeSession.value
        if (viewModel.uiState.value.screen == AppScreen.PLAYING && session != null) {
            val fretIdx = viewModel.uiState.value.settings.keyBindings.fretCodes.indexOf(keyCode)
            if (fretIdx in 0..4) {
                session.onLaneUp(fretIdx)
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun applyImmersiveMode(enabled: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (enabled) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
