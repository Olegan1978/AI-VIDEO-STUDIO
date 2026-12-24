package com.bubuworld.aivideostudio

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

private data class Scene(val number: Int, val seconds: Int, val heading: String, val visual: String, val camera: String, val action: String)
private data class SavedProject(val id: Long, val prompt: String, val ratio: String, val duration: String, val scenes: List<Scene>, val savedAt: Long)

private object ProjectHistory {
    private const val PREFS = "studio_projects"
    private const val KEY = "history"

    fun load(context: android.content.Context): List<SavedProject> = try {
        val raw = context.getSharedPreferences(PREFS, 0).getString(KEY, "[]") ?: "[]"
        val array = JSONArray(raw)
        (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            val sceneArray = item.getJSONArray("scenes")
            val scenes = (0 until sceneArray.length()).map { j ->
                val s = sceneArray.getJSONObject(j)
                Scene(s.getInt("number"), s.getInt("seconds"), s.getString("heading"), s.getString("visual"), s.getString("camera"), s.getString("action"))
            }
            SavedProject(item.getLong("id"), item.getString("prompt"), item.getString("ratio"), item.getString("duration"), scenes, item.getLong("savedAt"))
        }.sortedByDescending { it.savedAt }
    } catch (_: Exception) { emptyList() }

    fun save(context: android.content.Context, project: SavedProject): List<SavedProject> {
        val updated = (listOf(project) + load(context).filterNot { it.id == project.id }).take(30)
        val array = JSONArray()
        updated.forEach { p ->
            val scenes = JSONArray()
            p.scenes.forEach { s ->
                scenes.put(JSONObject().put("number", s.number).put("seconds", s.seconds).put("heading", s.heading)
                    .put("visual", s.visual).put("camera", s.camera).put("action", s.action))
            }
            array.put(JSONObject().put("id", p.id).put("prompt", p.prompt).put("ratio", p.ratio)
                .put("duration", p.duration).put("savedAt", p.savedAt).put("scenes", scenes))
        }
        context.getSharedPreferences(PREFS, 0).edit().putString(KEY, array.toString()).apply()
        return updated
    }

    fun delete(context: android.content.Context, id: Long): List<SavedProject> {
        val remaining = load(context).filterNot { it.id == id }
        val array = JSONArray()
        remaining.forEach { p ->
            val scenes = JSONArray()
            p.scenes.forEach { s -> scenes.put(JSONObject().put("number", s.number).put("seconds", s.seconds)
                .put("heading", s.heading).put("visual", s.visual).put("camera", s.camera).put("action", s.action)) }
            array.put(JSONObject().put("id", p.id).put("prompt", p.prompt).put("ratio", p.ratio)
                .put("duration", p.duration).put("savedAt", p.savedAt).put("scenes", scenes))
        }
        context.getSharedPreferences(PREFS, 0).edit().putString(KEY, array.toString()).apply()
        return remaining
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { StudioScreen() }
    }
}

private fun buildStoryboard(prompt: String, duration: String, ratio: String): List<Scene> {
    val total = duration.substringBefore(' ').toIntOrNull() ?: 15
    val count = when (total) { 15 -> 3; 30 -> 5; else -> 8 }
    val base = total / count
    val remainder = total % count
    val subject = prompt.trim().replace("\\s+".toRegex(), " ").take(240)
    val beats = listOf(
        Triple("Завязка", "Установочный план: показать место действия и главного героя.", "Плавный наезд камеры; герой появляется в кадре."),
        Triple("Цель", "Средний план героя и важного объекта истории.", "Камера следует за взглядом героя; действие понятно без слов."),
        Triple("Поворот", "Крупный план: неожиданное событие меняет ситуацию.", "Короткий динамичный поворот камеры и выразительная реакция."),
        Triple("Развитие", "Общий и средний планы чередуются, действие развивается.", "Герой предпринимает конкретное действие; сохраняется направление движения."),
        Triple("Кульминация", "Самый зрелищный момент истории, читаемый силуэт и эмоция.", "Динамичный проезд камеры, затем короткая фиксация результата."),
        Triple("Реакция", "Крупный план реакции героя и последствий события.", "Небольшая пауза для комедийного или эмоционального эффекта."),
        Triple("Развязка", "Показать итог истории и завершённое действие.", "Камера отъезжает, композиция остаётся устойчивой."),
        Triple("Финал", "Финальный выразительный кадр с героем в центре внимания.", "Мягкое затемнение или чистый стоп-кадр.")
    )
    return (0 until count).map { i ->
        val beat = beats[i]
        Scene(i + 1, base + if (i < remainder) 1 else 0, beat.first, "Единый визуальный стиль. Сюжетная основа: $subject. ${beat.second}", "Формат $ratio. ${beat.third}", when(i) {
            0 -> "Задать место, время и героя; не добавлять лишних персонажей."
            1 -> "Показать, чего хочет герой и на что он реагирует."
            2 -> "Ввести одно ясное неожиданное событие."
            3 -> "Продвинуть действие без скачков положения персонажей."
            4 -> "Показать кульминационное действие с понятной причиной и результатом."
            5 -> "Дать зрителю увидеть реакцию и последствия."
            6 -> "Логично завершить основное действие."
            else -> "Оставить запоминающийся финальный образ."
        })
    }
}

