package com.processoagil.jellystream.ui.navigation

/** Rotas de navegação do app. */
object Routes {
    const val LOGIN = "login"
    const val LIBRARIES = "libraries"

    // Detalhe de biblioteca: library/{libraryId}?name={name}
    const val ARG_LIBRARY_ID = "libraryId"
    const val ARG_LIBRARY_NAME = "name"
    const val LIBRARY_DETAIL = "library/{$ARG_LIBRARY_ID}?$ARG_LIBRARY_NAME={$ARG_LIBRARY_NAME}"

    fun libraryDetail(libraryId: String, name: String): String =
        "library/$libraryId?$ARG_LIBRARY_NAME=${android.net.Uri.encode(name)}"

    // Detalhe de item e player
    const val ARG_ITEM_ID = "itemId"
    const val ITEM_DETAIL = "item/{$ARG_ITEM_ID}"
    const val PLAYER = "player/{$ARG_ITEM_ID}"

    fun itemDetail(itemId: String): String = "item/$itemId"
    fun player(itemId: String): String = "player/$itemId"

    // Detalhe de pessoa (ator/diretor): person/{personId}
    const val ARG_PERSON_ID = "personId"
    const val PERSON = "person/{$ARG_PERSON_ID}"

    fun person(personId: String): String = "person/$personId"
}
