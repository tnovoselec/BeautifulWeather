package com.tnovoselec.beautifulweather.data

import com.tnovoselec.beautifulweather.data.remote.GeocodingApiClient
import com.tnovoselec.beautifulweather.data.remote.WeatherApiException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Verifies REQ-701: OpenWeatherMap Direct Geocoding client & offline DemoCitySearchRepository.
 */
class GeocodingApiClientTest {

    private fun mockHttpClient(engine: MockEngine): HttpClient = HttpClient(engine) {
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                    coerceInputValues = true
                },
            )
        }
    }

    @Test
    fun searchCities_sendsExpectedRequestAndDeduplicatesResults() = runTest {
        var capturedUrl = ""
        var capturedQuery: String? = null
        var capturedLimit: String? = null
        var capturedAppId: String? = null

        val engine = MockEngine { request ->
            capturedUrl = request.url.encodedPath
            capturedQuery = request.url.parameters["q"]
            capturedLimit = request.url.parameters["limit"]
            capturedAppId = request.url.parameters["appid"]
            respond(
                content = """
                    [
                      {"name": "London", "lat": 51.5073219, "lon": -0.1276474, "country": "GB", "state": "England", "local_names": {"en": "London"}},
                      {"name": "London", "lat": 51.5073, "lon": -0.1276, "country": "GB", "state": "England"},
                      {"name": "London", "lat": 42.9832406, "lon": -81.243372, "country": "CA", "state": "Ontario"},
                      {"name": "", "lat": 10.0, "lon": 10.0, "country": "XX"},
                      {"name": "BadCoords", "lat": 95.0, "lon": 10.0, "country": "XX"}
                    ]
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }

        val client = GeocodingApiClient(httpClient = mockHttpClient(engine), apiKey = "test-geo-key")
        val results = client.searchCities("  London  ", limit = 5)

        assertEquals("/geo/1.0/direct", capturedUrl)
        assertEquals("London", capturedQuery)
        assertEquals("5", capturedLimit)
        assertEquals("test-geo-key", capturedAppId)

        assertEquals(2, results.size)
        assertEquals("London", results[0].name)
        assertEquals("England", results[0].state)
        assertEquals("GB", results[0].country)
        assertEquals("England, GB", results[0].subtitle)
        assertEquals("London, England, GB", results[0].displayLabel)
        assertEquals(51.5073219, results[0].coordinates.latitude)
        assertEquals(-0.1276474, results[0].coordinates.longitude)

        assertEquals("CA", results[1].country)
        assertEquals("Ontario", results[1].state)
    }

    @Test
    fun searchCities_shortOrBlankQueryReturnsEmptyWithoutHttpCall() = runTest {
        var requestCount = 0
        val engine = MockEngine {
            requestCount++
            respond("[]", HttpStatusCode.OK)
        }
        val client = GeocodingApiClient(httpClient = mockHttpClient(engine), apiKey = "test-geo-key")

        assertTrue(client.searchCities("").isEmpty())
        assertTrue(client.searchCities("   ").isEmpty())
        assertTrue(client.searchCities("a").isEmpty())
        assertEquals(0, requestCount)
    }

    @Test
    fun searchCities_propagatesHttpAndParseErrorsWithoutLeakingSecretKey() = runTest {
        val secretKey = "super-secret-owm-key-999"
        val httpErrorEngine = MockEngine {
            respond(
                content = """{"cod":401,"message":"Invalid API key"}""",
                status = HttpStatusCode.Unauthorized,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val errorClient = GeocodingApiClient(httpClient = mockHttpClient(httpErrorEngine), apiKey = secretKey)
        val httpException = assertFailsWith<WeatherApiException> {
            errorClient.searchCities("Zagreb")
        }
        assertEquals(401, httpException.statusCode)
        assertFalse(httpException.message.contains(secretKey))

        val badJsonEngine = MockEngine {
            respond(
                content = "not-json",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val parseClient = GeocodingApiClient(httpClient = mockHttpClient(badJsonEngine), apiKey = secretKey)
        val parseException = assertFailsWith<WeatherApiException> {
            parseClient.searchCities("Zagreb")
        }
        assertFalse(parseException.message.contains(secretKey))
    }

    @Test
    fun demoCitySearchRepository_filtersWorldCitiesCaseInsensitively() = runTest {
        val repo = DemoCitySearchRepository()
        assertTrue(repo.searchCities("z").isEmpty())

        val zagreb = repo.searchCities("zag")
        assertEquals(1, zagreb.size)
        assertEquals("Zagreb", zagreb.first().name)
        assertEquals("HR", zagreb.first().country)

        val croatia = repo.searchCities("HR")
        assertTrue(croatia.any { it.name == "Zagreb" })
        assertTrue(croatia.any { it.name == "Split" })
    }
}
