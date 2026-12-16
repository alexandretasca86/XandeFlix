package com.processoagil.jellystream.ui.player

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.processoagil.jellystream.data.repository.PlaybackRepository
import com.processoagil.jellystream.data.session.PreferencesManager
import com.processoagil.jellystream.domain.model.AudioTrackOption
import com.processoagil.jellystream.domain.model.CastQueueItem
import com.processoagil.jellystream.domain.model.ExternalSubtitle
import com.processoagil.jellystream.domain.model.PlaybackData
import com.processoagil.jellystream.domain.model.SubtitleCue
import com.processoagil.jellystream.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Predefinição de qualidade para o Cast (bitrate + largura máxima). */
data class QualityPreset(val label: String, val bitrate: Int, val maxWidth: Int, val forceTranscode: Boolean)

val QUALITY_PRESETS = listOf(
    QualityPreset("Alta (1080p)", 20_000_000, 1920, false),
    QualityPreset("Média (720p)", 4_000_000, 1280, true),
    QualityPreset("Baixa (480p)", 1_500_000, 854, true),
)

/** Qualidade padrão ao iniciar o Cast (Média, não Alta). */
val DEFAULT_QUALITY: QualityPreset = QUALITY_PRESETS[1]

data class PlayerUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val title: String = "",
    val isCasting: Boolean = false,
    val audioTracks: List<AudioTrackOption> = emptyList(),
    val selectedAudioIndex: Int? = null,
    val subtitleTracks: List<ExternalSubtitle> = emptyList(),
    val selectedSubtitleIndex: Int? = null,
    val selectedQuality: String = DEFAULT_QUALITY.label,
    // Legenda local renderizada pelo app (permite ajuste de sincronia).
    val subtitleOffsetMs: Long = 0,
    val activeSubtitleText: String? = null,
    // Botões de segmento (Intro Skipper): aparecem conforme a posição atual.
    val showSkipIntro: Boolean = false,
    val showNextEpisode: Boolean = false,
    // Contagem regressiva para o próximo episódio nos créditos (null = não mostrando).
    val nextEpisodeCountdown: Int? = null,
)

