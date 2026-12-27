package com.example.cinemaclient.ui.management

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal fun canManageCinema(role: String?): Boolean = role == "ADMIN" || role == "MANAGER"

internal class StaffPanelRoutes(private val baseUrl: HttpUrl) {
    val origin: HttpUrl = baseUrl.newBuilder().encodedPath("/").query(null).fragment(null).build()
    val page: HttpUrl = origin.newBuilder().addPathSegment("index.html")
        .addQueryParameter("cinemaApp", "1").build()

    fun isPanelPage(url: String?): Boolean = url?.toHttpUrlOrNull() == page

    fun isServerUrl(url: String): Boolean = url.toHttpUrlOrNull()?.let(::hasSameOrigin) == true

    fun apiUrl(path: String, method: String): HttpUrl? {
        val url = resolveApiPath(path) ?: return null
        return when {
            isReport(url) -> null
            url.encodedPath == "/api/auth/me" || url.encodedPath == "/api/public/movies/genres" ->
                url.takeIf { method == "GET" }
            url.encodedPath.startsWith("/api/admin/") || url.encodedPath.startsWith("/api/manager/") ->
                url.takeIf { method in setOf("GET", "POST", "PUT", "DELETE") }
            else -> null
        }
    }

    fun reportUrl(path: String): HttpUrl? = resolveApiPath(path)?.takeIf(::isReport)

    private fun resolveApiPath(path: String): HttpUrl? {
        if (!path.startsWith("/api/")) return null
        return origin.resolve(path)?.takeIf {
            hasSameOrigin(it) && it.fragment == null && it.encodedPassword.isEmpty() && it.encodedUsername.isEmpty()
        }
    }

    private fun hasSameOrigin(url: HttpUrl): Boolean =
        url.scheme == origin.scheme && url.host == origin.host && url.port == origin.port

    private fun isReport(url: HttpUrl): Boolean =
        url.encodedPath == "/api/manager/reports/sales/excel" ||
            url.encodedPath == "/api/manager/reports/sales/pdf"
}
