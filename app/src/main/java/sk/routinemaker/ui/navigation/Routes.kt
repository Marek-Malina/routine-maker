package sk.routinemaker.ui.navigation

object Routes {
    const val ONBOARDING = "onboarding"
    const val OVERVIEW = "overview"
    const val MAP = "map"
    const val PLACES = "places"
    const val HISTORY = "history"

    const val PLACE_EDIT = "place/edit?placeId={placeId}&lat={lat}&lng={lng}"

    /** Úprava existujúceho miesta. */
    fun placeEdit(placeId: Long) = "place/edit?placeId=$placeId"

    /** Nové miesto na súradniciach. */
    fun placeNew(lat: Double, lng: Double) = "place/edit?lat=$lat&lng=$lng"
}
