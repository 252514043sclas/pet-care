package com.kavya.petcare.notifications

import android.content.Context
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.kavya.petcare.data.local.GroomingCacheStore
import com.kavya.petcare.data.repository.PetCareRepository
import com.kavya.petcare.data.session.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object AccountNotificationManager {
    private const val TAG = "AccountNotifManager"

    /**
     * Cancels all scheduled reminder alarms in AlarmManager for all categories (Grooming and Meals),
     * dismisses any active status-bar notifications, and clears local notification caches.
     * Guaranteed to be called on logout, session expiration, and before switching accounts.
     */
    fun cancelAllScheduledNotifications(context: Context) {
        try {
            Log.d(TAG, "Cancelling all scheduled alarms and notifications across the application...")
            GroomingNotificationScheduler.cancelAll(context)
            MealNotificationScheduler.cancelAll(context)
            NotificationManagerCompat.from(context).cancelAll()
            GroomingCacheStore.clearAll(context)
            FeedingScheduleStore.clearAll(context)
            Log.d(TAG, "All alarms and notifications successfully cancelled and caches cleared.")
        } catch (e: Exception) {
            Log.e(TAG, "Error cancelling scheduled notifications: ${e.message}", e)
        }
    }

    /**
     * Resynchronizes and schedules alarms strictly for the authenticated user's active reminders.
     * Called upon successful login, user switch, or app startup with a valid session.
     */
    fun syncUserNotifications(
        context: Context,
        userId: Int,
        repository: PetCareRepository,
        scope: CoroutineScope
    ) {
        val session = SessionManager.getInstance(context)
        if (!session.isLoggedIn() || session.getUserId() != userId || userId <= 0) {
            Log.w(TAG, "syncUserNotifications aborted: invalid or mismatched user session.")
            return
        }

        scope.launch(Dispatchers.IO) {
            try {
                Log.d(TAG, "Syncing reminders for authenticated user ID: $userId")

                // 1. Fetch grooming reminders for this user
                val groomingResult = repository.getGroomingReminders()
                groomingResult.onSuccess { reminders ->
                    val userReminders = reminders.filter { it.userId == userId || it.userId <= 0 }
                    GroomingCacheStore.saveReminders(context, userReminders)
                    GroomingNotificationScheduler.rescheduleAll(context, userReminders, userId)
                    Log.d(TAG, "Scheduled ${userReminders.size} grooming reminders for user $userId")
                }

                // 2. Fetch active pet meal schedules for this user
                val activePetId = session.getActivePetId()
                if (activePetId > 0) {
                    val activePetName = session.getSavedActivePetName() ?: "Your Pet"
                    val mealResult = repository.getMealSchedule(activePetId)
                    mealResult.onSuccess { schedules ->
                        FeedingScheduleStore.saveSchedules(context, activePetId, schedules, activePetName)
                        MealNotificationScheduler.rescheduleAllForPet(context, activePetId, activePetName, schedules, userId)
                        Log.d(TAG, "Scheduled ${schedules.size} meals for pet $activePetName (User: $userId)")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing user notifications: ${e.message}", e)
            }
        }
    }
}
