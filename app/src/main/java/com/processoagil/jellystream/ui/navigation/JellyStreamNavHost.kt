package com.processoagil.jellystream.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.processoagil.jellystream.ui.NavEventsViewModel
import com.processoagil.jellystream.ui.auth.LoginScreen
import com.processoagil.jellystream.ui.detail.ItemDetailScreen
import com.processoagil.jellystream.ui.libraries.LibrariesScreen
import com.processoagil.jellystream.ui.library.LibraryDetailScreen
import com.processoagil.jellystream.ui.person.PersonDetailScreen
import com.processoagil.jellystream.ui.player.PlayerScreen

@Composable
fun JellyStreamNavHost(startAuthenticated: Boolean) {
    val navController = rememberNavController()
    val start = if (startAuthenticated) Routes.LIBRARIES else Routes.LOGIN

    // Sessão expirada/revogada (401): limpa e volta ao login.
    val navEvents: NavEventsViewModel = hiltViewModel()
    val sessionInvalid by navEvents.sessionInvalid.collectAsStateWithLifecycle()
    LaunchedEffect(sessionInvalid) {
        if (sessionInvalid) {
            navController.navigate(Routes.LOGIN) {
                popUpTo(navController.graph.id) { inclusive = true }
                launchSingleTop = true
            }
            navEvents.onHandledLogout()
        }
    }

    NavHost(navController = navController, startDestination = start) {
        composable(Routes.LOGIN) {
            LoginScreen(
                onLoggedIn = {
                    // Limpa todo o grafo: serve tanto para o login inicial quanto para
                    // "adicionar perfil" (volta a uma Bibliotecas nova, já no novo usuário ativo).
                    navController.navigate(Routes.LIBRARIES) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(Routes.LIBRARIES) {
            LibrariesScreen(
                onOpenLibrary = { lib ->
                    navController.navigate(Routes.libraryDetail(lib.id, lib.name))
                },
                onOpenItem = { item -> navController.navigate(Routes.itemDetail(item.id)) },
                onPlayItem = { item -> navController.navigate(Routes.player(item.id)) },
                onLoggedOut = {
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(Routes.LIBRARIES) { inclusive = true }
                    }
                },
                onAddProfile = { navController.navigate(Routes.LOGIN) },
                onOpenCastControls = { itemId -> navController.navigate(Routes.player(itemId)) },
            )
        }

        composable(
            route = Routes.LIBRARY_DETAIL,
            arguments = listOf(
                navArgument(Routes.ARG_LIBRARY_ID) { type = NavType.StringType },
                navArgument(Routes.ARG_LIBRARY_NAME) {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) {
            LibraryDetailScreen(
                onBack = { navController.popBackStack() },
                onOpenItem = { item -> navController.navigate(Routes.itemDetail(item.id)) },
            )
        }

        composable(
            route = Routes.ITEM_DETAIL,
            arguments = listOf(navArgument(Routes.ARG_ITEM_ID) { type = NavType.StringType }),
        ) {
            ItemDetailScreen(
                onBack = { navController.popBackStack() },
                onPlay = { itemId -> navController.navigate(Routes.player(itemId)) },
                onOpenPerson = { personId -> navController.navigate(Routes.person(personId)) },
            )
        }

        composable(
            route = Routes.PERSON,
            arguments = listOf(navArgument(Routes.ARG_PERSON_ID) { type = NavType.StringType }),
        ) {
            PersonDetailScreen(
                onBack = { navController.popBackStack() },
                onOpenItem = { item -> navController.navigate(Routes.itemDetail(item.id)) },
            )
        }

        composable(
            route = Routes.PLAYER,
            arguments = listOf(navArgument(Routes.ARG_ITEM_ID) { type = NavType.StringType }),
        ) {
            PlayerScreen(onBack = { navController.popBackStack() })
        }
    }
}
