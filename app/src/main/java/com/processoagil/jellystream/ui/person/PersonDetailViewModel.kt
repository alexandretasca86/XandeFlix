package com.processoagil.jellystream.ui.person

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.processoagil.jellystream.data.repository.LibraryRepository
import com.processoagil.jellystream.domain.model.MediaItem
import com.processoagil.jellystream.domain.model.PersonDetail
import com.processoagil.jellystream.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PersonDetailUiState(
    val isLoading: Boolean = true,
    val person: PersonDetail? = null,
    val filmography: List<MediaItem> = emptyList(),
    val error: String? = null,
)

@HiltViewModel
class PersonDetailViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val personId: String = checkNotNull(savedStateHandle[Routes.ARG_PERSON_ID])

    private val _uiState = MutableStateFlow(PersonDetailUiState())
    val uiState: StateFlow<PersonDetailUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            // A filmografia é complementar: se falhar, ainda mostramos a bio.
            val filmography = libraryRepository.getFilmography(personId).getOrDefault(emptyList())
            libraryRepository.getPersonDetail(personId)
                .onSuccess { person ->
                    _uiState.update { it.copy(isLoading = false, person = person, filmography = filmography) }
                }
                .onFailure { t ->
                    _uiState.update { it.copy(isLoading = false, error = t.message ?: "Falha ao carregar.") }
                }
        }
    }
}
