package com.example.sports

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import org.json.JSONArray
import org.json.JSONObject

data class SavedMatchReminder(
    val matchId: String,
    val title: String,
    val competition: String,
    val startTimeEpochMs: Long,
    val triggerAtMs: Long,
)

/**
 * Manages cancellable local match reminders stored in SharedPreferences and scheduled via AlarmManager.
 */
class MatchReminderManager(private val context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun listSaved(): List<SavedMatchReminder> {
        val raw = prefs.getString(KEY_REMINDERS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val matchId = obj.optString("matchId", "")
                    if (matchId.isBlank()) continue
                    add(
                        SavedMatchReminder(
                            matchId = matchId,
                            title = obj.optString("title", "Match"),
                            competition = obj.optString("competition", ""),
                            startTimeEpochMs = obj.optLong("startTimeEpochMs", 0L),
                            triggerAtMs = obj.optLong("triggerAtMs", 0L),
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun savedIds(): Set<String> = listSaved().map { it.matchId }.toSet()

    fun scheduleReminder(item: ResolvedMatchItem, nowMs: Long = System.currentTimeMillis()): Boolean {
        val triggerAt = SportsMatchCentreLogic.computeReminderTriggerMs(item.fixture.startTimeEpochMs, nowMs)
            ?: return false
        val reminder = SavedMatchReminder(
            matchId = item.fixture.id.ifBlank { item.displayTitle },
            title = item.displayTitle,
            competition = item.fixture.competition,
            startTimeEpochMs = item.fixture.startTimeEpochMs,
            triggerAtMs = triggerAt,
        )
        val updated = listSaved().filterNot { it.matchId == reminder.matchId } + reminder
        persist(updated)
        scheduleAlarm(reminder)
        return true
    }

    fun cancelReminder(matchId: String) {
        val updated = listSaved().filterNot { it.matchId == matchId }
        persist(updated)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildPendingIntent(matchId, "", "", 0L))
    }

    fun rescheduleAllAfterBoot(nowMs: Long = System.currentTimeMillis()) {
        val valid = listSaved().filter { it.startTimeEpochMs > nowMs }
        persist(valid)
        valid.forEach { reminder ->
            val nextTrigger = SportsMatchCentreLogic.computeReminderTriggerMs(reminder.startTimeEpochMs, nowMs)
            if (nextTrigger != null) {
                scheduleAlarm(reminder.copy(triggerAtMs = nextTrigger))
            }
        }
    }

    private fun persist(items: List<SavedMatchReminder>) {
        val arr = JSONArray()
        items.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("matchId", r.matchId)
                    put("title", r.title)
                    put("competition", r.competition)
                    put("startTimeEpochMs", r.startTimeEpochMs)
                    put("triggerAtMs", r.triggerAtMs)
                }
            )
        }
        prefs.edit().putString(KEY_REMINDERS, arr.toString()).apply()
    }

    private fun scheduleAlarm(reminder: SavedMatchReminder) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildPendingIntent(
            matchId = reminder.matchId,
            title = reminder.title,
            competition = reminder.competition,
            startTimeEpochMs = reminder.startTimeEpochMs,
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAtMs, pi)
        }
    }

    private fun buildPendingIntent(
        matchId: String,
        title: String,
        competition: String,
        startTimeEpochMs: Long,
    ): PendingIntent {
        val intent = Intent(context, MatchReminderReceiver::class.java).apply {
            putExtra(EXTRA_MATCH_ID, matchId)
            putExtra(EXTRA_MATCH_TITLE, title)
            putExtra(EXTRA_MATCH_COMPETITION, competition)
            putExtra(EXTRA_START_MS, startTimeEpochMs)
        }
        val requestCode = matchId.hashCode() and 0x7FFFFFFF
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    companion object {
        const val CHANNEL_ID = "cinetra_match_reminders"
        const val CHANNEL_NAME = "Match Reminders"
        const val EXTRA_MATCH_ID = "match_id"
        const val EXTRA_MATCH_TITLE = "match_title"
        const val EXTRA_MATCH_COMPETITION = "match_competition"
        const val EXTRA_START_MS = "match_start_ms"
        private const val PREFS_NAME = "cinetra_match_reminders"
        private const val KEY_REMINDERS = "reminders_json"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply {
                        description = "Reminders before upcoming Live Sports matches (Asia/Dhaka)."
                        enableVibration(true)
                    }
                )
            }
        }
    }
}

class MatchReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val matchId = intent.getStringExtra(MatchReminderManager.EXTRA_MATCH_ID).orEmpty()
        val title = intent.getStringExtra(MatchReminderManager.EXTRA_MATCH_TITLE).orEmpty().ifBlank { "Match starting soon" }
        val competition = intent.getStringExtra(MatchReminderManager.EXTRA_MATCH_COMPETITION).orEmpty()
        val startMs = intent.getLongExtra(MatchReminderManager.EXTRA_START_MS, 0L)
        if (matchId.isBlank()) return

        MatchReminderManager.ensureChannel(context)
        val timeLabel = SportsMatchCentreLogic.formatDhakaTime(startMs)
        val body = buildString {
            if (competition.isNotBlank()) append(competition).append(" • ")
            append("Starts at ").append(timeLabel)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            matchId.hashCode() and 0x7FFFFFFF,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, MatchReminderManager.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(8200 + (matchId.hashCode() and 0x3FF), notification)

        // Clean up fired reminder
        MatchReminderManager(context).cancelReminder(matchId)
    }
}

class MatchReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            MatchReminderManager(context).rescheduleAllAfterBoot()
        }
    }
}
