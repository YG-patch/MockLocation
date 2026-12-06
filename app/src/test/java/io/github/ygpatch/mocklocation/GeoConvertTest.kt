package io.github.ygpatch.mocklocation

import io.github.ygpatch.mocklocation.map.GeoConvert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class GeoConvertTest {

    private fun errorMeters(
        lat1: Double, lng1: Double, lat2: Double, lng2: Double
    ): Double = hypot((lat1 - lat2) * 111_320.0, (lng1 - lng2) * 111_320.0 * Math.cos(Math.toRadians(lat1)))

    @Test
    fun `wgs to gcj round trip error is below 1cm for major cities`() {
        val samples = listOf(
            39.908722 to 116.397499, // 北京
            31.230416 to 121.473701, // 上海
            22.543096 to 114.057865, // 深圳
            30.572815 to 104.066801  // 成都
        )
        samples.forEach { (lat, lng) ->
            val (gcjLat, gcjLng) = GeoConvert.wgsToGcj(lat, lng)
            val (backLat, backLng) = GeoConvert.gcjToWgs(gcjLat, gcjLng)
            assertTrue("round trip error too large at ($lat,$lng)", errorMeters(lat, lng, backLat, backLng) < 0.01)
        }
    }

    @Test
    fun `gcj offset is in the expected magnitude`() {
        val (gcjLat, gcjLng) = GeoConvert.wgsToGcj(39.908722, 116.397499)
        assertTrue(gcjLat > 39.908722)   // 北京方向偏北
        assertTrue(gcjLng > 116.397499)
        // 偏移量应在 100~800 米量级
        val offset = errorMeters(39.908722, 116.397499, gcjLat, gcjLng)
        assertTrue("offset=$offset", offset in 100.0..800.0)
    }

    @Test
    fun `outside china is returned unchanged`() {
        val (lat, lng) = GeoConvert.wgsToGcj(40.7128, -74.0060) // 纽约
        assertEquals(40.7128, lat, 0.0)
        assertEquals(-74.0060, lng, 0.0)

        val (backLat, backLng) = GeoConvert.gcjToWgs(51.5074, -0.1278) // 伦敦
        assertEquals(51.5074, backLat, 0.0)
        assertEquals(-0.1278, backLng, 0.0)
    }
}
