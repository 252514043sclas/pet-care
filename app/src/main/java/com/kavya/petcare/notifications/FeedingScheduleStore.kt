package com.kavya.petcare.notifications

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.kavya.petcare.data.models.MealScheduleDto

object FeedingScheduleStore {
    private const val PREF_NAME = "petcare_feeding_schedules_cache"
    private const val KEY_SCHEDULE_PREFIX = "pet_schedules_"
    private const val KEY_PET_NAME_PREFIX = "pet_name_"
    private const val KEY_ALL_PET_IDS = "all_registered_pet_ids"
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

    fun savePetName(context: Context, petId: Int, petName: String) {
        if (petId <= 0 || petName.isBlank()) return
        val userId = getActiveUserId(context)
        val prefs = getPrefs(context, userId) ?: return
        trackKnownUser(context, userId)
        prefs.edit().putString(KEY_PET_NAME_PREFIX + petId, petName).apply()
    }

    fun getPetName(context: Context, petId: Int): String {
        if (petId <= 0) return "Your Pet"
        val prefs = getPrefs(context) ?: return "Your Pet"
        return prefs.getString(KEY_PET_NAME_PREFIX + petId, null) ?: "Your Pet"
    }

    fun saveSchedules(context: Context, petId: Int, schedules: List<MealScheduleDto>, petName: String? = null) {
        if (petId <= 0) return
        val userId = getActiveUserId(context)
        val prefs = getPrefs(context, userId) ?: return
        trackKnownUser(context, userId)
        val json = gson.toJson(schedules)
        val allIds = getAllStoredPetIds(context).toMutableSet().apply { add(petId) }

        val editor = prefs.edit()
            .putString(KEY_SCHEDULE_PREFIX + petId, json)
            .putStringSet(KEY_ALL_PET_IDS, allIds.map { it.toString() }.toSet())
        if (!petName.isNullOrBlank()) {
            editor.putString(KEY_PET_NAME_PREFIX + petId, petName)
        }
        editor.apply()
    }

    fun getSchedules(context: Context, petId: Int): List<MealScheduleDto> {
        if (petId <= 0) return emptyList()
        val prefs = getPrefs(context) ?: return emptyList()
        val json = prefs.getString(KEY_SCHEDULE_PREFIX + petId, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<MealScheduleDto>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun updateScheduleInCache(context: Context, petId: Int, updated: MealScheduleDto) {
        if (petId <= 0) return
        val existing = getSchedules(context, petId).toMutableList()
        val index = existing.indexOfFirst { it.id == updated.id }
        if (index >= 0) {
            existing[index] = updated
        } else {
            existing.add(updated)
        }
        saveSchedules(context, petId, existing)
    }

    fun deleteScheduleFromCache(context: Context, petId: Int, scheduleId: Int) {
        if (petId <= 0) return
        val existing = getSchedules(context, petId).filter { it.id != scheduleId }
        saveSchedules(context, petId, existing)
    }

    fun clearPet(context: Context, petId: Int) {
        if (petId <= 0) return
        val prefs = getPrefs(context) ?: return
        val allIds = getAllStoredPetIds(context).toMutableSet().apply { remove(petId) }
        prefs.edit()
            .remove(KEY_SCHEDULE_PREFIX + petId)
            .remove(KEY_PET_NAME_PREFIX + petId)
            .putStringSet(KEY_ALL_PET_IDS, allIds.map { it.toString() }.toSet())
            .apply()
    }

    fun getAllStoredPetIds(context: Context): Set<Int> {
        val prefs = getPrefs(context) ?: return emptySet()
        val set = prefs.getStringSet(KEY_ALL_PET_IDS, emptySet()) ?: emptySet()
        return set.mapNotNull { it.toIntOrNull() }.filter { it > 0 }.toSet()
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
