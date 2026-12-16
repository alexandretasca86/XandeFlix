package com.processoagil.jellystream.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.processoagil.jellystream.data.repository.LibraryRepository
import com.processoagil.jellystream.domain.model.Episode
import com.processoagil.jellystream.domain.model.ItemDetail
import com.processoagil.jellystream.domain.model.RemoteSubtitle
import com.processoagil.jellystream.domain.model.Season
import com.processoagil.jellystream.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ItemDetailUiState(
    val isLoading: Boolean = true,
    val item: ItemDetail? = null,
    val error: String? = null,
    // Busca de legendas (provedor remoto via servidor).
    val subtitleSearchOpen: Boolean = false,
    val subtitleSearching: Boolean = false,
    val subtitleResults: List<RemoteSubtitle> = emptyList(),
    val subtitleDownloadingId: String? = null,
    val subtitleDownloadedIds: Set<String> = emptySet(),
    val subtitleMessage: String? = null,
    // Séries: temporadas e episódios.
    val seasons: List<Season> = emptyList(),
    val selectedSeasonId: String? = null,
    val episodes: List<Episode> = emptyList(),
    val loadingEpisodes: Boolean = false,
)

@HiltViewModel
class ItemDetailViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val itemId: String = checkNotNull(savedStateHandle[Routes.ARG_ITEM_ID])

    private val _uiState = MutableStateFlow(ItemDetailUiState())
    val uiState: StateFlow<ItemDetailUiState> = _uiState.asStateFlow()

    // Item-alvo da busca de legendas: o próprio item (filme) ou um episódio da série.
    private var subtitleTargetId: String = itemId

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            libraryRepository.getItemDetail(itemId)
                .onSuccess { detail ->
                    _uiState.update { it.copy(isLoading = false, item = detail) }
                    if (detail.type == "Series") loadSeasons()
                }
                .onFailure { t -> _uiState.update { it.copy(isLoading = false, error = t.message ?: "Falha ao carregar.") } }
        }
    }

    private fun loadSeasons() {
        viewModelScope.launch {
            libraryRepository.getSeasons(itemId).onSuccess { seasons ->
                val first = seasons.firstOrNull()?.id
                _uiState.update { it.copy(seasons = seasons, selectedSeasonId = first) }
                first?.let { loadEpisodes(it) }
            }
        }
    }

    fun selectSeason(seasonId: String) {
        if (seasonId == _uiState.value.selectedSeasonId) return
        _uiState.update { it.copy(selectedSeasonId = seasonId) }
        loadEpisodes(seasonId)
    }

    private fun loadEpisodes(seasonId: String) {
        _uiState.update { it.copy(loadingEpisodes = true, episodes = emptyList()) }
        viewModelScope.launch {
            libraryRepository.getEpisodes(itemId, seasonId)
                .onSuccess { eps -> _uiState.update { it.copy(loadingEpisodes = false, episodes = eps) } }
                .onFailure { _uiState.update { it.copy(loadingEpisodes = false) } }
        }
    }

    /** Abre o painel de legendas e busca (pt-BR priorizado) para [targetId] (filme ou episódio). */
    fun searchSubtitles(targetId: String = itemId) {
        subtitleTargetId = targetId
        _uiState.update {
            it.copy(subtitleSearchOpen = true, subtitleSearching = true, subtitleResults = emptyList(), subtitleMessage = null)
        }
        viewModelScope.launch {
            _uiState.update { it.copy(subtitleDownloadedIds = libraryRepository.downloadedSubtitleIds()) }
            libraryRepository.searchSubtitles(targetId)
                .onSuccess { results ->
                    _uiState.update {
                        it.copy(
                            subtitleSearching = false,
                            subtitleResults = results,
                            subtitleMessage = if (results.isEmpty()) {
                                "Nenhuma legenda encontrada. Confira se o plugin Open Subtitles está configurado no servidor."
                            } else {
                                null
                            },
                        )
                    }
                }
                .onFailure { t ->
                    _uiState.update {
                        it.copy(subtitleSearching = false, subtitleMessage = t.message ?: "Falha ao buscar legendas.")
                    }
                }
        }
    }

    fun closeSubtitleSearch() {
        _uiState.update {
            it.copy(subtitleSearchOpen = false, subtitleResults = emptyList(), subtitleMessage = null, subtitleDownloadingId = null)
        }
    }

    /** Baixa a legenda escolhida (o servidor salva na pasta do filme) e recarrega o item. */
    fun downloadSubtitle(remote: RemoteSubtitle) {
        if (_uiState.value.subtitleDownloadingId != null) return
        _uiState.update { it.copy(subtitleDownloadingId = remote.id, subtitleMessage = null) }
        viewModelScope.launch {
            libraryRepository.downloadSubtitle(subtitleTargetId, remote.id)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            subtitleDownloadingId = null,
                            subtitleDownloadedIds = it.subtitleDownloadedIds + remote.id,
                            subtitleMessage = "Legenda baixada! Já disponível ao reproduzir.",
                        )
                    }
                }
                .onFailure { t ->
                    _uiState.update {
                        it.copy(subtitleDownloadingId = null, subtitleMessage = t.message ?: "Falha ao baixar legenda.")
                    }
                }
        }
    }
}
