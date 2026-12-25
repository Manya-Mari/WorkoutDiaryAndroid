package com.example.workoutdiaryandroid

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

// Системный получатель события, которое ранее запланировал AlarmManager.
class ReminderReceiver : BroadcastReceiver() {
    // Вызывается Android при наступлении времени напоминания.
    override fun onReceive(context: Context, intent: Intent?) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // На Android 8.0 и новее уведомления должны относиться к каналу.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Напоминания о тренировках", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        // Собираем системное уведомление с заголовком и текстом напоминания.
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Время тренироваться!")
            .setContentText("Открой дневник и запиши свою тренировку.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        // Передаём готовое уведомление системному менеджеру уведомлений Android.
        runCatching { NotificationManagerCompat.from(context).notify(1001, notification) }
    }

    companion object {
        const val CHANNEL_ID = "workout_reminders"
    }
}
