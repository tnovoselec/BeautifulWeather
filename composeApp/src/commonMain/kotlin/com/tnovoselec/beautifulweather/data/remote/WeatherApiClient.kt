package com.tnovoselec.beautifulweather.data.remote

import com.tnovoselec.beautifulweather.data.remote.dto.ForecastResponseDto
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException

/**
 * Typed exception for OpenWeatherMap API failures. Messages are sanitized so secret API keys
 * and raw query URLs are never exposed to callers or UI layers.
 */
class WeatherApiException(
    override val message: String,
    val statusCode: Int? = null,
    override val cause: Throwable? = null,
) : Exception(message, cause)

/**
 * Ktor client for OpenWeatherMap 5-day / 3-hour forecast endpoint.
 * Satisfies REQ-101, REQ-102, and REQ-103.
 */
class WeatherApiClient(
    private val httpClient: HttpClient,
    private val apiKey: String,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    suspend fun getForecast(latitude: Double, longitude: Double): ForecastResponseDto {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            throw WeatherApiException("OpenWeatherMap API key is missing.")
        }

        val response = try {
            httpClient.get(baseUrl) {
                parameter("lat", latitude)
                parameter("lon", longitude)
                parameter("units", "metric")
                parameter("APPID", trimmedKey)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: WeatherApiException) {
            throw e
        } catch (e: Throwable) {
            throw WeatherApiException(
                message = "Unable to reach weather service.",
                cause = e,
            )
        }

        if (!response.status.isSuccess()) {
            val code = response.status.value
            val errorMessage = when (code) {
                401 -> "Invalid OpenWeatherMap API key (HTTP 401)."
                429 -> "Weather service rate limit exceeded (HTTP 429)."
                in 400..499 -> "Weather request failed (HTTP $code)."
                else -> "Weather service is temporarily unavailable (HTTP $code)."
            }
            throw WeatherApiException(
                message = errorMessage,
                statusCode = code,
            )
        }

        return try {
            response.body<ForecastResponseDto>()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw WeatherApiException(
                message = "Unable to parse weather forecast response.",
                cause = e,
            )
        }
    }

    companion object {
        const val DEFAULT_BASE_URL: String = "https://api.openweathermap.org/data/2.5/forecast"
    }
}
