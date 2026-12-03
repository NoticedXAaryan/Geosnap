package com.geosnap.app.core.logic

import com.geosnap.app.core.design.GeoIcon
import com.geosnap.app.core.design.Icons
import com.geosnap.app.core.model.Weather
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.util.Locale

/** Port of v0 lib/weather.ts (Open-Meteo, free, no key). */
object WeatherLogic {
    fun url(latitude: Double, longitude: Double) =
        "https://api.open-meteo.com/v1/forecast?latitude=${String.format(Locale.US, "%.4f", latitude)}&longitude=${String.format(Locale.US, "%.4f", longitude)}" +
            "&current=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code&wind_speed_unit=kmh"

    fun parseOpenMeteo(json: JsonElement?): Weather? {
        val cur = (json as? JsonObject)?.get("current") as? JsonObject ?: return null
        fun num(k: String): Double? = ((cur[k] as? JsonPrimitive)?.takeIf { !it.isString })?.doubleOrNull?.takeIf { it.isFinite() }
        val t = num("temperature_2m") ?: return null
        val h = num("relative_humidity_2m") ?: return null
        val w = num("wind_speed_10m") ?: return null
        val c = num("weather_code") ?: return null
        return Weather(jsRound(t).toInt(), jsRound(h).toInt(), jsRound(w).toInt(), c.toInt())
    }

    data class Described(val label: String, val icon: GeoIcon, val iconKey: String)

    /** WMO weather interpretation codes → short label and icon. */
    fun describe(code: Int): Described = when {
        code == 0 -> Described("Clear", Icons.sunny, "sunny")
        code <= 2 -> Described("Partly cloudy", Icons.partlySunny, "partlySunny")
        code == 3 -> Described("Overcast", Icons.cloud, "cloud")
        code == 45 || code == 48 -> Described("Fog", Icons.cloud, "cloud")
        code in 51..67 || code in 80..82 -> Described("Rain", Icons.rain, "rain")
        code in 71..77 || code == 85 || code == 86 -> Described("Snow", Icons.snow, "snow")
        code in 95..99 -> Described("Thunderstorm", Icons.storm, "storm")
        else -> Described("Weather", Icons.cloud, "cloud")
    }
}
