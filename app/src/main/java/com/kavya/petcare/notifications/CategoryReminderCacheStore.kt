package com.kavya.petcare.notifications

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.kavya.petcare.data.models.EligibleAppointmentDto
import com.kavya.petcare.data.models.EligibleMedicationDto
import com.kavya.petcare.data.models.EligibleVaccinationDto
import com.kavya.petcare.data.session.SessionManager

object CategoryReminderCacheStore {
    private const val PREF_NAME = "petcare_category_reminders_cache"
    private const val KEY_VACCINATIONS = "vaccinations_cache"
    private const val KEY_MEDICATIONS = "medications_cache"
    private const val KEY_APPOINTMENTS = "appointments_cache"
    private const val KEY_TRIGGERED_SIGNATURES = "triggered_signatures"
    private const val KEY_KNOWN_USERS = "known_cache_user_ids"
    private val gson = Gson()

    private fun getActiveUserId(context: Context): Int {
        val session = SessionManager.getInstance(context)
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

    fun saveVaccinations(context: Context, items: List<EligibleVaccinationDto>) {
        val userId = getActiveUserId(context)
        val prefs = getPrefs(context, userId) ?: return
        trackKnownUser(context, userId)
        val scoped = items.filter { it.userId <= 0 || it.userId == userId }
        prefs.edit().putString(KEY_VACCINATIONS, gson.toJson(scoped)).apply()
    }

    fun getVaccinations(context: Context): List<EligibleVaccinationDto> {
        val userId = getActiveUserId(context)
        val prefs = getPrefs(context, userId) ?: return emptyList()
        val json = prefs.getString(KEY_VACCINATIONS, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<EligibleVaccinationDto>>() {}.type
            (gson.fromJson<List<EligibleVaccinationDto>>(json, type) ?: emptyList())
                .filter { it.userId <= 0 || it.userId == userId }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveMedications(context: Context, items: List<EligibleMedicationDto>) {
        val userId = getActiveUserId(context)
        val prefs = getPrefs(context, userId) ?: return
        trackKnownUser(context, userId)
        val scoped = items.filter { it.userId <= 0 || it.userId == userId }
        prefs.edit().putString(KEY_MEDICATIONS, gson.toJson(scoped)).apply()
    }

    fun getMedications(context: Context): List<EligibleMedicationDto> {
        val userId = getActiveUserId(context)
        val prefs = getPrefs(context, userId) ?: return emptyList()
        val json = prefs.getString(KEY_MEDICATIONS, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<EligibleMedicationDto>>() {}.type
            (gson.fromJson<List<EligibleMedicationDto>>(json, type) ?: emptyList())
                .filter { it.userId <= 0 || it.userId == userId }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveAppointments(context: Context, items: List<EligibleAppointmentDto>) {
        val userId = getActiveUserId(context)
        val prefs = getPrefs(context, userId) ?: return
        trackKnownUser(context, userId)
        val scoped = items.filter { it.userId <= 0 || it.userId == userId }
        prefs.edit().putString(KEY_APPOINTMENTS, gson.toJson(scoped)).apply()
    }

    fun getAppointments(context: Context): List<EligibleAppointmentDto> {
        val userId = getActiveUserId(context)
        val prefs = getPrefs(context, userId) ?: return emptyList()
        val json = prefs.getString(KEY_APPOINTMENTS, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<EligibleAppointmentDto>>() {}.type
            (gson.fromJson<List<EligibleAppointmentDto>>(json, type) ?: emptyList())
                .filter { it.userId <= 0 || it.userId == userId }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clearCategory(context: Context, category: String) {
        val prefs = getPrefs(context) ?: return
        val key = when (category) {
            CategoryReminderScheduler.CAT_VACCINATION -> KEY_VACCINATIONS
            CategoryReminderScheduler.CAT_MEDICATION -> KEY_MEDICATIONS
            CategoryReminderScheduler.CAT_APPOINTMENTS -> KEY_APPOINTMENTS
            else -> return
        }
        prefs.edit().remove(key).apply()
    }

    fun wasTriggered(context: Context, category: String, recordId: Int, signature: String): Boolean {
        val prefs = getPrefs(context) ?: return false
        val set = prefs.getStringSet(KEY_TRIGGERED_SIGNATURES, emptySet()) ?: return false
        return set.contains("$category|$recordId|$signature")
    }

    fun markTriggered(context: Context, category: String, recordId: Int, signature: String) {
        if (signature.isBlank()) return
        val userId = getActiveUserId(context)
        val prefs = getPrefs(context, userId) ?: return
        trackKnownUser(context, userId)
        val set = prefs.getStringSet(KEY_TRIGGERED_SIGNATURES, emptySet())?.toMutableSet() ?: mutableSetOf()
        set.removeAll { it.startsWith("$category|$recordId|") }
        set.add("$category|$recordId|$signature")
        prefs.edit().putStringSet(KEY_TRIGGERED_SIGNATURES, set).apply()
    }

    fun clearTriggeredForRecord(context: Context, category: String, recordId: Int) {
        val prefs = getPrefs(context) ?: return
        val set = prefs.getStringSet(KEY_TRIGGERED_SIGNATURES, emptySet())?.toMutableSet() ?: return
        if (set.removeAll { it.startsWith("$category|$recordId|") }) {
            prefs.edit().putStringSet(KEY_TRIGGERED_SIGNATURES, set).apply()
        }
    }

    fun removePetItems(context: Context, petId: Int) {
        if (petId <= 0) return
        saveVaccinations(context, getVaccinations(context).filter { it.petId != petId })
        saveMedications(context, getMedications(context).filter { it.petId != petId })
        saveAppointments(context, getAppointments(context).filter { it.petId != petId })
    }

    fun clearAll(context: Context) {
        val userId = SessionManager.getInstance(context).getUserId()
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
