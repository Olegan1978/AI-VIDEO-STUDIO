package com.bubuworld.aivideostudio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Kandinsky API adapter. The provider issues API tokens separately; the app never embeds one.
 * API flow: create task -> poll task -> download MP4.
 */
object KandinskyVideoProvider {
    private const val BASE = "https://kandinskyapi.sberdevices.ru/v1"

    /** The provider reported that the task itself failed, so it must be created again. */
    class TaskFailedException(message: String) : IllegalStateException(message)

    suspend fun createTask(
        prompt: String,
        ratio: String,
        durationSeconds: Int,
        token: String
    ): String = withContext(Dispatchers.IO) {
        require(prompt.isNotBlank()) { "Опиши сцену для генерации." }
        require(normalizeToken(token).isNotBlank()) { "Сначала добавь API-токен Kandinsky API." }
        require(durationSeconds in listOf(5, 10, 15)) { "Длительность Kandinsky должна быть 5, 10 или 15 секунд." }

        val payload = JSONObject()
            .put("censor", true)
            .put("params", JSONObject()
                .put("query", prompt.take(2048))
                .put("aspect_ratio", ratio)
                .put("duration", durationSeconds))
        val cleanToken = normalizeToken(token)
        val created = request("POST", "$BASE/tasks/kandinsky6.5-preview-t2va", cleanToken, payload.toString())
        val taskId = JSONObject(String(created, Charsets.UTF_8)).optString("task_id")
        if (taskId.isBlank()) throw IllegalStateException("Провайдер не вернул task_id.")
        taskId
    }

    suspend fun awaitClip(
        taskId: String,
        token: String,
        onProgress: (String) -> Unit
    ): ByteArray = withContext(Dispatchers.IO) {
        val cleanToken = normalizeToken(token)
        var finished = false
        var lastStatus = ""
        var networkErrors = 0
        for (attempt in 0 until 120) {
            delay(5000)
            val statusBytes = try {
                request("GET", "$BASE/tasks/$taskId", cleanToken).also { networkErrors = 0 }
            } catch (error: IOException) {
                if (++networkErrors >= 6) throw error
                onProgress("Нет связи, повторяю запрос…")
                continue
            }
            val statusJson = JSONObject(String(statusBytes, Charsets.UTF_8))
            lastStatus = statusJson.optString("status").ifBlank {
                statusJson.optString("state")
            }.lowercase()
            val error = statusJson.optString("error")
            if (lastStatus in listOf("failed", "error", "cancelled", "canceled")) {
                throw TaskFailedException(error.ifBlank { "Генерация завершилась ошибкой: $lastStatus" })
            }
            if (lastStatus in listOf("done", "success", "succeeded", "completed", "complete", "ready")) {
                finished = true
                break
            }
            onProgress("Генерация… статус: ${lastStatus.ifBlank { "в обработке" }}")
        }
        if (!finished) throw IllegalStateException("Провайдер не завершил задачу за 10 минут. Последний статус: $lastStatus")
        onProgress("Клип готов. Скачиваю MP4…")
        val bytes = request("GET", "$BASE/tasks/$taskId/result", cleanToken)
        if (bytes.size < 1024) {
            throw IllegalStateException("Провайдер вернул пустой или слишком маленький MP4.")
        }
        val hasFtyp = bytes.size >= 8 &&
            bytes[4] == 0x66.toByte() && bytes[5] == 0x74.toByte() &&
            bytes[6] == 0x79.toByte() && bytes[7] == 0x70.toByte()
        if (!hasFtyp) {
            throw IllegalStateException("Ответ провайдера не похож на MP4. Файл не сохранён.")
        }
        bytes
    }

    /** Accept either a raw token or a copied "Bearer <token>" value. */
    private fun normalizeToken(value: String): String = value.trim()
        .removePrefix("Bearer ").removePrefix("bearer ")
        .trim().trim('"').trim('\'').trim()

    private fun request(method: String, address: String, token: String, body: String? = null): ByteArray {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 30_000
            readTimeout = 120_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "*/*")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.use { it.readBytes() } ?: ByteArray(0)
            if (code !in 200..299) {
                val responseText = String(response, Charsets.UTF_8).trim()
                val detail = runCatching {
                    val json = JSONObject(responseText)
                    listOf("message", "detail", "error", "description")
                        .firstNotNullOfOrNull { key -> json.optString(key).takeIf { it.isNotBlank() && it != "null" } }
                }.getOrNull()
                val safeDetail = (detail ?: responseText).take(700)
                val hint = if (code == 401) {
                    "Kandinsky отклонил авторизацию (401). Нужен отдельный активный токен Kandinsky API, выданный для API-доступа; ключ GigaChat или токен личного кабинета не подойдёт."
                } else "Ошибка API HTTP $code."
                throw IllegalStateException(listOf(hint, safeDetail).filter { it.isNotBlank() }.joinToString("\n"))
            }
            return response
        } finally {
            connection.disconnect()
        }
    }
}
