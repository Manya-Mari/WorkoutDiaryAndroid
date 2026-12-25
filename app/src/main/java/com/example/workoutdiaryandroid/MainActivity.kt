package com.example.workoutdiaryandroid

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.os.Build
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationManagerCompat
import com.example.workoutdiaryandroid.data.*
import java.text.SimpleDateFormat
import java.util.*

private val Blue = Color(0xFF1769AA)
private val Sky = Color(0xFF58B8E8)
private val PaleBlue = Color(0xFFE5F4FC)
private val Ink = Color(0xFF142B3B)
private val Muted = Color(0xFF718596)
private val PageBg = Color(0xFFF3F8FC)

// Главная Activity приложения: запускает Compose-интерфейс.
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DiaryApp() }
    }
}

// Корневой composable: хранит состояние приложения и переключает основные экраны.
@Composable
private fun DiaryApp() {
    val context = LocalContext.current
    val storage = remember { WorkoutStorage(context) }
    var logged by remember { mutableStateOf(storage.isSignedIn()) }
    var username by remember { mutableStateOf(storage.userName()) }
    var records by remember { mutableStateOf(storage.loadWorkouts()) }
    var reminderTime by remember { mutableStateOf(storage.loadReminderTime()) }
    var tab by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("Адрес не определён") }
    // Запрашиваем разрешения на точную и приблизительную геолокацию средствами Android.
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) address = resolveAddress(context) ?: "Не удалось определить адрес"
        else address = "Доступ к геолокации не предоставлен"
    }
    MaterialTheme(colorScheme = lightColorScheme(primary = Blue, secondary = Sky, background = PageBg, surface = Color.White, onSurface = Ink)) {
        Surface(Modifier.fillMaxSize(), color = PageBg) {
            if (!logged) {
                AuthScreen(
                    register = { name, password ->
                        val ok = storage.register(name, password)
                        if (ok) { storage.signIn(name); username = name.trim(); logged = true; records = storage.loadWorkouts(); reminderTime = storage.loadReminderTime() }
                        ok
                    },
                    login = { name, password ->
                        val ok = storage.authenticate(name, password)
                        if (ok) { storage.signIn(name); username = name.trim(); logged = true; records = storage.loadWorkouts() }
                        ok
                    }
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    when (tab) {
                        0 -> HistoryScreen(username, records, address, { adding = true }, {
                            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            if (fine || coarse) address = resolveAddress(context) ?: "Не удалось определить адрес"
                            else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }, { id -> storage.deleteWorkout(id); records = storage.loadWorkouts() }, modifier = Modifier.weight(1f))
                        1 -> ProgressScreen(records, modifier = Modifier.weight(1f))
                        else -> SettingsScreen(username, reminderTime, {
                            configureReminder(context) { hour, minute ->
                                storage.saveReminderTime(hour, minute)
                                reminderTime = hour to minute
                            }
                        }, { storage.signOut(); logged = false }, modifier = Modifier.weight(1f))
                    }
                    NavigationBar(containerColor = Color.White, contentColor = Blue) {
                        NavigationBarItem(tab == 0, { tab = 0 }, icon = { Icon(Icons.Filled.History, contentDescription = "История") }, label = { Text("История") }, colors = NavigationBarItemDefaults.colors(selectedIconColor = Blue, selectedTextColor = Blue, indicatorColor = PaleBlue, unselectedIconColor = Muted, unselectedTextColor = Muted))
                        NavigationBarItem(tab == 1, { tab = 1 }, icon = { Icon(Icons.Filled.TrendingUp, contentDescription = "Прогресс") }, label = { Text("Прогресс") }, colors = NavigationBarItemDefaults.colors(selectedIconColor = Blue, selectedTextColor = Blue, indicatorColor = PaleBlue, unselectedIconColor = Muted, unselectedTextColor = Muted))
                        NavigationBarItem(tab == 2, { tab = 2 }, icon = { Icon(Icons.Filled.Settings, contentDescription = "Настройки") }, label = { Text("Настройки") }, colors = NavigationBarItemDefaults.colors(selectedIconColor = Blue, selectedTextColor = Blue, indicatorColor = PaleBlue, unselectedIconColor = Muted, unselectedTextColor = Muted))
                    }
                }
            }
            if (adding) WorkoutDialog(address, { adding = false }) { title, place, exercises ->
                storage.saveWorkout(WorkoutEntry(System.currentTimeMillis(), title, System.currentTimeMillis(), place, exercises))
                records = storage.loadWorkouts()
                adding = false
            }
        }
    }
}

