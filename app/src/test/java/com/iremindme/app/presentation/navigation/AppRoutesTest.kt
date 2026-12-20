package com.iremindme.app.presentation.navigation

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRoutesTest {

    @Test
    fun `top level destinations contain the four primary tabs in order`() {
        val routes = TopLevelDestination.entries.map { it.route }
        assertEquals(
            listOf(Route.Spaces, Route.Review, Route.Library, Route.Settings),
            routes
        )
        assertEquals(4, TopLevelDestination.entries.map { it.labelRes }.distinct().size)
        assertEquals(4, TopLevelDestination.entries.map { it.iconRes }.distinct().size)
    }

    @Test
    fun `image preview route serializes and deserializes file path and uri`() {
        val samplePaths = listOf(
            "/data/user/0/com.iremindme.app/files/images/photo_1.jpg",
            "content://media/external/images/media/42"
        )

        samplePaths.forEach { path ->
            val route = Route.ImagePreview(imagePath = path)
            val encoded = Json.encodeToString(route)
            val decoded = Json.decodeFromString<Route.ImagePreview>(encoded)
            assertEquals(route, decoded)
            assertTrue(encoded.contains("ImagePreview") || encoded.contains(path.substringAfterLast('/')))
        }
    }

    @Test
    fun `all singleton routes serialize cleanly`() {
        val routes = listOf(
            Json.decodeFromString<Route.Spaces>(Json.encodeToString(Route.Spaces)),
            Json.decodeFromString<Route.Review>(Json.encodeToString(Route.Review)),
            Json.decodeFromString<Route.Library>(Json.encodeToString(Route.Library)),
            Json.decodeFromString<Route.Settings>(Json.encodeToString(Route.Settings)),
            Json.decodeFromString<Route.Onboarding>(Json.encodeToString(Route.Onboarding)),
            Json.decodeFromString<Route.CameraCapture>(Json.encodeToString(Route.CameraCapture)),
            Json.decodeFromString<Route.Changelog>(Json.encodeToString(Route.Changelog)),
            Json.decodeFromString<Route.License>(Json.encodeToString(Route.License)),
            Json.decodeFromString<Route.Statistics>(Json.encodeToString(Route.Statistics)),
        )
        assertEquals(9, routes.size)
    }
}
