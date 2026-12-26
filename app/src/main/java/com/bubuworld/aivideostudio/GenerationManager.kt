package com.bubuworld.aivideostudio

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Runs generation outside the Activity, so rotating the screen does not stop it.
 * Task IDs and finished clips are kept on disk until the final video is saved,
 * so an interrupted job continues without paying for the same clip twice.
 */
object GenerationManager {
    private const val PREFS = "generation_job"
    private const val KEY = "job"

    var running by mutableStateOf(false)
        private set
    var hasPending by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var current: Job? = null

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun workDir(context: Context) = File(context.filesDir, "generation")

    fun restore(context: Context) {
        hasPending = prefs(context).contains(KEY)
        if (hasPending && !running) message = "Есть незавершённое видео. Нажми «Продолжить»."
    }

    fun start(context: Context, prompts: List<String>, ratio: String) {
        if (running) return
        workDir(context).deleteRecursively()
        val job = JSONObject()
            .put("ratio", ratio)
            .put("prompts", JSONArray(prompts))
            .put("tasks", JSONArray(List(prompts.size) { "" }))
        store(context, job)
        resume(context)
    }

    fun resume(context: Context) {
        if (running) return
        val app = context.applicationContext
        val raw = prefs(app).getString(KEY, null) ?: return
        running = true
        current = scope.launch {
            try {
                run(app, JSONObject(raw))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = "Генерация не завершена: ${error.message ?: "неизвестная ошибка"}"
            } finally {
                // A cancelled job may finish late, after a new one has already started.
                if (current === coroutineContext[Job]) running = false
            }
        }
    }

    fun cancel(context: Context) {
        current?.cancel()
        running = false
        prefs(context).edit().remove(KEY).apply()
        workDir(context).deleteRecursively()
        hasPending = false
        message = "Незавершённое видео отменено."
    }

    private fun store(context: Context, job: JSONObject) {
        prefs(context).edit().putString(KEY, job.toString()).commit()
        hasPending = true
    }

    private suspend fun run(context: Context, job: JSONObject) {
        val token = SecureApiKeyStore.read(context)
            ?: throw IllegalStateException("Добавь API-токен Kandinsky.")
        val prompts = job.getJSONArray("prompts")
        val tasks = job.getJSONArray("tasks")
        val total = prompts.length()
        val dir = workDir(context).apply { mkdirs() }

        val clips = (0 until total).map { i ->
            val label = if (total == 1) "" else "Часть ${i + 1} из $total. "
            val clip = File(dir, "clip_$i.mp4")
            if (!clip.exists()) {
                var taskId = tasks.getString(i)
                if (taskId.isBlank()) {
                    message = label + "Отправляю задачу Kandinsky…"
                    taskId = KandinskyVideoProvider.createTask(prompts.getString(i), job.getString("ratio"), 15, token)
                    currentCoroutineContextCheck()
                    tasks.put(i, taskId)
                    store(context, job)
                }
                val bytes = try {
                    KandinskyVideoProvider.awaitClip(taskId, token) { message = label + it }
                } catch (error: KandinskyVideoProvider.TaskFailedException) {
                    tasks.put(i, "")
                    store(context, job)
                    throw error
                }
                withContext(Dispatchers.IO) {
                    val temp = File(dir, "clip_$i.tmp")
                    temp.writeBytes(bytes)
                    check(temp.renameTo(clip)) { "Не удалось сохранить часть видео." }
                }
            }
            clip
        }

        val result = if (clips.size == 1) clips.first() else {
            message = "Склеиваю $total части в одно видео…"
            File(dir, "final.mp4").also { join(context, clips, it) }
        }
        withContext(Dispatchers.IO) { saveToGallery(context, result) }

        prefs(context).edit().remove(KEY).apply()
        dir.deleteRecursively()
        hasPending = false
        message = "Готово! Видео на ${total * 15} секунд сохранено в Movies/AI Video Studio."
    }

    private suspend fun currentCoroutineContextCheck() = kotlin.coroutines.coroutineContext.ensureActive()

    /** Must be called on the main thread: Transformer needs a Looper. */
    private suspend fun join(context: Context, clips: List<File>, output: File) {
        output.delete()
        suspendCancellableCoroutine { continuation ->
            val items = clips.map { EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(it))).build() }
            val composition = Composition.Builder(EditedMediaItemSequence(items)).build()
            val transformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        continuation.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        continuation.resumeWithException(
                            IllegalStateException("Не удалось склеить части: ${exportException.message}")
                        )
                    }
                })
                .build()
            continuation.invokeOnCancellation { transformer.cancel() }
            transformer.start(composition, output.absolutePath)
        }
    }

    private fun saveToGallery(context: Context, source: File) {
        val name = "AI_VIDEO_STUDIO_${System.currentTimeMillis()}.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/AI Video Studio")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Не удалось создать файл в галерее.")
            try {
                val output = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Не удалось записать MP4.")
                output.use { out -> source.inputStream().use { it.copyTo(out) } }
                resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            } catch (error: Exception) {
                resolver.delete(uri, null, null)
                throw error
            }
        } else {
            @Suppress("DEPRECATION")
            val movies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            val folder = File(movies, "AI Video Studio")
            check(folder.isDirectory || folder.mkdirs()) { "Не удалось создать папку для видео." }
            val target = File(folder, name)
            source.copyTo(target)
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf("video/mp4"), null)
        }
    }
}