@Composable
private fun StudioScreen() {
    var prompt by remember { mutableStateOf("") }
    var ratio by remember { mutableStateOf("9:16") }
    var duration by remember { mutableStateOf("15 секунд") }
    var status by remember { mutableStateOf("Введите идею и нажмите «Собрать сценарий».") }
    var scenes by remember { mutableStateOf<List<Scene>>(emptyList()) }
    var showApiDialog by remember { mutableStateOf(false) }
    var apiKeyInput by remember { mutableStateOf("") }
    var keyConfigured by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<SavedProject>>(emptyList()) }
    var generating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val panel = Color(0xFF151D2E)
    val accent = Color(0xFF8B70FF)

    LaunchedEffect(Unit) { keyConfigured = SecureApiKeyStore.hasKey(context); history = ProjectHistory.load(context) }

    MaterialTheme(colorScheme = darkColorScheme(primary = accent, surface = panel)) {
        Column(
            modifier = Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF17213A), Color(0xFF090D18))))
                .verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("AI VIDEO STUDIO", fontSize = 25.sp, fontWeight = FontWeight.Black, color = Color.White)
                Text("Сценарий • раскадровка • подготовка генерации", color = Color(0xFFB8C2D9), fontSize = 13.sp)
            }
            Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("1. Идея видео", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                    OutlinedTextField(
                        value = prompt, onValueChange = { prompt = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 135.dp),
                        placeholder = { Text("Например: забавная погоня панды за воздушным шаром в ярком 3D-мире...") },
                        minLines = 4
                    )
                    Text("Из одного описания приложение автоматически построит последовательность сцен.", color = Color(0xFFB8C2D9), fontSize = 12.sp)
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("2. Параметры", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                    Text("Формат", color = Color(0xFFB8C2D9))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        listOf("9:16", "16:9", "1:1").forEach { FilterChip(selected = ratio == it, onClick = { ratio = it }, label = { Text(it) }) }
                    }
                    Text("Длительность", color = Color(0xFFB8C2D9))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("15 секунд", "30 секунд", "60 секунд").forEach { FilterChip(selected = duration == it, onClick = { duration = it }, label = { Text(it) }) }
                    }
                }
            }
            Button(onClick = {
                if (prompt.isBlank()) {
                    status = "Сначала напишите идею видео."
                    scenes = emptyList()
                } else {
                    scenes = buildStoryboard(prompt, duration, ratio)
                    val saved = SavedProject(System.currentTimeMillis(), prompt.trim(), ratio, duration, scenes, System.currentTimeMillis())
                    history = ProjectHistory.save(context, saved)
                    status = "Раскадровка собрана и сохранена в истории: ${scenes.size} сцен, $duration, формат $ratio. Это план производства, не готовый MP4."
                }
            }, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp)) {
                Text("СОБРАТЬ СЦЕНАРИЙ И РАСКАДРОВКУ", fontWeight = FontWeight.Bold)
            }
            if (scenes.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("3. План сцен", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    TextButton(onClick = {
                        val continuity = "НЕПРЕРЫВНОСТЬ: Во всех сценах сохраняй одинаковую внешность, одежду, пропорции, цвет и возраст персонажей. Не добавляй новых героев без причины. Сохраняй направление движения и расположение объектов."
                        val negatives = "ИЗБЕГАТЬ: смены внешности героя, лишних конечностей, мерцания, скачков масштаба, внезапной смены локации, текста и логотипов, нелогичных перемещений предметов."
                        val text = scenes.joinToString("\n\n") { s ->
                            "СЦЕНА ${s.number} / ${s.seconds} сек. — ${s.heading}\nПРОМПТ: ${s.visual} ${s.camera} ${s.action}\n$continuity\n$negatives"
                        }
                        clipboard.setText(AnnotatedString("AI VIDEO STUDIO — ПАКЕТ ПРОМПТОВ\nИдея: $prompt\nФормат: $ratio • $duration\n\n$text"))
                        status = "Полный пакет промптов для ${scenes.size} сцен скопирован."
                    }) { Text("Копировать промпты") }
                }
                scenes.forEach { scene ->
                    Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("СЦЕНА ${scene.number} • ${scene.seconds} сек. — ${scene.heading}", color = Color.White, fontWeight = FontWeight.Bold)
                            Text(scene.visual, color = Color(0xFFD8E0F0), fontSize = 13.sp)
                            Text("КАМЕРА: ${scene.camera}", color = Color(0xFFB8C2D9), fontSize = 12.sp)
                            Text("ДЕЙСТВИЕ: ${scene.action}", color = Color(0xFFB8C2D9), fontSize = 12.sp)
                        }
                    }
                }
            }
            if (history.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("История проектов", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp)
                        Text("Последние 30 проектов сохраняются локально на этом телефоне.", color = Color(0xFFB8C2D9), fontSize = 12.sp)
                        history.forEach { project ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(project.prompt.take(75), color = Color.White, fontWeight = FontWeight.Medium)
                                    Text("${project.duration} • ${project.ratio} • ${project.scenes.size} сцен", color = Color(0xFFB8C2D9), fontSize = 11.sp)
                                }
                                TextButton(onClick = {
                                    prompt = project.prompt
                                    ratio = project.ratio
                                    duration = project.duration
                                    scenes = project.scenes
                                    status = "Проект открыт из истории."
                                }) { Text("Открыть") }
                                TextButton(onClick = { history = ProjectHistory.delete(context, project.id) }) { Text("Удалить") }
                            }
                            Divider(color = Color(0xFF303B52))
                        }
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Генерация через Google Flow", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp)
                    Text("Бесплатный дневной лимит Flow используется на сайте Google. Приложение подготовит промпт и откроет Flow; генерация и скачивание выполняются в самом Flow.", color = Color(0xFFB8C2D9), fontSize = 12.sp)
                    Button(onClick = {
                        if (prompt.isBlank()) {
                            status = "Сначала напишите идею видео."
                        } else {
                            val sceneSummary = scenes.takeIf { it.isNotEmpty() }?.joinToString(" ") { s ->
                                "${s.heading}: ${s.visual} ${s.camera} ${s.action}"
                            } ?: prompt.trim()
                            val flowPrompt = """
Create one complete 10-second video. Aspect ratio: $ratio.
Story idea: ${prompt.trim()}
Visual direction and action: $sceneSummary
Maintain strict character and object continuity throughout the entire clip. Keep the same character appearance, clothing, proportions, colors and location. Show one clear beginning, action and payoff within 10 seconds. Natural fluid motion, expressive characters, cinematic composition, coherent physics, stable camera movement.
No cuts that change character identity, no extra limbs, no flicker, no subtitles, no captions, no logos, no visible watermark, no borders.
""".trimIndent()
                            clipboard.setText(AnnotatedString(flowPrompt))
                            status = "Промпт для 10-секундного ролика скопирован. Открой Google Flow и вставь его в поле генерации."
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("СКОПИРОВАТЬ ПРОМПТ ДЛЯ FLOW • 10 СЕК") }
                    OutlinedButton(onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://labs.google/fx/tools/flow"))
                        context.startActivity(intent)
                    }, modifier = Modifier.fillMaxWidth()) { Text("ОТКРЫТЬ GOOGLE FLOW") }
                    Text("Примечание: доступность бесплатных кредитов зависит от страны и аккаунта. В приложении нет обхода ограничений и скрытого подключения к Flow API.", color = Color(0xFFB8C2D9), fontSize = 11.sp)
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Подключение видеопровайдера", fontWeight = FontWeight.Bold, color = Color.White)
                    Text(if (keyConfigured) "API-ключ сохранён на устройстве." else "API-ключ не добавлен.", color = Color(0xFFB8C2D9), fontSize = 12.sp)
                    OutlinedButton(onClick = { apiKeyInput = ""; showApiDialog = true }) { Text(if (keyConfigured) "Изменить API-ключ" else "Добавить API-ключ") }
                    Button(
                        onClick = {
                            if (prompt.isBlank()) {
                                status = "Сначала напиши идею видео."
                            } else if (duration != "15 секунд") {
                                status = "Сейчас подключена генерация одного ролика до 15 секунд. Для теста выбери длительность 15 секунд."
                            } else {
                                scope.launch {
                                    generating = true
                                    try {
                                        val token = SecureApiKeyStore.read(context)
                                            ?: throw IllegalStateException("Добавь API-токен Kandinsky.")
                                        status = "Отправляю задачу Kandinsky…"
                                        val scenePrompt = scenes.takeIf { it.isNotEmpty() }?.joinToString("\n") { scene ->
                                            "Сцена ${scene.number}: ${scene.visual}. ${scene.camera}. ${scene.action}."
                                        } ?: prompt.trim()
                                        val mp4 = KandinskyVideoProvider.generateClip(
                                            prompt = (prompt.trim() + "\n" + scenePrompt).take(2048),
                                            ratio = ratio,
                                            durationSeconds = 15,
                                            token = token,
                                            onProgress = { message -> scope.launch { status = message } }
                                        )
                                        val savedUri = withContext(Dispatchers.IO) {
                                            val values = ContentValues().apply {
                                                put(MediaStore.Video.Media.DISPLAY_NAME, "AI_VIDEO_STUDIO_${System.currentTimeMillis()}.mp4")
                                                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                                                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/AI Video Studio")
                                            }
                                            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                                                ?: throw IllegalStateException("Не удалось создать файл в галерее.")
                                            context.contentResolver.openOutputStream(uri)?.use { it.write(mp4) }
                                                ?: throw IllegalStateException("Не удалось записать MP4.")
                                            uri
                                        }
                                        status = "Готово! 15-секундный клип сохранён в Movies/AI Video Studio. Файл: $savedUri"
                                    } catch (error: Exception) {
                                        status = "Генерация не завершена: ${error.message ?: "неизвестная ошибка"}"
                                    } finally {
                                        generating = false
                                    }
                                }
                            }
                        },
                        enabled = keyConfigured && !generating && prompt.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (generating) "ГЕНЕРАЦИЯ…" else "СОЗДАТЬ ВИДЕО 15 СЕКУНД")
                    }
                    Text("Провайдер: Kandinsky 6.5 Preview T2VA. Создаёт MP4 со звуком до 15 секунд. Нужен отдельный API-токен.", color = Color(0xFFB8C2D9), fontSize = 11.sp)
                    if (keyConfigured) TextButton(onClick = {
                        SecureApiKeyStore.clear(context); keyConfigured = false; status = "Ключ удалён с устройства."
                    }) { Text("Удалить ключ") }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("ℹ", color = accent, fontSize = 20.sp)
                    Text(status, color = Color(0xFFD8E0F0), fontSize = 13.sp)
                }
            }
            Text("Версия 0.5.0 • Kandinsky API • История проектов", color = Color(0xFF7F8BA5), fontSize = 11.sp)
        }
    }

    if (showApiDialog) {
        AlertDialog(
            onDismissRequest = { showApiDialog = false },
            title = { Text("Ключ API видеопровайдера") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Вставь отдельный токен Kandinsky API. Можно вставить как сам токен, так и строку Bearer с токеном. Ключ GigaChat не подходит.")
                    OutlinedTextField(value = apiKeyInput, onValueChange = { apiKeyInput = it }, modifier = Modifier.fillMaxWidth(), label = { Text("API-ключ") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        SecureApiKeyStore.save(context, apiKeyInput.trim())
                        keyConfigured = true
                        status = "Ключ сохранён. Для генерации MP4 нужно подключить API видеопровайдера."
                        showApiDialog = false
                    } catch (error: Exception) {
                        status = "Не удалось сохранить ключ: ${error.localizedMessage ?: "ошибка"}"
                    }
                }, enabled = apiKeyInput.isNotBlank()) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { showApiDialog = false }) { Text("Отмена") } }
        )
    }
}
