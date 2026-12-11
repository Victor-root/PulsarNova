package com.supernova.launcher.ui.theme

import java.time.ZoneId

// Where each time zone's main city is (latitude, longitude), from the tz
// database's zone.tab (public domain), kept as a tab-separated resource.
object ZoneCoordinates {

    private val places: Map<String, Pair<Double, Double>> by lazy {
        val stream = ZoneCoordinates::class.java.getResourceAsStream("/zone_coordinates.tsv")
            ?: return@lazy emptyMap()
        stream.bufferedReader().useLines { lines ->
            lines.map { it.split('\t') }
                .filter { it.size == FIELDS }
                .associate { (zone, lat, lon) -> zone to (lat.toDouble() to lon.toDouble()) }
        }
    }

    private const val FIELDS = 3

    fun of(zone: ZoneId): Pair<Double, Double>? = places[zone.id]
}
