package com.tnovoselec.beautifulweather.data

import com.tnovoselec.beautifulweather.data.remote.HttpClientFactory
import com.tnovoselec.beautifulweather.data.remote.WeatherApiClient
import com.tnovoselec.beautifulweather.data.remote.WeatherApiException
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Verifies REQ-101, REQ-102, and REQ-103 using Ktor MockEngine.
 */
@OptIn(ExperimentalTime::class)
class WeatherApiClientTest {

    /** Verifies REQ-101 & REQ-103: exact OpenWeatherMap URL, query params, and JSON deserialization. */
    @Test
    fun getForecastSendsExpectedRequestAndDeserializesResponse() = runTest {
        var capturedMethod: HttpMethod? = null
        var capturedHost: String? = null
        var capturedPath: String? = null
        var capturedScheme: String? = null
        var capturedLat: String? = null
        var capturedLon: String? = null
        var capturedUnits: String? = null
        var capturedAppId: String? = null

        val mockEngine = MockEngine { request ->
            capturedMethod = request.method
            capturedScheme = request.url.protocol.name
            capturedHost = request.url.host
            capturedPath = request.url.encodedPath
            capturedLat = request.url.parameters["lat"]
            capturedLon = request.url.parameters["lon"]
            capturedUnits = request.url.parameters["units"]
            capturedAppId = request.url.parameters["APPID"]

            respond(
                content = VALID_FORECAST_JSON,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }

        val httpClient = HttpClientFactory.create(mockEngine)
        val apiClient = WeatherApiClient(httpClient = httpClient, apiKey = "test-key")

        val response = apiClient.getForecast(latitude = 45.815, longitude = 15.9819)

        assertEquals(HttpMethod.Get, capturedMethod)
        assertEquals("https", capturedScheme)
        assertEquals("api.openweathermap.org", capturedHost)
        assertEquals("/data/2.5/forecast", capturedPath)
        assertEquals("45.815", capturedLat)
        assertEquals("15.9819", capturedLon)
        assertEquals("metric", capturedUnits)
        assertEquals("test-key", capturedAppId)

        assertEquals("Zagreb", response.city?.name)
        assertEquals("HR", response.city?.country)
        assertEquals(1, response.list.size)
        val first = response.list.first()
        assertEquals(1778403600L, first.dt)
        assertEquals(1778403600_000L, first.timestampMillis)
        assertEquals(Instant.fromEpochSeconds(1778403600L), first.toInstant())
        assertEquals(21.5, first.main?.temp)
        assertEquals(65.0, first.main?.humidity)
        assertEquals(4.2, first.wind?.speed)
        assertEquals(800, first.weather.first().id)
        assertEquals("clear sky", first.weather.first().description)

        httpClient.close()
    }

    /** Verifies REQ-103 edge cases: missing optional nested objects and empty weather array deserialize safely. */
    @Test
    fun getForecastIgnoresUnknownKeysAndHandlesMissingOptionalFields() = runTest {
        val mockEngine = MockEngine {
            respond(
                content = """
                {
                  "cod": "200",
                  "message": 0,
                  "cnt": 1,
                  "list": [
                    {
                      "dt": 1778403600,
                      "main": { "temp": 18.0 },
                      "weather": [],
                      "visibility": 10000,
                      "pop": 0.2,
                      "sys": { "pod": "d" },
                      "dt_txt": "2026-05-10 09:00:00"
                    }
                  ],
                  "city": { "id": 42 }
                }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }

        val httpClient = HttpClientFactory.create(mockEngine)
        val apiClient = WeatherApiClient(httpClient = httpClient, apiKey = "valid-key")

        val response = apiClient.getForecast(0.0, 0.0)
        assertEquals("Unknown", response.city?.name)
        assertEquals("", response.city?.country)
        assertEquals(1, response.list.size)
        assertTrue(response.list.first().weather.isEmpty())
        assertEquals(null, response.list.first().wind)
        assertEquals(null, response.list.first().clouds)

        httpClient.close()
    }

    /** Verifies REQ-101 edge cases: HTTP 401 and 500 throw WeatherApiException without leaking API key. */
    @Test
    fun getForecastPropagatesHttpErrorsWithoutLeakingSecretKey() = runTest {
        val secretKey = "super-secret-owm-key-999"

        for (status in listOf(HttpStatusCode.Unauthorized, HttpStatusCode.TooManyRequests, HttpStatusCode.InternalServerError)) {
            val mockEngine = MockEngine {
                respond(
                    content = """{"cod":${status.value},"message":"error"}""",
                    status = status,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }
            val httpClient = HttpClientFactory.create(mockEngine)
            val apiClient = WeatherApiClient(httpClient = httpClient, apiKey = secretKey)

            val error = assertFailsWith<WeatherApiException> {
                apiClient.getForecast(45.815, 15.9819)
            }

            assertEquals(status.value, error.statusCode)
            assertFalse(error.message.contains(secretKey))

            httpClient.close()
        }
    }

    /** Verifies REQ-101 edge case: malformed JSON fails with WeatherApiException. */
    @Test
    fun getForecastThrowsOnMalformedJson() = runTest {
        val mockEngine = MockEngine {
            respond(
                content = """{"list": [{"dt": "not-a-number""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val httpClient = HttpClientFactory.create(mockEngine)
        val apiClient = WeatherApiClient(httpClient = httpClient, apiKey = "test-key")

        assertFailsWith<WeatherApiException> {
            apiClient.getForecast(45.815, 15.9819)
        }

        httpClient.close()
    }

    /** Verifies REQ-102: blank or whitespace-only API key fails fast without making a network call. */
    @Test
    fun blankApiKeyFailsFastWithoutNetworkCall() = runTest {
        var requestCount = 0
        val mockEngine = MockEngine {
            requestCount++
            respond(content = VALID_FORECAST_JSON, status = HttpStatusCode.OK)
        }
        val httpClient = HttpClientFactory.create(mockEngine)

        for (blankKey in listOf("", "   ")) {
            val apiClient = WeatherApiClient(httpClient = httpClient, apiKey = blankKey)
            assertFailsWith<WeatherApiException> {
                apiClient.getForecast(45.815, 15.9819)
            }
        }

        assertEquals(0, requestCount)
        httpClient.close()
    }

    companion object {
        private val VALID_FORECAST_JSON = """
            {
              "cod": "200",
              "message": 0,
              "cnt": 1,
              "list": [
                {
                  "dt": 1778403600,
                  "main": {
                    "temp": 21.5,
                    "temp_min": 19.0,
                    "temp_max": 23.0,
                    "pressure": 1015.0,
                    "humidity": 65.0
                  },
                  "weather": [
                    {
                      "id": 800,
                      "main": "Clear",
                      "description": "clear sky",
                      "icon": "01d"
                    }
                  ],
                  "clouds": { "all": 5.0 },
                  "wind": { "speed": 4.2, "deg": 180.0 },
                  "visibility": 10000,
                  "pop": 0.0,
                  "sys": { "pod": "d" },
                  "dt_txt": "2026-05-10 09:00:00"
                }
              ],
              "city": {
                "id": 3186886,
                "name": "Zagreb",
                "country": "HR",
                "timezone": 7200
              }
            }
        """.trimIndent()
    }
}
