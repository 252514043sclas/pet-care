package com.kavya.petcare.notifications

import android.content.Context
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.kavya.petcare.data.local.GroomingCacheStore
import com.kavya.petcare.data.repository.PetCareRepository
import com.kavya.petcare.data.session.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

object AccountNotificationManager {
    private const val TAG = "AccountNotifManager"

    @Volatile
    private var activeSyncJob: Job? = null

    /**
     * Cancels any in-flight sync job, cancels all scheduled reminder alarms in AlarmManager
     * for all categories (Grooming and Meals), dismisses any active status-bar notifications,
     * and clears all local notification caches.
     * Guaranteed to be called on logout, session expiration, and before switching accounts.
     */
    fun cancelAllScheduledNotifications(context: Context) {
        try {
            Log.d(TAG, "Cancelling all scheduled alarms and notifications across the application...")
            activeSyncJob?.cancel()
            activeSyncJob = null
            GroomingNotificationScheduler.cancelAll(context)
            MealNotificationScheduler.cancelAll(context)
            CategoryReminderScheduler.cancelAll(context)
            NotificationManagerCompat.from(context).cancelAll()
            GroomingCacheStore.clearAll(context)
            FeedingScheduleStore.clearAll(context)
            CategoryReminderCacheStore.clearAll(context)
            Log.d(TAG, "All alarms and notifications successfully cancelled and caches cleared.")
        } catch (e: Exception) {
            Log.e(TAG, "Error cancelling scheduled notifications: ${e.message}", e)
        }
    }

