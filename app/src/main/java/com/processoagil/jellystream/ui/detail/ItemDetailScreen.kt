package com.processoagil.jellystream.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.mediarouter.app.MediaRouteButton
import coil.compose.AsyncImage
import com.google.android.gms.cast.framework.CastButtonFactory
import com.processoagil.jellystream.domain.model.CastMember
import com.processoagil.jellystream.domain.model.Episode
import com.processoagil.jellystream.domain.model.ItemDetail
import com.processoagil.jellystream.domain.model.RemoteSubtitle
import com.processoagil.jellystream.domain.model.Season

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemDetailScreen(
    onBack: () -> Unit,
    onPlay: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
    viewModel: ItemDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.item?.name ?: "Detalhe") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    // Botão de Cast: conecta na TV aqui; ao dar Reproduzir, já casta direto.
                    // O botão some sozinho quando não há dispositivo de Cast na rede.
                    AndroidView(
                        factory = { ctx ->
                            MediaRouteButton(ctx).also { btn ->
                                runCatching { CastButtonFactory.setUpMediaRouteButton(ctx, btn) }
                            }
                        },
                        modifier = Modifier.padding(end = 8.dp),
                    )
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            when {
                state.isLoading -> CircularProgressIndicator()
                state.error != null -> Text(state.error!!, color = MaterialTheme.colorScheme.error)
                state.item != null -> DetailContent(
                    state = state,
                    onPlay = onPlay,
                    onOpenPerson = onOpenPerson,
                    onSearchSubtitles = { viewModel.searchSubtitles() },
                    onSearchEpisodeSubtitles = { episodeId -> viewModel.searchSubtitles(episodeId) },
                    onSelectSeason = viewModel::selectSeason,
                )
            }
        }
    }

    if (state.subtitleSearchOpen) {
        SubtitleSearchDialog(
            searching = state.subtitleSearching,
            results = state.subtitleResults,
            downloadingId = state.subtitleDownloadingId,
            downloadedIds = state.subtitleDownloadedIds,
            message = state.subtitleMessage,
            onDownload = viewModel::downloadSubtitle,
            onDismiss = viewModel::closeSubtitleSearch,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailContent(
    state: ItemDetailUiState,
    onPlay: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
    onSearchSubtitles: () -> Unit,
    onSearchEpisodeSubtitles: (String) -> Unit,
    onSelectSeason: (String) -> Unit,
) {
    val item = state.item ?: return
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Cabeçalho: pôster (centralizado, sem corte) + ficha resumida.
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Poster(url = item.imageUrl, name = item.name)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(item.name, style = MaterialTheme.typography.titleLarge)
                item.tagline?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val meta = listOfNotNull(
                    item.year?.toString(),
                    item.runtimeMinutes?.let { "$it min" },
                ).joinToString("  •  ")
                if (meta.isNotBlank()) {
                    Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                // Classificação indicativa + nota da comunidade.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item.officialRating?.let { Chip(it) }
                    item.communityRating?.let { rating ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text("  %.1f".format(rating), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                if (item.genres.isNotEmpty()) {
                    FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                        item.genres.forEach { Chip(it) }
                    }
                }
            }
        }

        if (item.type == "Series") {
            item.overview?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            SeriesSection(
                seasons = state.seasons,
                selectedSeasonId = state.selectedSeasonId,
                episodes = state.episodes,
                loading = state.loadingEpisodes,
                onSelectSeason = onSelectSeason,
                onPlayEpisode = onPlay,
                onSearchEpisodeSubtitles = onSearchEpisodeSubtitles,
            )
        } else {
            Button(onClick = { onPlay(item.id) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Text("  Reproduzir")
            }

            OutlinedButton(onClick = onSearchSubtitles, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Subtitles, contentDescription = null)
                Text("  Procurar legendas (PT-BR)")
            }

            item.overview?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
        }

        DetailRow("Diretor", item.directors)
        DetailRow("Roteiro", item.writers)
        DetailRow("Estúdio", item.studios)

        if (item.cast.isNotEmpty()) {
            Text("Elenco", style = MaterialTheme.typography.titleMedium)
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(item.cast) { person ->
                    CastCard(
                        person = person,
                        onClick = person.id?.let { id -> { onOpenPerson(id) } },
                    )
                }
            }
        }

        if (item.tags.isNotEmpty()) {
            Text("Etiquetas", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item.tags.forEach { Chip(it) }
            }
        }
    }
}

