package com.processoagil.jellystream.ui.player

import android.content.Context
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.DefaultMediaItemConverter
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Dono ÚNICO (app-wide) do [CastPlayer]. A sessão de Cast é global do aplicativo: manter
 * o player aqui (e não na PlayerViewModel, que morre ao sair da tela) faz a transmissão na
 * TV continuar mesmo quando o usuário volta e navega pelo app. Cada tela apenas registra e
 * remove seus próprios listeners; ninguém libera este player.
 *
 * Criado sob demanda na thread que instancia a primeira PlayerViewModel (main thread), como
 * exige o Cast SDK. Fica nulo se o dispositivo não tiver suporte a Cast / Play Services.
 */
@UnstableApi
@Singleton
class CastPlayerHolder @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val castContext: CastContext? =
        runCatching { CastContext.getSharedInstance(context) }.getOrNull()

    val castPlayer: CastPlayer? = castContext?.let { CastPlayer(it, DefaultMediaItemConverter()) }

    // Item tocando na TV agora (reativo): alimenta o atalho "voltar ao controle do Cast".
    private val _castingItemId = MutableStateFlow<String?>(null)
    val castingItemId: StateFlow<String?> = _castingItemId.asStateFlow()

    init {
        castPlayer?.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refresh()
            override fun onTimelineChanged(timeline: Timeline, reason: Int) = refresh()
            override fun onIsPlayingChanged(isPlaying: Boolean) = refresh()
        })
        // Conectar/desconectar/retomar a sessão (inclusive ao reabrir o app).
        castContext?.sessionManager?.addSessionManagerListener(
            object : SessionManagerListener<CastSession> {
                override fun onSessionStarted(s: CastSession, sessionId: String) = refresh()
                override fun onSessionResumed(s: CastSession, wasSuspended: Boolean) = refresh()
                override fun onSessionEnded(s: CastSession, error: Int) = refresh()
                override fun onSessionSuspended(s: CastSession, reason: Int) = refresh()
                override fun onSessionStarting(s: CastSession) = Unit
                override fun onSessionStartFailed(s: CastSession, error: Int) = Unit
                override fun onSessionEnding(s: CastSession) = Unit
                override fun onSessionResuming(s: CastSession, sessionId: String) = Unit
                override fun onSessionResumeFailed(s: CastSession, error: Int) = Unit
            },
            CastSession::class.java,
        )
        refresh()
    }

    /** Há uma sessão de Cast ativa agora? */
    fun isCasting(): Boolean = castPlayer?.isCastSessionAvailable == true

    /** Recalcula o item em cast (chamável ao retomar a tela, além dos listeners). */
    fun refresh() {
        _castingItemId.value = computeCurrentCastItemId()
    }

    fun currentCastItemId(): String? = computeCurrentCastItemId()

    private fun computeCurrentCastItemId(): String? {
        val player = castPlayer ?: return null
        if (!player.isCastSessionAvailable) return null
        val item = player.currentMediaItem ?: return null
        item.mediaId.takeIf { it.isNotBlank() && it != MediaItem.DEFAULT_MEDIA_ID }?.let { return it }
        // Fallback: extrai o itemId da URL do stream (.../Videos/{itemId}/...).
        val uri = item.localConfiguration?.uri?.toString() ?: return null
        return Regex("/Videos/([^/]+)/").find(uri)?.groupValues?.getOrNull(1)
    }
}