    /**
     * Applies a single reminder category toggle immediately:
     * - If disabled: cancels all pending alarms & notifications for that category and clears its cache.
     * - If enabled: fetches eligible records for that category from the backend and schedules alarms.
     */
    fun applyCategoryPreference(
        context: Context,
        userId: Int,
        category: String,
        enabled: Boolean,
        repository: PetCareRepository,
        scope: CoroutineScope,
        onDone: ((Int) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        val session = SessionManager.getInstance(appContext)
        val expectedGen = session.getSessionGeneration()
        if (!session.isLoggedIn() || session.getUserId() != userId || userId <= 0) {
            onDone?.invoke(0)
            return
        }

        if (!enabled) {
            CategoryReminderScheduler.cancelCategory(appContext, category)
            CategoryReminderCacheStore.clearCategory(appContext, category)
            if (category == CategoryReminderScheduler.CAT_APPOINTMENTS) {
                GroomingNotificationScheduler.cancelAll(appContext)
            }
            onDone?.invoke(0)
            return
        }

        scope.launch(Dispatchers.IO) {
            try {
                if (!session.isLoggedIn() || session.getUserId() != userId || session.getSessionGeneration() != expectedGen) {
                    return@launch
                }
                // Ensure owned pet IDs are populated
                repository.getPets().onSuccess { pets ->
                    if (session.isLoggedIn() && session.getUserId() == userId && session.getSessionGeneration() == expectedGen) {
                        session.setOwnedPetIds(userId, pets.map { it.id }.toSet())
                    }
                }
                if (!session.isLoggedIn() || session.getUserId() != userId || session.getSessionGeneration() != expectedGen) {
                    return@launch
                }

                var count = 0
                when (category) {
                    CategoryReminderScheduler.CAT_VACCINATION -> {
                        repository.getEligibleVaccinations().onSuccess { res ->
                            if (session.isLoggedIn() && session.getUserId() == userId && session.getSessionGeneration() == expectedGen && res.enabled) {
                                CategoryReminderCacheStore.saveVaccinations(appContext, res.items)
                                CategoryReminderScheduler.rescheduleVaccinations(appContext, res.items, userId)
                                count = res.items.size
                            }
                        }
                    }
                    CategoryReminderScheduler.CAT_MEDICATION -> {
                        repository.getEligibleMedications().onSuccess { res ->
                            if (session.isLoggedIn() && session.getUserId() == userId && session.getSessionGeneration() == expectedGen && res.enabled) {
                                CategoryReminderCacheStore.saveMedications(appContext, res.items)
                                CategoryReminderScheduler.rescheduleMedications(appContext, res.items, userId)
                                count = res.items.size
                            }
                        }
                    }
                    CategoryReminderScheduler.CAT_APPOINTMENTS -> {
                        repository.getEligibleAppointments().onSuccess { res ->
                            if (session.isLoggedIn() && session.getUserId() == userId && session.getSessionGeneration() == expectedGen && res.enabled) {
                                CategoryReminderCacheStore.saveAppointments(appContext, res.items)
                                CategoryReminderScheduler.rescheduleAppointments(appContext, res.items, userId)
                                count = res.items.size
                            }
                        }
                    }
                }
                onDone?.invoke(count)
            } catch (e: Exception) {
                Log.e(TAG, "Error applying preference for $category: ${e.message}", e)
                onDone?.invoke(0)
            }
        }
    }

    /**
     * Resynchronizes and schedules alarms strictly for the authenticated user's active reminders
     * across all pets owned by the user, respecting their notification category preferences.
     */
    fun syncUserNotifications(
        context: Context,
        userId: Int,
        repository: PetCareRepository,
        scope: CoroutineScope
    ) {
        val appContext = context.applicationContext
        val session = SessionManager.getInstance(appContext)
        val expectedGen = session.getSessionGeneration()
        if (!session.isLoggedIn() || session.getUserId() != userId || userId <= 0) {
            Log.w(TAG, "syncUserNotifications aborted: invalid or mismatched user session.")
            return
        }

        fun isSessionStillValid(): Boolean {
            return session.isLoggedIn() &&
                session.getUserId() == userId &&
                session.getSessionGeneration() == expectedGen
        }

        activeSyncJob?.cancel()
        activeSyncJob = scope.launch(Dispatchers.IO) {
            try {
                Log.d(TAG, "Syncing reminders for authenticated user ID: $userId (gen: $expectedGen)")

                // 1. Fetch all pets owned by the authenticated user to verify ownership
                val petsResult = repository.getPets()
                if (!isSessionStillValid()) {
                    Log.w(TAG, "Aborted sync after getPets: session changed or logged out.")
                    return@launch
                }

                val ownedPets = petsResult.getOrNull()
                if (ownedPets != null) {
                    val ownedPetIds = ownedPets.map { it.id }.toSet()
                    session.setOwnedPetIds(userId, ownedPetIds)

                    if (ownedPets.isEmpty()) {
                        // User has no pets -> ensure zero scheduled reminders remain
                        GroomingNotificationScheduler.cancelAll(appContext)
                        MealNotificationScheduler.cancelAll(appContext)
                        CategoryReminderScheduler.cancelAll(appContext)
                        GroomingCacheStore.clearAll(appContext)
                        FeedingScheduleStore.clearAll(appContext)
                        CategoryReminderCacheStore.clearAll(appContext)
                        Log.d(TAG, "User $userId has 0 pets; cleared all scheduled notifications.")
                        return@launch
                    }

                    // 2. Fetch preference-aware Vaccination, Medication, and Appointment reminders
                    repository.getAllEligibleReminders().onSuccess { allEligible ->
                        if (!isSessionStillValid()) return@onSuccess
                        val prefs = allEligible.preferences
                        session.saveNotificationPreferences(
                            vaccination = prefs.notifVaccination,
                            medication = prefs.notifMedication,
                            appointments = prefs.notifAppointments
                        )

                        if (prefs.notifVaccination) {
                            val vax = allEligible.vaccinations.filter { it.userId == userId && ownedPetIds.contains(it.petId) }
                            CategoryReminderCacheStore.saveVaccinations(appContext, vax)
                            CategoryReminderScheduler.rescheduleVaccinations(appContext, vax, userId)
                        } else {
                            CategoryReminderScheduler.cancelCategory(appContext, CategoryReminderScheduler.CAT_VACCINATION)
                            CategoryReminderCacheStore.clearCategory(appContext, CategoryReminderScheduler.CAT_VACCINATION)
                        }

                        if (prefs.notifMedication) {
                            val meds = allEligible.medications.filter { it.userId == userId && ownedPetIds.contains(it.petId) }
                            CategoryReminderCacheStore.saveMedications(appContext, meds)
                            CategoryReminderScheduler.rescheduleMedications(appContext, meds, userId)
                        } else {
                            CategoryReminderScheduler.cancelCategory(appContext, CategoryReminderScheduler.CAT_MEDICATION)
                            CategoryReminderCacheStore.clearCategory(appContext, CategoryReminderScheduler.CAT_MEDICATION)
                        }

                        if (prefs.notifAppointments) {
                            val appts = allEligible.appointments.filter { it.userId == userId && ownedPetIds.contains(it.petId) }
                            CategoryReminderCacheStore.saveAppointments(appContext, appts)
                            CategoryReminderScheduler.rescheduleAppointments(appContext, appts, userId)
                        } else {
                            CategoryReminderScheduler.cancelCategory(appContext, CategoryReminderScheduler.CAT_APPOINTMENTS)
                            CategoryReminderCacheStore.clearCategory(appContext, CategoryReminderScheduler.CAT_APPOINTMENTS)
                            GroomingNotificationScheduler.cancelAll(appContext)
                        }
                    }

                    // 3. Fetch grooming reminders across all pets for this user (only schedule if appointment notifs enabled)
                    val groomingResult = repository.getGroomingReminders(petId = null)
                    if (!isSessionStillValid()) {
                        Log.w(TAG, "Aborted sync after getGroomingReminders: session changed or logged out.")
                        return@launch
                    }
                    groomingResult.onSuccess { reminders ->
                        val verifiedReminders = reminders.filter {
                            it.userId == userId && ownedPetIds.contains(it.petId)
                        }
                        GroomingNotificationScheduler.cancelAll(appContext)
                        GroomingCacheStore.saveReminders(appContext, verifiedReminders)
                        if (session.isAppointmentNotifEnabled()) {
                            GroomingNotificationScheduler.rescheduleAll(appContext, verifiedReminders, userId)
                            Log.d(TAG, "Scheduled ${verifiedReminders.size} grooming reminders for user $userId")
                        }
                    }

                    // 4. Fetch meal schedules for every pet owned by this user
                    MealNotificationScheduler.cancelAll(appContext)
                    FeedingScheduleStore.clearAll(appContext)
                    ownedPets.forEach { pet ->
                        if (!isSessionStillValid()) return@launch
                        val mealResult = repository.getMealSchedule(pet.id)
                        if (!isSessionStillValid()) {
                            Log.w(TAG, "Aborted meal sync for pet ${pet.id}: session changed or logged out.")
                            return@launch
                        }
                        mealResult.onSuccess { schedules ->
                            val verifiedSchedules = schedules.filter { it.petId == pet.id }
                            FeedingScheduleStore.saveSchedules(appContext, pet.id, verifiedSchedules, pet.name)
                            MealNotificationScheduler.rescheduleAllForPet(
                                context = appContext,
                                petId = pet.id,
                                petName = pet.name,
                                schedules = verifiedSchedules,
                                targetUserId = userId
                            )
                            Log.d(TAG, "Scheduled ${verifiedSchedules.size} meals for pet ${pet.name} (ID: ${pet.id}, User: $userId)")
                        }
                    }
                } else {
                    // Fallback if pets call failed transiently: still try active pet & grooming strictly checking userId
                    val groomingResult = repository.getGroomingReminders()
                    if (!isSessionStillValid()) return@launch
                    groomingResult.onSuccess { reminders ->
                        val verified = reminders.filter {
                            it.userId == userId && session.isPetOwnedByCurrentUser(it.petId)
                        }
                        GroomingCacheStore.saveReminders(appContext, verified)
                        if (session.isAppointmentNotifEnabled()) {
                            GroomingNotificationScheduler.rescheduleAll(appContext, verified, userId)
                        }
                    }

                    val activePetId = session.getActivePetId()
                    if (activePetId > 0 && isSessionStillValid()) {
                        val activePetName = session.getSavedActivePetName() ?: "Your Pet"
                        val mealResult = repository.getMealSchedule(activePetId)
                        if (!isSessionStillValid()) return@launch
                        mealResult.onSuccess { schedules ->
                            val verifiedSchedules = schedules.filter { it.petId == activePetId }
                            FeedingScheduleStore.saveSchedules(appContext, activePetId, verifiedSchedules, activePetName)
                            MealNotificationScheduler.rescheduleAllForPet(appContext, activePetId, activePetName, verifiedSchedules, userId)
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                Log.d(TAG, "syncUserNotifications cancelled cleanly.")
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing user notifications: ${e.message}", e)
            }
        }
    }
}
