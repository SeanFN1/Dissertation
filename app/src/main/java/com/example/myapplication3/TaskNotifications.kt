package com.example.dissertationapplication

import android.Manifest
import android.R
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.annotation.RequiresPermission
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class TaskReminderReceiver : BroadcastReceiver() {
    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(TaskNotificationScheduler.EXTRA_TASK_ID) ?: return
        val taskName = intent.getStringExtra(TaskNotificationScheduler.EXTRA_TASK_NAME) ?: "Task Reminder"
        val taskDue = intent.getStringExtra(TaskNotificationScheduler.EXTRA_TASK_DUE) ?: "today"

        val notification = NotificationCompat.Builder(context, TaskNotificationScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_dialog_info)
            .setContentTitle("Task due: $taskName")
            .setContentText("Due on $taskDue")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(taskId.hashCode(), notification)
    }
}

object TaskNotificationScheduler {
    const val CHANNEL_ID = "task_reminders_channel"
    const val CHANNEL_NAME = "Task Reminders"

    const val EXTRA_TASK_ID = "extra_task_id"
    const val EXTRA_TASK_NAME = "extra_task_name"
    const val EXTRA_TASK_DUE = "extra_task_due"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Automatic reminders for task due dates"
            }
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun scheduleReminder(context: Context, task: userTasks) {
        val dueDate = try {
            LocalDate.parse(task.taskDue)
        } catch (_: Exception) {
            null
        } ?: return

        if (task.taskArchived == "yes" || task.taskComplete == "yes") return

        val triggerAtMillis = LocalDateTime
            .of(dueDate.year, dueDate.monthValue, dueDate.dayOfMonth, 9, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        if (triggerAtMillis <= System.currentTimeMillis()) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = reminderPendingIntent(context, task.id, task.taskName, task.taskDue)

        try {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } catch (_: SecurityException) {
            // Fallback when exact alarms are not allowed on device settings.
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    fun cancelReminder(context: Context, taskId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = reminderPendingIntent(context, taskId, "", "")
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun rescheduleAll(context: Context, tasks: List<userTasks>) {
        tasks.forEach { task ->
            cancelReminder(context, task.id)
            scheduleReminder(context, task)
        }
    }

    private fun reminderPendingIntent(
        context: Context,
        taskId: String,
        taskName: String,
        taskDue: String
    ): PendingIntent {
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TASK_NAME, taskName)
            putExtra(EXTRA_TASK_DUE, taskDue)
        }
        return PendingIntent.getBroadcast(
            context,
            taskId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