@Composable
private fun SeriesSection(
    seasons: List<Season>,
    selectedSeasonId: String?,
    episodes: List<Episode>,
    loading: Boolean,
    onSelectSeason: (String) -> Unit,
    onPlayEpisode: (String) -> Unit,
    onSearchEpisodeSubtitles: (String) -> Unit,
) {
    if (seasons.size > 1) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(seasons, key = { it.id }) { season ->
                FilterChip(
                    selected = season.id == selectedSeasonId,
                    onClick = { onSelectSeason(season.id) },
                    label = { Text(season.name) },
                )
            }
        }
    }
    when {
        loading -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Text("  Carregando episódios…", style = MaterialTheme.typography.bodyMedium)
        }
        episodes.isEmpty() -> Text("Nenhum episódio encontrado.", style = MaterialTheme.typography.bodyMedium)
        else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            episodes.forEach { ep -> EpisodeRow(ep, onPlayEpisode, onSearchEpisodeSubtitles) }
        }
    }
}

@Composable
private fun EpisodeRow(ep: Episode, onPlay: (String) -> Unit, onSearchSubtitles: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPlay(ep.id) },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(132.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (ep.imageUrl != null) {
                AsyncImage(
                    model = ep.imageUrl,
                    contentDescription = ep.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            val title = listOfNotNull(ep.episodeNumber?.let { "E$it" }, ep.name).joinToString(" · ")
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            ep.overview?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val status = buildList {
                ep.runtimeMinutes?.let { add("$it min") }
                when {
                    ep.played -> add("Assistido")
                    ep.resumePositionMs > 0 -> add("Continuar")
                }
            }.joinToString("  •  ")
            if (status.isNotBlank()) {
                Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(Icons.Filled.PlayArrow, contentDescription = "Reproduzir", tint = MaterialTheme.colorScheme.primary)
        IconButton(onClick = { onSearchSubtitles(ep.id) }) {
            Icon(
                Icons.Filled.Subtitles,
                contentDescription = "Procurar legendas do episódio",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Pôster retrato (2:3) centralizado no seu espaço, sem corte (ContentScale.Fit). */
@Composable
private fun Poster(url: String?, name: String) {
    Box(
        modifier = Modifier
            .width(130.dp)
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun Chip(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(50),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun DetailRow(label: String, values: List<String>) {
    if (values.isEmpty()) return
    Row {
        Text("$label: ", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text(values.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SubtitleSearchDialog(
    searching: Boolean,
    results: List<RemoteSubtitle>,
    downloadingId: String?,
    downloadedIds: Set<String>,
    message: String?,
    onDownload: (RemoteSubtitle) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Procurar legendas (PT-BR)") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                message?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (searching) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("  Buscando…")
                    }
                } else if (results.isNotEmpty()) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(results, key = { it.id }) { sub ->
                            SubtitleResultRow(sub, downloadingId, sub.id in downloadedIds, onDownload)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}

@Composable
private fun SubtitleResultRow(
    sub: RemoteSubtitle,
    downloadingId: String?,
    downloaded: Boolean,
    onDownload: (RemoteSubtitle) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = downloadingId == null && !downloaded) { onDownload(sub) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(sub.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(
                sub.providerName,
                if (sub.isBrazilian) "PT-BR" else null,
                sub.downloadCount?.let { "$it downloads" },
            ).joinToString("  •  ")
            if (meta.isNotBlank()) {
                Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        when {
            downloadingId == sub.id ->
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            downloaded ->
                Icon(Icons.Filled.Check, contentDescription = "Já baixada", tint = MaterialTheme.colorScheme.primary)
            else ->
                Icon(Icons.Filled.Download, contentDescription = "Baixar", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun CastCard(person: CastMember, onClick: (() -> Unit)?) {
    Column(
        modifier = Modifier
            .width(96.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (person.imageUrl != null) {
                AsyncImage(
                    model = person.imageUrl,
                    contentDescription = person.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            person.name.take(1).uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Text(
            person.name,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
        person.role?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
