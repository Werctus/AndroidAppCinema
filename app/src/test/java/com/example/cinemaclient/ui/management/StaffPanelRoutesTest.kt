package com.example.cinemaclient.ui.management

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StaffPanelRoutesTest {
    private val routes = StaffPanelRoutes("http://localhost:8080/".toHttpUrl())

    @Test
    fun onlyStaffRolesCanOpenPanel() {
        assertTrue(canManageCinema("ADMIN"))
        assertTrue(canManageCinema("MANAGER"))
        assertFalse(canManageCinema("USER"))
        assertFalse(canManageCinema("CASHIER"))
        assertFalse(canManageCinema(null))
    }

    @Test
    fun bridgeIsRestrictedToEmbeddedPageAndStaffApi() {
        assertTrue(routes.isPanelPage("http://localhost:8080/index.html?cinemaApp=1"))
        assertFalse(routes.isPanelPage("http://localhost:8080/index.html"))
        assertFalse(routes.isPanelPage("http://localhost:8081/index.html?cinemaApp=1"))
        assertNotNull(routes.apiUrl("/api/auth/me", "GET"))
        assertNotNull(routes.apiUrl("/api/public/movies/genres", "GET"))
        assertNotNull(routes.apiUrl("/api/manager/sessions/12", "PUT"))
        assertNotNull(routes.apiUrl("/api/admin/users", "GET"))
        assertNull(routes.apiUrl("/api/auth/refresh", "POST"))
        assertNull(routes.apiUrl("/api/manager/../bookings", "GET"))
        assertNull(routes.apiUrl("/api/manager/sessions/12", "PATCH"))
        assertNull(routes.apiUrl("https://example.org/api/admin/users", "GET"))
    }

    @Test
    fun reportsUseTheFileDownloadRoute() {
        val path = "/api/manager/reports/sales/pdf?start=2026-12-01&end=2026-12-31"
        assertNull(routes.apiUrl(path, "GET"))
        assertEquals("2026-12-01", routes.reportUrl(path)?.queryParameter("start"))
        assertNull(routes.reportUrl("/api/manager/sessions"))
    }
}
