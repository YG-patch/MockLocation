package io.github.ygpatch.mocklocation

import io.github.ygpatch.mocklocation.mock.RouteMath
import io.github.ygpatch.mocklocation.model.MockConfig
import io.github.ygpatch.mocklocation.model.RoutePlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteMathTest {

    private val route = RoutePlan(
        fromLat = 39.9042, fromLng = 116.4074,
        toLat = 39.9100, toLng = 116.4200,
        durationMs = 10_000L,
        startAtMs = 1_000_000L
    )

    @Test
    fun `progress 0 returns the start point`() {
        val sample = RouteMath.sample(MockConfig(), route, route.startAtMs)
        assertEquals(route.fromLat, sample.config.latitude, 1e-9)
        assertEquals(route.fromLng, sample.config.longitude, 1e-9)
        assertEquals(0f, sample.progress, 1e-6f)
        assertFalse(sample.finished)
    }

    @Test
    fun `progress 1 returns the end point and finishes`() {
        val sample = RouteMath.sample(MockConfig(), route, route.startAtMs + route.durationMs + 5_000)
        assertEquals(route.toLat, sample.config.latitude, 1e-9)
        assertEquals(route.toLng, sample.config.longitude, 1e-9)
        assertEquals(1f, sample.progress, 1e-6f)
        assertTrue(sample.finished)
    }

    @Test
    fun `halfway is close to the mid point`() {
        val sample = RouteMath.sample(MockConfig(), route, route.startAtMs + route.durationMs / 2)
        assertEquals((route.fromLat + route.toLat) / 2, sample.config.latitude, 1e-9)
        assertEquals((route.fromLng + route.toLng) / 2, sample.config.longitude, 1e-9)
        assertEquals(0.5f, sample.progress, 1e-6f)
        assertFalse(sample.finished)
    }

    @Test
    fun `speed equals total distance over duration`() {
        val distance = RouteMath.distanceMeters(route.fromLat, route.fromLng, route.toLat, route.toLng)
        val sample = RouteMath.sample(MockConfig(), route, route.startAtMs + 1_000)
        assertEquals(distance / 10.0, sample.config.speedMps.toDouble(), 0.01)
        assertTrue(sample.config.speedMps > 0f)
    }

    @Test
    fun `bearing is within 0 to 360 and points east for eastward route`() {
        val bearing = RouteMath.bearingTo(route.fromLat, route.fromLng, route.toLat, route.toLng)
        assertTrue(bearing in 0.0..360.0)
        // 终点在起点正东偏北，方位角应落在 0~90 度
        assertTrue(bearing in 0.0..90.0)
    }

    @Test
    fun `clamp before start keeps the start position`() {
        val sample = RouteMath.sample(MockConfig(), route, route.startAtMs - 60_000)
        assertEquals(route.fromLat, sample.config.latitude, 1e-9)
        assertFalse(sample.finished)
    }
}
