package com.kavya.petcare.data.session

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SessionManager private constructor(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREF_NAME = "petcare_session_prefs"
        private const val KEY_AUTH_TOKEN = "key_auth_token"
        private const val KEY_USER_ID = "key_user_id"
        private const val KEY_USER_NAME = "key_user_name"
        private const val KEY_USER_EMAIL = "key_user_email"
        private const val KEY_USER_AVATAR_URL = "key_user_avatar_url"
        private const val KEY_ACTIVE_PET_ID = "key_active_pet_id"
        private const val KEY_ACTIVE_PET_NAME = "key_active_pet_name"
        private const val KEY_ACTIVE_PET_TYPE = "key_active_pet_type"
        private const val KEY_ACTIVE_PET_BREED = "key_active_pet_breed"
        private const val KEY_ACTIVE_PET_AGE = "key_active_pet_age"
        private const val KEY_ACTIVE_PET_WEIGHT = "key_active_pet_weight"
        private const val KEY_ACTIVE_PET_IMAGE_URL = "key_active_pet_image_url"
        private const val KEY_ACTIVE_PET_GENDER = "key_active_pet_gender"
        private const val KEY_ACTIVE_PET_MICROCHIP = "key_active_pet_microchip"
        private const val KEY_ACTIVE_PET_HEALTH_SCORE = "key_active_pet_health_score"
        private const val KEY_ACTIVE_PET_VACCINATION = "key_active_pet_vaccination"
        private const val KEY_BASE_URL = "key_base_url"
        private const val KEY_ONBOARDING_COMPLETED = "key_onboarding_completed"
        private const val KEY_THEME_MODE = "key_theme_mode"
        private const val KEY_FONT_SIZE = "key_font_size"
        private const val KEY_SESSION_GENERATION = "key_session_generation"
        private const val KEY_OWNED_PET_IDS = "key_owned_pet_ids"
        private const val KEY_OWNED_PETS_USER_ID = "key_owned_pets_user_id"
        private const val KEY_NOTIF_VACCINATION = "key_notif_vaccination"
        private const val KEY_NOTIF_MEDICATION = "key_notif_medication"
        private const val KEY_NOTIF_APPOINTMENTS = "key_notif_appointments"

        @Volatile
        private var INSTANCE: SessionManager? = null

        fun getInstance(context: Context): SessionManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SessionManager(context).also { INSTANCE = it }
            }
        }
    }

    fun saveAuthSession(token: String, userId: Int, userName: String, email: String, activePetId: Int? = null) {
        val nextGen = prefs.getLong(KEY_SESSION_GENERATION, 0L) + 1L
        prefs.edit().apply {
            putLong(KEY_SESSION_GENERATION, nextGen)
            putString(KEY_AUTH_TOKEN, token)
            putInt(KEY_USER_ID, userId)
            putString(KEY_USER_NAME, userName)
            putString(KEY_USER_EMAIL, email)
            if (activePetId != null && activePetId > 0) {
                putInt(KEY_ACTIVE_PET_ID, activePetId)
                putInt(KEY_OWNED_PETS_USER_ID, userId)
                putStringSet(KEY_OWNED_PET_IDS, setOf(activePetId.toString()))
            } else {
                remove(KEY_ACTIVE_PET_ID)
                remove(KEY_OWNED_PETS_USER_ID)
                remove(KEY_OWNED_PET_IDS)
            }
            putBoolean(KEY_ONBOARDING_COMPLETED, true)
            apply()
        }
    }

    fun getSessionGeneration(): Long = prefs.getLong(KEY_SESSION_GENERATION, 0L)

    fun setOwnedPetIds(userId: Int, petIds: Set<Int>) {
        if (userId <= 0 || userId != getUserId()) return
        prefs.edit()
            .putInt(KEY_OWNED_PETS_USER_ID, userId)
            .putStringSet(KEY_OWNED_PET_IDS, petIds.filter { it > 0 }.map { it.toString() }.toSet())
            .apply()
    }

    fun addOwnedPetId(userId: Int, petId: Int) {
        if (userId <= 0 || petId <= 0 || userId != getUserId()) return
        val current = if (prefs.getInt(KEY_OWNED_PETS_USER_ID, -1) == userId) {
            prefs.getStringSet(KEY_OWNED_PET_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        } else {
            mutableSetOf()
        }
        current.add(petId.toString())
        prefs.edit()
            .putInt(KEY_OWNED_PETS_USER_ID, userId)
            .putStringSet(KEY_OWNED_PET_IDS, current)
            .apply()
    }

    fun removeOwnedPetId(userId: Int, petId: Int) {
        if (userId <= 0 || petId <= 0 || userId != getUserId()) return
        if (prefs.getInt(KEY_OWNED_PETS_USER_ID, -1) != userId) return
        val current = prefs.getStringSet(KEY_OWNED_PET_IDS, emptySet())?.toMutableSet() ?: return
        current.remove(petId.toString())
        prefs.edit().putStringSet(KEY_OWNED_PET_IDS, current).apply()
    }

    fun isPetOwnedByCurrentUser(petId: Int): Boolean {
        val currentUserId = getUserId()
        if (!isLoggedIn() || currentUserId <= 0 || petId <= 0) return false
        val syncedForUser = prefs.getInt(KEY_OWNED_PETS_USER_ID, -1)
        if (syncedForUser != currentUserId) {
            // Owned pets list not yet synced for this user; check active pet ID if set
            val activeId = getActivePetId()
            return activeId <= 0 || activeId == petId
        }
        val owned = prefs.getStringSet(KEY_OWNED_PET_IDS, emptySet()) ?: emptySet()
        return owned.contains(petId.toString())
    }

    fun saveNotificationPreferences(vaccination: Boolean, medication: Boolean, appointments: Boolean) {
        prefs.edit()
            .putBoolean(KEY_NOTIF_VACCINATION, vaccination)
            .putBoolean(KEY_NOTIF_MEDICATION, medication)
            .putBoolean(KEY_NOTIF_APPOINTMENTS, appointments)
            .apply()
    }

    fun isVaccinationNotifEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_VACCINATION, true)
    fun isMedicationNotifEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_MEDICATION, true)
    fun isAppointmentNotifEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_APPOINTMENTS, true)

    fun updateUserInfo(userId: Int? = null, userName: String? = null, email: String? = null, avatarUrl: String? = null) {
        prefs.edit().apply {
            if (userId != null && userId > 0) putInt(KEY_USER_ID, userId)
            if (!userName.isNullOrBlank()) putString(KEY_USER_NAME, userName)
            if (!email.isNullOrBlank()) putString(KEY_USER_EMAIL, email)
            if (avatarUrl != null) putString(KEY_USER_AVATAR_URL, avatarUrl)
            apply()
        }
    }

    fun getUserAvatarUrl(): String? = prefs.getString(KEY_USER_AVATAR_URL, null)

    fun setUserAvatarUrl(url: String?) {
        prefs.edit().putString(KEY_USER_AVATAR_URL, url).apply()
    }

    fun saveActivePetDetails(
        id: Int,
        name: String,
        type: String,
        breed: String,
        age: String,
        weight: String,
        imageUrl: String?,
        gender: String = "Female",
        microchipId: String? = null,
        healthScore: Int = 0,
        vaccinationStatus: String = ""
    ) {
        prefs.edit().apply {
            putInt(KEY_ACTIVE_PET_ID, id)
            putString(KEY_ACTIVE_PET_NAME, name)
            putString(KEY_ACTIVE_PET_TYPE, type)
            putString(KEY_ACTIVE_PET_BREED, breed)
            putString(KEY_ACTIVE_PET_AGE, age)
            putString(KEY_ACTIVE_PET_WEIGHT, weight)
            putString(KEY_ACTIVE_PET_IMAGE_URL, imageUrl)
            putString(KEY_ACTIVE_PET_GENDER, gender)
            putString(KEY_ACTIVE_PET_MICROCHIP, microchipId)
            putInt(KEY_ACTIVE_PET_HEALTH_SCORE, healthScore)
            putString(KEY_ACTIVE_PET_VACCINATION, vaccinationStatus)
            apply()
        }
    }

    fun getSavedActivePetName(): String? = prefs.getString(KEY_ACTIVE_PET_NAME, null)
    fun getSavedActivePetType(): String? = prefs.getString(KEY_ACTIVE_PET_TYPE, null)
    fun getSavedActivePetBreed(): String? = prefs.getString(KEY_ACTIVE_PET_BREED, null)
    fun getSavedActivePetAge(): String? = prefs.getString(KEY_ACTIVE_PET_AGE, null)
    fun getSavedActivePetWeight(): String? = prefs.getString(KEY_ACTIVE_PET_WEIGHT, null)
    fun getSavedActivePetImageUrl(): String? = prefs.getString(KEY_ACTIVE_PET_IMAGE_URL, null)

    fun setActivePetImageUrl(url: String?) {
        prefs.edit().putString(KEY_ACTIVE_PET_IMAGE_URL, url).apply()
    }

    fun setActivePetHealthScore(score: Int) {
        prefs.edit().putInt(KEY_ACTIVE_PET_HEALTH_SCORE, score).apply()
    }

    fun setActivePetVaccinationStatus(status: String) {
        prefs.edit().putString(KEY_ACTIVE_PET_VACCINATION, status).apply()
    }

    fun setActivePetType(type: String) {
        prefs.edit().putString(KEY_ACTIVE_PET_TYPE, type).apply()
    }
    fun getSavedActivePetGender(): String? = prefs.getString(KEY_ACTIVE_PET_GENDER, null)
    fun getSavedActivePetMicrochip(): String? = prefs.getString(KEY_ACTIVE_PET_MICROCHIP, null)
    fun getSavedActivePetHealthScore(): Int = prefs.getInt(KEY_ACTIVE_PET_HEALTH_SCORE, 0)
    fun getSavedActivePetVaccination(): String = prefs.getString(KEY_ACTIVE_PET_VACCINATION, "") ?: ""

    fun getToken(): String? = prefs.getString(KEY_AUTH_TOKEN, null)

    fun isLoggedIn(): Boolean = !getToken().isNullOrBlank()

    fun getUserId(): Int = prefs.getInt(KEY_USER_ID, -1)

    fun getUserName(): String = prefs.getString(KEY_USER_NAME, "User") ?: "User"

    fun getUserEmail(): String = prefs.getString(KEY_USER_EMAIL, "") ?: ""

    fun setActivePetId(petId: Int) {
        prefs.edit().putInt(KEY_ACTIVE_PET_ID, petId).apply()
    }

    fun getActivePetDetails(): com.kavya.petcare.data.models.PetDto? {
        val id = getActivePetId()
        val name = getSavedActivePetName()
        if (id <= 0 || name.isNullOrBlank()) return null
        return com.kavya.petcare.data.models.PetDto(
            id = id,
            name = name,
            species = getSavedActivePetType() ?: "",
            breed = getSavedActivePetBreed() ?: "",
            ageYears = getSavedActivePetAge() ?: "",
            weightKg = getSavedActivePetWeight()?.toDoubleOrNull() ?: 0.0,
            gender = getSavedActivePetGender() ?: "Female",
            imageUrl = getSavedActivePetImageUrl(),
            healthScore = getSavedActivePetHealthScore(),
            vaccinationStatus = getSavedActivePetVaccination(),
            isActive = 1
        )
    }

    fun getActivePetId(): Int = prefs.getInt(KEY_ACTIVE_PET_ID, -1)

    fun clearActivePet() {
        prefs.edit().apply {
            remove(KEY_ACTIVE_PET_ID)
            remove(KEY_ACTIVE_PET_NAME)
            remove(KEY_ACTIVE_PET_TYPE)
            remove(KEY_ACTIVE_PET_BREED)
            remove(KEY_ACTIVE_PET_AGE)
            remove(KEY_ACTIVE_PET_WEIGHT)
            remove(KEY_ACTIVE_PET_IMAGE_URL)
            remove(KEY_ACTIVE_PET_GENDER)
            remove(KEY_ACTIVE_PET_MICROCHIP)
            remove(KEY_ACTIVE_PET_HEALTH_SCORE)
            remove(KEY_ACTIVE_PET_VACCINATION)
            apply()
        }
    }

    fun saveBaseUrl(url: String) {
        prefs.edit().putString(KEY_BASE_URL, url).apply()
    }

    fun getBaseUrl(): String? = prefs.getString(KEY_BASE_URL, null)

    fun isOnboardingCompleted(): Boolean = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
    }

    // Appearance Preferences Flow & Storage
    private val _themeModeFlow = MutableStateFlow(getThemeMode())
    val themeModeFlow: StateFlow<String> = _themeModeFlow.asStateFlow()

    private val _fontSizeFlow = MutableStateFlow(getFontSize())
    val fontSizeFlow: StateFlow<String> = _fontSizeFlow.asStateFlow()

    fun getThemeMode(): String = prefs.getString(KEY_THEME_MODE, "system") ?: "system"

    fun setThemeMode(mode: String) {
        val normalized = when (mode.lowercase()) {
            "light" -> "light"
            "dark" -> "dark"
            else -> "system"
        }
        prefs.edit().putString(KEY_THEME_MODE, normalized).apply()
        _themeModeFlow.value = normalized
    }

    fun getFontSize(): String = prefs.getString(KEY_FONT_SIZE, "normal") ?: "normal"

    fun setFontSize(size: String) {
        val normalized = when (size.lowercase()) {
            "small" -> "small"
            "large" -> "large"
            else -> "normal"
        }
        prefs.edit().putString(KEY_FONT_SIZE, normalized).apply()
        _fontSizeFlow.value = normalized
    }

    fun clearSession() {
        val nextGen = prefs.getLong(KEY_SESSION_GENERATION, 0L) + 1L
        prefs.edit().apply {
            putLong(KEY_SESSION_GENERATION, nextGen)
            remove(KEY_AUTH_TOKEN)
            remove(KEY_USER_ID)
            remove(KEY_USER_NAME)
            remove(KEY_USER_EMAIL)
            remove(KEY_USER_AVATAR_URL)
            remove(KEY_OWNED_PET_IDS)
            remove(KEY_OWNED_PETS_USER_ID)
            remove(KEY_NOTIF_VACCINATION)
            remove(KEY_NOTIF_MEDICATION)
            remove(KEY_NOTIF_APPOINTMENTS)
            remove(KEY_ACTIVE_PET_ID)
            remove(KEY_ACTIVE_PET_NAME)
            remove(KEY_ACTIVE_PET_TYPE)
            remove(KEY_ACTIVE_PET_BREED)
            remove(KEY_ACTIVE_PET_AGE)
            remove(KEY_ACTIVE_PET_WEIGHT)
            remove(KEY_ACTIVE_PET_IMAGE_URL)
            remove(KEY_ACTIVE_PET_GENDER)
            remove(KEY_ACTIVE_PET_MICROCHIP)
            remove(KEY_ACTIVE_PET_HEALTH_SCORE)
            remove(KEY_ACTIVE_PET_VACCINATION)
            apply()
        }
    }
}

