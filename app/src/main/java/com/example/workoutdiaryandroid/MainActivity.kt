package com.example.workoutdiaryandroid

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.workoutdiaryandroid.data.*
import java.text.SimpleDateFormat
import java.util.*

private val Green = Color(0xFF245B45)
private val Pale = Color(0xFFDDF3E7)
private val Ink = Color(0xFF17211D)
private val Muted = Color(0xFF78837C)
private val Bg = Color(0xFFF5F7F3)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DiaryApp() }
    }
}

@Composable
private fun DiaryApp() {
    val context = LocalContext.current
    val storage = remember { WorkoutStorage(context) }
    var logged by remember { mutableStateOf(storage.isSignedIn()) }
    var username by remember { mutableStateOf(storage.userName()) }
    var records by remember { mutableStateOf(storage.loadWorkouts()) }
    var page by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var place by remember { mutableStateOf("Местоположение не определено") }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        place = if (result.values.any { it }) locate(context) ?: "Не удалось получить координаты" else "Доступ не предоставлен"
    }
    MaterialTheme(colorScheme = lightColorScheme(primary = Green, secondary = Color(0xFFE99B55), background = Bg)) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            if (!logged) {
                Login { value -> storage.signIn(value); username = value.trim(); logged = true }
            } else {
                Column(Modifier.fillMaxSize()) {
                    when (page) {
                        0 -> Dashboard(username, records, place, { adding = true }, {
                            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            if (fine || coarse) place = locate(context) ?: "Не удалось получить координаты"
                            else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }, { page = 1 })
                        1 -> History(records) { id -> storage.deleteWorkout(id); records = storage.loadWorkouts() }
                        2 -> Statistics(records)
                        else -> Profile(username, place, { reminder(context) }) { storage.signOut(); logged = false }
                    }
                    NavigationBar(containerColor = Color.White) {
                        listOf("Главная", "История", "Прогресс", "Профиль").forEachIndexed { index, label ->
                            NavigationBarItem(selected = page == index, onClick = { page = index },
                                icon = { Text(listOf("⌂", "▤", "↗", "●")[index]) }, label = { Text(label) })
                        }
                    }
                }
            }
            if (adding) WorkoutDialog(place, { adding = false }) { title, location, exercises ->
                storage.saveWorkout(WorkoutEntry(System.currentTimeMillis(), title, System.currentTimeMillis(), location, exercises))
                records = storage.loadWorkouts()
                adding = false
            }
        }
    }
}

@Composable
private fun Login(onLogin: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center) {
        Text("WORKOUT", color = Green, fontWeight = FontWeight.Bold)
        Text("DIARY", color = Ink, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Black)
        Text("Твой прогресс — в твоих руках.", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(28.dp))
        OutlinedTextField(name, { name = it }, label = { Text("Имя пользователя") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Button(onClick = { onLogin(name) }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Начать") }
        Text("Учебная авторизация: профиль хранится локально.", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Dashboard(name: String, records: List<WorkoutEntry>, place: String, add: () -> Unit, geo: () -> Unit, history: () -> Unit) {
    val volume = records.sumOf { w -> w.exercises.sumOf { it.sets * it.reps * it.weight } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text("ТВОЙ ТРЕНИРОВОЧНЫЙ ДНЕВНИК", color = Green, fontWeight = FontWeight.Bold)
            Text("Привет, " + name + "!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Green), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.fillMaxWidth().padding(22.dp)) {
                    Text("ТВОЯ АКТИВНОСТЬ", color = Pale)
                    Text(records.size.toString(), style = MaterialTheme.typography.displayLarge, color = Color.White, fontWeight = FontWeight.Black)
                    Text("тренировок записано", color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text("Общий объём: " + volume.toInt() + " кг", color = Color.White)
                    Text("Упражнений: " + records.sumOf { it.exercises.size }, color = Pale)
                }
            }
        }
        item { Button(onClick = add, modifier = Modifier.fillMaxWidth().height(54.dp)) { Text("+  Записать тренировку") } }
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("Место тренировки", fontWeight = FontWeight.Bold); Text(place, color = Muted, style = MaterialTheme.typography.bodySmall) }
                    TextButton(onClick = geo) { Text("Определить") }
                }
            }
        }
        item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Последние тренировки", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); TextButton(onClick = history) { Text("Все") } } }
        if (records.isEmpty()) item { Empty("Пока нет тренировок", "Добавь первую запись, чтобы начать отслеживать прогресс.") }
        else items(records.take(3), key = { it.id }) { WorkoutCard(it) }
    }
}

