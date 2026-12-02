package com.kavya.petcare.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class MealBootReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "MealBootReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        Log.d(TAG, "Received broadcast action: $action")

        val validActions = listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED
        )

        if (action in validActions) {
            val session = com.kavya.petcare.data.session.SessionManager.getInstance(context)
            if (!session.isLoggedIn()) {
                Log.d(TAG, "Device rebooted, but no user is currently logged in. Cancelling any residual alarms.")
                MealNotificationScheduler.cancelAll(context)
                GroomingNotificationScheduler.cancelAll(context)
                CategoryReminderScheduler.cancelAll(context)
                return
            }

            val currentUserId = session.getUserId()
            if (currentUserId <= 0) {
                Log.w(TAG, "Invalid user ID on boot. Cancelling any residual alarms.")
                MealNotificationScheduler.cancelAll(context)
                GroomingNotificationScheduler.cancelAll(context)
                CategoryReminderScheduler.cancelAll(context)
                return
            }

            val petIds = FeedingScheduleStore.getAllStoredPetIds(context)
            Log.d(TAG, "Restoring feeding schedule alarms for user $currentUserId, pets: $petIds")

            petIds.forEach { petId ->
                if (!session.isPetOwnedByCurrentUser(petId)) {
                    Log.w(TAG, "BootReceiver skipping unowned pet $petId for user $currentUserId")
                    MealNotificationScheduler.cancelAllForPet(context, petId)
                    return@forEach
                }
                val schedules = FeedingScheduleStore.getSchedules(context, petId)
                val petName = FeedingScheduleStore.getPetName(context, petId)

                if (schedules.isNotEmpty()) {
                    Log.d(TAG, "Re-scheduling ${schedules.size} meals for pet $petName (ID: $petId, User: $currentUserId)")
                    MealNotificationScheduler.rescheduleAllForPet(
                        context = context,
                        petId = petId,
                        petName = petName,
                        schedules = schedules,
                        targetUserId = currentUserId
                    )
                }
            }

            // Restore grooming calendar reminders strictly for this authenticated user & owned pets
            if (session.isAppointmentNotifEnabled()) {
                val groomingReminders = com.kavya.petcare.data.local.GroomingCacheStore.getReminders(context)
                    .filter { (it.userId <= 0 || it.userId == currentUserId) && session.isPetOwnedByCurrentUser(it.petId) }
                if (groomingReminders.isNotEmpty()) {
                    Log.d(TAG, "Restoring ${groomingReminders.size} grooming reminders for user $currentUserId")
                    GroomingNotificationScheduler.rescheduleAll(context, groomingReminders, currentUserId)
                }
            } else {
                GroomingNotificationScheduler.cancelAll(context)
            }

            // Restore enabled category reminders (Vaccination, Medication, Appointments)
            if (session.isVaccinationNotifEnabled()) {
                val cachedVax = CategoryReminderCacheStore.getVaccinations(context)
                if (cachedVax.isNotEmpty()) {
                    CategoryReminderScheduler.rescheduleVaccinations(context, cachedVax, currentUserId)
                }
            } else {
                CategoryReminderScheduler.cancelCategory(context, CategoryReminderScheduler.CAT_VACCINATION)
            }

            if (session.isMedicationNotifEnabled()) {
                val cachedMeds = CategoryReminderCacheStore.getMedications(context)
                if (cachedMeds.isNotEmpty()) {
                    CategoryReminderScheduler.rescheduleMedications(context, cachedMeds, currentUserId)
                }
            } else {
                CategoryReminderScheduler.cancelCategory(context, CategoryReminderScheduler.CAT_MEDICATION)
            }

            if (session.isAppointmentNotifEnabled()) {
                val cachedAppts = CategoryReminderCacheStore.getAppointments(context)
                if (cachedAppts.isNotEmpty()) {
                    CategoryReminderScheduler.rescheduleAppointments(context, cachedAppts, currentUserId)
                }
            } else {
                CategoryReminderScheduler.cancelCategory(context, CategoryReminderScheduler.CAT_APPOINTMENTS)
            }
        }
    }
}

