package com.bubuworld.aivideostudio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { StudioScreen() }
    }
}

@Composable
private fun StudioScreen() {
    var prompt by remember { mutableStateOf("") }
    var ratio by remember { mutableStateOf("9:16") }
    var duration by remember { mutableStateOf("15 секунд") }
    var status by remember { mutableStateOf("Опишите видео — приложение подготовит проект.") }
    val panel = Color(0xFF151D2E)
    val accent = Color(0xFF7C5CFF)

    MaterialTheme(colorScheme = darkColorScheme(primary = accent, surface = panel)) {
        Column(
            modifier = Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF17213A), Color(0xFF090D18))))
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("AI VIDEO STUDIO", fontSize = 25.sp, fontWeight = FontWeight.Black, color = Color.White)
                Text("От идеи до готового видео", color = Color(0xFFB8C2D9))
            }
            Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("1. Опишите, что создать", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                    OutlinedTextField(
                        value = prompt, onValueChange = { prompt = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp),
                        placeholder = { Text("Например: яркий 3D-мультфильм о панде и обезьянке...") },
                        minLines = 5
                    )
                    Text("Персонажи, сценарий и сцены должны создаваться автоматически из описания.",
                        color = Color(0xFFB8C2D9), fontSize = 12.sp)
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("2. Параметры видео", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                    Text("Формат", color = Color(0xFFB8C2D9))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("9:16", "16:9", "1:1").forEach {
                            FilterChip(selected = ratio == it, onClick = { ratio = it }, label = { Text(it) })
                        }
                    }
                    Text("Длительность", color = Color(0xFFB8C2D9))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("15 секунд", "30 секунд", "60 секунд").forEach {
                            FilterChip(selected = duration == it, onClick = { duration = it }, label = { Text(it) })
                        }
                    }
                }
            }
            Button(onClick = {
                status = if (prompt.isBlank()) "Сначала напишите идею для видео."
                else "Запрос принят: " + ratio + ", " + duration +
                    ". Генерация пока недоступна: видеопровайдер ещё не подключён. Приложение не выдаёт статичную картинку за MP4."
            }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp)) {
                Text("СОЗДАТЬ ВИДЕО", fontWeight = FontWeight.Bold)
            }
            Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("ℹ", color = accent, fontSize = 20.sp)
                    Text(status, color = Color(0xFFD8E0F0), fontSize = 13.sp)
                }
            }
            Text("Версия 0.1.0 • Основа приложения", color = Color(0xFF7F8BA5), fontSize = 11.sp)
        }
    }
}
