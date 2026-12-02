package com.kavya.petcare.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kavya.petcare.AppointmentRemindersActivity
import com.kavya.petcare.GroomingCalendarActivity
import com.kavya.petcare.MedicationRemindersActivity
import com.kavya.petcare.R
import com.kavya.petcare.VaccinationRemindersActivity
import com.kavya.petcare.data.session.SessionManager

class CategoryReminderReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "CategoryReminderRcvr"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != CategoryReminderScheduler.ACTION_CATEGORY_REMINDER) {
            return
        }

        val intentUserId = intent.getIntExtra(CategoryReminderScheduler.EXTRA_USER_ID, -1)
        val petId = intent.getIntExtra(CategoryReminderScheduler.EXTRA_PET_ID, -1)
        val petName = intent.getStringExtra(CategoryReminderScheduler.EXTRA_PET_NAME) ?: "Your Pet"
        val category = intent.getStringExtra(CategoryReminderScheduler.EXTRA_CATEGORY) ?: ""
        val recordId = intent.getIntExtra(CategoryReminderScheduler.EXTRA_RECORD_ID, -1)
        val source = intent.getStringExtra(CategoryReminderScheduler.EXTRA_SOURCE) ?: ""
        val title = intent.getStringExtra(CategoryReminderScheduler.EXTRA_TITLE) ?: "Pet Care Reminder"
        val body = intent.getStringExtra(CategoryReminderScheduler.EXTRA_BODY) ?: ""
        val frequency = intent.getStringExtra(CategoryReminderScheduler.EXTRA_FREQUENCY) ?: "Once"
        val scheduledTime = intent.getStringExtra(CategoryReminderScheduler.EXTRA_SCHEDULED_TIME) ?: ""
        val endDate = intent.getStringExtra(CategoryReminderScheduler.EXTRA_END_DATE) ?: ""
        val slotIndex = intent.getIntExtra(CategoryReminderScheduler.EXTRA_SLOT_INDEX, 0)
        val triggerSig = intent.getStringExtra(CategoryReminderScheduler.EXTRA_TRIGGER_SIG) ?: ""
        val notifId = intent.getIntExtra(
            CategoryReminderScheduler.EXTRA_NOTIFICATION_ID,
            CategoryReminderScheduler.getRequestCode(intentUserId, category, recordId, source, slotIndex)
        )

        // 1. Strict Account, Pet Ownership & Category Preference Validation
        val session = SessionManager.getInstance(context)
        val currentUserId = session.getUserId()
        if (!session.isLoggedIn() || currentUserId <= 0 || intentUserId <= 0 || intentUserId != currentUserId) {
            Log.w(TAG, "Suppressed $category notification: session invalid or user mismatch (intent=$intentUserId, active=$currentUserId)")
            CategoryReminderScheduler.cancelRequestCode(context, notifId)
            return
        }

        if (petId <= 0 || !session.isPetOwnedByCurrentUser(petId)) {
            Log.w(TAG, "Suppressed $category notification: pet $petId not owned by user $currentUserId")
            CategoryReminderScheduler.cancelRequestCode(context, notifId)
            return
        }

        val categoryEnabled = when (category) {
            CategoryReminderScheduler.CAT_VACCINATION -> session.isVaccinationNotifEnabled()
            CategoryReminderScheduler.CAT_MEDICATION -> session.isMedicationNotifEnabled()
            CategoryReminderScheduler.CAT_APPOINTMENTS -> session.isAppointmentNotifEnabled()
            else -> false
        }
        if (!categoryEnabled) {
            Log.d(TAG, "Suppressed $category notification: category disabled by user $currentUserId")
            CategoryReminderScheduler.cancelRequestCode(context, notifId)
            return
        }

        // 2. Verify record is still active/scheduled and notification-enabled in user-scoped cache (if cached)
        when (category) {
            CategoryReminderScheduler.CAT_VACCINATION -> {
                val cached = CategoryReminderCacheStore.getVaccinations(context)
                if (cached.isNotEmpty()) {
                    val match = cached.find { it.vaccineId == recordId }
                    if (match != null && !match.notificationEnabled) {
                        Log.d(TAG, "Suppressed vaccination $recordId: disabled")
                        CategoryReminderScheduler.cancelRequestCode(context, notifId)
                        return
                    }
                }
            }
            CategoryReminderScheduler.CAT_APPOINTMENTS -> {
                val cached = CategoryReminderCacheStore.getAppointments(context)
                if (cached.isNotEmpty()) {
                    val match = cached.find { it.id == recordId && it.source == source }
                    if (match != null && (!match.status.equals("Scheduled", ignoreCase = true) || !match.notificationEnabled)) {
                        Log.d(TAG, "Suppressed appointment $recordId: status=${match.status}, enabled=${match.notificationEnabled}")
                        CategoryReminderScheduler.cancelRequestCode(context, notifId)
                        return
                    }
                }
            }
            CategoryReminderScheduler.CAT_MEDICATION -> {
                val cached = CategoryReminderCacheStore.getMedications(context)
                if (cached.isNotEmpty()) {
                    val match = cached.find { it.id == recordId }
                    if (match != null && (!match.isActive || !match.status.equals("Active", ignoreCase = true) || !match.notificationEnabled)) {
                        Log.d(TAG, "Suppressed medication $recordId: inactive/completed/disabled")
                        CategoryReminderScheduler.cancelRequestCode(context, notifId)
                        return
                    }
                }
            }
        }

        if (body.isBlank()) {
            return
        }

        // 3. Build Destination Screen Intent
        val targetActivity = when (category) {
            CategoryReminderScheduler.CAT_VACCINATION -> VaccinationRemindersActivity::class.java
            CategoryReminderScheduler.CAT_MEDICATION -> MedicationRemindersActivity::class.java
            else -> if (source == "grooming") GroomingCalendarActivity::class.java else AppointmentRemindersActivity::class.java
        }
        val tapIntent = Intent(context, targetActivity).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("pet_id", petId)
            putExtra("record_id", recordId)
            putExtra("reminder_category", category)
        }
        val tapPendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 4. Post Notification
        CategoryReminderScheduler.createNotificationChannels(context)
        val channelId = CategoryReminderScheduler.getChannelId(category)

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_pet_default)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(tapPendingIntent)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .build()

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) {
            try {
                NotificationManagerCompat.from(context).notify(notifId, notification)
                if (triggerSig.isNotBlank()) {
                    CategoryReminderCacheStore.markTriggered(context, category, recordId, triggerSig)
                }
                Log.d(TAG, "Posted $category notification (ID: $notifId) for pet $petName")
            } catch (se: SecurityException) {
                Log.e(TAG, "SecurityException posting notification: ${se.message}")
            }
        } else {
            Log.w(TAG, "POST_NOTIFICATIONS permission denied; skipping display")
        }

        // 5. Re-arm daily recurring medication schedule if applicable
        val isRecurringMed = !frequency.equals("Once", ignoreCase = true)
        if (category == CategoryReminderScheduler.CAT_MEDICATION && isRecurringMed && scheduledTime.isNotBlank()) {
            CategoryReminderScheduler.scheduleNextMedicationDaily(
                context = context,
                userId = currentUserId,
                petId = petId,
                petName = petName,
                recordId = recordId,
                title = title,
                body = body,
                scheduledTime = scheduledTime,
                endDate = endDate,
                frequency = frequency,
                slotIndex = slotIndex
            )
        }
    }
}
