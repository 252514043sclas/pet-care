package com.kavya.petcare.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.kavya.petcare.data.models.EligibleAppointmentDto
import com.kavya.petcare.data.models.EligibleMedicationDto
import com.kavya.petcare.data.models.EligibleVaccinationDto
import com.kavya.petcare.data.session.SessionManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object CategoryReminderScheduler {
    private const val TAG = "CategoryNotifScheduler"

    const val ACTION_CATEGORY_REMINDER = "com.kavya.petcare.ACTION_CATEGORY_REMINDER"

    const val CAT_VACCINATION = "vaccination"
    const val CAT_MEDICATION = "medication"
    const val CAT_APPOINTMENTS = "appointments"

    const val CHANNEL_VACCINATION_ID = "vaccination_reminders_channel"
    const val CHANNEL_MEDICATION_ID = "medication_reminders_channel"
    const val CHANNEL_APPOINTMENTS_ID = "appointment_reminders_channel"

    const val EXTRA_USER_ID = "EXTRA_USER_ID"
    const val EXTRA_PET_ID = "EXTRA_PET_ID"
    const val EXTRA_PET_NAME = "EXTRA_PET_NAME"
    const val EXTRA_CATEGORY = "EXTRA_CATEGORY"
    const val EXTRA_RECORD_ID = "EXTRA_RECORD_ID"
    const val EXTRA_SOURCE = "EXTRA_SOURCE"
    const val EXTRA_TITLE = "EXTRA_TITLE"
    const val EXTRA_BODY = "EXTRA_BODY"
    const val EXTRA_FREQUENCY = "EXTRA_FREQUENCY"
    const val EXTRA_SCHEDULED_TIME = "EXTRA_SCHEDULED_TIME"
    const val EXTRA_END_DATE = "EXTRA_END_DATE"
    const val EXTRA_SLOT_INDEX = "EXTRA_SLOT_INDEX"
    const val EXTRA_TRIGGER_SIG = "EXTRA_TRIGGER_SIG"
    const val EXTRA_NOTIFICATION_ID = "EXTRA_NOTIFICATION_ID"

    private const val PREF_TRACKED = "petcare_scheduled_category_alarms"
    private const val KEY_TRACKED_ENTRIES = "tracked_entries" // format: "category|requestCode|petId|recordId"

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channels = listOf(
                NotificationChannel(
                    CHANNEL_VACCINATION_ID,
                    "Vaccination Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts for upcoming pet booster shots and immunization due dates"
                    enableVibration(true)
                    enableLights(true)
                },
                NotificationChannel(
                    CHANNEL_MEDICATION_ID,
                    "Medication Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Daily prescription and dosage alerts for your pets"
                    enableVibration(true)
                    enableLights(true)
                },
                NotificationChannel(
                    CHANNEL_APPOINTMENTS_ID,
                    "Appointment Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Reminders for vet clinic visits and grooming bookings"
                    enableVibration(true)
                    enableLights(true)
                }
            )
            channels.forEach { nm.createNotificationChannel(it) }
        }
    }

    fun getChannelId(category: String): String = when (category) {
        CAT_VACCINATION -> CHANNEL_VACCINATION_ID
        CAT_MEDICATION -> CHANNEL_MEDICATION_ID
        else -> CHANNEL_APPOINTMENTS_ID
    }

    fun getRequestCode(userId: Int, category: String, recordId: Int, source: String = "", slotIndex: Int = 0): Int {
        val base = when (category) {
            CAT_VACCINATION -> 2_000_000
            CAT_MEDICATION -> 3_000_000
            else -> if (source == "grooming") 4_500_000 else 4_000_000
        }
        val safeUser = (userId.coerceAtLeast(1) % 90) * 10000
        val safeId = (recordId.coerceAtLeast(1) % 900) * 10 + slotIndex.coerceIn(0, 9)
        return base + safeUser + safeId
    }

    private fun trackEntry(context: Context, category: String, requestCode: Int, petId: Int, recordId: Int) {
        val prefs = context.getSharedPreferences(PREF_TRACKED, Context.MODE_PRIVATE)
        val set = prefs.getStringSet(KEY_TRACKED_ENTRIES, emptySet())?.toMutableSet() ?: mutableSetOf()
        set.add("$category|$requestCode|$petId|$recordId")
        prefs.edit().putStringSet(KEY_TRACKED_ENTRIES, set).apply()
    }

    private fun untrackRequestCode(context: Context, requestCode: Int) {
        val prefs = context.getSharedPreferences(PREF_TRACKED, Context.MODE_PRIVATE)
        val set = prefs.getStringSet(KEY_TRACKED_ENTRIES, emptySet())?.toMutableSet() ?: return
        set.removeAll { it.split("|").getOrNull(1)?.toIntOrNull() == requestCode }
        prefs.edit().putStringSet(KEY_TRACKED_ENTRIES, set).apply()
    }

    private fun parseDateOnly(dateStr: String): Calendar? {
        val patterns = listOf("yyyy-MM-dd", "MMM d, yyyy", "MMM dd, yyyy", "dd MMM yyyy", "yyyy/MM/dd")
        val clean = dateStr.trim()
        for (pat in patterns) {
            try {
                val sdf = SimpleDateFormat(pat, Locale.US).apply { isLenient = false }
                val date = sdf.parse(clean)
                if (date != null) {
                    return Calendar.getInstance().apply { time = date }
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun setExactOrFallback(alarmManager: AlarmManager, triggerMillis: Long, pendingIntent: PendingIntent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm permission denied, using inexact fallback: ${se.message}")
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
        }
    }

    private fun scheduleAlarm(
        context: Context,
        userId: Int,
        petId: Int,
        petName: String,
        category: String,
        recordId: Int,
        source: String,
        title: String,
        body: String,
        triggerMillis: Long,
        frequency: String = "Once",
        scheduledTime: String = "",
        endDate: String? = null,
        slotIndex: Int = 0,
        triggerSig: String = ""
    ) {
        val session = SessionManager.getInstance(context)
        if (!session.isLoggedIn() || session.getUserId() <= 0 || userId != session.getUserId()) {
            Log.w(TAG, "Aborted scheduling $category reminder: invalid or mismatched user session")
            return
        }
        if (petId <= 0 || !session.isPetOwnedByCurrentUser(petId)) {
            Log.w(TAG, "Aborted scheduling $category reminder: pet $petId not owned by user $userId")
            return
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        createNotificationChannels(context)

        val requestCode = getRequestCode(userId, category, recordId, source, slotIndex)
        val intent = Intent(context, CategoryReminderReceiver::class.java).apply {
            action = ACTION_CATEGORY_REMINDER
            putExtra(EXTRA_USER_ID, userId)
            putExtra(EXTRA_PET_ID, petId)
            putExtra(EXTRA_PET_NAME, petName)
            putExtra(EXTRA_CATEGORY, category)
            putExtra(EXTRA_RECORD_ID, recordId)
            putExtra(EXTRA_SOURCE, source)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_FREQUENCY, frequency)
            putExtra(EXTRA_SCHEDULED_TIME, scheduledTime)
            putExtra(EXTRA_END_DATE, endDate ?: "")
            putExtra(EXTRA_SLOT_INDEX, slotIndex)
            putExtra(EXTRA_TRIGGER_SIG, triggerSig)
            putExtra(EXTRA_NOTIFICATION_ID, requestCode)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        setExactOrFallback(alarmManager, triggerMillis, pendingIntent)
        trackEntry(context, category, requestCode, petId, recordId)
        Log.d(TAG, "Scheduled $category reminder [$recordId#$slotIndex] for $petName (User: $userId) at $triggerMillis")
    }

    fun rescheduleVaccinations(
        context: Context,
        items: List<EligibleVaccinationDto>,
        targetUserId: Int? = null
    ) {
        val session = SessionManager.getInstance(context)
        val userId = targetUserId ?: session.getUserId()
        cancelCategory(context, CAT_VACCINATION)

        if (!session.isLoggedIn() || userId <= 0 || userId != session.getUserId() || !session.isVaccinationNotifEnabled()) {
            return
        }

        val now = System.currentTimeMillis()
        items.forEach { item ->
            if (!item.notificationEnabled) return@forEach
            if ((item.userId <= 0 || item.userId == userId) && session.isPetOwnedByCurrentUser(item.petId)) {
                val remDate = item.reminderDate?.takeIf { it.isNotBlank() }
                val remTime = item.reminderTime?.takeIf { it.isNotBlank() } ?: "09:00 AM"

                val customMillis = if (remDate != null) {
                    GroomingNotificationScheduler.parseDateTimeToMillis(remDate, remTime)
                } else {
                    null
                }

                val notifyMillis: Long = if (customMillis != null) {
                    customMillis
                } else {
                    val dueCal = parseDateOnly(item.nextDueDate) ?: return@forEach
                    val cal = (dueCal.clone() as Calendar).apply {
                        add(Calendar.DAY_OF_YEAR, -1)
                        set(Calendar.HOUR_OF_DAY, 9)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    cal.timeInMillis
                }

                val sig = "${remDate ?: item.nextDueDate}|$remTime|${item.nextDueDate}"
                val statusLabel = when {
                    item.daysUntilDue < 0 -> "Overdue (due ${item.nextDueDate})"
                    item.daysUntilDue == 0 -> "Due today (${item.nextDueDate})"
                    item.daysUntilDue <= 30 -> "Due soon (${item.nextDueDate})"
                    else -> "Next due ${item.nextDueDate}"
                }
                val body = "${item.petName}: ${item.vaccineName} vaccination — $statusLabel."

                val triggerMillis = when {
                    notifyMillis > now -> notifyMillis
                    !CategoryReminderCacheStore.wasTriggered(context, CAT_VACCINATION, item.vaccineId, sig) &&
                        (notifyMillis >= now - 86_400_000L || item.daysUntilDue <= 7) -> now + 2_500L
                    else -> return@forEach
                }

                scheduleAlarm(
                    context = context,
                    userId = userId,
                    petId = item.petId,
                    petName = item.petName,
                    category = CAT_VACCINATION,
                    recordId = item.vaccineId,
                    source = "vaccine",
                    title = "Vaccination Reminder • ${item.petName}",
                    body = body,
                    triggerMillis = triggerMillis,
                    triggerSig = sig
                )
            }
        }
    }

    fun parseMedicationTimes(scheduledTime: String, additionalTimes: String?): List<String> {
        val list = mutableListOf<String>()
        if (scheduledTime.isNotBlank()) list.add(scheduledTime.trim())
        additionalTimes?.split(",")?.forEach { raw ->
            val trimmed = raw.trim()
            if (trimmed.isNotBlank() && list.none { it.equals(trimmed, ignoreCase = true) }) {
                list.add(trimmed)
            }
        }
        return list.take(8)
    }

    fun rescheduleMedications(
        context: Context,
        items: List<EligibleMedicationDto>,
        targetUserId: Int? = null
    ) {
        val session = SessionManager.getInstance(context)
        val userId = targetUserId ?: session.getUserId()
        cancelCategory(context, CAT_MEDICATION)

        if (!session.isLoggedIn() || userId <= 0 || userId != session.getUserId() || !session.isMedicationNotifEnabled()) {
            return
        }

        val now = System.currentTimeMillis()
        items.forEach { item ->
            if (!item.isActive || !item.status.equals("Active", ignoreCase = true) || !item.notificationEnabled) return@forEach
            if ((item.userId <= 0 || item.userId == userId) && session.isPetOwnedByCurrentUser(item.petId)) {
                val endCal = item.endDate?.takeIf { it.isNotBlank() }?.let { parseDateOnly(it) }
                if (endCal != null && endCal.timeInMillis + 86_400_000L < now) {
                    return@forEach
                }
                val startCal = item.startDate.takeIf { it.isNotBlank() }?.let { parseDateOnly(it) }

                val times = parseMedicationTimes(item.scheduledTime, item.additionalTimes)
                val body = "Give ${item.petName} ${item.dosage} of ${item.medicineName} (${item.frequency})."
                times.forEachIndexed { slotIdx, timeStr ->
                    val cal = MealNotificationScheduler.parseTimeToCalendar(timeStr)
                    if (startCal != null) {
                        val minCal = (startCal.clone() as Calendar).apply {
                            set(Calendar.HOUR_OF_DAY, cal.get(Calendar.HOUR_OF_DAY))
                            set(Calendar.MINUTE, cal.get(Calendar.MINUTE))
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        if (minCal.timeInMillis > cal.timeInMillis) {
                            cal.timeInMillis = minCal.timeInMillis
                        }
                    }
                    if (endCal != null && cal.timeInMillis > endCal.timeInMillis + 86_400_000L) {
                        return@forEachIndexed
                    }
                    scheduleAlarm(
                        context = context,
                        userId = userId,
                        petId = item.petId,
                        petName = item.petName,
                        category = CAT_MEDICATION,
                        recordId = item.id,
                        source = "medication",
                        title = "Medication Reminder • ${item.petName}",
                        body = body,
                        triggerMillis = cal.timeInMillis,
                        frequency = item.frequency,
                        scheduledTime = timeStr,
                        endDate = item.endDate,
                        slotIndex = slotIdx
                    )
                }
            }
        }
    }

    fun scheduleNextMedicationDaily(
        context: Context,
        userId: Int,
        petId: Int,
        petName: String,
        recordId: Int,
        title: String,
        body: String,
        scheduledTime: String,
        endDate: String,
        frequency: String = "Daily",
        slotIndex: Int = 0
    ) {
        val session = SessionManager.getInstance(context)
        if (!session.isLoggedIn() || session.getUserId() != userId || !session.isMedicationNotifEnabled() || !session.isPetOwnedByCurrentUser(petId)) {
            return
        }
        val cal = MealNotificationScheduler.parseTimeToCalendar(scheduledTime)
        if (cal.timeInMillis <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        if (endDate.isNotBlank()) {
            val endCal = parseDateOnly(endDate)
            if (endCal != null && cal.timeInMillis > endCal.timeInMillis + 86_400_000L) {
                return
            }
        }
        scheduleAlarm(
            context = context,
            userId = userId,
            petId = petId,
            petName = petName,
            category = CAT_MEDICATION,
            recordId = recordId,
            source = "medication",
            title = title,
            body = body,
            triggerMillis = cal.timeInMillis,
            frequency = frequency,
            scheduledTime = scheduledTime,
            endDate = endDate,
            slotIndex = slotIndex
        )
    }

    fun cancelMedicationSlots(context: Context, userId: Int, medId: Int) {
        for (slot in 0..7) {
            cancelRequestCode(context, getRequestCode(userId, CAT_MEDICATION, medId, "medication", slot))
        }
    }

    fun rescheduleAppointments(
        context: Context,
        items: List<EligibleAppointmentDto>,
        targetUserId: Int? = null
    ) {
        val session = SessionManager.getInstance(context)
        val userId = targetUserId ?: session.getUserId()
        cancelCategory(context, CAT_APPOINTMENTS)

        if (!session.isLoggedIn() || userId <= 0 || userId != session.getUserId() || !session.isAppointmentNotifEnabled()) {
            return
        }

        val now = System.currentTimeMillis()
        items.forEach { item ->
            // Grooming reminders are scheduled exclusively by GroomingNotificationScheduler to prevent duplicate alerts
            if (item.source.equals("grooming", ignoreCase = true)) return@forEach
            if (!item.status.equals("Scheduled", ignoreCase = true) || !item.notificationEnabled) return@forEach
            if ((item.userId <= 0 || item.userId == userId) && session.isPetOwnedByCurrentUser(item.petId)) {
                val apptMillis = GroomingNotificationScheduler.parseDateTimeToMillis(item.appointmentDate, item.appointmentTime)
                    ?: return@forEach
                if (apptMillis <= now) {
                    return@forEach
                }

                val leadMinutes = item.remindBeforeMinutes.coerceAtLeast(0)
                val targetNotifyMillis = apptMillis - leadMinutes * 60_000L
                val sig = "${item.appointmentDate}|${item.appointmentTime}|$leadMinutes"

                val triggerMillis = when {
                    targetNotifyMillis > now -> targetNotifyMillis
                    !CategoryReminderCacheStore.wasTriggered(context, CAT_APPOINTMENTS, item.id, sig) -> now + 2_500L
                    else -> return@forEach
                }

                val clinicPart = item.clinicOrVet?.takeIf { it.isNotBlank() }?.let { " at $it" } ?: ""
                val addrPart = item.clinicAddress?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                val purpose = item.title.ifBlank { item.appointmentType.ifBlank { "Appointment" } }
                val body = "${item.petName}: $purpose$clinicPart$addrPart on ${item.appointmentDate} at ${item.appointmentTime}."

                scheduleAlarm(
                    context = context,
                    userId = userId,
                    petId = item.petId,
                    petName = item.petName,
                    category = CAT_APPOINTMENTS,
                    recordId = item.id,
                    source = item.source,
                    title = "Appointment Reminder • ${item.petName}",
                    body = body,
                    triggerMillis = triggerMillis,
                    triggerSig = sig
                )
            }
        }
    }

    fun cancelRequestCode(context: Context, requestCode: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, CategoryReminderReceiver::class.java).apply {
            action = ACTION_CATEGORY_REMINDER
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
        try {
            NotificationManagerCompat.from(context).cancel(requestCode)
        } catch (_: Exception) {
        }
        untrackRequestCode(context, requestCode)
    }

    fun cancelCategory(context: Context, category: String) {
        try {
            val prefs = context.getSharedPreferences(PREF_TRACKED, Context.MODE_PRIVATE)
            val set = prefs.getStringSet(KEY_TRACKED_ENTRIES, emptySet())?.toSet() ?: emptySet()
            val remaining = mutableSetOf<String>()
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            val nm = NotificationManagerCompat.from(context)

            set.forEach { entry ->
                val parts = entry.split("|")
                val entryCat = parts.getOrNull(0)
                val reqCode = parts.getOrNull(1)?.toIntOrNull()
                if (entryCat == category && reqCode != null) {
                    val intent = Intent(context, CategoryReminderReceiver::class.java).apply {
                        action = ACTION_CATEGORY_REMINDER
                    }
                    val pi = PendingIntent.getBroadcast(
                        context,
                        reqCode,
                        intent,
                        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                    )
                    if (pi != null) {
                        alarmManager?.cancel(pi)
                        pi.cancel()
                    }
                    try { nm.cancel(reqCode) } catch (_: Exception) {}
                } else {
                    remaining.add(entry)
                }
            }
            prefs.edit().putStringSet(KEY_TRACKED_ENTRIES, remaining).apply()
            Log.d(TAG, "Cancelled all alarms and notifications for category: $category")
        } catch (e: Exception) {
            Log.e(TAG, "Error cancelling category $category: ${e.message}")
        }
    }

    fun cancelAllForPet(context: Context, petId: Int) {
        if (petId <= 0) return
        try {
            val prefs = context.getSharedPreferences(PREF_TRACKED, Context.MODE_PRIVATE)
            val set = prefs.getStringSet(KEY_TRACKED_ENTRIES, emptySet())?.toSet() ?: emptySet()
            set.forEach { entry ->
                val parts = entry.split("|")
                val reqCode = parts.getOrNull(1)?.toIntOrNull()
                val entryPetId = parts.getOrNull(2)?.toIntOrNull()
                if (entryPetId == petId && reqCode != null) {
                    cancelRequestCode(context, reqCode)
                }
            }
            CategoryReminderCacheStore.removePetItems(context, petId)
        } catch (e: Exception) {
            Log.e(TAG, "Error cancelling category alarms for pet $petId: ${e.message}")
        }
    }

    fun cancelAll(context: Context) {
        cancelCategory(context, CAT_VACCINATION)
        cancelCategory(context, CAT_MEDICATION)
        cancelCategory(context, CAT_APPOINTMENTS)
        context.getSharedPreferences(PREF_TRACKED, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
