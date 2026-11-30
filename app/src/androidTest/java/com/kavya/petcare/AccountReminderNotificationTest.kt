package com.kavya.petcare

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kavya.petcare.data.local.GroomingCacheStore
import com.kavya.petcare.data.models.GroomingReminderDto
import com.kavya.petcare.data.models.MealScheduleDto
import com.kavya.petcare.data.session.SessionManager
import com.kavya.petcare.notifications.AccountNotificationManager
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
}
