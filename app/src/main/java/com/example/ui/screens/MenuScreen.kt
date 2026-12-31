package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.PlayMode
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LaneColors
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StageSurface
import com.example.ui.theme.StageSurfaceBorder
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MenuScreen(
    songCount: Int,
    playMode: PlayMode,
    isFullscreen: Boolean,
    onPlayClick: () -> Unit,
    onImportZipClick: () -> Unit,
    onImportFolderClick: () -> Unit,
    onCalibrateClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onTogglePlayMode: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_stage_bg_1798689822554)
    } else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Full-bleed concert stage artwork
        AsyncImage(
            model = R.drawable.img_stage_bg_1798689822554,
            contentDescription = stringResource(R.string.cd_stage_bg),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // Atmospheric gradient scrim so typography pops crisply
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ObsidianBg.copy(alpha = 0.65f),
                            ObsidianBg.copy(alpha = 0.42f),
                            ObsidianBg.copy(alpha = 0.88f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: mode badge + fullscreen toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onTogglePlayMode,
                    shape = RoundedCornerShape(50),
                    color = StageSurface.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("menu_mode_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "MODO: ${playMode.labelEs.uppercase()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = StageSurface.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, StageSurfaceBorder)
                    ) {
                        Text(
                            text = "$songCount canciones · .CHART / .MID",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier.testTag("menu_fullscreen_btn")
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = stringResource(R.string.btn_fullscreen),
                            tint = TextPrimary
                        )
                    }
                }
            }

            // Center hero brand block
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Iconic 5-lane neon accent bars
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    LaneColors.forEachIndexed { idx, col ->
                        val w = if (idx == 2) 44.dp else 28.dp
                        Box(
                            modifier = Modifier
                                .width(w)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(col)
                        )
                    }
                }

                Text(
                    text = "FRETPULSE",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 54.sp,
                        letterSpacing = 6.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.tagline).uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 2.4.sp),
                    color = ElectricCyan
                )
            }

            // Bottom action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPlayClick,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .height(58.dp)
                        .width(200.dp)
                        .testTag("menu_play_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.btn_play),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, letterSpacing = 1.5.sp)
                    )
                }

                Spacer(Modifier.width(12.dp))

                OutlinedButton(
                    onClick = onImportZipClick,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, NeonMagenta.copy(alpha = 0.8f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = StageSurface.copy(alpha = 0.72f),
                        contentColor = TextPrimary
                    ),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("menu_import_zip_button")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, tint = NeonMagenta, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_import_zip), style = MaterialTheme.typography.labelLarge)
                }

                Spacer(Modifier.width(10.dp))

                OutlinedButton(
                    onClick = onImportFolderClick,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StageSurfaceBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = StageSurface.copy(alpha = 0.72f),
                        contentColor = TextPrimary
                    ),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("menu_import_folder_button")
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("CARPETA", style = MaterialTheme.typography.labelLarge)
                }

                Spacer(Modifier.width(10.dp))

                OutlinedButton(
                    onClick = onCalibrateClick,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StageSurfaceBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = StageSurface.copy(alpha = 0.72f),
                        contentColor = TextPrimary
                    ),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("menu_calibrate_button")
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, tint = Color(0xFFFFD84A), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_calibrate), style = MaterialTheme.typography.labelLarge)
                }

                Spacer(Modifier.width(8.dp))

                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(StageSurface.copy(alpha = 0.78f))
                        .testTag("menu_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.btn_settings),
                        tint = TextPrimary
                    )
                }
            }
        }
    }
}
