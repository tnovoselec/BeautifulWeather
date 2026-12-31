package com.tnovoselec.beautifulweather.data.remote

import com.tnovoselec.beautifulweather.data.remote.dto.GeocodingResultDto
import com.tnovoselec.beautifulweather.domain.model.CitySearchResult
import com.tnovoselec.beautifulweather.domain.model.Coordinates
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException

/**
 * Ktor client for OpenWeatherMap Direct Geocoding API (`/geo/1.0/direct`).
 * Reuses the existing OpenWeatherMap API key and sanitizes all failure messages (REQ-701).
 */
class GeocodingApiClient(
    private val httpClient: HttpClient,
    private val apiKey: String,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    suspend fun searchCities(query: String, limit: Int = DEFAULT_LIMIT): List<CitySearchResult> {
        val trimmedQuery = query.trim()
        if (trimmedQuery.length < MIN_QUERY_LENGTH) {
            return emptyList()
        }

        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            throw WeatherApiException("OpenWeatherMap API key is missing.")
        }

        val clampedLimit = limit.coerceIn(1, MAX_LIMIT)
        val response = try {
            httpClient.get(baseUrl) {
                parameter("q", trimmedQuery)
                parameter("limit", clampedLimit)
                parameter("appid", trimmedKey)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: WeatherApiException) {
            throw e
        } catch (e: Throwable) {
            throw WeatherApiException(
                message = "Unable to reach city search service.",
                cause = e,
            )
        }

        if (!response.status.isSuccess()) {
            val code = response.status.value
            val errorMessage = when (code) {
                401 -> "Invalid OpenWeatherMap API key (HTTP 401)."
                429 -> "City search rate limit exceeded (HTTP 429)."
                in 400..499 -> "City search request failed (HTTP $code)."
                else -> "City search service is temporarily unavailable (HTTP $code)."
            }
            throw WeatherApiException(
                message = errorMessage,
                statusCode = code,
            )
        }

        val rawItems = try {
            response.body<List<GeocodingResultDto>>()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw WeatherApiException(
                message = "Unable to parse city search response.",
                cause = e,
            )
        }

        val seenKeys = HashSet<String>()
        return rawItems.mapNotNull { dto ->
            val cleanName = dto.name.trim()
            val lat = dto.lat
            val lon = dto.lon
            if (
                cleanName.isEmpty() ||
                lat == null || !lat.isFinite() || lat !in -90.0..90.0 ||
                lon == null || !lon.isFinite() || lon !in -180.0..180.0
            ) {
                return@mapNotNull null
            }
            val cleanState = dto.state?.trim()?.takeIf { it.isNotEmpty() }
            val cleanCountry = dto.country.trim()
            val dedupKey = "${cleanName.lowercase()}|${cleanState?.lowercase().orEmpty()}|${cleanCountry.lowercase()}"
            if (!seenKeys.add(dedupKey)) {
                return@mapNotNull null
            }
            CitySearchResult(
                name = cleanName,
                state = cleanState,
                country = cleanCountry,
                coordinates = Coordinates(latitude = lat, longitude = lon),
            )
        }
    }

    companion object {
        const val DEFAULT_BASE_URL: String = "https://api.openweathermap.org/geo/1.0/direct"
        const val MIN_QUERY_LENGTH: Int = 2
        const val DEFAULT_LIMIT: Int = 5
        private const val MAX_LIMIT: Int = 10
    }
}
