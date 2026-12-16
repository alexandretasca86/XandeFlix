package com.processoagil.jellystream

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Application class raiz do Hilt. A anotação [HiltAndroidApp] dispara a geração
 * do container de dependências do app.
 */
@HiltAndroidApp
class JellyStreamApp : Application()
