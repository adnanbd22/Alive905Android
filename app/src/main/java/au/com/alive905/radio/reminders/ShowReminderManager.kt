package au.com.alive905.radio.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import au.com.alive905.radio.data.ProgramCatalogItem
import au.com.alive905.radio.data.ScheduleMatcher
import au.com.alive905.radio.data.ShowScheduleSlot
import au.com.alive905.radio.security.PermissionGuard
import org.json.JSONArray
import org.json.JSONObject

object ShowReminderManager {

    private const val PREFS_NAME = "alive905_reminders"
    private const val KEY_REMINDERS_JSON = "scheduled_reminders_json"
    const val LEAD_MINUTES = 10L
    const val EXTRA_SHOW_ID = "extra_show_id"
    const val EXTRA_SHOW_NAME = "extra_show_name"
    const val EXTRA_START_TIME = "extra_start_time"

    fun scheduleReminderForProgram(context: Context, program: ProgramCatalogItem): Long? {
        if (!PermissionGuard.hasNotificationPermission(context)) return null
        if (program.id.isBlank() || program.scheduleSlots.isEmpty()) return null
        saveProgramReminderSpec(context, program)
        return scheduleNextAlarmFromSlots(
            context = context,
            showId = program.id,
            showName = program.name,
            slots = program.scheduleSlots
        )
    }

    fun rescheduleSavedReminder(context: Context, showId: String): Long? {
        if (!PermissionGuard.hasNotificationPermission(context)) return null
        val spec = loadSavedReminderSpec(context, showId) ?: return null
        return scheduleNextAlarmFromSlots(
            context = context,
            showId = spec.id,
            showName = spec.name,
            slots = spec.scheduleSlots
        )
    }

    fun rescheduleAllSavedReminders(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = runCatching { JSONObject(prefs.getString(KEY_REMINDERS_JSON, "{}") ?: "{}") }
            .getOrNull() ?: return
        val keys = root.keys()
        while (keys.hasNext()) {
            val showId = keys.next()
            rescheduleSavedReminder(context, showId)
        }
    }

    fun cancelReminder(context: Context, showId: String) {
        removeProgramReminderSpec(context, showId)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildPendingIntent(context, showId, "", "")
        alarmManager.cancel(pi)
        pi.cancel()
    }

    private fun scheduleNextAlarmFromSlots(
        context: Context,
        showId: String,
        showName: String,
        slots: List<ShowScheduleSlot>
    ): Long? {
        val nextSlotAndTrigger = slots.mapNotNull { slot ->
            val triggerAt = ScheduleMatcher.nextWeeklyTriggerEpochMs(
                dayName = slot.day,
                startTime = slot.startTime,
                leadMinutes = LEAD_MINUTES
            ) ?: return@mapNotNull null
            slot to triggerAt
        }.minByOrNull { it.second } ?: return null

        val slot = nextSlotAndTrigger.first
        val triggerAtMs = nextSlotAndTrigger.second
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return null
        val displayTime = ScheduleMatcher.formatTo12HourTime(slot.startTime).ifBlank { slot.startTime }
        val pi = buildPendingIntent(context, showId, showName, displayTime)
        try {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        } catch (_: Throwable) {
            return null
        }
        return triggerAtMs
    }

    private fun buildPendingIntent(
        context: Context,
        showId: String,
        showName: String,
        startTimeLabel: String
    ): PendingIntent {
        val intent = Intent(context, ShowReminderReceiver::class.java).apply {
            action = "au.com.alive905.radio.ACTION_SHOW_REMINDER"
            putExtra(EXTRA_SHOW_ID, showId)
            putExtra(EXTRA_SHOW_NAME, showName)
            putExtra(EXTRA_START_TIME, startTimeLabel)
        }
        val requestCode = showId.hashCode() and 0x7FFFFFFF
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun saveProgramReminderSpec(context: Context, program: ProgramCatalogItem) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = runCatching { JSONObject(prefs.getString(KEY_REMINDERS_JSON, "{}") ?: "{}") }
            .getOrElse { JSONObject() }
        val slotsArr = JSONArray()
        program.scheduleSlots.forEach { slot ->
            slotsArr.put(
                JSONObject().apply {
                    put("day", slot.day)
                    put("startTime", slot.startTime)
                    put("endTime", slot.endTime)
                }
            )
        }
        root.put(
            program.id,
            JSONObject().apply {
                put("id", program.id)
                put("name", program.name)
                put("slots", slotsArr)
            }
        )
        prefs.edit { putString(KEY_REMINDERS_JSON, root.toString()) }
    }

    private fun removeProgramReminderSpec(context: Context, showId: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = runCatching { JSONObject(prefs.getString(KEY_REMINDERS_JSON, "{}") ?: "{}") }
            .getOrElse { JSONObject() }
        root.remove(showId)
        prefs.edit { putString(KEY_REMINDERS_JSON, root.toString()) }
    }

    private fun loadSavedReminderSpec(context: Context, showId: String): ProgramCatalogItem? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = runCatching { JSONObject(prefs.getString(KEY_REMINDERS_JSON, "{}") ?: "{}") }
            .getOrNull() ?: return null
        val obj = root.optJSONObject(showId) ?: return null
        val name = obj.optString("name", "").trim()
        val slotsArr = obj.optJSONArray("slots") ?: return null
        val slots = buildList {
            for (i in 0 until slotsArr.length()) {
                val s = slotsArr.optJSONObject(i) ?: continue
                add(
                    ShowScheduleSlot(
                        day = s.optString("day", ""),
                        startTime = s.optString("startTime", ""),
                        endTime = s.optString("endTime", "")
                    )
                )
            }
        }
        if (name.isBlank() || slots.isEmpty()) return null
        return ProgramCatalogItem(id = showId, name = name, scheduleSlots = slots)
    }
}
