package com.processoagil.jellystream.data.repository

import com.processoagil.jellystream.data.remote.JellyfinApi
import com.processoagil.jellystream.data.remote.dto.BaseItemDto
import com.processoagil.jellystream.data.session.SessionManager
import com.processoagil.jellystream.data.session.SessionStore
import com.processoagil.jellystream.domain.model.Episode
import com.processoagil.jellystream.domain.model.ItemDetail
import com.processoagil.jellystream.domain.model.MediaItem
import com.processoagil.jellystream.domain.model.PersonDetail
import com.processoagil.jellystream.domain.model.Season
import com.processoagil.jellystream.domain.model.RemoteSubtitle
import com.processoagil.jellystream.domain.model.toEpisode
import com.processoagil.jellystream.domain.model.toItemDetail
import com.processoagil.jellystream.domain.model.toRemoteSubtitle
import com.processoagil.jellystream.domain.model.toMediaItem
import com.processoagil.jellystream.domain.model.toPersonDetail
import com.processoagil.jellystream.domain.model.toSeason
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepository @Inject constructor(
    private val api: JellyfinApi,
    private val sessionManager: SessionManager,
    private val sessionStore: SessionStore,
) {
    /** Bibliotecas (views) do usuário: Filmes, Séries, Música, etc. */
    suspend fun getUserViews(): Result<List<MediaItem>> = runCatching {
        val userId = requireUserId()
        api.getUserViews(userId).items.map { it.toMediaItem(sessionManager.serverUrl) }
    }

    /** "Continuar assistindo": itens com progresso para retomar. */
    suspend fun getContinueWatching(): Result<List<MediaItem>> = runCatching {
        api.getResume(requireUserId()).items.map { it.toMediaItem(sessionManager.serverUrl) }
    }

    /** "Próximos episódios" (Next Up). */
    suspend fun getNextUp(): Result<List<MediaItem>> = runCatching {
        api.getNextUp(requireUserId()).items.map { it.toMediaItem(sessionManager.serverUrl) }
    }

    /** "Recém-adicionados". */
    suspend fun getLatest(): Result<List<MediaItem>> = runCatching {
        api.getLatest(requireUserId()).map { it.toMediaItem(sessionManager.serverUrl) }
    }

    /** Itens filhos diretos de uma biblioteca/pasta (ex.: filmes de "Filmes"). */
    suspend fun getItems(parentId: String): Result<List<MediaItem>> = runCatching {
        val userId = requireUserId()
        api.getItems(userId = userId, parentId = parentId)
            .items.map { it.toMediaItem(sessionManager.serverUrl) }
    }

    /** Detalhe completo de um item (sinopse, duração, imagem). */
    suspend fun getItemDetail(itemId: String): Result<ItemDetail> = runCatching {
        val userId = requireUserId()
        api.getItem(userId, itemId).toItemDetail(sessionManager.serverUrl)
    }

    /** Temporadas de uma série (ordenadas por número). */
    suspend fun getSeasons(seriesId: String): Result<List<Season>> = runCatching {
        val userId = requireUserId()
        api.getSeasons(seriesId, userId).items
            .map { it.toSeason() }
            .sortedBy { it.number ?: Int.MAX_VALUE }
    }

    /**
     * Episódios de uma temporada, na MESMA ordem em que os arquivos estão na pasta
     * (ordem natural do nome do arquivo). Isso evita a ordem errada quando o Jellyfin
     * interpreta mal o número do episódio a partir do nome (ex.: coletâneas de anime).
     * Sem caminho disponível, cai no número do episódio como desempate.
     */
    suspend fun getEpisodes(seriesId: String, seasonId: String?): Result<List<Episode>> = runCatching {
        val userId = requireUserId()
        api.getEpisodes(seriesId, userId, seasonId).items
            .sortedWith(
                compareBy<BaseItemDto, String>(NATURAL_ORDER) { it.fileName() }
                    .thenBy { it.indexNumber ?: Int.MAX_VALUE },
            )
            .map { it.toEpisode(sessionManager.serverUrl) }
    }

    /** Detalhe de uma pessoa (ator/diretor): nome, biografia e foto. */
    suspend fun getPersonDetail(personId: String): Result<PersonDetail> = runCatching {
        val userId = requireUserId()
        api.getItem(userId, personId).toPersonDetail(sessionManager.serverUrl)
    }

    /** Filmografia: títulos no servidor em que a pessoa aparece. */
    suspend fun getFilmography(personId: String): Result<List<MediaItem>> = runCatching {
        val userId = requireUserId()
        api.getItems(
            userId = userId,
            personIds = personId,
            recursive = true,
            includeItemTypes = "Movie,Series",
        ).items.map { it.toMediaItem(sessionManager.serverUrl) }
    }

    /** Busca legendas (pt-BR priorizado) em provedores remotos configurados no servidor. */
    suspend fun searchSubtitles(itemId: String): Result<List<RemoteSubtitle>> = runCatching {
        api.searchRemoteSubtitles(itemId, SUBTITLE_LANGUAGE)
            .map { it.toRemoteSubtitle() }
            .sortedWith(
                compareByDescending<RemoteSubtitle> { it.isBrazilian }
                    .thenByDescending { it.downloadCount ?: 0 },
            )
    }

    /** IDs de legendas remotas já baixadas (persistido), para marcar com ✓ na busca. */
    suspend fun downloadedSubtitleIds(): Set<String> = sessionStore.downloadedSubtitleIds()

    /** Pede ao servidor para baixar a legenda escolhida e anexá-la ao filme. */
    suspend fun downloadSubtitle(itemId: String, subtitleId: String): Result<Unit> = runCatching {
        api.downloadRemoteSubtitle(itemId, subtitleId)
        sessionStore.addDownloadedSubtitleId(subtitleId)
    }

    private fun requireUserId(): String =
        sessionManager.userId ?: error("Sessão expirada. Faça login novamente.")

    private companion object {
        // "pob" = português BRASILEIRO no Jellyfin/OpenSubtitles ("por" traz Portugal!).
        const val SUBTITLE_LANGUAGE = "pob"
    }
}

/** Nome do arquivo (sem diretório) para ordenar; cai no nome do item se não houver caminho. */
internal fun BaseItemDto.fileName(): String =
    (path ?: name).orEmpty().substringAfterLast('/').substringAfterLast('\\')

/**
 * Ordenação "natural": blocos de dígitos comparados por VALOR (054 < 71) e texto sem
 * diferenciar maiúsculas. Assim "Ep 2" vem antes de "Ep 10", com ou sem zero à esquerda.
 */
internal val NATURAL_ORDER = Comparator<String> { a, b ->
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        val ca = a[i]
        val cb = b[j]
        if (ca.isDigit() && cb.isDigit()) {
            val startA = i
            val startB = j
            while (i < a.length && a[i].isDigit()) i++
            while (j < b.length && b[j].isDigit()) j++
            val numA = a.substring(startA, i).trimStart('0').ifEmpty { "0" }
            val numB = b.substring(startB, j).trimStart('0').ifEmpty { "0" }
            val cmp = if (numA.length != numB.length) numA.length - numB.length else numA.compareTo(numB)
            if (cmp != 0) return@Comparator cmp
        } else {
            val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
            if (cmp != 0) return@Comparator cmp
            i++
            j++
        }
    }
    a.length - b.length
}
