package com.processoagil.jellystream

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.cast.framework.CastContext
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.processoagil.jellystream.ui.AppViewModel
import com.processoagil.jellystream.ui.navigation.JellyStreamNavHost
import com.processoagil.jellystream.ui.theme.JellyStreamTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JellyStreamTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val appViewModel: AppViewModel = hiltViewModel()
                    val state by appViewModel.state.collectAsStateWithLifecycle()

                    if (state.isLoading) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        JellyStreamNavHost(startAuthenticated = state.isAuthenticated)
                    }
                }
            }
        }
    }

    /**
     * Enquanto houver uma sessão de Cast ativa, os botões de volume do celular controlam
     * o volume da Chromecast (o SDK do Cast trata isso). Sem Cast ativo, o volume é o normal.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val handledByCast = runCatching {
            CastContext.getSharedInstance(this).onDispatchVolumeKeyEventBeforeJellyBean(event)
        }.getOrDefault(false)
        return handledByCast || super.dispatchKeyEvent(event)
    }
}
