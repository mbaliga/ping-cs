package com.asoc.ping.models

import com.asoc.ping.data.ai.AsomProbe
import com.asoc.ping.data.ai.AsomStatus
import com.asoc.ping.data.ai.FitMark
import com.asoc.ping.data.ai.ModelCatalogue
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {
    private val catalogue = ModelCatalogue.parse(File("src/main/assets/models/catalogue.v1.json").readText())

    @Test fun `the shipped catalogue parses and every model is permissive and ungated`() {
        assertTrue(catalogue.models.size >= 5)
        assertTrue(catalogue.models.all { it.permissive && !it.gated && it.minRamMb > 0 && it.tasks.isNotEmpty() })
        assertEquals(setOf("XS", "S", "M", "L", "XL"), catalogue.defaults.keys)
        catalogue.defaults.values.forEach { id -> assertTrue(id, catalogue.models.any { it.id == id }) }
    }

    @Test fun `fit marks follow the phone's memory`() {
        assertEquals(FitMark.FITS, ModelCatalogue.fit(4096, 12_288))
        assertEquals(FitMark.TIGHT, ModelCatalogue.fit(8192, 8192))
        assertEquals(FitMark.TOO_BIG, ModelCatalogue.fit(12_288, 8192))
    }

    @Test fun `the recommended model is the largest default that fits comfortably`() {
        assertEquals("qwen3.5-9b", ModelCatalogue.defaultFor(catalogue, 24_576)?.id)   // a 24 GB phone
        assertEquals("gemma4-e2b", ModelCatalogue.defaultFor(catalogue, 9_216)?.id)    // ~9 GB
        assertEquals(null, ModelCatalogue.defaultFor(catalogue, 2_048))                // nothing fits
        assertEquals("1.5 GB", ModelCatalogue.size(1_500_000_000)); assertEquals("500 MB", ModelCatalogue.size(500_000_000))
    }

    @Test fun `ASOM probe - ready, empty, error and not running, in plain words`() = runTest {
        val server = MockWebServer().also { it.start() }
        val probe = AsomProbe(OkHttpClient(), server.url("/v1").toString().trimEnd('/'), Dispatchers.Unconfined)
        server.enqueue(MockResponse().setBody("""{"object":"list","data":[{"id":"qwen3.5-2b"},{"id":"gemma4-e2b"}]}"""))
        assertEquals(AsomStatus.Ready(listOf("gemma4-e2b", "qwen3.5-2b")), probe.check())
        assertEquals("/v1/models", server.takeRequest().path)
        server.enqueue(MockResponse().setBody("""{"data":[]}"""))
        assertEquals(AsomStatus.NoModels, probe.check())
        server.enqueue(MockResponse().setResponseCode(500))
        assertEquals(AsomStatus.Unreachable("ASOM answered with an error (HTTP 500)."), probe.check())
        server.shutdown()
        val down = probe.check() as AsomStatus.Unreachable
        assertTrue(down.message, down.message.startsWith("ASOM is not running on this phone"))
    }
}
