package com.kavya.petcare

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kavya.petcare.data.local.GroomingCacheStore
import com.kavya.petcare.data.models.EligibleAppointmentDto
import com.kavya.petcare.data.models.EligibleMedicationDto
import com.kavya.petcare.data.models.EligibleVaccinationDto
import com.kavya.petcare.data.models.GroomingReminderDto
import com.kavya.petcare.data.models.MealScheduleDto
import com.kavya.petcare.data.session.SessionManager
import com.kavya.petcare.notifications.AccountNotificationManager
import com.kavya.petcare.notifications.CategoryReminderCacheStore
import com.kavya.petcare.notifications.CategoryReminderReceiver
import com.kavya.petcare.notifications.CategoryReminderScheduler
import com.kavya.petcare.notifications.FeedingScheduleStore
import com.kavya.petcare.notifications.GroomingNotificationScheduler
import com.kavya.petcare.notifications.GroomingReminderReceiver
import com.kavya.petcare.notifications.MealBootReceiver
import com.kavya.petcare.notifications.MealNotificationScheduler
import com.kavya.petcare.notifications.MealReminderReceiver
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountReminderNotificationTest {

    private lateinit var context: Context
    private lateinit var session: SessionManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        session = SessionManager.getInstance(context)
        // Ensure starting from clean state
        AccountNotificationManager.cancelAllScheduledNotifications(context)
        session.clearSession()
    }

    @Test
    fun testUserASchedulingAndLogoutCancellation() {
        // 1. Log in User A
        val userAId = 101
        session.saveAuthSession("token_a", userAId, "User A", "user_a@test.com", activePetId = 1)

        val reminderA = GroomingReminderDto(
            id = 501,
            userId = userAId,
            petId = 1,
            petName = "Buddy",
            petSpecies = "Dog",
            activity = "Bathing",
            reminderDate = "2027-01-01",
            reminderTime = "10:00 AM",
            notificationEnabled = true,
            status = "Scheduled"
        )

        // 2. Schedule reminder for User A
        GroomingNotificationScheduler.scheduleReminder(context, reminderA, userAId)

        // 3. Verify alarm pending intent was created
        val intent = Intent(context, GroomingReminderReceiver::class.java).apply {
            action = GroomingNotificationScheduler.ACTION_GROOMING_REMINDER
        }
        val requestCode = GroomingNotificationScheduler.getRequestCode(reminderA.id)
        val pendingIntentBefore = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNotNull("PendingIntent should be registered for User A reminder", pendingIntentBefore)

        // 4. Logout User A
        AccountNotificationManager.cancelAllScheduledNotifications(context)
        session.clearSession()

        // 5. Verify alarm pending intent is cancelled
        val pendingIntentAfter = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNull("PendingIntent must be cancelled on logout", pendingIntentAfter)
    }

    @Test
    fun testAccountSwitchingIsolation() {
        val userAId = 201
        val userBId = 202

        // User A logs in and saves reminders
        session.saveAuthSession("token_a", userAId, "User A", "user_a@test.com", activePetId = 1)
        val reminderA = GroomingReminderDto(
            id = 601,
            userId = userAId,
            petId = 1,
            petName = "Max",
            petSpecies = "Dog",
            activity = "Nail Trim",
            reminderDate = "2027-02-01",
            reminderTime = "11:00 AM",
            notificationEnabled = true,
            status = "Scheduled"
        )
        GroomingCacheStore.saveReminders(context, listOf(reminderA))
        GroomingNotificationScheduler.scheduleReminder(context, reminderA, userAId)

        // User A logs out
        AccountNotificationManager.cancelAllScheduledNotifications(context)
        session.clearSession()

        // User B logs in
        session.saveAuthSession("token_b", userBId, "User B", "user_b@test.com", activePetId = 2)

        // User B cache must be completely isolated and empty
        val userBCached = GroomingCacheStore.getReminders(context)
        assertTrue("User B must not see User A's cached reminders", userBCached.isEmpty())

        // Test Receiver Suppression: If an alarm intent intended for User A fires while User B is logged in
        val receiver = GroomingReminderReceiver()
        val firingIntent = Intent(context, GroomingReminderReceiver::class.java).apply {
            action = GroomingNotificationScheduler.ACTION_GROOMING_REMINDER
            putExtra(GroomingNotificationScheduler.EXTRA_USER_ID, userAId) // From User A
            putExtra(GroomingNotificationScheduler.EXTRA_REMINDER_ID, 601)
            putExtra(GroomingNotificationScheduler.EXTRA_PET_NAME, "Max")
            putExtra(GroomingNotificationScheduler.EXTRA_ACTIVITY_NAME, "Nail Trim")
        }

        // Must suppress without crashing
        receiver.onReceive(context, firingIntent)

        // User B logs out and User A logs back in
        AccountNotificationManager.cancelAllScheduledNotifications(context)
        session.clearSession()

        session.saveAuthSession("token_a", userAId, "User A", "user_a@test.com", activePetId = 1)

        // Reschedule User A reminders
        GroomingNotificationScheduler.rescheduleAll(context, listOf(reminderA), userAId)

        val intent = Intent(context, GroomingReminderReceiver::class.java).apply {
            action = GroomingNotificationScheduler.ACTION_GROOMING_REMINDER
        }
        val requestCode = GroomingNotificationScheduler.getRequestCode(reminderA.id)
        val pendingIntentRestored = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNotNull("User A reminder alarm should be restored cleanly", pendingIntentRestored)

        // Rescheduling again must not duplicate
        GroomingNotificationScheduler.rescheduleAll(context, listOf(reminderA), userAId)
        val pendingIntentNoDup = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNotNull("PendingIntent remains stable without duplicates", pendingIntentNoDup)
    }

    @Test
    fun testMealReminderIsolationAndDailyReArmProtection() {
        val userAId = 301
        val userBId = 302

        // User A logs in
        session.saveAuthSession("token_a", userAId, "User A", "user_a@test.com", activePetId = 10)
        val scheduleA = MealScheduleDto(
            id = 701,
            petId = 10,
            mealName = "Breakfast",
            scheduledTime = "08:30 AM",
            foodName = "Kibble",
            foodQuantity = "1 cup",
            calories = 300,
            isReminderEnabled = 1
        )

        MealNotificationScheduler.scheduleMealReminder(context, scheduleA, "Charlie", 10, userAId)

        val intent = Intent(context, MealReminderReceiver::class.java).apply {
            action = MealNotificationScheduler.ACTION_MEAL_REMINDER
        }
        val requestCode = MealNotificationScheduler.getRequestCode(10, 701)
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNotNull("Meal reminder pending intent must exist for User A", pi)

        // Logout User A
        AccountNotificationManager.cancelAllScheduledNotifications(context)
        session.clearSession()

        val piAfterLogout = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNull("Meal reminder pending intent must be cancelled on logout", piAfterLogout)

        // User B logs in
        session.saveAuthSession("token_b", userBId, "User B", "user_b@test.com", activePetId = 20)

        // If MealReminderReceiver fires for User A's schedule, it must suppress and NOT re-arm
        val receiver = MealReminderReceiver()
        val firingIntent = Intent(context, MealReminderReceiver::class.java).apply {
            action = MealNotificationScheduler.ACTION_MEAL_REMINDER
            putExtra(MealNotificationScheduler.EXTRA_USER_ID, userAId) // Belongs to User A
            putExtra(MealNotificationScheduler.EXTRA_SCHEDULE_ID, 701)
            putExtra(MealNotificationScheduler.EXTRA_PET_ID, 10)
            putExtra(MealNotificationScheduler.EXTRA_PET_NAME, "Charlie")
            putExtra(MealNotificationScheduler.EXTRA_MEAL_NAME, "Breakfast")
            putExtra(MealNotificationScheduler.EXTRA_SCHEDULED_TIME, "08:30 AM")
        }

        receiver.onReceive(context, firingIntent)

        // Verify that NO alarm was re-armed for the next day
        val piCheckReArm = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNull("Logged-out user's alarm must NOT be re-armed", piCheckReArm)
    }

    @Test
    fun testBootReceiverSuppressionWhenLoggedOut() {
        // Ensure logged out
        session.clearSession()

        val bootReceiver = MealBootReceiver()
        val bootIntent = Intent(Intent.ACTION_BOOT_COMPLETED)

        // Call boot receiver while logged out
        bootReceiver.onReceive(context, bootIntent)

        // Verify 0 alarms tracked
        val prefsGrooming = context.getSharedPreferences("petcare_scheduled_grooming_alarms", Context.MODE_PRIVATE)
        val trackedGrooming = prefsGrooming.getStringSet("grooming_alarm_ids", emptySet()) ?: emptySet()
        assertTrue("No grooming alarms should be scheduled on boot when logged out", trackedGrooming.isEmpty())

        val prefsMeal = context.getSharedPreferences("petcare_scheduled_meal_alarms", Context.MODE_PRIVATE)
        val trackedMeal = prefsMeal.getStringSet("meal_alarm_keys", emptySet()) ?: emptySet()
        assertTrue("No meal alarms should be scheduled on boot when logged out", trackedMeal.isEmpty())
    }

    @Test
    fun testPetOwnershipAndMissingUserIdSuppression() {
        val userBId = 402
        val petAId = 901
        val petBId = 902

        // Log in User B who ONLY owns petBId
        session.saveAuthSession("token_b", userBId, "User B", "user_b@test.com", activePetId = petBId)
        session.setOwnedPetIds(userBId, setOf(petBId))

        // 1. Attempt to schedule a reminder for unowned petAId under User B -> must be rejected
        val forgedGrooming = GroomingReminderDto(
            id = 801,
            userId = userBId,
            petId = petAId,
            petName = "ForeignPet",
            petSpecies = "Dog",
            activity = "Bathing",
            reminderDate = "2027-03-01",
            reminderTime = "10:00 AM",
            notificationEnabled = true,
            status = "Scheduled"
        )
        GroomingNotificationScheduler.scheduleReminder(context, forgedGrooming, userBId)
        val groomingIntent = Intent(context, GroomingReminderReceiver::class.java).apply {
            action = GroomingNotificationScheduler.ACTION_GROOMING_REMINDER
        }
        val piForged = PendingIntent.getBroadcast(
            context,
            GroomingNotificationScheduler.getRequestCode(801),
            groomingIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNull("Unowned pet grooming reminder must NOT be scheduled", piForged)

        // 2. Attempt to schedule a meal for unowned petAId under User B -> must be rejected
        val forgedMeal = MealScheduleDto(
            id = 802,
            petId = petAId,
            mealName = "Dinner",
            scheduledTime = "07:00 PM",
            foodName = "Kibble",
            foodQuantity = "1 cup",
            calories = 250,
            isReminderEnabled = 1
        )
        MealNotificationScheduler.scheduleMealReminder(context, forgedMeal, "ForeignPet", petAId, userBId)
        val mealIntent = Intent(context, MealReminderReceiver::class.java).apply {
            action = MealNotificationScheduler.ACTION_MEAL_REMINDER
        }
        val piMealForged = PendingIntent.getBroadcast(
            context,
            MealNotificationScheduler.getRequestCode(petAId, 802),
            mealIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNull("Unowned pet meal reminder must NOT be scheduled", piMealForged)

        // 3. Fire MealReminderReceiver without EXTRA_USER_ID (legacy unauthenticated intent) -> must NOT re-arm
        val mealReceiver = MealReminderReceiver()
        val legacyMealIntent = Intent(context, MealReminderReceiver::class.java).apply {
            action = MealNotificationScheduler.ACTION_MEAL_REMINDER
            putExtra(MealNotificationScheduler.EXTRA_SCHEDULE_ID, 803)
            putExtra(MealNotificationScheduler.EXTRA_PET_ID, petBId)
            putExtra(MealNotificationScheduler.EXTRA_PET_NAME, "Luna")
            putExtra(MealNotificationScheduler.EXTRA_MEAL_NAME, "Breakfast")
            putExtra(MealNotificationScheduler.EXTRA_SCHEDULED_TIME, "08:00 AM")
        }
        mealReceiver.onReceive(context, legacyMealIntent)
        val piLegacy = PendingIntent.getBroadcast(
            context,
            MealNotificationScheduler.getRequestCode(petBId, 803),
            mealIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNull("Legacy alarm missing EXTRA_USER_ID must NOT re-arm", piLegacy)
    }

    @Test
    fun testSessionGenerationAndCacheWipeAcrossAccountSwitch() {
        val userAId = 501
        val userBId = 502

        session.saveAuthSession("token_a", userAId, "User A", "user_a@test.com", activePetId = 51)
        val genA = session.getSessionGeneration()
        FeedingScheduleStore.saveSchedules(
            context,
            51,
            listOf(MealScheduleDto(id = 901, petId = 51, mealName = "Lunch", scheduledTime = "12:00 PM", calories = 200, isReminderEnabled = 1)),
            "Buddy"
        )
        assertFalse(FeedingScheduleStore.getSchedules(context, 51).isEmpty())

        // Simulate 401 session expiration clearing session BEFORE cache clear runs
        session.clearSession()
        val genCleared = session.getSessionGeneration()
        assertTrue("Session generation must increment on clearSession", genCleared > genA)

        AccountNotificationManager.cancelAllScheduledNotifications(context)

        // Log in as User B and verify User A cache was wiped even after prior clearSession
        session.saveAuthSession("token_b", userBId, "User B", "user_b@test.com", activePetId = 52)
        val genB = session.getSessionGeneration()
        assertTrue("Session generation must increment on new login", genB > genCleared)
        assertTrue("User B must see 0 meal schedules for Pet 51", FeedingScheduleStore.getSchedules(context, 51).isEmpty())
    }

    @Test
    fun testCategoryReminderSchedulingCancellationAndAccountIsolation() {
        val userAId = 601
        val userBId = 602
        val petA1 = 61
        val petA2 = 62
        val petB1 = 63

        // Format future date (2 days from now) so alarms always register cleanly
        val cal = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, 2) }
        val futureDate = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(cal.time)

        // 1. User A logs in with 2 pets and all 3 categories enabled
        session.saveAuthSession("token_a", userAId, "User A", "user_a@test.com", activePetId = petA1)
        session.setOwnedPetIds(userAId, setOf(petA1, petA2))
        session.saveNotificationPreferences(vaccination = true, medication = true, appointments = true)

        val vax = EligibleVaccinationDto(
            vaccineId = 11,
            userId = userAId,
            petId = petA1,
            petName = "Shero",
            petSpecies = "Dog",
            vaccineName = "Rabies",
            vaccinationDate = "2025-12-01",
            nextDueDate = futureDate,
            daysUntilDue = 2,
            status = "DUE SOON"
        )
        val med = EligibleMedicationDto(
            id = 22,
            petId = petA2,
            userId = userAId,
            petName = "Coco",
            petSpecies = "Cat",
            medicineName = "Amoxicillin",
            dosage = "1 tablet",
            frequency = "Daily",
            scheduledTime = "09:00 AM",
            startDate = "2026-12-01",
            isActive = true
        )
        val apptScheduled = EligibleAppointmentDto(
            id = 33,
            source = "vet_appointment",
            petId = petA1,
            userId = userAId,
            petName = "Shero",
            petSpecies = "Dog",
            appointmentType = "Veterinary Appointment",
            title = "Annual Checkup",
            appointmentDate = futureDate,
            appointmentTime = "10:00 AM",
            status = "Scheduled"
        )
        val apptCancelled = apptScheduled.copy(id = 34, status = "Cancelled", title = "Cancelled Checkup")

        CategoryReminderCacheStore.saveVaccinations(context, listOf(vax))
        CategoryReminderCacheStore.saveMedications(context, listOf(med))
        CategoryReminderCacheStore.saveAppointments(context, listOf(apptScheduled, apptCancelled))

        CategoryReminderScheduler.rescheduleVaccinations(context, listOf(vax), userAId)
        CategoryReminderScheduler.rescheduleMedications(context, listOf(med), userAId)
        CategoryReminderScheduler.rescheduleAppointments(context, listOf(apptScheduled, apptCancelled), userAId)

        val catIntent = Intent(context, CategoryReminderReceiver::class.java).apply {
            action = CategoryReminderScheduler.ACTION_CATEGORY_REMINDER
        }
        val piVax = PendingIntent.getBroadcast(
            context,
            CategoryReminderScheduler.getRequestCode(userAId, CategoryReminderScheduler.CAT_VACCINATION, 11, "vaccine"),
            catIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        val piMed = PendingIntent.getBroadcast(
            context,
            CategoryReminderScheduler.getRequestCode(userAId, CategoryReminderScheduler.CAT_MEDICATION, 22, "medication"),
            catIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        val piAppt = PendingIntent.getBroadcast(
            context,
            CategoryReminderScheduler.getRequestCode(userAId, CategoryReminderScheduler.CAT_APPOINTMENTS, 33, "vet_appointment"),
            catIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        val piCancelled = PendingIntent.getBroadcast(
            context,
            CategoryReminderScheduler.getRequestCode(userAId, CategoryReminderScheduler.CAT_APPOINTMENTS, 34, "vet_appointment"),
            catIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )

        assertNotNull("Vaccination reminder alarm should be scheduled", piVax)
        assertNotNull("Medication reminder alarm should be scheduled for Pet 2", piMed)
        assertNotNull("Scheduled appointment alarm should be scheduled", piAppt)
        assertNull("Cancelled appointment must NOT be scheduled", piCancelled)

        // 2. Disable ONLY Vaccination category -> Vaccination alarm cancelled, Medication & Appointment stay active
        session.saveNotificationPreferences(vaccination = false, medication = true, appointments = true)
        CategoryReminderScheduler.cancelCategory(context, CategoryReminderScheduler.CAT_VACCINATION)
        val piVaxAfterDisable = PendingIntent.getBroadcast(
            context,
            CategoryReminderScheduler.getRequestCode(userAId, CategoryReminderScheduler.CAT_VACCINATION, 11, "vaccine"),
            catIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        val piMedStillActive = PendingIntent.getBroadcast(
            context,
            CategoryReminderScheduler.getRequestCode(userAId, CategoryReminderScheduler.CAT_MEDICATION, 22, "medication"),
            catIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNull("Vaccination alarm must be cancelled when switch turned OFF", piVaxAfterDisable)
        assertNotNull("Medication alarm must remain active when only Vaccination disabled", piMedStillActive)

        // 3. Delete Pet A2 -> Pet A2's Medication alarm cancelled while Pet A1's Appointment stays active
        CategoryReminderScheduler.cancelAllForPet(context, petA2)
        val piMedAfterPetDelete = PendingIntent.getBroadcast(
            context,
            CategoryReminderScheduler.getRequestCode(userAId, CategoryReminderScheduler.CAT_MEDICATION, 22, "medication"),
            catIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNull("Deleted pet's medication alarm must be cancelled", piMedAfterPetDelete)

        // 4. Logout User A -> ALL alarms & caches cleared; User B logs in with 0 records
        AccountNotificationManager.cancelAllScheduledNotifications(context)
        session.clearSession()
        val piApptAfterLogout = PendingIntent.getBroadcast(
            context,
            CategoryReminderScheduler.getRequestCode(userAId, CategoryReminderScheduler.CAT_APPOINTMENTS, 33, "vet_appointment"),
            catIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        assertNull("Appointment alarm must be cancelled on logout", piApptAfterLogout)

        session.saveAuthSession("token_b", userBId, "User B", "user_b@test.com", activePetId = petB1)
        session.setOwnedPetIds(userBId, setOf(petB1))
        assertTrue("User B must see 0 vaccinations", CategoryReminderCacheStore.getVaccinations(context).isEmpty())
        assertTrue("User B must see 0 medications", CategoryReminderCacheStore.getMedications(context).isEmpty())
        assertTrue("User B must see 0 appointments", CategoryReminderCacheStore.getAppointments(context).isEmpty())

        // 5. Empty records under enabled switches schedules 0 alarms
        CategoryReminderScheduler.rescheduleVaccinations(context, emptyList(), userBId)
        CategoryReminderScheduler.rescheduleMedications(context, emptyList(), userBId)
        CategoryReminderScheduler.rescheduleAppointments(context, emptyList(), userBId)
        val trackedPrefs = context.getSharedPreferences("petcare_scheduled_category_alarms", Context.MODE_PRIVATE)
        assertTrue(
            "Empty records must schedule zero alarms",
            (trackedPrefs.getStringSet("tracked_entries", emptySet()) ?: emptySet()).isEmpty()
        )
    }
}
