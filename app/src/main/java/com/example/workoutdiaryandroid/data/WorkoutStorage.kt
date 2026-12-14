package com.example.workoutdiaryandroid.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ExerciseEntry(
    val name: String,
    val sets: Int,
    val reps: Int,
    val weight: Double
)

data class WorkoutEntry(
    val id: Long,
    val title: String,
    val date: Long,
    val location: String,
    val exercises: List<ExerciseEntry>
)

class WorkoutStorage(context: Context) {
    private val prefs = context.getSharedPreferences("workout_diary", Context.MODE_PRIVATE)

    fun isSignedIn(): Boolean = prefs.getBoolean("signed_in", false)
    fun userName(): String = prefs.getString("user_name", "") ?: ""
    fun signIn(name: String) {
        prefs.edit().putString("user_name", name.trim()).putBoolean("signed_in", true).apply()
    }
    fun signOut() {
        prefs.edit().putBoolean("signed_in", false).apply()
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
                            add(ExerciseEntry(
                                ex.optString("name"),
                                ex.optInt("sets", 3),
                                ex.optInt("reps", 10),
                                ex.optDouble("weight", 0.0)
                            ))
                        }
                    }
                    add(WorkoutEntry(
                        item.optLong("id"),
                        item.optString("title"),
                        item.optLong("date"),
                        item.optString("location", "Не указано"),
                        exercises
                    ))
                }
            }.sortedByDescending { it.date }
        }.getOrDefault(emptyList())
    }

    fun saveWorkout(workout: WorkoutEntry) {
        val all = loadWorkouts().filterNot { it.id == workout.id } + workout
        val array = JSONArray()
        all.sortedByDescending { it.date }.forEach { item ->
            val exercises = JSONArray()
            item.exercises.forEach { ex ->
                exercises.put(JSONObject().put("name", ex.name).put("sets", ex.sets)
                    .put("reps", ex.reps).put("weight", ex.weight))
            }
            array.put(JSONObject().put("id", item.id).put("title", item.title)
                .put("date", item.date).put("location", item.location)
                .put("exercises", exercises))
        }
        prefs.edit().putString("workouts", array.toString()).apply()
    }

    fun deleteWorkout(id: Long) {
        val array = JSONArray()
        loadWorkouts().filterNot { it.id == id }.forEach { item ->
            val exercises = JSONArray()
            item.exercises.forEach { ex ->
                exercises.put(JSONObject().put("name", ex.name).put("sets", ex.sets)
                    .put("reps", ex.reps).put("weight", ex.weight))
            }
            array.put(JSONObject().put("id", item.id).put("title", item.title)
                .put("date", item.date).put("location", item.location)
                .put("exercises", exercises))
        }
        prefs.edit().putString("workouts", array.toString()).apply()
    }
}
