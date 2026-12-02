package com.leandro.casahub

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class WeatherInfo(
    val temperatureC: Double,
    val humidity: Int,
    val maxTempC: Double,
    val minTempC: Double,
    val rainChance: Int,
    val description: String
)

object WeatherRepository {
    suspend fun fetchWeather(lat: Double, lon: Double): WeatherInfo? = withContext(Dispatchers.IO) {
        try {
            val urlStr =
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,relative_humidity_2m,weather_code" +
                    "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                    "&timezone=America%2FSao_Paulo"
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
            }
            if (conn.responseCode != 200) return@withContext null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val current = json.getJSONObject("current")
            val daily = json.getJSONObject("daily")
            val code = current.optInt("weather_code", 0)
            WeatherInfo(
                temperatureC = current.optDouble("temperature_2m", 0.0),
                humidity = current.optInt("relative_humidity_2m", 0),
                maxTempC = daily.getJSONArray("temperature_2m_max").optDouble(0, 0.0),
                minTempC = daily.getJSONArray("temperature_2m_min").optDouble(0, 0.0),
                rainChance = daily.getJSONArray("precipitation_probability_max").optInt(0, 0),
                description = weatherCodeToPt(code)
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun weatherCodeToPt(code: Int): String = when (code) {
        0 -> "Céu limpo"
        1, 2 -> "Parcialmente nublado"
        3 -> "Nublado"
        45, 48 -> "Neblina"
        51, 53, 55 -> "Garoa"
        61, 63, 65 -> "Chuva"
        80, 81, 82 -> "Pancadas de chuva"
        95, 96, 99 -> "Tempestade"
        else -> "Tempo estável"
    }
}