// Экран регистрации и входа. Проверку учётных данных выполняет WorkoutStorage.
@Composable
private fun AuthScreen(register: (String, String) -> Boolean, login: (String, String) -> Boolean) {
    var isRegister by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(26.dp), verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(62.dp).background(Blue, RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
            Text("WD", color = Color.White, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.height(22.dp))
        Text("WORKOUT DIARY", color = Blue, fontWeight = FontWeight.ExtraBold)
        Text(if (isRegister) "Создай аккаунт" else "С возвращением", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Записывай тренировки и следи за прогрессом.", color = Muted)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(name, { name = it; error = "" }, label = { Text("Имя пользователя") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(password, { password = it; error = "" }, label = { Text("Пароль") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
        if (isRegister) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(confirm, { confirm = it; error = "" }, label = { Text("Повтори пароль") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(14.dp))
        Button(onClick = {
            error = when {
                name.isBlank() -> "Введи имя пользователя."
                password.length < 6 -> "Пароль должен содержать не менее 6 символов."
                isRegister && password != confirm -> "Пароли не совпадают."
                isRegister && !register(name.trim(), password) -> "Аккаунт с таким именем уже существует."
                !isRegister && !login(name.trim(), password) -> "Неверное имя пользователя или пароль."
                else -> ""
            }
        }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) {
            Text(if (isRegister) "Зарегистрироваться" else "Войти")
        }
        TextButton(onClick = { isRegister = !isRegister; error = ""; confirm = "" }, modifier = Modifier.fillMaxWidth()) {
            Text(if (isRegister) "Уже есть аккаунт? Войти" else "Нет аккаунта? Зарегистрироваться")
        }
        Text("Аккаунт хранится локально на этом устройстве.", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

// Экран истории: показывает сохранённые занятия, позволяет добавить, удалить и определить место.
@Composable
private fun HistoryScreen(username: String, records: List<WorkoutEntry>, address: String, add: () -> Unit, locate: () -> Unit, delete: (Long) -> Unit, modifier: Modifier = Modifier) {
    val volume = records.sumOf { w -> w.exercises.sumOf { it.sets * it.reps * it.weight } }
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("ИСТОРИЯ ТРЕНИРОВОК", color = Blue, fontWeight = FontWeight.Bold)
            Text("Твои занятия", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Привет, " + username + "! Здесь собраны все сохранённые тренировки.", color = Muted)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Blue), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("ТВОЯ АКТИВНОСТЬ", color = PaleBlue)
                    Text(records.size.toString(), style = MaterialTheme.typography.displayLarge, color = Color.White, fontWeight = FontWeight.Black)
                    Text("тренировок в дневнике", color = Color.White)
                    Spacer(Modifier.height(10.dp))
                    Text("Объём нагрузки: " + volume.toInt() + " кг", color = Color.White)
                    Text("Упражнений: " + records.sumOf { it.exercises.size }, color = PaleBlue)
                }
            }
        }
        item { Button(onClick = add, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("+  Записать тренировку") } }
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Место тренировки", fontWeight = FontWeight.Bold)
                        Text(address, color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = locate) { Text("Определить") }
                }
            }
        }
        item { Text("Все тренировки", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        if (records.isEmpty()) item { EmptyState("История пока пуста", "Добавь первую тренировку — она появится здесь.") }
        else items(records, key = { it.id }) { w ->
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(w.title, fontWeight = FontWeight.Bold)
                            Text(formatDate(w.date), color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { delete(w.id) }) { Text("Удалить") }
                    }
                    w.exercises.forEach { e -> Text("• " + e.name + ": " + e.sets + " × " + e.reps + " · " + e.weight + " кг") }
                    Text("⌖  " + w.location, color = Blue, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

// Экран статистики: рассчитывает показатели по уже сохранённым тренировкам.
@Composable
private fun ProgressScreen(records: List<WorkoutEntry>, modifier: Modifier = Modifier) {
    val count = records.sumOf { it.exercises.size }
    val sets = records.sumOf { w -> w.exercises.sumOf { it.sets } }
    val volume = records.sumOf { w -> w.exercises.sumOf { it.sets * it.reps * it.weight } }
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("АНАЛИЗ РЕЗУЛЬТАТОВ", color = Blue, fontWeight = FontWeight.Bold)
            Text("Прогресс", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Статистика и краткие итоги твоих тренировок.", color = Muted)
        }
        item { MetricCard("Всего тренировок", records.size.toString(), "Сохранено в истории") }
        item { MetricCard("Упражнения", count.toString(), sets.toString() + " рабочих подходов") }
        item { MetricCard("Общий объём", volume.toInt().toString() + " кг", "Подходы × повторы × вес") }
        item { MetricCard("Последняя тренировка", records.firstOrNull()?.let { formatDate(it.date) } ?: "Пока нет", "Дата последней записи") }
        item { Text("Последние занятия", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        if (records.isEmpty()) item { EmptyState("Нет данных для статистики", "Запиши тренировку, чтобы увидеть показатели.") }
        else items(records.take(5), key = { it.id }) { w ->
            Card(shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(w.title, fontWeight = FontWeight.Bold)
                        Text(formatDate(w.date), color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(w.exercises.size.toString() + " упр.", color = Blue, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, hint: String) {
    Card(shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text(title, color = Muted)
            Text(value, color = Blue, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(hint, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

// Экран настроек аккаунта и ежедневного напоминания.
@Composable
private fun SettingsScreen(username: String, reminderTime: Pair<Int, Int>?, onReminder: () -> Unit, onLogout: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onReminder()
        else android.widget.Toast.makeText(context, "Разреши уведомления в настройках устройства.", android.widget.Toast.LENGTH_LONG).show()
    }
    Column(modifier.fillMaxWidth().padding(18.dp)) {
        Text("НАСТРОЙКИ", color = Blue, fontWeight = FontWeight.Bold)
        Text("Профиль и уведомления", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Card(shape = RoundedCornerShape(20.dp)) {
            Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(54.dp).background(PaleBlue, CircleShape), contentAlignment = Alignment.Center) {
                    Text(username.take(1).uppercase(), color = Blue, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(username, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Локальный аккаунт", color = Muted)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Card(shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("Уведомления", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text("Выбери время ежедневного напоминания о тренировке.", color = Muted)
                Spacer(Modifier.height(8.dp))
                Text(
                    reminderTime?.let { "Напоминание включено: %02d:%02d".format(it.first, it.second) } ?: "Напоминание пока не настроено",
                    color = if (reminderTime == null) Muted else Blue,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else onReminder()
                }) { Text("Настроить напоминание") }
            }
        }
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text("Выйти из аккаунта") }
    }
}

private class ExerciseDraft {
    var name by mutableStateOf("")
    var sets by mutableStateOf("3")
    var reps by mutableStateOf("10")
    var weight by mutableStateOf("0")
}

// Диалог создания тренировки и ввода параметров каждого упражнения.
@Composable
private fun WorkoutDialog(address: String, onDismiss: () -> Unit, onSave: (String, String, List<ExerciseEntry>) -> Unit) {
    var title by remember { mutableStateOf("Силовая тренировка") }
    var place by remember { mutableStateOf(address) }
    val exercises = remember { mutableStateListOf(ExerciseDraft()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая тренировка") },
        text = {
            LazyColumn(Modifier.heightIn(max = 470.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                item {
                    OutlinedTextField(title, { title = it }, label = { Text("Название") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(place, { place = it }, label = { Text("Адрес / место") }, modifier = Modifier.fillMaxWidth())
                    Text("Упражнения", fontWeight = FontWeight.Bold)
                }
                items(exercises) { row ->
                    Card(colors = CardDefaults.cardColors(containerColor = PageBg)) {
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
                item { TextButton(onClick = { exercises.add(ExerciseDraft()) }) { Text("+ Добавить упражнение") } }
            }
        },
        confirmButton = {
            Button(enabled = title.isNotBlank() && exercises.any { it.name.isNotBlank() }, onClick = {
                val parsed = exercises.filter { it.name.isNotBlank() }.map {
                    ExerciseEntry(it.name.trim(), it.sets.toIntOrNull()?.coerceAtLeast(1) ?: 1, it.reps.toIntOrNull()?.coerceAtLeast(1) ?: 1, it.weight.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0)
                }
                onSave(title.trim(), place.ifBlank { "Адрес не указан" }, parsed)
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("＋", color = Sky, style = MaterialTheme.typography.displaySmall)
        Text(title, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

// Преобразует время тренировки в дату и время для отображения в интерфейсе.
private fun formatDate(value: Long): String = SimpleDateFormat("d MMM yyyy, HH:mm", Locale("ru")).format(Date(value))

// Получает последнее известное местоположение и пытается преобразовать координаты в адрес.
// Вызывается после проверки разрешения на геолокацию.
@Suppress("MissingPermission", "DEPRECATION")
private fun resolveAddress(context: Context): String? {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val location = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstNotNullOfOrNull { provider ->
        runCatching { if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null }.getOrNull()
    } ?: return null
    if (!Geocoder.isPresent()) return "Адресный сервис недоступен"
    return runCatching {
        Geocoder(context, Locale.getDefault()).getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()?.getAddressLine(0)
    }.getOrNull()
}

// Показывает выбор времени и регистрирует ежедневное неточное событие через AlarmManager.
private fun configureReminder(context: Context, onTimeSelected: (Int, Int) -> Unit) {
    val now = Calendar.getInstance()
    TimePickerDialog(context, { _, hour, minute ->
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            android.widget.Toast.makeText(context, "Уведомления отключены для приложения. Разреши их в настройках Android.", android.widget.Toast.LENGTH_LONG).show()
            return@TimePickerDialog
        }
        val alarmTime = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        val intent = Intent(context, ReminderReceiver::class.java)
        val requestCode = context.getSharedPreferences("workout_diary", Context.MODE_PRIVATE)
            .getString("signed_account", "default").orEmpty().hashCode()
        // PendingIntent позволяет Android вызвать ReminderReceiver в запланированное время.
        val pending = android.app.PendingIntent.getBroadcast(
            context, requestCode, intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // Повторение ежедневное, но система может немного сдвигать время доставки ради экономии энергии.
        alarm.setInexactRepeating(AlarmManager.RTC_WAKEUP, alarmTime.timeInMillis, AlarmManager.INTERVAL_DAY, pending)
        onTimeSelected(hour, minute)
        android.widget.Toast.makeText(context, "Ежедневное напоминание установлено: %02d:%02d".format(hour, minute), android.widget.Toast.LENGTH_LONG).show()
    }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true).show()
}
