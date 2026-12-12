package sk.routinemaker.ui.navigation

/** Požiadavka na otvorenie obrazovky po kliknutí na notifikáciu (DESIGN.md, kapitola 9). */
sealed interface NavRequest {
    /** Obrazovka Dnes (denné zhrnutie). */
    data object Today : NavRequest

    /** Detail miesta (pripomienka). */
    data class Place(val placeId: Long) : NavRequest
}
