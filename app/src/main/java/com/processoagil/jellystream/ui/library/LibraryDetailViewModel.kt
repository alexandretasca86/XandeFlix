package com.processoagil.jellystream.ui.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.processoagil.jellystream.data.repository.LibraryRepository
import com.processoagil.jellystream.domain.model.MediaItem
import com.processoagil.jellystream.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.Normalizer
import javax.inject.Inject

data class LibraryDetailUiState(
    val isLoading: Boolean = true,
    val title: String = "",
    val query: String = "",
    val items: List<MediaItem> = emptyList(), // já filtrados pela busca
    val error: String? = null,
)

@HiltViewModel
class LibraryDetailViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val libraryId: String = checkNotNull(savedStateHandle[Routes.ARG_LIBRARY_ID])
    private val libraryName: String = savedStateHandle.get<String>(Routes.ARG_LIBRARY_NAME).orEmpty()

    // Lista completa carregada do servidor; a UI mostra a versão filtrada.
    private var allItems: List<MediaItem> = emptyList()

    private val _uiState = MutableStateFlow(LibraryDetailUiState(title = libraryName))
    val uiState: StateFlow<LibraryDetailUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            libraryRepository.getItems(libraryId)
                .onSuccess { items ->
                    allItems = items
                    _uiState.update {
                        it.copy(isLoading = false, items = applyFilter(items, it.query))
                    }
                }
                .onFailure { t ->
                    _uiState.update { it.copy(isLoading = false, error = t.message ?: "Falha ao carregar itens.") }
                }
        }
    }

    /** Atualiza o texto da busca e refiltra a lista (nome PT ou título original/EN). */
    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query, items = applyFilter(allItems, query)) }
    }

    private fun applyFilter(items: List<MediaItem>, query: String): List<MediaItem> {
        val q = normalize(query)
        if (q.isBlank()) return items
        return items.filter { item ->
            normalize(item.name).contains(q) ||
                (item.originalName?.let { normalize(it).contains(q) } == true)
        }
    }

    /** Minúsculas + sem acentos, para a busca casar "lua" com "Lúa", "cafe" com "Café" etc. */
    private fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .trim()
}
