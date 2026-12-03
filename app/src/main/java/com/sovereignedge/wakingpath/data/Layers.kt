package com.sovereignedge.wakingpath.data

/** The depths of the game's internet, in the order the player goes down through them. */
object Layers {
    val ALL = listOf("Tutorial", "Chapter I", "Chapter II", "Chapter III", "Endings")

    /** Short blurbs for headers. */
    fun blurb(layer: String) = when (layer) {
        "Tutorial" -> "The laptop and its tools"
        "Chapter I" -> "The Sleepy Wiki, down to a room key"
        "Chapter II" -> "Lucky links and the way into the shadow web"
        "Chapter III" -> "Waiting on the seeker, then the last site"
        "Endings" -> "Three known ways out"
        else -> ""
    }
}
