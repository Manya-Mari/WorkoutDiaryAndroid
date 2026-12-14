package com.example.workoutdiaryandroid.data

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class ExerciseEntry(val name: String, val sets: Int, val reps: Int, val weight: Double)
data class WorkoutEntry(val id: Long, val title: String, val date: Long, val location: String, val exercises: List<ExerciseEntry>)

class WorkoutStorage(context: Context) {
    private val prefs = context.getSharedPreferences("workout_diary", Context.MODE_PRIVATE)

    fun isSignedIn(): Boolean = prefs.getBoolean("signed_in", false)
    fun userName(): String = prefs.getString("user_name", "") ?: ""

    fun register(name: String, password: String): Boolean {
        val normalized = name.trim().lowercase()
        if (normalized.isBlank() || prefs.contains("password_hash")) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPassword(password, salt)
        prefs.edit().putString("user_name", name.trim()).putString("account_name", normalized)
            .putString("password_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("password_hash", Base64.encodeToString(hash, Base64.NO_WRAP)).apply()
        return true
    }

    fun authenticate(name: String, password: String): Boolean {
        if (prefs.getString("account_name", null) != name.trim().lowercase()) return false
        return runCatching {
            val salt = Base64.decode(prefs.getString("password_salt", "") ?: "", Base64.NO_WRAP)
            val expected = Base64.decode(prefs.getString("password_hash", "") ?: "", Base64.NO_WRAP)
            MessageDigest.isEqual(expected, hashPassword(password, salt))
        }.getOrDefault(false)
    }

    fun signIn(name: String) { prefs.edit().putString("user_name", name.trim()).putBoolean("signed_in", true).apply() }
    fun signOut() { prefs.edit().putBoolean("signed_in", false).apply() }

    private fun hashPassword(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }

    fun loadWorkouts(): List<WorkoutEntry> {
        val raw = prefs.getString("workouts", "[]") ?: "[]"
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

    fun saveWorkout(workout: WorkoutEntry) {
        val all = loadWorkouts().filterNot { it.id == workout.id } + workout
        val array = JSONArray()
        all.sortedByDescending { it.date }.forEach { item ->
            val exercises = JSONArray()
            item.exercises.forEach { ex -> exercises.put(JSONObject().put("name", ex.name).put("sets", ex.sets).put("reps", ex.reps).put("weight", ex.weight)) }
            array.put(JSONObject().put("id", item.id).put("title", item.title).put("date", item.date).put("location", item.location).put("exercises", exercises))
        }
        prefs.edit().putString("workouts", array.toString()).apply()
    }

    fun deleteWorkout(id: Long) {
        val array = JSONArray()
        loadWorkouts().filterNot { it.id == id }.forEach { item ->
            val exercises = JSONArray()
            item.exercises.forEach { ex -> exercises.put(JSONObject().put("name", ex.name).put("sets", ex.sets).put("reps", ex.reps).put("weight", ex.weight)) }
            array.put(JSONObject().put("id", item.id).put("title", item.title).put("date", item.date).put("location", item.location).put("exercises", exercises))
        }
        prefs.edit().putString("workouts", array.toString()).apply()
    }
}
