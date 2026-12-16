package com.processoagil.jellystream.ui.libraries

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.processoagil.jellystream.data.session.Account
import com.processoagil.jellystream.data.session.UserPreferences
import com.processoagil.jellystream.domain.model.MediaItem
import com.processoagil.jellystream.ui.components.PosterCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibrariesScreen(
    onOpenLibrary: (MediaItem) -> Unit,
    onOpenItem: (MediaItem) -> Unit,
    onPlayItem: (MediaItem) -> Unit,
    onLoggedOut: () -> Unit,
    onAddProfile: () -> Unit,
    onOpenCastControls: (String) -> Unit,
    viewModel: LibrariesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showSettings by remember { mutableStateOf(false) }
    var showProfiles by remember { mutableStateOf(false) }
    var showPrefs by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(state.loggedOut) {
        if (state.loggedOut) onLoggedOut()
    }
    // Ao abrir/retomar a tela, confere se há algo castando (para mostrar o atalho de controle).
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        viewModel.refreshCastingState()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { showProfiles = true }) {
                        Avatar(url = state.activeAvatarUrl, size = 32.dp)
                    }
                },
                title = { Text(if (state.userName.isNotBlank()) "Olá, ${state.userName}" else "Bibliotecas") },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Configurações")
                    }
                    IconButton(onClick = viewModel::logout) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sair")
                    }
                },
            )
        },
    ) { padding ->
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(padding)) {
        state.castingItemId?.let { castId ->
            CastingBanner(onClick = { onOpenCastControls(castId) })
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val everythingEmpty = state.libraries.isEmpty() && state.continueWatching.isEmpty() &&
                state.nextUp.isEmpty() && state.latest.isEmpty()
            when {
                state.isLoading -> CircularProgressIndicator()
                state.error != null -> ConnectionError(onRetry = viewModel::load)
                everythingEmpty -> Text("Nenhuma biblioteca encontrada.")
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // Bibliotecas (Filmes, Séries) no topo.
                    if (state.libraries.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                "Bibliotecas",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                            )
                        }
                        items(state.libraries, key = { it.id }) { lib ->
                            PosterCard(item = lib, aspectRatio = 16f / 9f, onClick = { onOpenLibrary(lib) })
                        }
                    }
                    if (state.continueWatching.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            // Abre o detalhe (filme/episódio) em vez de tocar direto.
                            HomeRow("Continuar assistindo", state.continueWatching, 16f / 9f, 220.dp, onOpenItem)
                        }
                    }
                    if (state.nextUp.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            HomeRow("Próximos episódios", state.nextUp, 16f / 9f, 220.dp, onPlayItem)
                        }
                    }
                    if (state.latest.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            HomeRow("Recém-adicionados", state.latest, 2f / 3f, 120.dp, onOpenItem)
                        }
                    }
                }
            }
        }
        }
    }

    if (showProfiles) {
        ProfilesDialog(
            accounts = state.accounts,
            activeUserId = state.activeUserId,
            onSwitch = {
                viewModel.switchUser(it)
                showProfiles = false
            },
            onRemove = { viewModel.removeAccount(it) },
            onAdd = {
                showProfiles = false
                onAddProfile()
            },
            onOpenPreferences = {
                showProfiles = false
                showPrefs = true
            },
            onDismiss = { showProfiles = false },
        )
    }

    if (showPrefs) {
        PreferencesDialog(
            preferences = state.preferences,
            onSetAudioLanguage = viewModel::setPreferredAudioLanguage,
            onSetSubtitleLanguage = viewModel::setPreferredSubtitleLanguage,
            onSetAutoplayNext = viewModel::setAutoplayNext,
            onDismiss = { showPrefs = false },
        )
    }

    if (showSettings) {
        SettingsDialog(
            serverUrl = state.serverUrl,
            castLocalUrl = state.castLocalUrl,
            onSave = { server, castLocal ->
                viewModel.saveSettings(server, castLocal)
                showSettings = false
            },
            onDismiss = { showSettings = false },
        )
    }
}

/** Uma seção horizontal da home: título + carrossel de pôsteres. */
@Composable
private fun HomeRow(
    title: String,
    items: List<MediaItem>,
    aspectRatio: Float,
    cardWidth: Dp,
    onClick: (MediaItem) -> Unit,
) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            lazyRowItems(items, key = { it.id }) { item ->
                PosterCard(
                    item = item,
                    aspectRatio = aspectRatio,
                    onClick = { onClick(item) },
                    modifier = Modifier.width(cardWidth),
                )
            }
        }
    }
}

