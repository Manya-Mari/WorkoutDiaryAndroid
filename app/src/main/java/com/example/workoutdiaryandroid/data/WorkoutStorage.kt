package com.example.workoutdiaryandroid.data

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

// Модель одного упражнения: название, количество подходов и повторений, рабочий вес.
data class ExerciseEntry(val name: String, val sets: Int, val reps: Int, val weight: Double)
// Модель тренировки: идентификатор, название, дата, место и список упражнений.
data class WorkoutEntry(val id: Long, val title: String, val date: Long, val location: String, val exercises: List<ExerciseEntry>)

// Отвечает за локальное хранение аккаунтов, настроек и тренировок в SharedPreferences.
class WorkoutStorage(context: Context) {
    private val prefs = context.getSharedPreferences("workout_diary", Context.MODE_PRIVATE)

    init {
        migrateLegacyAccount()
    }

    private fun normalize(name: String) = name.trim().lowercase()
    private fun accountKey(name: String, field: String) = "account_${normalize(name)}_$field"
    private fun workoutsKey(name: String) = "workouts_${normalize(name)}"
    private fun reminderHourKey(name: String) = "reminder_${normalize(name)}_hour"
    private fun reminderMinuteKey(name: String) = "reminder_${normalize(name)}_minute"

    // Переносит данные старого формата в ключи, привязанные к конкретному аккаунту.
    private fun migrateLegacyAccount() {
        val legacyName = prefs.getString("account_name", null) ?: return
        if (legacyName.isBlank() || !prefs.contains("password_hash")) return
        val hashKey = accountKey(legacyName, "password_hash")
        if (!prefs.contains(hashKey)) {
            prefs.edit()
                .putString(accountKey(legacyName, "user_name"), prefs.getString("user_name", legacyName))
                .putString(hashKey, prefs.getString("password_hash", ""))
                .putString(accountKey(legacyName, "password_salt"), prefs.getString("password_salt", ""))
                .apply()
        }
        val oldWorkouts = prefs.getString("workouts", null)
        val newWorkoutsKey = workoutsKey(legacyName)
        if (oldWorkouts != null && !prefs.contains(newWorkoutsKey)) {
            prefs.edit().putString(newWorkoutsKey, oldWorkouts).apply()
        }
    }

    fun isSignedIn(): Boolean = prefs.getBoolean("signed_in", false) &&
        prefs.getString("signed_account", null) != null

    fun userName(): String = prefs.getString("signed_user_name", "") ?: ""

    // Создаёт аккаунт: генерирует соль и сохраняет не исходный пароль, а его PBKDF2-хеш.
    fun register(name: String, password: String): Boolean {
        val cleanName = name.trim()
        val normalized = normalize(cleanName)
        if (normalized.isBlank() || password.length < 6) return false
        val hashKey = accountKey(normalized, "password_hash")
        if (prefs.contains(hashKey)) return false

        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPassword(password, salt)
        prefs.edit()
            .putString(accountKey(normalized, "user_name"), cleanName)
            .putString(hashKey, Base64.encodeToString(hash, Base64.NO_WRAP))
            .putString(accountKey(normalized, "password_salt"), Base64.encodeToString(salt, Base64.NO_WRAP))
            .apply()
        return true
    }

    // Проверяет пароль, повторно вычисляя хеш с сохранённой солью.
    fun authenticate(name: String, password: String): Boolean {
        val normalized = normalize(name)
        val storedHash = prefs.getString(accountKey(normalized, "password_hash"), null) ?: return false
        return runCatching {
            val salt = Base64.decode(prefs.getString(accountKey(normalized, "password_salt"), "") ?: "", Base64.NO_WRAP)
            val expected = Base64.decode(storedHash, Base64.NO_WRAP)
            MessageDigest.isEqual(expected, hashPassword(password, salt))
        }.getOrDefault(false)
    }

    // Запоминает, какой локальный аккаунт сейчас используется.
    fun signIn(name: String) {
        val normalized = normalize(name)
        val displayName = prefs.getString(accountKey(normalized, "user_name"), name.trim()) ?: name.trim()
        prefs.edit()
            .putString("signed_account", normalized)
            .putString("signed_user_name", displayName)
            .putBoolean("signed_in", true)
            .apply()
    }

    // Завершает текущую сессию, не удаляя сохранённые данные аккаунта.
    fun signOut() {
        prefs.edit().putBoolean("signed_in", false).remove("signed_account").remove("signed_user_name").apply()
    }

    private fun currentAccount(): String = prefs.getString("signed_account", null)
        ?: prefs.getString("account_name", null)
        ?: ""

    // Сохраняет выбранное время напоминания отдельно для текущего аккаунта.
    fun saveReminderTime(hour: Int, minute: Int) {
        val account = currentAccount()
        if (account.isBlank()) return
        prefs.edit().putInt(reminderHourKey(account), hour).putInt(reminderMinuteKey(account), minute).apply()
    }

    fun loadReminderTime(): Pair<Int, Int>? {
        val account = currentAccount()
        if (account.isBlank() || !prefs.contains(reminderHourKey(account)) || !prefs.contains(reminderMinuteKey(account))) return null
        return prefs.getInt(reminderHourKey(account), 0) to prefs.getInt(reminderMinuteKey(account), 0)
    }

    // Получает криптографический хеш пароля с помощью PBKDF2 и случайной соли.
    private fun hashPassword(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }

    // Читает JSON из SharedPreferences и восстанавливает список тренировок.
    fun loadWorkouts(): List<WorkoutEntry> {
        val key = workoutsKey(currentAccount())
        val raw = prefs.getString(key, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    val exercisesJson = item.optJSONArray("exercises") ?: JSONArray()
                    val exercises = buildList {
                        for (j in 0 until exercisesJson.length()) {
                            val ex = exercisesJson.getJSONObject(j)
                            add(ExerciseEntry(ex.optString("name"), ex.optInt("sets", 3), ex.optInt("reps", 10), ex.optDouble("weight", 0.0)))
                        }
                    }
                    add(WorkoutEntry(item.optLong("id"), item.optString("title"), item.optLong("date"), item.optString("location", "Адрес не указан"), exercises))
                }
            }.sortedByDescending { it.date }
        }.getOrDefault(emptyList())
    }

    // Добавляет тренировку или заменяет запись с таким же идентификатором.
    fun saveWorkout(workout: WorkoutEntry) {
        val all = loadWorkouts().filterNot { it.id == workout.id } + workout
        saveWorkoutList(all)
    }

    // Удаляет тренировку по её уникальному идентификатору.
    fun deleteWorkout(id: Long) {
        saveWorkoutList(loadWorkouts().filterNot { it.id == id })
    }

    // Преобразует модели тренировок в JSON и сохраняет их для текущего аккаунта.
    private fun saveWorkoutList(workouts: List<WorkoutEntry>) {
        val array = JSONArray()
        workouts.sortedByDescending { it.date }.forEach { item ->
            val exercises = JSONArray()
            item.exercises.forEach { ex ->
                exercises.put(JSONObject().put("name", ex.name).put("sets", ex.sets).put("reps", ex.reps).put("weight", ex.weight))
            }
            array.put(JSONObject().put("id", item.id).put("title", item.title).put("date", item.date).put("location", item.location).put("exercises", exercises))
        }
        prefs.edit().putString(workoutsKey(currentAccount()), array.toString()).apply()
    }
}