@Composable
private fun History(records: List<WorkoutEntry>, delete: (Long) -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("История", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Все сохранённые тренировки", color = Muted)
        if (records.isEmpty()) Empty("История пуста", "Сохрани тренировку, чтобы она появилась здесь.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(records, key = { it.id }) { w ->
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(w.title, fontWeight = FontWeight.Bold); Text(date(w.date), color = Muted, style = MaterialTheme.typography.bodySmall) }
                            TextButton(onClick = { delete(w.id) }) { Text("Удалить") }
                        }
                        w.exercises.forEach { e -> Text("• " + e.name + ": " + e.sets + " × " + e.reps + " · " + e.weight + " кг") }
                        Text("⌖ " + w.location, color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun Statistics(records: List<WorkoutEntry>) {
    val exerciseCount = records.sumOf { it.exercises.size }
    val sets = records.sumOf { w -> w.exercises.sumOf { it.sets } }
    val volume = records.sumOf { w -> w.exercises.sumOf { it.sets * it.reps * it.weight } }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("Прогресс", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Твои результаты в цифрах", color = Muted)
        Spacer(Modifier.height(16.dp))
        Stat("Всего тренировок", records.size.toString(), "Записей в дневнике")
        Stat("Выполнено упражнений", exerciseCount.toString(), sets.toString() + " рабочих подходов")
        Stat("Общий объём нагрузки", volume.toInt().toString() + " кг", "Подходы × повторения × вес")
    }
}

@Composable
private fun Stat(title: String, value: String, note: String) {
    Card(Modifier.fillMaxWidth().padding(bottom = 12.dp), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(18.dp)) { Text(title, color = Muted); Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text(note, color = Muted) }
    }
}

@Composable
private fun Profile(name: String, place: String, setAlarm: () -> Unit, logout: () -> Unit) {
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) setAlarm()
        else android.widget.Toast.makeText(context, "Разрешите уведомления в настройках устройства.", android.widget.Toast.LENGTH_LONG).show()
    }
    val requestReminder = {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else setAlarm()
    }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("Профиль", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        Card(shape = RoundedCornerShape(18.dp)) {
            Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(Pale, CircleShape), contentAlignment = Alignment.Center) { Text(name.take(1).uppercase(), color = Green, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(12.dp))
                Column { Text(name, fontWeight = FontWeight.Bold); Text("Локальный профиль", color = Muted) }
            }
        }
        Spacer(Modifier.height(14.dp))
        Card(shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(18.dp)) {
                Text("Напоминания", fontWeight = FontWeight.Bold)
                Text("Ежедневное уведомление о тренировке", color = Muted)
                TextButton(onClick = { requestReminder() }) { Text("Настроить время") }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("Последнее местоположение", fontWeight = FontWeight.Bold)
        Text(place, color = Muted)
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = logout, modifier = Modifier.fillMaxWidth()) { Text("Выйти из профиля") }
    }
}

private class ExerciseDraft {
    var name by mutableStateOf("")
    var sets by mutableStateOf("3")
    var reps by mutableStateOf("10")
    var weight by mutableStateOf("0")
}

@Composable
private fun WorkoutDialog(place: String, dismiss: () -> Unit, save: (String, String, List<ExerciseEntry>) -> Unit) {
    var title by remember { mutableStateOf("Силовая тренировка") }
    var location by remember { mutableStateOf(if (place.startsWith("Местоположение")) "Не указано" else place) }
    val rows = remember { mutableStateListOf(ExerciseDraft()) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Новая тренировка") },
        text = {
            LazyColumn(Modifier.heightIn(max = 470.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                item {
                    OutlinedTextField(title, { title = it }, label = { Text("Название") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(location, { location = it }, label = { Text("Место") }, modifier = Modifier.fillMaxWidth())
                    Text("Упражнения", fontWeight = FontWeight.Bold)
                }
                items(rows) { row ->
                    Card(colors = CardDefaults.cardColors(containerColor = Bg)) {
                        Column(Modifier.padding(8.dp)) {
                            OutlinedTextField(row.name, { row.name = it }, label = { Text("Упражнение") }, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedTextField(row.sets, { row.sets = it }, label = { Text("Подходы") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                                OutlinedTextField(row.reps, { row.reps = it }, label = { Text("Повторы") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                                OutlinedTextField(row.weight, { row.weight = it }, label = { Text("Вес") }, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                            }
                        }
                    }
                }
                item { TextButton(onClick = { rows.add(ExerciseDraft()) }) { Text("+ Добавить упражнение") } }
            }
        },
        confirmButton = {
            Button(enabled = title.isNotBlank() && rows.any { it.name.isNotBlank() }, onClick = {
                val result = rows.filter { it.name.isNotBlank() }.map {
                    ExerciseEntry(it.name.trim(), it.sets.toIntOrNull()?.coerceAtLeast(1) ?: 1, it.reps.toIntOrNull()?.coerceAtLeast(1) ?: 1, it.weight.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0)
                }
                save(title.trim(), location.ifBlank { "Не указано" }, result)
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Отмена") } }
    )
}

@Composable
private fun WorkoutCard(w: WorkoutEntry) {
    Card(shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(w.title, fontWeight = FontWeight.Bold)
            Text(date(w.date), color = Muted, style = MaterialTheme.typography.bodySmall)
            Text(w.exercises.size.toString() + " упражнений · " + w.exercises.sumOf { it.sets } + " подходов", color = Green)
        }
    }
}

@Composable
private fun Empty(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("＋", color = Green, style = MaterialTheme.typography.displaySmall)
        Text(title, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

private fun date(value: Long) = SimpleDateFormat("d MMM yyyy, HH:mm", Locale("ru")).format(Date(value))

@Suppress("MissingPermission")
private fun locate(context: Context): String? {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val result = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).firstNotNullOfOrNull { provider ->
        runCatching { if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null }.getOrNull()
    } ?: return null
    return String.format(Locale.US, "%.5f, %.5f", result.latitude, result.longitude)
}

private fun reminder(context: Context) {
    val now = Calendar.getInstance()
    TimePickerDialog(context, { _, hour, minute ->
        val alarmTime = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        val intent = Intent(context, ReminderReceiver::class.java)
        val pending = android.app.PendingIntent.getBroadcast(context, 1001, intent, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.setRepeating(AlarmManager.RTC_WAKEUP, alarmTime.timeInMillis, AlarmManager.INTERVAL_DAY, pending)
        android.widget.Toast.makeText(context, "Напоминание установлено: " + "%02d:%02d".format(hour, minute), android.widget.Toast.LENGTH_LONG).show()
    }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true).show()
}