/** Estado amigável de erro de conexão, com botão para tentar de novo. */
@Composable
private fun ConnectionError(onRetry: () -> Unit) {
    Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Filled.CloudOff,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Não foi possível conectar ao servidor",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            "Verifique sua conexão (Wi-Fi ou Tailscale) e tente novamente.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onRetry) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Text("  Tentar novamente")
        }
    }
}

/** Aviso tocável: há uma transmissão em andamento; abre o controle do Cast (áudio/legenda/qualidade). */
@Composable
private fun CastingBanner(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Filled.Cast,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                "Transmitindo na TV — toque para controlar (áudio, legenda, qualidade)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Foto circular do usuário; cai num ícone de pessoa se não houver imagem. */
@Composable
private fun Avatar(url: String?, size: Dp) {
    val shape = CircleShape
    if (url != null) {
        AsyncImage(
            model = url,
            contentDescription = null,
            modifier = Modifier.size(size).clip(shape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(size * 0.6f),
            )
        }
    }
}

/** Seletor de perfil: lista as contas salvas, permite trocar, remover e adicionar. */
@Composable
private fun ProfilesDialog(
    accounts: List<Account>,
    activeUserId: String?,
    onSwitch: (String) -> Unit,
    onRemove: (String) -> Unit,
    onAdd: () -> Unit,
    onOpenPreferences: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Perfis") },
        text = {
            Column {
                accounts.forEach { account ->
                    val isActive = account.userId == activeUserId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isActive) { onSwitch(account.userId) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(url = account.avatarUrl, size = 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            account.userName,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                        if (isActive) {
                            IconButton(onClick = onOpenPreferences) {
                                Icon(
                                    Icons.Filled.Tune,
                                    contentDescription = "Preferências de ${account.userName}",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            IconButton(onClick = { onRemove(account.userId) }) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Remover ${account.userName}",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAdd() }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text("Adicionar perfil", style = MaterialTheme.typography.bodyLarge)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}

/** Preferências do perfil ativo: idioma de áudio preferido e autoplay do próximo episódio. */
@Composable
private fun PreferencesDialog(
    preferences: UserPreferences,
    onSetAudioLanguage: (String?) -> Unit,
    onSetSubtitleLanguage: (String?) -> Unit,
    onSetAutoplayNext: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    // label -> código ISO (null = usar o idioma default do servidor).
    val audioOptions: List<Pair<String, String?>> = listOf(
        "Original (do servidor)" to null,
        "Português" to "por",
        "Inglês" to "eng",
    )
    // label -> código ISO (null = legenda desligada).
    val subtitleOptions: List<Pair<String, String?>> = listOf(
        "Desligada" to null,
        "Português" to "por",
        "Inglês" to "eng",
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Preferências do perfil") },
        text = {
            Column {
                Text("Idioma de áudio preferido", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Ao abrir um vídeo, o app já escolhe a faixa nesse idioma, se existir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                audioOptions.forEach { (label, code) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSetAudioLanguage(code) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = preferences.preferredAudioLanguage == code,
                            onClick = { onSetAudioLanguage(code) },
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(label)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Legenda preferida", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Ao abrir um vídeo, o app já ativa a legenda nesse idioma, se existir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                subtitleOptions.forEach { (label, code) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSetSubtitleLanguage(code) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = preferences.preferredSubtitleLanguage == code,
                            onClick = { onSetSubtitleLanguage(code) },
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(label)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Tocar o próximo episódio automaticamente",
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = preferences.autoplayNext, onCheckedChange = onSetAutoplayNext)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}

/** Configurações: endereço do servidor (app) e endereço LAN do Cast (Chromecast em casa). */
@Composable
private fun SettingsDialog(
    serverUrl: String,
    castLocalUrl: String,
    onSave: (server: String, castLocal: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var server by remember { mutableStateOf(serverUrl) }
    var castLocal by remember { mutableStateOf(castLocalUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configurações") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Endereço do servidor", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Onde o app acessa o Jellyfin. Ex.: https://jellyfin.exemplo.com " +
                        "ou http://100.x.x.x:8096 (Tailscale).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = server,
                    onValueChange = { server = it },
                    singleLine = true,
                    placeholder = { Text("https://jellyfin.exemplo.com") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Endereço local para Cast",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    "A Chromecast usa este endereço na rede de casa (ex.: http://192.168.0.10:8096). " +
                        "Deixe vazio para usar o endereço do servidor acima.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = castLocal,
                    onValueChange = { castLocal = it },
                    singleLine = true,
                    placeholder = { Text("http://192.168.x.x:8096") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(server, castLocal) }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
