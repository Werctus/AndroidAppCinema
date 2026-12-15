package com.example.cinemaclient.util

import org.json.JSONObject
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

fun Throwable.toUserFriendlyMessage(fallback: String = "Произошла ошибка. Попробуйте позже."): String {
    return when (this) {
        is ConnectException ->
            "Не удалось подключиться к серверу. Проверьте, запущен ли сервер и совпадает ли адрес подключения."
        is SocketTimeoutException ->
            "Превышено время ожидания ответа от сервера. Попробуйте ещё раз."
        is UnknownHostException ->
            "Сервер недоступен. Проверьте подключение к интернету или адрес сервера."
        is HttpException -> {
            val serverMessage = try {
                val raw = response()?.errorBody()?.string()
                if (!raw.isNullOrBlank()) JSONObject(raw).optString("message").takeIf { it.isNotBlank() } else null
            } catch (_: Exception) {
                null
            }
            serverMessage ?: when (code()) {
                400 -> "Некорректные данные запроса."
                401 -> "Необходимо войти в аккаунт или сессия истекла."
                403 -> "Доступ запрещён."
                404 -> "Запрашиваемые данные не найдены."
                409 -> "Конфликт данных. Попробуйте обновить экран."
                in 500..599 -> "Ошибка на сервере. Попробуйте позже."
                else -> "Ошибка сервера (${code()})."
            }
        }
        is IOException -> {
            val msg = message.orEmpty().lowercase()
            when {
                "failed to connect" in msg || "connection refused" in msg ->
                    "Не удалось подключиться к серверу. Проверьте, запущен ли сервер."
                "timeout" in msg ->
                    "Превышено время ожидания ответа от сервера."
                else -> "Ошибка сети. Проверьте подключение к интернету."
            }
        }
        else -> message?.takeIf { it.isNotBlank() } ?: fallback
    }
}
