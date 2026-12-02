package com.kavya.petcare.data.local

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.kavya.petcare.data.models.GroomingReminderDto

object GroomingCacheStore {
    private const val PREF_NAME = "petcare_grooming_cache"
    private const val KEY_REMINDERS = "grooming_reminders_all"
    private const val KEY_KNOWN_USERS = "known_cache_user_ids"
    private val gson = Gson()

    private fun getActiveUserId(context: Context): Int {
        val session = com.kavya.petcare.data.session.SessionManager.getInstance(context)
        return if (session.isLoggedIn()) session.getUserId() else -1
    }

    private fun getPrefs(context: Context, explicitUserId: Int? = null): SharedPreferences? {
        val userId = explicitUserId ?: getActiveUserId(context)
        if (userId <= 0) return null
        return context.getSharedPreferences("${PREF_NAME}_u$userId", Context.MODE_PRIVATE)
    }

    private fun trackKnownUser(context: Context, userId: Int) {
        if (userId <= 0) return
        val root = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val users = root.getStringSet(KEY_KNOWN_USERS, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (users.add(userId.toString())) {
            root.edit().putStringSet(KEY_KNOWN_USERS, users).apply()
        }
    }

    fun saveReminders(context: Context, reminders: List<GroomingReminderDto>) {
        val userId = getActiveUserId(context)
        val prefs = getPrefs(context, userId) ?: return
        trackKnownUser(context, userId)
        val scoped = reminders.filter { it.userId <= 0 || it.userId == userId }
        val json = gson.toJson(scoped)
        prefs.edit().putString(KEY_REMINDERS, json).apply()
    }

    fun mergeRemindersForPet(context: Context, petId: Int, petReminders: List<GroomingReminderDto>) {
        val userId = getActiveUserId(context)
        if (userId <= 0 || petId <= 0) return
        val otherPets = getReminders(context).filter { it.petId != petId }
        saveReminders(context, petReminders + otherPets)
    }

    fun getReminders(context: Context): List<GroomingReminderDto> {
        val userId = getActiveUserId(context)
        val prefs = getPrefs(context, userId) ?: return emptyList()
        val json = prefs.getString(KEY_REMINDERS, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<GroomingReminderDto>>() {}.type
            val list: List<GroomingReminderDto> = gson.fromJson(json, type) ?: emptyList()
            list.filter { it.userId <= 0 || it.userId == userId }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun upsertReminder(context: Context, reminder: GroomingReminderDto) {
        val userId = getActiveUserId(context)
        if (userId <= 0) return
        if (reminder.userId > 0 && reminder.userId != userId) return
        val current = getReminders(context).toMutableList()
        val index = current.indexOfFirst { it.id == reminder.id }
        if (index >= 0) {
            current[index] = reminder
        } else {
            current.add(0, reminder)
        }
        saveReminders(context, current)
    }

    fun removeReminder(context: Context, reminderId: Int) {
        val current = getReminders(context).filter { it.id != reminderId }
        saveReminders(context, current)
    }

    fun removeRemindersForPet(context: Context, petId: Int) {
        if (petId <= 0) return
        val current = getReminders(context).filter { it.petId != petId }
        saveReminders(context, current)
    }

    fun updateStatus(context: Context, reminderId: Int, newStatus: String) {
        val current = getReminders(context).map {
            if (it.id == reminderId) it.copy(status = newStatus) else it
        }
        saveReminders(context, current)
    }

    fun clearAll(context: Context) {
        val userId = com.kavya.petcare.data.session.SessionManager.getInstance(context).getUserId()
        if (userId > 0) {
            context.getSharedPreferences("${PREF_NAME}_u$userId", Context.MODE_PRIVATE).edit().clear().apply()
        }
        val root = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val knownUsers = root.getStringSet(KEY_KNOWN_USERS, emptySet()) ?: emptySet()
        knownUsers.forEach { idStr ->
            idStr.toIntOrNull()?.takeIf { it > 0 }?.let { knownId ->
                context.getSharedPreferences("${PREF_NAME}_u$knownId", Context.MODE_PRIVATE).edit().clear().apply()
            }
        }
        root.edit().clear().apply()
    }
}
