package io.github.marshalljr.pulse.data.garmin

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class GarminPersonalApiClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: GarminPersonalApiClient

    // JWT factice dont la date d'expiration est lointaine.
    private val jwt = "eyJhbGciOiJub25lIn0.eyJleHAiOjQxMDI0NDQ4MDB9.sig"

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val http = OkHttpClient()
        val config = GarminConfig(baseUrl = server.url("/").toString())
        val tokens = PersonalApiTokenProvider(http, config, keyProvider = { "ma-cle" })
        client = GarminPersonalApiClient(http, config, tokens)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `exchanges the api key then calls the endpoint with the bearer token`() = runTest {
        server.enqueue(MockResponse().setBody(jwt))
        server.enqueue(MockResponse().setBody("""{"restingHeartRate":57}"""))

        val body = client.dailyHeartRate(LocalDate.of(2026, 12, 4))
        assertEquals("57", body!!.jsonObject["restingHeartRate"].toString())

        val tokenRequest: RecordedRequest = server.takeRequest()
        assertEquals("POST", tokenRequest.method)
        assertEquals(PersonalApiTokenProvider.TOKEN_PATH, tokenRequest.path)
        assertEquals("ApiKey ma-cle", tokenRequest.getHeader("Authorization"))

        val dataRequest: RecordedRequest = server.takeRequest()
        assertEquals("/wellness-service/wellness/dailyHeartRate?date=2026-12-04", dataRequest.path)
        assertEquals("Bearer $jwt", dataRequest.getHeader("Authorization"))
    }

    @Test
    fun `a missing day returns null`() = runTest {
        server.enqueue(MockResponse().setBody(jwt))
        server.enqueue(MockResponse().setResponseCode(404))
        assertNull(client.hrv(LocalDate.of(2026, 12, 4)))
    }

    @Test
    fun `renews the token once on 401 then reports an auth error`() = runTest {
        server.enqueue(MockResponse().setBody(jwt))
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setBody(jwt))
        server.enqueue(MockResponse().setResponseCode(401))
        assertFailsWith<GarminAuthException> { client.dailySleep(LocalDate.of(2026, 12, 4)) }
        assertEquals(4, server.requestCount)
    }

    @Test
    fun `a refused key is an auth error`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))
        assertFailsWith<GarminAuthException> { client.dailySleep(LocalDate.of(2026, 12, 4)) }
    }
}
