package com.processoagil.jellystream.data.remote

import com.processoagil.jellystream.data.remote.dto.AuthenticateByNameRequest
import com.processoagil.jellystream.data.remote.dto.AuthenticationResult
import com.processoagil.jellystream.data.remote.dto.BaseItemDto
import com.processoagil.jellystream.data.remote.dto.BaseItemDtoQueryResult
import com.processoagil.jellystream.data.remote.dto.MediaSegmentDtoQueryResult
import com.processoagil.jellystream.data.remote.dto.PlaybackInfoResponse
import com.processoagil.jellystream.data.remote.dto.PlaybackProgressInfo
import com.processoagil.jellystream.data.remote.dto.PlaybackStartInfo
import com.processoagil.jellystream.data.remote.dto.PlaybackStopInfo
import com.processoagil.jellystream.data.remote.dto.PublicSystemInfoDto
import com.processoagil.jellystream.data.remote.dto.RemoteSubtitleInfoDto
import kotlinx.serialization.json.JsonObject
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

/**
 * Endpoints REST do Jellyfin. Conjunto mínimo para a Etapa 2:
 * autenticação, bibliotecas do usuário e listagem de itens.
 * Demais endpoints (detalhe, PlaybackInfo, streams) entram nas próximas etapas.
 */
interface JellyfinApi {

    /** Informações públicas do servidor (sem autenticação). Usado para validar o endereço. */
    @GET("System/Info/Public")
    suspend fun getPublicSystemInfo(): PublicSystemInfoDto

    /** Autentica por usuário/senha. O header Authorization (sem token) é injetado pelo interceptor. */
    @POST("Users/AuthenticateByName")
    suspend fun authenticateByName(
        @Body body: AuthenticateByNameRequest,
    ): AuthenticationResult

    /** Encerra a sessão atual no servidor (revoga o token). */
    @POST("Sessions/Logout")
    suspend fun logout()

    /** Bibliotecas (views) do usuário: Filmes, Séries, etc. */
    @GET("Users/{userId}/Views")
    suspend fun getUserViews(
        @Path("userId") userId: String,
    ): BaseItemDtoQueryResult

    /** Lista itens (filmes de uma biblioteca, temporadas de uma série, episódios, …). */
    @GET("Users/{userId}/Items")
    suspend fun getItems(
        @Path("userId") userId: String,
        @Query("ParentId") parentId: String? = null,
        @Query("PersonIds") personIds: String? = null,
        @Query("IncludeItemTypes") includeItemTypes: String? = null,
        @Query("Recursive") recursive: Boolean? = null,
        @Query("SortBy") sortBy: String? = "SortName",
        @Query("SortOrder") sortOrder: String? = "Ascending",
        @Query("StartIndex") startIndex: Int? = null,
        @Query("Limit") limit: Int? = null,
        @Query("Fields") fields: String? = "Overview,PrimaryImageAspectRatio,OriginalTitle",
    ): BaseItemDtoQueryResult

    /** Detalhe de um item específico, incluindo trilhas de mídia e progresso. */
    @GET("Users/{userId}/Items/{itemId}")
    suspend fun getItem(
        @Path("userId") userId: String,
        @Path("itemId") itemId: String,
        @Query("Fields") fields: String? = "Overview,MediaStreams,Genres,Studios,People,Tags,Taglines",
    ): BaseItemDto

    /** "Continuar assistindo": itens com progresso para retomar. */
    @GET("Users/{userId}/Items/Resume")
    suspend fun getResume(
        @Path("userId") userId: String,
        @Query("MediaTypes") mediaTypes: String? = "Video",
        @Query("Limit") limit: Int? = 20,
        @Query("Fields") fields: String? = "PrimaryImageAspectRatio",
    ): BaseItemDtoQueryResult

    /** "Próximos episódios" (Next Up) das séries em andamento. */
    @GET("Shows/NextUp")
    suspend fun getNextUp(
        @Query("userId") userId: String,
        @Query("Limit") limit: Int? = 20,
        @Query("Fields") fields: String? = "PrimaryImageAspectRatio",
    ): BaseItemDtoQueryResult

    /** "Recém-adicionados". Este endpoint retorna um ARRAY cru (sem envelope). */
    @GET("Users/{userId}/Items/Latest")
    suspend fun getLatest(
        @Path("userId") userId: String,
        @Query("Limit") limit: Int? = 20,
        @Query("IncludeItemTypes") includeItemTypes: String? = "Movie,Series",
        @Query("Fields") fields: String? = "PrimaryImageAspectRatio",
    ): List<BaseItemDto>

    /** Temporadas de uma série. */
    @GET("Shows/{seriesId}/Seasons")
    suspend fun getSeasons(
        @Path("seriesId") seriesId: String,
        @Query("userId") userId: String,
    ): BaseItemDtoQueryResult

    /** Episódios de uma série (opcionalmente filtrando por temporada). */
    @GET("Shows/{seriesId}/Episodes")
    suspend fun getEpisodes(
        @Path("seriesId") seriesId: String,
        @Query("userId") userId: String,
        @Query("seasonId") seasonId: String? = null,
        @Query("Fields") fields: String? = "Overview,Path",
    ): BaseItemDtoQueryResult

    /**
     * Segmentos de mídia (abertura/créditos/recap) de um item — detectados por plugins como
     * o Intro Skipper. Usado para os botões "Pular abertura" e "Próximo episódio".
     */
    @GET("MediaSegments/{itemId}")
    suspend fun getMediaSegments(
        @Path("itemId") itemId: String,
    ): MediaSegmentDtoQueryResult

    /** Decide direct play vs transcode com base no DeviceProfile enviado no corpo. */
    @POST("Items/{itemId}/PlaybackInfo")
    suspend fun getPlaybackInfo(
        @Path("itemId") itemId: String,
        @Query("UserId") userId: String,
        @Body body: JsonObject,
        @Query("AudioStreamIndex") audioStreamIndex: Int? = null,
    ): PlaybackInfoResponse

    // --- Reporte de reprodução (atualiza "assistido" e posição para retomar) ---

    @POST("Sessions/Playing")
    suspend fun reportPlaybackStart(@Body body: PlaybackStartInfo)

    @POST("Sessions/Playing/Progress")
    suspend fun reportPlaybackProgress(@Body body: PlaybackProgressInfo)

    @POST("Sessions/Playing/Stopped")
    suspend fun reportPlaybackStopped(@Body body: PlaybackStopInfo)

    /** Baixa o conteúdo de uma legenda (WebVTT) por caminho relativo, para renderização própria. */
    @GET
    suspend fun getSubtitle(@Url path: String): ResponseBody

    /** Busca legendas em provedores remotos (ex.: OpenSubtitles) para o idioma (ISO 639-2, ex.: "por"). */
    @GET("Items/{itemId}/RemoteSearch/Subtitles/{language}")
    suspend fun searchRemoteSubtitles(
        @Path("itemId") itemId: String,
        @Path("language") language: String,
    ): List<RemoteSubtitleInfoDto>

    /** Manda o servidor baixar a legenda escolhida e anexá-la ao item (na pasta do filme). */
    @POST("Items/{itemId}/RemoteSearch/Subtitles/{subtitleId}")
    suspend fun downloadRemoteSubtitle(
        @Path("itemId") itemId: String,
        @Path("subtitleId") subtitleId: String,
    )
}