@UnstableApi
@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val playbackRepository: PlaybackRepository,
    private val preferencesManager: PreferencesManager,
    castPlayerHolder: CastPlayerHolder,
    private val appScope: CoroutineScope,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val itemId: String = checkNotNull(savedStateHandle[Routes.ARG_ITEM_ID])

    // Item atualmente carregado (muda ao dar autoplay do próximo episódio).
    private var currentItemId: String = itemId

    private val localPlayer: ExoPlayer = ExoPlayer.Builder(context).build()

    // Player de Cast é global do app (sobrevive à saída desta tela); esta VM só usa e observa.
    private val castPlayer: CastPlayer? = castPlayerHolder.castPlayer

    private val _currentPlayer = MutableStateFlow<Player>(localPlayer)
    val currentPlayer: StateFlow<Player> = _currentPlayer.asStateFlow()

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var data: PlaybackData? = null
    private var localMediaItem: MediaItem? = null
    private var castMediaItem: MediaItem? = null
    private var progressJob: Job? = null
    private var segmentJob: Job? = null
    private var nextEpisodeCountdownJob: Job? = null
    // true quando o usuário cancelou a contagem deste episódio (não mostrar de novo até o próximo).
    private var nextEpisodeCancelled = false
    private var castBaseUrl: String? = null
    // Fila (playlist) enviada à Chromecast — ela avança sozinha por estes episódios.
    private var castQueue: List<CastQueueItem> = emptyList()
    // Idioma de áudio/legenda a aplicar na fila do Cast (seleção atual; null = padrão/sem legenda).
    private var castAudioLang: String? = null
    private var castSubLang: String? = null
    // Qualidade do Cast selecionada (default = alta).
    private var castBitrate = DEFAULT_QUALITY.bitrate
    private var castMaxWidth = DEFAULT_QUALITY.maxWidth
    private var castForceTranscode = DEFAULT_QUALITY.forceTranscode
    // Offset do transcode do Cast: posição absoluta = castStartOffsetMs + castPlayer.currentPosition.
    private var castStartOffsetMs = 0L
    private fun currentCastAbsMs(): Long = castStartOffsetMs + (castPlayer?.currentPosition ?: 0L)

    // Em direct play, a faixa só pode ser fixada quando o ExoPlayer já enumerou as
    // trilhas; guardamos a posição-alvo e aplicamos no onTracksChanged.
    private var pendingAudioOrdinal: Int? = null

    // Legenda renderizada pelo app (local): cues interpretados + loop que escolhe o atual.
    private var localCues: List<SubtitleCue> = emptyList()
    private var subtitleTickJob: Job? = null

    // Após recarregar o Cast (troca de legenda/áudio/qualidade), o Chromecast pode travar o
    // vídeo no último frame até receber um seek. Guardamos a posição-alvo para "cutucar" no READY.
    private var pendingCastSeekMs: Long? = null

    // Listener do player local (nomeado para remover no onCleared).
    private val localListener = object : Player.Listener {
        override fun onTracksChanged(tracks: Tracks) {
            pendingAudioOrdinal?.let { ordinal ->
                applyAudioOrdinal(ordinal)
                pendingAudioOrdinal = null
            }
            // Reflete na UI a faixa de áudio que o ExoPlayer está realmente tocando
            // (verificação da troca em direct play).
            syncActiveAudioFromPlayer()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            // Ao terminar um episódio (reprodução local), toca o próximo automaticamente.
            if (playbackState == Player.STATE_ENDED && _currentPlayer.value === localPlayer) {
                playNextEpisode()
            }
        }
    }

    // Listeners do Cast nomeados (não anônimos) para poder REMOVÊ-los no onCleared sem liberar
    // o castPlayer global — assim a transmissão segue na TV depois que a tela é fechada.
    private val sessionAvailabilityListener = object : SessionAvailabilityListener {
        override fun onCastSessionAvailable() {
            viewModelScope.launch { startCasting(localPlayer.currentPosition) }
        }

        override fun onCastSessionUnavailable() {
            stopCasting()
        }
    }

    private val castListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            // Destrava o vídeo no Chromecast após um reload: faz o seek pendente quando pronto.
            if (playbackState == Player.STATE_READY) {
                pendingCastSeekMs?.let { target ->
                    pendingCastSeekMs = null
                    castPlayer?.seekTo(target)
                }
                // Reaplica a faixa de legenda side-loaded selecionada (vídeo direto no Cast).
                if (data?.castIsTranscode == false) {
                    _uiState.value.selectedSubtitleIndex?.let { idx ->
                        _uiState.value.subtitleTracks.firstOrNull { it.serverIndex == idx }
                            ?.let { selectCastTextTrack(it) }
                    }
                }
            }
            // Fallback: terminou no Cast SEM fila (ex.: falha ao montar a fila). Tenta o próximo
            // pelo caminho antigo. Com fila, a TV avança sozinha e isto não roda.
            if (playbackState == Player.STATE_ENDED && _currentPlayer.value === castPlayer && castQueue.isEmpty()) {
                playNextEpisode()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // A Chromecast avançou na fila (sozinha, ou pelo botão "Próximo"): sincroniza o app.
            val newId = mediaItem?.mediaId
            if (newId.isNullOrBlank() || newId == currentItemId) return
            if (_currentPlayer.value !== castPlayer) return
            resetNextEpisodeCountdown()
            _uiState.update { it.copy(nextEpisodeCountdown = null) }
            val prev = data
            // Marca o episódio anterior como assistido (posição = fim).
            appScope.launch {
                if (prev != null) playbackRepository.reportStopped(prev.itemId, prev.mediaSourceId, prev.runTimeMs)
            }
            currentItemId = newId
            // Atualiza a UI (título, faixas, segmentos) para o novo episódio — sem mexer no Cast.
            viewModelScope.launch {
                playbackRepository.loadPlayback(newId).onSuccess { d ->
                    data = d
                    localMediaItem = buildLocalMediaItem(d)
                    _uiState.update {
                        it.copy(
                            title = d.title,
                            audioTracks = d.audioTracks,
                            selectedAudioIndex = d.selectedAudioIndex,
                            subtitleTracks = d.externalSubtitles,
                            selectedSubtitleIndex = null,
                            showSkipIntro = false,
                            showNextEpisode = false,
                        )
                    }
                    playbackRepository.reportStart(d.itemId, d.mediaSourceId, 0)
                }
            }
        }
    }

    init {
        // Renderizamos a legenda nós mesmos (para permitir ajuste de sincronia), então
        // desabilitamos a faixa de texto do ExoPlayer para não exibir em dobro.
        localPlayer.trackSelectionParameters = localPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        // Segura wake lock + wifi lock durante a reprodução: mantém a CPU/rede vivas com a tela
        // bloqueada, para o áudio não cortar e o AUTOPLAY do próximo episódio funcionar.
        localPlayer.setWakeMode(C.WAKE_MODE_NETWORK)
        localPlayer.addListener(localListener)
        castPlayer?.setSessionAvailabilityListener(sessionAvailabilityListener)
        castPlayer?.addListener(castListener)
        prepare()
    }

    private fun prepare() {
        // Estado de legenda é por item — zera ao carregar (inclusive no autoplay do próximo ep.).
        subtitleTickJob?.cancel()
        resetNextEpisodeCountdown()
        localCues = emptyList()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    activeSubtitleText = null,
                    selectedSubtitleIndex = null,
                    subtitleOffsetMs = 0,
                    showSkipIntro = false,
                    showNextEpisode = false,
                    nextEpisodeCountdown = null,
                )
            }
            playbackRepository.loadPlayback(currentItemId)
                .onSuccess { d ->
                    data = d
                    localMediaItem = buildLocalMediaItem(d)

                    // Já está castando ESTE item? Então apenas RECONECTA aos controles (não recasta).
                    val attachToCast = castPlayer?.isCastSessionAvailable == true &&
                        castPlayer?.currentMediaItem?.mediaId == currentItemId
                    if (attachToCast) {
                        attachToOngoingCast(d)
                    } else if (castPlayer?.isCastSessionAvailable == true) {
                        startCasting(d.startPositionMs)
                    } else {
                        loadInto(localPlayer, d.startPositionMs)
                        _currentPlayer.value = localPlayer
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            title = d.title,
                            audioTracks = d.audioTracks,
                            selectedAudioIndex = d.selectedAudioIndex,
                            subtitleTracks = d.externalSubtitles,
                        )
                    }
                    // Ao reconectar, NÃO reaplica preferências nem reporta início (já está tocando).
                    if (!attachToCast) {
                        applyPreferredAudio(d)
                        applyPreferredSubtitle(d)
                        playbackRepository.reportStart(d.itemId, d.mediaSourceId, d.startPositionMs)
                    }
                    startProgressLoop()
                    startSegmentLoop()
                }
                .onFailure { t ->
                    _uiState.update { it.copy(isLoading = false, error = t.message ?: "Falha ao iniciar reprodução.") }
                }
        }
    }

    /** Autoplay: ao terminar o episódio, carrega e toca o próximo (se houver e se o perfil permitir). */
    private fun playNextEpisode() {
        if (!preferencesManager.current.autoplayNext) return
        val d = data ?: return
        val next = d.nextEpisodeId ?: return
        // Reporta o fim usando a posição do player que está tocando (Cast ou local).
        val endPos = if (_currentPlayer.value === castPlayer) currentCastAbsMs() else localPlayer.currentPosition
        appScope.launch { playbackRepository.reportStopped(d.itemId, d.mediaSourceId, endPos) }
        currentItemId = next
        prepare()
    }

    /**
     * Se o perfil ativo tem idioma de áudio preferido e o título tem uma faixa nesse idioma
     * (diferente da default do servidor), seleciona-a automaticamente ao carregar.
     */
    private fun applyPreferredAudio(d: PlaybackData) {
        val pref = preferencesManager.current.preferredAudioLanguage?.takeIf { it.isNotBlank() } ?: return
        val match = d.audioTracks.firstOrNull { languageMatches(it.language, pref) } ?: return
        if (match.serverIndex == d.selectedAudioIndex) return
        _uiState.update { it.copy(selectedAudioIndex = match.serverIndex) }
        if (_currentPlayer.value === castPlayer || d.isTranscoding) {
            reloadStream(match.serverIndex, _uiState.value.selectedSubtitleIndex)
        } else {
            // Direct play local: aplica quando o ExoPlayer enumerar as trilhas (onTracksChanged).
            pendingAudioOrdinal = match.ordinal
        }
    }

    /**
     * Se o perfil ativo tem idioma de legenda preferido e o título tem legenda nesse idioma,
     * ativa-a automaticamente ao carregar (local: baixa e renderiza; cast: queima/side-load).
     * Sem preferência (null) mantém a legenda desligada.
     */
    private fun applyPreferredSubtitle(d: PlaybackData) {
        val pref = preferencesManager.current.preferredSubtitleLanguage?.takeIf { it.isNotBlank() } ?: return
        val match = d.externalSubtitles.firstOrNull { languageMatches(it.language, pref) } ?: return
        selectSubtitle(match)
    }

    /** Compara códigos de idioma por "família", tolerando variações (por/pt/pt-BR, eng/en). */
    private fun languageMatches(trackLang: String?, pref: String): Boolean {
        if (trackLang.isNullOrBlank()) return false
        return langFamily(trackLang) == langFamily(pref)
    }

    private fun langFamily(code: String): String = when (code.lowercase().substringBefore('-')) {
        "por", "pt", "pob" -> "pt"
        "eng", "en" -> "en"
        "spa", "es" -> "es"
        else -> code.lowercase().substringBefore('-')
    }

    /** Recarrega o stream com as seleções atuais (áudio/legenda/qualidade do Cast). */
    private fun reloadStream(audioIdx: Int?, subIdx: Int?) {
        val onCast = _currentPlayer.value === castPlayer
        val absPos = if (onCast) currentCastAbsMs() else _currentPlayer.value.currentPosition
        viewModelScope.launch {
            playbackRepository.loadPlayback(currentItemId, audioIdx, subIdx, castBitrate, castMaxWidth, castForceTranscode)
                .onSuccess { d ->
                    data = d
                    localMediaItem = buildLocalMediaItem(d)
                    if (onCast) reloadCast(absPos, nudge = true) else loadInto(localPlayer, absPos)
                }
        }
    }

    /** Troca a trilha de áudio. Cast/transcode: recarrega; direct play local: override no ExoPlayer. */
    fun selectAudio(option: AudioTrackOption) {
        val current = data ?: return
        if (option.serverIndex == _uiState.value.selectedAudioIndex) return
        _uiState.update { it.copy(selectedAudioIndex = option.serverIndex) }
        if (_currentPlayer.value === castPlayer) castAudioLang = option.language
        if (_currentPlayer.value === castPlayer || current.isTranscoding) {
            reloadStream(option.serverIndex, _uiState.value.selectedSubtitleIndex)
        } else {
            // Direct play: troca via seleção de trilha do ExoPlayer. Se a faixa-alvo não
            // for suportada (ex.: codec que o aparelho não decoda), força um reload pelo
            // servidor com essa faixa (que então transcodifica para AAC).
            val applied = applyAudioOrdinal(option.ordinal)
            if (!applied) reloadStream(option.serverIndex, _uiState.value.selectedSubtitleIndex)
        }
    }

    /**
     * Seleciona a legenda. No Cast: recarrega "queimando" no vídeo (única forma no Chromecast).
     * No player local: baixa o VTT e renderiza pelo app (permite ajuste de sincronia). null = desliga.
     */
    fun selectSubtitle(sub: ExternalSubtitle?) {
        _uiState.update { it.copy(selectedSubtitleIndex = sub?.serverIndex) }
        if (_currentPlayer.value === castPlayer) castSubLang = sub?.language
        if (_currentPlayer.value === castPlayer) {
            if (data?.castIsTranscode == true) {
                // Vídeo já transcodifica → queima a legenda no vídeo (recarrega).
                reloadStream(_uiState.value.selectedAudioIndex, sub?.serverIndex)
            } else {
                // Vídeo direto → faixa VTT side-loaded: o Chromecast troca na hora, sem reload.
                selectCastTextTrack(sub)
            }
        } else {
            loadLocalSubtitle(sub)
        }
    }

    /** Ativa/desativa a faixa de legenda VTT no Chromecast (sem recarregar o vídeo). */
    private fun selectCastTextTrack(sub: ExternalSubtitle?) {
        val cast = castPlayer ?: return
        val builder = cast.trackSelectionParameters.buildUpon()
        if (sub == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            val group = cast.currentTracks.groups.firstOrNull { g ->
                g.type == C.TRACK_TYPE_TEXT &&
                    (0 until g.length).any { i -> g.getTrackFormat(i).label == sub.label }
            }
            if (group != null) {
                builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
            } else {
                sub.language?.let { builder.setPreferredTextLanguage(it) }
            }
        }
        cast.trackSelectionParameters = builder.build()
    }

    /** Adianta (delta < 0) ou atrasa (delta > 0) a legenda local; reflete imediatamente. */
    fun nudgeSubtitle(deltaMs: Long) {
        _uiState.update { it.copy(subtitleOffsetMs = it.subtitleOffsetMs + deltaMs) }
        updateActiveCue()
    }

    private fun loadLocalSubtitle(sub: ExternalSubtitle?) {
        subtitleTickJob?.cancel()
        localCues = emptyList()
        _uiState.update { it.copy(activeSubtitleText = null) }
        if (sub == null) return
        viewModelScope.launch {
            playbackRepository.fetchSubtitleCues(sub.path).onSuccess { cues ->
                localCues = cues
                startSubtitleTicker()
            }
        }
    }

    private fun startSubtitleTicker() {
        subtitleTickJob?.cancel()
        subtitleTickJob = viewModelScope.launch {
            while (isActive) {
                updateActiveCue()
                delay(150)
            }
        }
    }

    /** Escolhe a legenda do momento conforme a posição do player e o offset de sincronia. */
    private fun updateActiveCue() {
        if (localCues.isEmpty() || _currentPlayer.value === castPlayer) return
        val pos = localPlayer.currentPosition
        val off = _uiState.value.subtitleOffsetMs
        val text = localCues.firstOrNull { pos >= it.startMs + off && pos < it.endMs + off }?.text
        if (text != _uiState.value.activeSubtitleText) {
            _uiState.update { it.copy(activeSubtitleText = text) }
        }
    }

    /** Troca a qualidade do Cast (bitrate/resolução) e recarrega o stream. */
    fun selectQuality(preset: QualityPreset) {
        castBitrate = preset.bitrate
        castMaxWidth = preset.maxWidth
        castForceTranscode = preset.forceTranscode
        _uiState.update { it.copy(selectedQuality = preset.label) }
        if (_currentPlayer.value === castPlayer) {
            reloadStream(_uiState.value.selectedAudioIndex, _uiState.value.selectedSubtitleIndex)
        }
    }

    /**
     * Fixa a faixa de áudio no ExoPlayer pela posição [ordinal] (ordem das faixas de áudio
     * no arquivo, = ordem do servidor). NÃO filtra por suportadas para manter o alinhamento
     * do ordinal; verifica o suporte só na faixa-alvo. Retorna false se a faixa não existe
     * ou não é suportada (aí o chamador força um reload via servidor).
     */
    private fun applyAudioOrdinal(ordinal: Int): Boolean {
        val audioGroups = localPlayer.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        val group = audioGroups.getOrNull(ordinal) ?: return false
        if (!group.isSupported) return false
        localPlayer.trackSelectionParameters = localPlayer.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
            .build()
        return true
    }

    /** Atualiza [PlayerUiState.selectedAudioIndex] com a faixa que está de fato tocando. */
    private fun syncActiveAudioFromPlayer() {
        val d = data ?: return
        if (d.isTranscoding || _currentPlayer.value === castPlayer) return // transcode/cast: 1 faixa só
        val audioGroups = localPlayer.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        val selectedOrdinal = audioGroups.indexOfFirst { it.isSelected }
        if (selectedOrdinal < 0) return
        val serverIndex = d.audioTracks.firstOrNull { it.ordinal == selectedOrdinal }?.serverIndex ?: return
        if (serverIndex != _uiState.value.selectedAudioIndex) {
            _uiState.update { it.copy(selectedAudioIndex = serverIndex) }
        }
    }

    /**
     * Reconecta a tela aos controles de uma transmissão JÁ EM ANDAMENTO (sem recomeçar nada).
     * Usado quando o usuário volta ao player do item que está tocando na TV.
     */
    private suspend fun attachToOngoingCast(d: PlaybackData) {
        val cast = castPlayer ?: return
        castBaseUrl = playbackRepository.resolveCastBase(d.castBase)
        // Idiomas da fila = preferência do perfil (como o cast provavelmente começou); usados se
        // o usuário trocar áudio/legenda/qualidade (refaz a fila a partir do item atual).
        castAudioLang = preferencesManager.current.preferredAudioLanguage
        castSubLang = preferencesManager.current.preferredSubtitleLanguage
        _currentPlayer.value = cast
        _uiState.update { it.copy(isCasting = true) }
    }

    private suspend fun startCasting(absPositionMs: Long) {
        val cast = castPlayer ?: return
        val d = data ?: return
        // Em casa usa o IP local (LAN, rápido); fora de casa cai no domínio. Decidido por alcance.
        castBaseUrl = playbackRepository.resolveCastBase(d.castBase)
        if (_currentPlayer.value !== cast) _currentPlayer.value.stop()
        // No Cast a legenda é renderizada/queimada; pausa a renderização local.
        subtitleTickJob?.cancel()
        _uiState.update { it.copy(activeSubtitleText = null) }
        // Recarrega o stream com as seleções atuais do celular (áudio + LEGENDA) e na
        // qualidade do Cast — assim a legenda que estava tocando já entra no Cast (queimada,
        // quando transcode; ou como faixa, quando direct play, via o listener de READY).
        playbackRepository.loadPlayback(
            currentItemId,
            _uiState.value.selectedAudioIndex,
            _uiState.value.selectedSubtitleIndex,
            castBitrate,
            castMaxWidth,
            castForceTranscode,
        ).onSuccess {
            data = it
            localMediaItem = buildLocalMediaItem(it)
        }
        // Idiomas atuais (seleção em tela) que a fila vai seguir em todos os episódios.
        castAudioLang = _uiState.value.audioTracks
            .firstOrNull { it.serverIndex == _uiState.value.selectedAudioIndex }?.language
        castSubLang = _uiState.value.subtitleTracks
            .firstOrNull { it.serverIndex == _uiState.value.selectedSubtitleIndex }?.language
        castBaseUrl = castBaseUrl ?: return
        reloadCast(absPositionMs, nudge = false)
        _currentPlayer.value = cast
        _uiState.update { it.copy(isCasting = true) }
    }

    /**
     * Carrega o Cast: se for série e o autoplay estiver ligado, envia a FILA da temporada
     * (a TV avança sozinha); senão, um único item (filme, ou autoplay desligado).
     */
    private suspend fun reloadCast(absPositionMs: Long, nudge: Boolean) {
        val d = data ?: return
        val base = castBaseUrl ?: return
        if (d.seriesId != null && preferencesManager.current.autoplayNext) {
            val queue = playbackRepository.buildCastQueue(
                seriesId = d.seriesId,
                seasonId = d.seasonId,
                fromItemId = currentItemId,
                castBase = base,
                castMaxBitrate = castBitrate,
                castMaxWidth = castMaxWidth,
                preferredAudioLang = castAudioLang,
                preferredSubtitleLang = castSubLang,
            ).getOrDefault(emptyList())
            if (queue.isNotEmpty()) {
                loadCastQueue(queue, absPositionMs, nudge)
                return
            }
        }
        castQueue = emptyList()
        loadCast(absPositionMs, nudgeAfterReady = nudge)
    }

    private fun loadCastQueue(items: List<CastQueueItem>, absPositionMs: Long, nudge: Boolean) {
        val cast = castPlayer ?: return
        castQueue = items
        val mediaItems = items.map { buildCastQueueMediaItem(it) }
        if (nudge && absPositionMs > 1_000) {
            cast.setMediaItems(mediaItems, 0, (absPositionMs - 3_000).coerceAtLeast(0))
            pendingCastSeekMs = absPositionMs
        } else {
            cast.setMediaItems(mediaItems, 0, absPositionMs)
            pendingCastSeekMs = null
        }
        cast.playWhenReady = true
        cast.prepare()
    }

    private fun buildCastQueueMediaItem(item: CastQueueItem): MediaItem =
        MediaItem.Builder()
            .setUri(item.uri)
            .setMimeType(item.mimeType)
            .setMediaId(item.itemId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(item.title)
                    .apply { item.posterUrl?.let { setArtworkUri(Uri.parse(it)) } }
                    .build(),
            )
            .build()

    private fun stopCasting() {
        val absPos = currentCastAbsMs()
        castQueue = emptyList()
        castPlayer?.stop()
        loadInto(localPlayer, absPos)
        _currentPlayer.value = localPlayer
        _uiState.update { it.copy(isCasting = false) }
        // Retoma a renderização local da legenda escolhida, se houver.
        _uiState.value.selectedSubtitleIndex?.let { idx ->
            _uiState.value.subtitleTracks.firstOrNull { it.serverIndex == idx }?.let { loadLocalSubtitle(it) }
        }
    }

    /**
     * Carrega o Cast na posição informada. Em reload ([nudgeAfterReady]=true) carrega um pouco
     * antes e agenda um seek até a posição real no READY — isso destrava o decoder de vídeo do
     * Chromecast, que senão congela no último frame ao trocar legenda/áudio/qualidade.
     */
    private fun loadCast(absPositionMs: Long, nudgeAfterReady: Boolean = false) {
        val d = data ?: return
        val base = castBaseUrl ?: return
        val cast = castPlayer ?: return
        castMediaItem = buildCastMediaItem(d, base)
        if (nudgeAfterReady && absPositionMs > 1_000) {
            cast.setMediaItem(castMediaItem!!, (absPositionMs - 3_000).coerceAtLeast(0))
            pendingCastSeekMs = absPositionMs
        } else {
            cast.setMediaItem(castMediaItem!!, absPositionMs)
            pendingCastSeekMs = null
        }
        cast.playWhenReady = true
        cast.prepare()
    }

    private fun loadInto(player: Player, positionMs: Long) {
        val mediaItem = if (player === castPlayer) castMediaItem else localMediaItem
        if (mediaItem != null) {
            player.setMediaItem(mediaItem, positionMs)
            player.playWhenReady = true
            player.prepare()
        }
    }

    private fun subtitleConfigs(d: PlaybackData, base: String) =
        d.externalSubtitles.map { sub ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(base + sub.path))
                .setMimeType("text/vtt")
                .setLanguage(sub.language)
                .setLabel(sub.label)
                .build()
        }

    // Local: sem legendas embutidas no MediaItem — o app renderiza por conta própria
    // (com offset ajustável). O Cast continua usando subtitleConfigs/burn-in.
    private fun buildLocalMediaItem(d: PlaybackData): MediaItem =
        MediaItem.Builder()
            .setUri(d.streamUrl)
            .build()

    private fun buildCastMediaItem(d: PlaybackData, base: String): MediaItem =
        MediaItem.Builder()
            .setUri(base + d.castStreamPath)
            .setMimeType(d.castMimeType)
            .setMediaId(d.itemId)
            .setSubtitleConfigurations(subtitleConfigs(d, base))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(d.title)
                    .apply { d.posterUrl?.let { setArtworkUri(Uri.parse(it)) } }
                    .build(),
            )
            .build()

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                delay(10_000)
                val d = data ?: continue
                val player = _currentPlayer.value
                val pos = if (player === castPlayer) currentCastAbsMs() else player.currentPosition
                playbackRepository.reportProgress(
                    itemId = d.itemId,
                    mediaSourceId = d.mediaSourceId,
                    positionMs = pos,
                    isPaused = !player.isPlaying,
                )
            }
        }
    }

    /**
     * Atualiza (a cada 1s) a visibilidade dos botões conforme a posição atual:
     * "Pular abertura" durante o segmento de intro; "Próximo episódio" a partir do início
     * dos créditos (se houver próximo). Funciona igual no player local e no Cast.
     */
    private fun startSegmentLoop() {
        segmentJob?.cancel()
        segmentJob = viewModelScope.launch {
            while (isActive) {
                val d = data
                val player = _currentPlayer.value
                val pos = if (player === castPlayer) currentCastAbsMs() else player.currentPosition

                val inIntro = d?.introEndMs?.let { end ->
                    pos >= (d.introStartMs ?: 0L) && pos < end
                } ?: false
                val inOutro = d?.outroStartMs?.let { start ->
                    d.nextEpisodeId != null && pos >= start
                } ?: false

                // Nos créditos finais: com autoplay, inicia a contagem regressiva p/ o próximo;
                // sem autoplay, mostra apenas o botão manual "Próximo episódio".
                val autoplay = preferencesManager.current.autoplayNext
                if (inOutro && autoplay && !nextEpisodeCancelled &&
                    nextEpisodeCountdownJob == null && _uiState.value.nextEpisodeCountdown == null
                ) {
                    startNextEpisodeCountdown()
                }
                val showManualNext = inOutro && !autoplay
                _uiState.update {
                    if (it.showSkipIntro != inIntro || it.showNextEpisode != showManualNext) {
                        it.copy(showSkipIntro = inIntro, showNextEpisode = showManualNext)
                    } else {
                        it
                    }
                }
                delay(1_000)
            }
        }
    }

    /** Contagem regressiva de 10s nos créditos; ao chegar a 0, vai para o próximo episódio. */
    private fun startNextEpisodeCountdown() {
        nextEpisodeCountdownJob?.cancel()
        nextEpisodeCountdownJob = viewModelScope.launch {
            for (s in 10 downTo 1) {
                _uiState.update { it.copy(nextEpisodeCountdown = s) }
                delay(1_000)
            }
            nextEpisodeCountdownJob = null
            _uiState.update { it.copy(nextEpisodeCountdown = null) }
            goToNextEpisode()
        }
    }

    /** Cancela a contagem regressiva (fica nos créditos); não reaparece até o próximo episódio. */
    fun cancelNextEpisodeCountdown() {
        nextEpisodeCountdownJob?.cancel()
        nextEpisodeCountdownJob = null
        nextEpisodeCancelled = true
        _uiState.update { it.copy(nextEpisodeCountdown = null) }
    }

    /** Zera o estado da contagem (ao carregar/trocar de episódio). */
    private fun resetNextEpisodeCountdown() {
        nextEpisodeCountdownJob?.cancel()
        nextEpisodeCountdownJob = null
        nextEpisodeCancelled = false
    }

    /** "Pular abertura": salta para o fim do segmento de intro (player local ou Cast). */
    fun skipIntro() {
        val target = data?.introEndMs ?: return
        val player = _currentPlayer.value
        if (player === castPlayer) castPlayer?.seekTo(target) else player.seekTo(target)
        _uiState.update { it.copy(showSkipIntro = false) }
    }

    /** "Próximo episódio" (manual): carrega o próximo, independente da preferência de autoplay. */
    fun goToNextEpisode() {
        nextEpisodeCountdownJob?.cancel()
        nextEpisodeCountdownJob = null
        _uiState.update { it.copy(nextEpisodeCountdown = null, showNextEpisode = false) }
        // No Cast com fila, o próximo já está enfileirado: pula na hora (a TV troca sozinha).
        if (_currentPlayer.value === castPlayer && castPlayer?.hasNextMediaItem() == true) {
            castPlayer?.seekToNextMediaItem() // onMediaItemTransition sincroniza a UI e reporta
            return
        }
        val d = data ?: return
        val next = d.nextEpisodeId ?: return
        val onCast = _currentPlayer.value === castPlayer
        val endPos = if (onCast) currentCastAbsMs() else localPlayer.currentPosition
        appScope.launch { playbackRepository.reportStopped(d.itemId, d.mediaSourceId, endPos) }
        currentItemId = next
        prepare()
    }

    override fun onCleared() {
        super.onCleared()
        progressJob?.cancel()
        segmentJob?.cancel()
        nextEpisodeCountdownJob?.cancel()
        subtitleTickJob?.cancel()
        val casting = _currentPlayer.value === castPlayer
        val d = data
        val position = if (casting) currentCastAbsMs() else localPlayer.currentPosition

        // Desliga apenas os listeners DESTA tela. O castPlayer é global do app e NÃO é
        // liberado aqui — quem o possui é o CastPlayerHolder (singleton).
        localPlayer.removeListener(localListener)
        castPlayer?.removeListener(castListener)
        castPlayer?.setSessionAvailabilityListener(null)
        localPlayer.release() // player local é por-tela

        if (casting) {
            // Transmitindo na TV: fechar a tela NÃO interrompe. Não reportamos "parado"
            // (isso mataria o transcode do Jellyfin que alimenta a Chromecast) nem mexemos
            // na sessão de Cast. A TV segue tocando; parar só pelo botão de Cast (desconectar)
            // ou ao iniciar outro vídeo. Obs.: o progresso deixa de ser reportado ao Jellyfin
            // enquanto fora da tela (a posição de "continuar" congela no ponto em que saiu).
            return
        }

        // Reprodução local encerrada: informa o Jellyfin (limpa transcode/marca posição).
        appScope.launch {
            if (d != null) playbackRepository.reportStopped(d.itemId, d.mediaSourceId, position)
        }
    }
}
