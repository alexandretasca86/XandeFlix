package com.processoagil.jellystream.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.framework.CastButtonFactory
import com.processoagil.jellystream.domain.model.AudioTrackOption
import com.processoagil.jellystream.domain.model.ExternalSubtitle

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val player by viewModel.currentPlayer.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    // Acompanha a visibilidade dos controles do Media3 para mostrar/ocultar a
    // barra superior (voltar + título + ações) em sincronia com eles.
    var controllerVisible by remember { mutableStateOf(true) }

    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val originalOrientation = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        // Mantém a tela ligada enquanto o player está aberto (não trava durante o filme).
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val controller = activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
        onDispose {
            activity?.requestedOrientation =
                originalOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    // Legenda é renderizada pelo app (com ajuste de sincronia), não pelo PlayerView.
                    setShowSubtitleButton(false)
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    controllerShowTimeoutMs = 3500
                    setControllerVisibilityListener(
                        PlayerView.ControllerVisibilityListener { visibility ->
                            controllerVisible = visibility == View.VISIBLE
                        },
                    )
                }
            },
            update = { it.player = player },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )

        // Barra superior: voltar + título à esquerda, ações (qualidade/legenda/áudio/cast)
        // à direita. Aparece/some junto com os controles do vídeo; durante carregamento
        // ou erro fica sempre visível para o usuário poder voltar.
        AnimatedVisibility(
            visible = controllerVisible || state.isLoading || state.error != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent),
                        ),
                    )
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Voltar",
                        tint = Color.White,
                    )
                }
                Text(
                    text = state.title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                // Qualidade do Cast (bitrate/resolução).
                if (state.isCasting) {
                    IconButton(onClick = { showQualityDialog = true }) {
                        Icon(Icons.Filled.HighQuality, contentDescription = "Qualidade", tint = Color.White)
                    }
                }
                // Legenda: seleção (local renderiza pelo app; Cast queima no vídeo).
                if (state.subtitleTracks.isNotEmpty()) {
                    IconButton(onClick = { showSubtitleDialog = true }) {
                        Icon(Icons.Filled.ClosedCaption, contentDescription = "Legenda", tint = Color.White)
                    }
                }
                if (state.audioTracks.size > 1) {
                    IconButton(onClick = { showAudioDialog = true }) {
                        Icon(Icons.Filled.Audiotrack, contentDescription = "Áudio", tint = Color.White)
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        MediaRouteButton(ctx).also { btn ->
                            runCatching { CastButtonFactory.setUpMediaRouteButton(ctx, btn) }
                        }
                    },
                )
            }
        }

        when {
            state.isLoading -> CircularProgressIndicator()
            state.error != null -> Text(state.error!!, color = MaterialTheme.colorScheme.error)
            state.isCasting -> Text(
                "Transmitindo para a TV",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
            )
        }

        // Legenda renderizada pelo app (local), na parte inferior.
        state.activeSubtitleText?.let { text ->
            Text(
                text = text,
                color = Color.White,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 64.dp, start = 24.dp, end = 24.dp)
                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        // Controles de sincronia da legenda (só local, com uma legenda ativa e controles à mostra).
        if (controllerVisible && !state.isCasting && state.selectedSubtitleIndex != null) {
            SubtitleSyncBar(
                offsetMs = state.subtitleOffsetMs,
                onNudge = { delta -> viewModel.nudgeSubtitle(delta) },
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 64.dp),
            )
        }

        // Botões de segmento (Intro Skipper): pular abertura / próximo episódio.
        // Ficam sempre visíveis na janela detectada (independem dos controles do vídeo).
        Column(
            modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.showSkipIntro) {
                Button(onClick = viewModel::skipIntro) { Text("Pular abertura") }
            }
            val countdown = state.nextEpisodeCountdown
            if (countdown != null) {
                // Créditos: contagem regressiva para o próximo episódio.
                Surface(
                    color = Color.Black.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text(
                            "Próximo episódio em ${countdown}s",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = viewModel::cancelNextEpisodeCountdown) {
                                Text("Cancelar", color = Color.White)
                            }
                            Button(onClick = viewModel::goToNextEpisode) { Text("Assistir agora") }
                        }
                    }
                }
            } else if (state.showNextEpisode) {
                Button(onClick = viewModel::goToNextEpisode) { Text("Próximo episódio") }
            }
        }
    }

    if (showAudioDialog) {
        AudioTrackDialog(
            tracks = state.audioTracks,
            selectedIndex = state.selectedAudioIndex,
            onSelect = {
                viewModel.selectAudio(it)
                showAudioDialog = false
            },
            onDismiss = { showAudioDialog = false },
        )
    }

    if (showSubtitleDialog) {
        SubtitleDialog(
            tracks = state.subtitleTracks,
            selectedIndex = state.selectedSubtitleIndex,
            onSelect = {
                viewModel.selectSubtitle(it)
                showSubtitleDialog = false
            },
            onDismiss = { showSubtitleDialog = false },
        )
    }

    if (showQualityDialog) {
        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            title = { Text("Qualidade (TV)") },
            text = {
                androidx.compose.foundation.layout.Column {
                    QUALITY_PRESETS.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = preset.label == state.selectedQuality,
                                    onClick = { viewModel.selectQuality(preset); showQualityDialog = false },
                                )
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = preset.label == state.selectedQuality,
                                onClick = { viewModel.selectQuality(preset); showQualityDialog = false },
                            )
                            Text(preset.label, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showQualityDialog = false }) { Text("Fechar") } },
        )
    }
}

/**
 * Barra de ajuste de sincronia da legenda local. Negativo = adianta (legenda mais cedo),
 * positivo = atrasa. Passos de 0,1s (ajuste fino) e 1s (diferenças grandes).
 */
@Composable
private fun SubtitleSyncBar(
    offsetMs: Long,
    onNudge: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = Color.Black.copy(alpha = 0.6f),
        shape = RoundedCornerShape(50),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            SyncStep("−1s") { onNudge(-1000) }
            SyncStep("−0,1s") { onNudge(-100) }
            Text(
                text = ("%+.1f".format(offsetMs / 1000.0)).replace('.', ',') + "s",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            SyncStep("+0,1s") { onNudge(100) }
            SyncStep("+1s") { onNudge(1000) }
        }
    }
}

@Composable
private fun SyncStep(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = Color.White,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    )
}

@Composable
private fun SubtitleDialog(
    tracks: List<ExternalSubtitle>,
    selectedIndex: Int?,
    onSelect: (ExternalSubtitle?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Legenda") },
        text = {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                // Opção "Desligada"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = selectedIndex == null, onClick = { onSelect(null) })
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selectedIndex == null, onClick = { onSelect(null) })
                    Text("Desligada", modifier = Modifier.padding(start = 8.dp))
                }
                tracks.forEach { track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = track.serverIndex == selectedIndex,
                                onClick = { onSelect(track) },
                            )
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = track.serverIndex == selectedIndex,
                            onClick = { onSelect(track) },
                        )
                        Text(track.label, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}

@Composable
private fun AudioTrackDialog(
    tracks: List<AudioTrackOption>,
    selectedIndex: Int?,
    onSelect: (AudioTrackOption) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Faixa de áudio") },
        text = {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                tracks.forEach { track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = track.serverIndex == selectedIndex,
                                onClick = { onSelect(track) },
                            )
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = track.serverIndex == selectedIndex,
                            onClick = { onSelect(track) },
                        )
                        Text(track.label, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        },
    )
}

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
