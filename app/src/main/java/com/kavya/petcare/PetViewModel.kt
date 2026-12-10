package com.kavya.petcare

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kavya.petcare.data.local.WeightMealCacheStore
import com.kavya.petcare.data.models.*
import com.kavya.petcare.data.repository.PetCareRepository
import com.kavya.petcare.data.session.SessionManager
import com.kavya.petcare.data.local.GroomingCacheStore
import com.kavya.petcare.notifications.FeedingScheduleStore
import com.kavya.petcare.notifications.MealNotificationScheduler
import com.kavya.petcare.notifications.GroomingNotificationScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// ----------------------------------------------------
// UI Models (Retained for 100% UI Compatibility)
// ----------------------------------------------------
data class PetProfile(
    val id: String = "",
    val name: String = "",
    val type: String = "",
    val breed: String = "",
    val age: String = "",
    val weight: String = "",
    val healthScore: Int = 0,
    val gender: String = "Female",
    val microchipId: String = "",
    val vaccinationStatus: String = "",
    val imageUrl: String? = null
) {
    val hasPet: Boolean get() = id.isNotBlank() && id != "-1" && id != "0" && name.isNotBlank()
}

data class CareReminder(
    val id: String,
    val title: String,
    val time: String,
    val isCompleted: Boolean = false
)

data class MealEntry(
    val id: String,
    val mealName: String,
    val calories: Int,
    val time: String
)

data class WeightEntry(
    val date: String,
    val weightKg: Float
)

// ----------------------------------------------------
// Production-Ready MVVM ViewModel
// ----------------------------------------------------
class PetViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PetCareRepository(application.applicationContext)
    private val session = SessionManager.getInstance(application.applicationContext)

    private fun isCurrentSession(expectedUserId: Int, expectedGen: Long): Boolean {
        return session.isLoggedIn() &&
            expectedUserId > 0 &&
            session.getUserId() == expectedUserId &&
            session.getSessionGeneration() == expectedGen
    }

    // UI Loading & Error StateFlows
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    // Active Pet Profile StateFlow initialized from persistent SessionManager
    private val _activePet = MutableStateFlow(
        if (session.getActivePetId() > 0 && !session.getSavedActivePetName().isNullOrBlank()) {
            PetProfile(
                id = session.getActivePetId().toString(),
                name = session.getSavedActivePetName() ?: "",
                type = session.getSavedActivePetType() ?: "",
                breed = session.getSavedActivePetBreed() ?: "",
                age = session.getSavedActivePetAge() ?: "",
                weight = session.getSavedActivePetWeight() ?: "",
                healthScore = session.getSavedActivePetHealthScore(),
                gender = session.getSavedActivePetGender() ?: "Female",
                microchipId = session.getSavedActivePetMicrochip() ?: "",
                vaccinationStatus = session.getSavedActivePetVaccination(),
                imageUrl = session.getSavedActivePetImageUrl()
            )
        } else {
            PetProfile()
        }
    )
    val activePet: StateFlow<PetProfile> = _activePet.asStateFlow()

    // User Avatar StateFlow
    private val _userAvatarUrl = MutableStateFlow<String?>(session.getUserAvatarUrl())
    val userAvatarUrl: StateFlow<String?> = _userAvatarUrl.asStateFlow()

    // Reminders StateFlow
    private val _reminders = MutableStateFlow<List<CareReminder>>(emptyList())
    val reminders: StateFlow<List<CareReminder>> = _reminders.asStateFlow()

    // Meals StateFlow (NO hardcoded dummy data)
    private val _meals = MutableStateFlow<List<MealEntry>>(emptyList())
    val meals: StateFlow<List<MealEntry>> = _meals.asStateFlow()

    // Persistent Meal History StateFlow (from MySQL + local cache)
    private val _mealHistory = MutableStateFlow<List<MealEntryDto>>(emptyList())
    val mealHistory: StateFlow<List<MealEntryDto>> = _mealHistory.asStateFlow()

    private val _isLoadingMeals = MutableStateFlow(false)
    val isLoadingMeals: StateFlow<Boolean> = _isLoadingMeals.asStateFlow()

    private val _mealHistoryError = MutableStateFlow<String?>(null)
    val mealHistoryError: StateFlow<String?> = _mealHistoryError.asStateFlow()

    // Dynamic Food Analysis StateFlows (Calories + Species Safety)
    private val _foodAnalysis = MutableStateFlow<FoodAnalysisDto?>(null)
    val foodAnalysis: StateFlow<FoodAnalysisDto?> = _foodAnalysis.asStateFlow()

    private val _isAnalyzingFood = MutableStateFlow(false)
    val isAnalyzingFood: StateFlow<Boolean> = _isAnalyzingFood.asStateFlow()

    private val _foodAnalysisError = MutableStateFlow<String?>(null)
    val foodAnalysisError: StateFlow<String?> = _foodAnalysisError.asStateFlow()

    // Feeding Schedule / Meal Schedules StateFlow
    private val _mealSchedules = MutableStateFlow<List<MealScheduleDto>>(emptyList())
    val mealSchedules: StateFlow<List<MealScheduleDto>> = _mealSchedules.asStateFlow()

    // Diet Summary StateFlow
    private val _dietSummary = MutableStateFlow<DietSummaryDto?>(null)
    val dietSummary: StateFlow<DietSummaryDto?> = _dietSummary.asStateFlow()

    // Weight History StateFlow (NO hardcoded dummy data)
    private val _weightHistory = MutableStateFlow<List<WeightEntry>>(emptyList())
    val weightHistory: StateFlow<List<WeightEntry>> = _weightHistory.asStateFlow()

    // Persistent Weight Tracker StateFlows (from MySQL + local cache)
    private val _weightOverview = MutableStateFlow<WeightOverviewDto?>(null)
    val weightOverview: StateFlow<WeightOverviewDto?> = _weightOverview.asStateFlow()

    private val _weightEntries = MutableStateFlow<List<WeightEntryDto>>(emptyList())
    val weightEntries: StateFlow<List<WeightEntryDto>> = _weightEntries.asStateFlow()

    // Safe vs Toxic Foods
    private val _safeToxicFoods = MutableStateFlow<List<SafeToxicFoodDto>>(emptyList())
    val safeToxicFoods: StateFlow<List<SafeToxicFoodDto>> = _safeToxicFoods.asStateFlow()

    // Care Calendar Tasks
    private val _calendarTasks = MutableStateFlow<List<CalendarTaskDto>>(emptyList())
    val calendarTasks: StateFlow<List<CalendarTaskDto>> = _calendarTasks.asStateFlow()

    // Grooming Guides
    private val _groomingGuides = MutableStateFlow<List<GroomingGuideDto>>(emptyList())
    val groomingGuides: StateFlow<List<GroomingGuideDto>> = _groomingGuides.asStateFlow()

    private val _conditionDetail = MutableStateFlow<ConditionGuideDto?>(null)
    val conditionDetail: StateFlow<ConditionGuideDto?> = _conditionDetail.asStateFlow()

    // All User Pets (for Pet Management)
    private val _allPets = MutableStateFlow<List<PetDto>>(emptyList())
    val allPets: StateFlow<List<PetDto>> = _allPets.asStateFlow()

    // User Preferences (Notifications & Theme)
    private val _preferences = MutableStateFlow(
        PreferencesDto(
            userId = session.getUserId().coerceAtLeast(0),
            notifVaccination = session.isVaccinationNotifEnabled(),
            notifMedication = session.isMedicationNotifEnabled(),
            notifAppointments = session.isAppointmentNotifEnabled(),
            themeMode = session.getThemeMode(),
            fontSize = session.getFontSize()
        )
    )
    val preferences: StateFlow<PreferencesDto> = _preferences.asStateFlow()

    private val _isSavingPreferences = MutableStateFlow(false)
    val isSavingPreferences: StateFlow<Boolean> = _isSavingPreferences.asStateFlow()

    // Dynamic Grooming Calendar Reminders
    private val _groomingReminders = MutableStateFlow<List<GroomingReminderDto>>(emptyList())
    val groomingReminders: StateFlow<List<GroomingReminderDto>> = _groomingReminders.asStateFlow()

    private val _isLoadingGrooming = MutableStateFlow<Boolean>(false)
    val isLoadingGrooming: StateFlow<Boolean> = _isLoadingGrooming.asStateFlow()

    private val _groomingError = MutableStateFlow<String?>(null)
    val groomingError: StateFlow<String?> = _groomingError.asStateFlow()

    // Dynamic Pet Health Score & Records
    private val _healthScoreOverview = MutableStateFlow<PetHealthScoreOverviewDto?>(null)
    val healthScoreOverview: StateFlow<PetHealthScoreOverviewDto?> = _healthScoreOverview.asStateFlow()

    private val _isLoadingHealthScore = MutableStateFlow<Boolean>(false)
    val isLoadingHealthScore: StateFlow<Boolean> = _isLoadingHealthScore.asStateFlow()

    // Dynamic Pet Vaccinations
    private val _vaccinationOverview = MutableStateFlow<VaccinationOverviewDto?>(null)
    val vaccinationOverview: StateFlow<VaccinationOverviewDto?> = _vaccinationOverview.asStateFlow()

    private val _vaccinationCatalogue = MutableStateFlow<VaccinationCatalogueResponseDto?>(null)
    val vaccinationCatalogue: StateFlow<VaccinationCatalogueResponseDto?> = _vaccinationCatalogue.asStateFlow()

    private val _isLoadingVaccines = MutableStateFlow<Boolean>(false)
    val isLoadingVaccines: StateFlow<Boolean> = _isLoadingVaccines.asStateFlow()

    // Dedicated Reminder Management States (Vaccination, Medication, Appointment)
    private val _allVaccinationReminders = MutableStateFlow<List<EligibleVaccinationDto>>(emptyList())
    val allVaccinationReminders: StateFlow<List<EligibleVaccinationDto>> = _allVaccinationReminders.asStateFlow()

    private val _allMedicationReminders = MutableStateFlow<List<EligibleMedicationDto>>(emptyList())
    val allMedicationReminders: StateFlow<List<EligibleMedicationDto>> = _allMedicationReminders.asStateFlow()

    private val _allAppointments = MutableStateFlow<List<EligibleAppointmentDto>>(emptyList())
    val allAppointments: StateFlow<List<EligibleAppointmentDto>> = _allAppointments.asStateFlow()

    private val _isLoadingCategoryReminders = MutableStateFlow<Boolean>(false)
    val isLoadingCategoryReminders: StateFlow<Boolean> = _isLoadingCategoryReminders.asStateFlow()

    init {
        // Only load and restore user data if there is an active session
        if (session.isLoggedIn()) {
            val cachedGrooming = GroomingCacheStore.getReminders(getApplication())
            if (cachedGrooming.isNotEmpty()) {
                _groomingReminders.value = cachedGrooming
            }

            refreshDashboard()
            loadAllPets()
            loadPreferences()
            loadSafeToxicFoods()
            loadCalendarTasks()
            loadGroomingReminders()
            loadConditionDetail(1)
            loadMealSchedules()
            loadDietSummary()
            loadWeightHistory()
            loadMealHistory()
            loadHealthScore()
            loadVaccinations()
        }
    }

    // ----------------------------------------------------
    // Authentication Operations
    // ----------------------------------------------------
    fun login(email: String, pass: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null

            // Clean slate: cancel any residual alarms from prior session
            com.kavya.petcare.notifications.AccountNotificationManager.cancelAllScheduledNotifications(getApplication())

            val result = repository.login(email, pass)
            _isLoading.value = false
            result.onSuccess { authData ->
                if (authData.activePet != null && authData.activePet.id > 0 && authData.activePet.name.isNotBlank()) {
                    val p = authData.activePet
                    _activePet.value = PetProfile(
                        id = p.id.toString(),
                        name = p.name,
                        type = p.species,
                        breed = p.breed,
                        age = p.ageYears,
                        weight = "${p.weightKg} kg",
                        healthScore = p.healthScore,
                        gender = p.gender ?: "Female",
                        microchipId = p.microchipId ?: "",
                        vaccinationStatus = p.vaccinationStatus,
                        imageUrl = p.imageUrl
                    )
                } else {
                    _activePet.value = PetProfile()
                    session.clearActivePet()
                }

                // Sync and schedule notifications strictly for this user's active reminders
                com.kavya.petcare.notifications.AccountNotificationManager.syncUserNotifications(
                    context = getApplication(),
                    userId = authData.user.id,
                    repository = repository,
                    scope = viewModelScope
                )

                refreshDashboard()
                loadAllPets()
                loadPreferences()
                loadGroomingReminders()
                loadMealSchedules()
                onSuccess()
            }.onFailure { err ->
                _errorMessage.value = err.message
                onError(err.message ?: "Login failed")
            }
        }
    }

    fun register(name: String, email: String, pass: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null

            // Clean slate: ensure zero alarms exist for a new registration
            com.kavya.petcare.notifications.AccountNotificationManager.cancelAllScheduledNotifications(getApplication())

            val result = repository.register(name, email, pass)
            _isLoading.value = false
            result.onSuccess {
                _activePet.value = PetProfile()
                _allPets.value = emptyList()
                _reminders.value = emptyList()
                _groomingReminders.value = emptyList()
                _mealSchedules.value = emptyList()
                _meals.value = emptyList()
                session.clearActivePet()
                onSuccess()
            }.onFailure { err ->
                _errorMessage.value = err.message
                onError(err.message ?: "Registration failed")
            }
        }
    }

    fun forgotPassword(email: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            val result = repository.forgotPassword(email)
            _isLoading.value = false
            result.onSuccess { msg ->
                onResult(true, msg)
            }.onFailure { err ->
                onResult(false, err.message ?: "Could not send reset link")
            }
        }
    }

    fun validateSession(onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val valid = repository.validateSession()
            onResult(valid)
        }
    }

    // ----------------------------------------------------
    // Dashboard & Data Synchronization
    // ----------------------------------------------------
    fun refreshDashboard() {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        if (!isCurrentSession(reqUserId, reqGen)) return

        viewModelScope.launch {
            repository.getDashboard().onSuccess { dash ->
                if (!isCurrentSession(reqUserId, reqGen)) return@onSuccess
                val p = dash.activePet
                if (p != null && p.id > 0 && p.name.isNotBlank()) {
                    val profile = PetProfile(
                        id = p.id.toString(),
                        name = p.name,
                        type = p.species,
                        breed = p.breed,
                        age = p.ageYears,
                        weight = "${p.weightKg} kg",
                        healthScore = p.healthScore,
                        gender = p.gender ?: "Female",
                        microchipId = p.microchipId ?: "",
                        vaccinationStatus = p.vaccinationStatus,
                        imageUrl = p.imageUrl
                    )
                    _activePet.value = profile
                    session.saveActivePetDetails(
                        id = p.id,
                        name = p.name,
                        type = p.species,
                        breed = p.breed,
                        age = p.ageYears,
                        weight = "${p.weightKg} kg",
                        imageUrl = p.imageUrl,
                        gender = p.gender ?: "Female",
                        microchipId = p.microchipId,
                        healthScore = p.healthScore,
                        vaccinationStatus = p.vaccinationStatus
                    )
                    loadWeightHistory(p.id)
                    loadMealHistory(p.id)
                } else {
                    _activePet.value = PetProfile()
                    session.clearActivePet()
                }
                _userAvatarUrl.value = session.getUserAvatarUrl()

                if (dash.todaySchedule.isNotEmpty()) {
                    _reminders.value = dash.todaySchedule.map { item ->
                        CareReminder(
                            id = item.id,
                            title = item.title,
                            time = item.time,
                            isCompleted = item.isCompleted
                        )
                    }
                } else {
                    _reminders.value = emptyList()
                }
            }
        }
    }

    // ----------------------------------------------------
    // Pet Operations
    // ----------------------------------------------------
    fun createPetProfile(
        name: String,
        breed: String,
        age: String,
        weight: String,
        type: String,
        onComplete: () -> Unit
    ) {
        createPetProfile(name, breed, age, weight, type, null, null, onComplete)
    }

    fun createPetProfile(
        name: String,
        breed: String,
        age: String,
        weight: String,
        type: String,
        imageBase64: String?,
        bitmap: android.graphics.Bitmap?,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            val weightKg = weight.toDoubleOrNull() ?: 1.8
            val result = repository.createPet(
                name = name,
                species = type,
                breed = breed,
                ageYears = age,
                weightKg = weightKg,
                imageBase64 = imageBase64
            )
            _isLoading.value = false
            result.onSuccess { pet ->
                if (bitmap != null && !pet.imageUrl.isNullOrBlank()) {
                    com.kavya.petcare.ui.components.PetImageLoader.cacheBitmap(getApplication(), pet.imageUrl, bitmap)
                    val full = com.kavya.petcare.ui.components.PetImageLoader.resolveFullUrl(getApplication(), pet.imageUrl)
                    com.kavya.petcare.ui.components.PetImageLoader.cacheBitmap(getApplication(), full, bitmap)
                }
                val profile = PetProfile(
                    id = pet.id.toString(),
                    name = pet.name,
                    type = pet.species,
                    breed = pet.breed,
                    age = pet.ageYears,
                    weight = "${pet.weightKg} kg",
                    healthScore = pet.healthScore,
                    gender = pet.gender ?: "Female",
                    microchipId = pet.microchipId ?: "",
                    vaccinationStatus = pet.vaccinationStatus,
                    imageUrl = pet.imageUrl
                )
                _activePet.value = profile
                session.saveActivePetDetails(
                    id = pet.id,
                    name = pet.name,
                    type = pet.species,
                    breed = pet.breed,
                    age = pet.ageYears,
                    weight = "${pet.weightKg} kg",
                    imageUrl = pet.imageUrl,
                    gender = pet.gender ?: "Female",
                    microchipId = pet.microchipId,
                    healthScore = pet.healthScore,
                    vaccinationStatus = pet.vaccinationStatus
                )
                refreshDashboard()
                loadAllPets()
                onComplete()
            }.onFailure {
                // Keep local state update for seamless UX even if offline
                updatePetProfile(name, breed, age, weight, type)
                session.saveActivePetDetails(
                    id = session.getActivePetId(),
                    name = name,
                    type = type,
                    breed = breed,
                    age = age,
                    weight = weight,
                    imageUrl = null
                )
                onComplete()
            }
        }
    }

    fun updatePetProfile(name: String, breed: String, age: String, weight: String, type: String) {
        _activePet.value = _activePet.value.copy(
            name = name,
            breed = breed,
            age = age,
            weight = weight,
            type = type
        )
    }

    fun loadAllPets() {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        if (!isCurrentSession(reqUserId, reqGen)) return

        viewModelScope.launch {
            repository.getPets().onSuccess { list ->
                if (!isCurrentSession(reqUserId, reqGen)) return@onSuccess
                _allPets.value = list
                if (list.isEmpty()) {
                    _activePet.value = PetProfile()
                    session.clearActivePet()
                }
            }
        }
    }

    fun selectActivePet(p: PetDto) {
        val profile = PetProfile(
            id = p.id.toString(),
            name = p.name,
            type = p.species,
            breed = p.breed,
            age = p.ageYears,
            weight = "${p.weightKg} kg",
            healthScore = p.healthScore,
            gender = p.gender ?: "Female",
            microchipId = p.microchipId ?: "",
            vaccinationStatus = p.vaccinationStatus,
            imageUrl = p.imageUrl
        )
        _activePet.value = profile
        session.setActivePetId(p.id)
        session.saveActivePetDetails(
            id = p.id,
            name = p.name,
            type = p.species,
            breed = p.breed,
            age = p.ageYears,
            weight = "${p.weightKg} kg",
            imageUrl = p.imageUrl,
            gender = p.gender ?: "Female",
            microchipId = p.microchipId,
            healthScore = p.healthScore,
            vaccinationStatus = p.vaccinationStatus
        )
        // Permanently persist active pet selection to MySQL
        viewModelScope.launch {
            repository.updatePetDetails(p.id, UpdatePetRequest(isActive = 1))
            refreshDashboard()
            loadAllPets()
            loadWeightHistory(p.id)
            loadMealHistory(p.id)
            loadHealthScore(p.id)
            loadVaccinations(p.id)
            loadMealSchedules(p.id)
            loadDietSummary(p.id)
        }
    }

    fun editPetProfile(
        petId: Int,
        name: String,
        breed: String,
        age: String,
        weight: String,
        type: String,
        gender: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            val cleanedWeight = weight.replace(Regex("(?i)kg"), "").trim()
            val weightKg = cleanedWeight.toDoubleOrNull() ?: 1.8
            val trimmedAge = age.trim()
            val formattedAge = if (trimmedAge.isNotBlank() && !trimmedAge.contains(Regex("[a-zA-Z]"))) {
                "$trimmedAge yrs"
            } else {
                trimmedAge
            }
            val request = UpdatePetRequest(
                name = name.trim(),
                species = type.trim(),
                breed = breed.trim(),
                ageYears = formattedAge,
                weightKg = weightKg,
                gender = gender.trim().ifBlank { "Female" }
            )
            val result = repository.updatePetDetails(petId, request)
            _isLoading.value = false
            result.onSuccess { updated ->
                _activePet.value = PetProfile(
                    id = updated.id.toString(),
                    name = updated.name,
                    type = updated.species,
                    breed = updated.breed,
                    age = updated.ageYears,
                    weight = "${updated.weightKg} kg",
                    healthScore = updated.healthScore,
                    gender = updated.gender,
                    microchipId = updated.microchipId ?: _activePet.value.microchipId,
                    vaccinationStatus = updated.vaccinationStatus,
                    imageUrl = updated.imageUrl ?: _activePet.value.imageUrl
                )
                refreshDashboard()
                loadAllPets()
                onSuccess()
            }.onFailure { err ->
                onError(err.message ?: "Failed to update pet profile")
            }
        }
    }

    fun uploadPetPhoto(petId: Int, base64: String, onDone: (Boolean, String) -> Unit) {
        uploadPetPhoto(petId, base64, null, onDone)
    }

    fun uploadPetPhoto(petId: Int, base64: String, bitmap: android.graphics.Bitmap?, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            if (bitmap != null) {
                com.kavya.petcare.ui.components.PetImageLoader.cacheBitmap(getApplication(), base64, bitmap)
            }
            val result = repository.uploadPetPhoto(petId, base64)
            _isLoading.value = false
            result.onSuccess { data ->
                if (bitmap != null) {
                    com.kavya.petcare.ui.components.PetImageLoader.cacheBitmap(getApplication(), data.imageUrl, bitmap)
                    val fullUrl = com.kavya.petcare.ui.components.PetImageLoader.resolveFullUrl(getApplication(), data.imageUrl)
                    com.kavya.petcare.ui.components.PetImageLoader.cacheBitmap(getApplication(), fullUrl, bitmap)
                }
                if (_activePet.value.id == petId.toString()) {
                    _activePet.value = _activePet.value.copy(imageUrl = data.imageUrl)
                    session.setActivePetImageUrl(data.imageUrl)
                }
                refreshDashboard()
                loadAllPets()
                onDone(true, "Pet photo updated successfully")
            }.onFailure { err ->
                onDone(false, err.message ?: "Failed to upload photo")
            }
        }
    }

    fun deletePet(petId: Int, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            val result = repository.deletePet(petId)
            _isLoading.value = false
            result.onSuccess {
                loadAllPets()
                refreshDashboard()
                onDone(true, "Pet deleted successfully")
            }.onFailure { err ->
                onDone(false, err.message ?: "Failed to delete pet")
            }
        }
    }

    fun logout(onComplete: () -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true

            // 1. Cancel all scheduled alarms and clear notification cache BEFORE network call
            com.kavya.petcare.notifications.AccountNotificationManager.cancelAllScheduledNotifications(getApplication())

            repository.logout()
            com.kavya.petcare.ui.components.PetImageLoader.clearMemoryCache()
            WeightMealCacheStore.clearAll(getApplication())
            // 2. Ensure any in-flight alarms/caches triggered during logout are also wiped
            com.kavya.petcare.notifications.AccountNotificationManager.cancelAllScheduledNotifications(getApplication())
            _activePet.value = PetProfile()
            _userAvatarUrl.value = null
            _allPets.value = emptyList()
            _reminders.value = emptyList()
            _groomingReminders.value = emptyList()
            _mealSchedules.value = emptyList()
            _weightOverview.value = null
            _weightEntries.value = emptyList()
            _weightHistory.value = emptyList()
            _mealHistory.value = emptyList()
            _meals.value = emptyList()
            _foodAnalysis.value = null
            _vaccinationOverview.value = null
            _vaccinationCatalogue.value = null
            _allVaccinationReminders.value = emptyList()
            _allMedicationReminders.value = emptyList()
            _allAppointments.value = emptyList()
            session.clearSession()
            resetShared()
            _isLoading.value = false
            onComplete()
        }
    }

    fun updateUserProfile(name: String, email: String, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            val result = repository.updateProfile(name, email)
            _isLoading.value = false
            result.onSuccess { user ->
                onDone(true, "Profile updated successfully")
            }.onFailure { err ->
                onDone(false, err.message ?: "Failed to update profile")
            }
        }
    }

    fun uploadUserAvatar(base64: String, onDone: (Boolean, String) -> Unit) {
        uploadUserAvatar(base64, null, onDone)
    }

    fun uploadUserAvatar(base64: String, bitmap: android.graphics.Bitmap?, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            if (bitmap != null) {
                com.kavya.petcare.ui.components.PetImageLoader.cacheBitmap(getApplication(), base64, bitmap)
            }
            val result = repository.uploadUserAvatar(base64)
            _isLoading.value = false
            result.onSuccess { avatarUrl ->
                if (bitmap != null && avatarUrl.isNotBlank()) {
                    com.kavya.petcare.ui.components.PetImageLoader.cacheBitmap(getApplication(), avatarUrl, bitmap)
                    val fullUrl = com.kavya.petcare.ui.components.PetImageLoader.resolveFullUrl(getApplication(), avatarUrl)
                    com.kavya.petcare.ui.components.PetImageLoader.cacheBitmap(getApplication(), fullUrl, bitmap)
                }
                _userAvatarUrl.value = avatarUrl
                session.setUserAvatarUrl(avatarUrl)
                refreshDashboard()
                onDone(true, "Avatar updated successfully")
            }.onFailure { err ->
                onDone(false, err.message ?: "Failed to upload avatar")
            }
        }
    }

    fun changePassword(currentPass: String, newPass: String, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            val result = repository.changePassword(currentPass, newPass)
            _isLoading.value = false
            result.onSuccess {
                onDone(true, "Password changed successfully")
            }.onFailure { err ->
                onDone(false, err.message ?: "Failed to change password")
            }
        }
    }

    fun loadPreferences() {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        if (!isCurrentSession(reqUserId, reqGen)) return

        viewModelScope.launch {
            repository.getPreferences().onSuccess { prefs ->
                if (!isCurrentSession(reqUserId, reqGen)) return@onSuccess
                _preferences.value = prefs
                session.saveNotificationPreferences(
                    vaccination = prefs.notifVaccination,
                    medication = prefs.notifMedication,
                    appointments = prefs.notifAppointments
                )
                session.setThemeMode(prefs.themeMode)
                session.setFontSize(prefs.fontSize)
            }
        }
    }

    fun updatePreferences(map: Map<String, Any>, onDone: ((Boolean, String) -> Unit)? = null) {
        val themeMode = map["theme_mode"] as? String
        val fontSize = map["font_size"] as? String
        val reqPetId = _activePet.value.id.toIntOrNull()?.takeIf { it > 0 } ?: session.getActivePetId().takeIf { it > 0 }

        val req = UpdatePreferencesRequest(
            petId = reqPetId,
            notifVaccination = map["notif_vaccination"] as? Boolean,
            notifMedication = map["notif_medication"] as? Boolean,
            notifAppointments = map["notif_appointments"] as? Boolean,
            themeMode = themeMode,
            fontSize = fontSize
        )
        updatePreferences(req, onDone)
    }

    fun updatePreferences(request: UpdatePreferencesRequest, onDone: ((Boolean, String) -> Unit)? = null) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        if (!isCurrentSession(reqUserId, reqGen)) {
            onDone?.invoke(false, "Session expired. Please log in again.")
            return
        }

        val previousPrefs = _preferences.value
        request.themeMode?.let {
            session.setThemeMode(it)
            _preferences.value = _preferences.value.copy(themeMode = it)
        }
        request.fontSize?.let {
            session.setFontSize(it)
            _preferences.value = _preferences.value.copy(fontSize = it)
        }
        request.notifVaccination?.let {
            _preferences.value = _preferences.value.copy(notifVaccination = it)
        }
        request.notifMedication?.let {
            _preferences.value = _preferences.value.copy(notifMedication = it)
        }
        request.notifAppointments?.let {
            _preferences.value = _preferences.value.copy(notifAppointments = it)
        }
        session.saveNotificationPreferences(
            vaccination = _preferences.value.notifVaccination,
            medication = _preferences.value.notifMedication,
            appointments = _preferences.value.notifAppointments
        )

        viewModelScope.launch {
            _isSavingPreferences.value = true
            val result = repository.updatePreferences(request)
            _isSavingPreferences.value = false

            if (!isCurrentSession(reqUserId, reqGen)) {
                return@launch
            }

            result.onSuccess { updated ->
                _preferences.value = updated
                session.saveNotificationPreferences(
                    vaccination = updated.notifVaccination,
                    medication = updated.notifMedication,
                    appointments = updated.notifAppointments
                )
                session.setThemeMode(updated.themeMode)
                session.setFontSize(updated.fontSize)

                val ctx = getApplication<Application>()
                request.notifVaccination?.let { enabled ->
                    com.kavya.petcare.notifications.AccountNotificationManager.applyCategoryPreference(
                        context = ctx,
                        userId = reqUserId,
                        category = com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_VACCINATION,
                        enabled = enabled,
                        repository = repository,
                        scope = viewModelScope
                    )
                }
                request.notifMedication?.let { enabled ->
                    com.kavya.petcare.notifications.AccountNotificationManager.applyCategoryPreference(
                        context = ctx,
                        userId = reqUserId,
                        category = com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_MEDICATION,
                        enabled = enabled,
                        repository = repository,
                        scope = viewModelScope
                    )
                }
                request.notifAppointments?.let { enabled ->
                    com.kavya.petcare.notifications.AccountNotificationManager.applyCategoryPreference(
                        context = ctx,
                        userId = reqUserId,
                        category = com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_APPOINTMENTS,
                        enabled = enabled,
                        repository = repository,
                        scope = viewModelScope
                    )
                    if (enabled) {
                        loadGroomingReminders()
                    }
                }

                val statusMsg = when {
                    request.notifVaccination == true -> "Vaccination reminders enabled and synced."
                    request.notifVaccination == false -> "Vaccination reminders disabled."
                    request.notifMedication == true -> "Medication reminders enabled and synced."
                    request.notifMedication == false -> "Medication reminders disabled."
                    request.notifAppointments == true -> "Appointment reminders enabled and synced."
                    request.notifAppointments == false -> "Appointment reminders disabled."
                    else -> "Preferences updated"
                }
                onDone?.invoke(true, statusMsg)
            }.onFailure { err ->
                // Revert optimistic state on backend failure
                _preferences.value = previousPrefs
                session.saveNotificationPreferences(
                    vaccination = previousPrefs.notifVaccination,
                    medication = previousPrefs.notifMedication,
                    appointments = previousPrefs.notifAppointments
                )
                onDone?.invoke(false, err.message ?: "Failed to update preferences")
            }
        }
    }

    fun submitSupportReport(category: String, subject: String, description: String, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            val result = repository.submitSupportReport(category, subject, description)
            _isLoading.value = false
            result.onSuccess { ticket ->
                onDone(true, "Report submitted successfully! Ticket #${ticket.ticketId}")
            }.onFailure { err ->
                onDone(false, err.message ?: "Failed to submit report")
            }
        }
    }

    // ----------------------------------------------------
    // Reminder Operations
    // ----------------------------------------------------
    fun addReminder(title: String, time: String, onDone: (() -> Unit)? = null) {
        viewModelScope.launch {
            val localReminder = CareReminder(
                id = java.util.UUID.randomUUID().toString(),
                title = title,
                time = time
            )
            _reminders.value = _reminders.value + localReminder

            repository.createReminder(title, time).onSuccess {
                refreshDashboard()
                loadCalendarTasks()
            }
            onDone?.invoke()
        }
    }

    fun toggleReminder(id: String) {
        _reminders.value = _reminders.value.map {
            if (it.id == id) it.copy(isCompleted = !it.isCompleted) else it
        }

        val numericId = id.toIntOrNull()
        if (numericId != null) {
            viewModelScope.launch {
                repository.toggleReminder(numericId)
            }
        }
    }

    // ----------------------------------------------------
    // Dynamic Grooming Reminders & Calendar
    // ----------------------------------------------------
    fun loadGroomingReminders(petId: Int? = null, status: String? = null, onComplete: (() -> Unit)? = null) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        if (!isCurrentSession(reqUserId, reqGen)) {
            _groomingReminders.value = emptyList()
            onComplete?.invoke()
            return
        }

        viewModelScope.launch {
            _isLoadingGrooming.value = true
            _groomingError.value = null

            val targetPetId = petId ?: _activePet.value.id.toIntOrNull()?.takeIf { it > 0 } ?: session.getActivePetId().takeIf { it > 0 }

            repository.getGroomingReminders(petId = targetPetId, status = status).onSuccess { reminders ->
                if (!isCurrentSession(reqUserId, reqGen)) {
                    onComplete?.invoke()
                    return@onSuccess
                }
                val verified = reminders.filter {
                    (it.userId <= 0 || it.userId == reqUserId) && session.isPetOwnedByCurrentUser(it.petId)
                }
                _groomingReminders.value = verified
                _isLoadingGrooming.value = false
                if (targetPetId != null && targetPetId > 0) {
                    GroomingCacheStore.mergeRemindersForPet(getApplication(), targetPetId, verified)
                } else {
                    GroomingCacheStore.saveReminders(getApplication(), verified)
                }
                GroomingNotificationScheduler.rescheduleAll(getApplication(), verified, reqUserId)
                onComplete?.invoke()
            }.onFailure { err ->
                if (!isCurrentSession(reqUserId, reqGen)) {
                    onComplete?.invoke()
                    return@onFailure
                }
                _isLoadingGrooming.value = false
                _groomingError.value = err.message
                val cached = GroomingCacheStore.getReminders(getApplication())
                    .filter { (targetPetId == null || it.petId == targetPetId) && session.isPetOwnedByCurrentUser(it.petId) }
                if (cached.isNotEmpty()) {
                    _groomingReminders.value = cached
                }
                onComplete?.invoke()
            }
        }
    }

    fun createGroomingReminder(
        petId: Int,
        activity: String,
        reminderDate: String,
        reminderTime: String,
        notificationEnabled: Boolean = true,
        status: String = "Scheduled",
        onDone: (Boolean, String?) -> Unit
    ) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        if (!isCurrentSession(reqUserId, reqGen)) {
            onDone(false, "Session expired. Please log in again.")
            return
        }

        viewModelScope.launch {
            _isLoadingGrooming.value = true
            val request = CreateGroomingReminderRequest(
                petId = petId,
                activity = activity.trim(),
                reminderDate = reminderDate.trim(),
                reminderTime = reminderTime.trim(),
                notificationEnabled = notificationEnabled,
                status = status
            )

            repository.createGroomingReminder(request).onSuccess { newReminder ->
                _isLoadingGrooming.value = false
                if (!isCurrentSession(reqUserId, reqGen)) {
                    onDone(true, null)
                    return@onSuccess
                }
                _groomingReminders.value = listOf(newReminder) + _groomingReminders.value.filter { it.id != newReminder.id }
                GroomingCacheStore.upsertReminder(getApplication(), newReminder)
                if (newReminder.notificationEnabled && !newReminder.isCompleted && session.isAppointmentNotifEnabled()) {
                    GroomingNotificationScheduler.scheduleReminder(getApplication(), newReminder, reqUserId)
                }
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_APPOINTMENTS,
                    session.isAppointmentNotifEnabled()
                )
                refreshDashboard()
                onDone(true, null)
            }.onFailure { err ->
                _isLoadingGrooming.value = false
                _groomingError.value = err.message
                onDone(false, err.message ?: "Failed to save reminder")
            }
        }
    }

    fun updateGroomingReminder(
        id: Int,
        petId: Int,
        activity: String,
        reminderDate: String,
        reminderTime: String,
        notificationEnabled: Boolean = true,
        status: String? = null,
        onDone: (Boolean, String?) -> Unit
    ) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        if (!isCurrentSession(reqUserId, reqGen)) {
            onDone(false, "Session expired. Please log in again.")
            return
        }

        viewModelScope.launch {
            _isLoadingGrooming.value = true
            val request = UpdateGroomingReminderRequest(
                petId = petId,
                activity = activity.trim(),
                reminderDate = reminderDate.trim(),
                reminderTime = reminderTime.trim(),
                notificationEnabled = notificationEnabled,
                status = status
            )

            repository.updateGroomingReminder(id, request).onSuccess { updated ->
                _isLoadingGrooming.value = false
                if (!isCurrentSession(reqUserId, reqGen)) {
                    onDone(true, null)
                    return@onSuccess
                }
                _groomingReminders.value = _groomingReminders.value.map { if (it.id == id) updated else it }
                GroomingCacheStore.upsertReminder(getApplication(), updated)
                GroomingNotificationScheduler.cancelReminder(getApplication(), id)
                GroomingNotificationScheduler.clearTriggered(getApplication(), id)
                if (updated.notificationEnabled && !updated.isCompleted && session.isAppointmentNotifEnabled()) {
                    GroomingNotificationScheduler.scheduleReminder(getApplication(), updated, reqUserId)
                }
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_APPOINTMENTS,
                    session.isAppointmentNotifEnabled()
                )
                refreshDashboard()
                onDone(true, null)
            }.onFailure { err ->
                _isLoadingGrooming.value = false
                _groomingError.value = err.message
                onDone(false, err.message ?: "Failed to update reminder")
            }
        }
    }

    fun updateGroomingStatus(id: Int, newStatus: String, onDone: ((Boolean, String?) -> Unit)? = null) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        if (!isCurrentSession(reqUserId, reqGen)) {
            onDone?.invoke(false, "Session expired.")
            return
        }

        viewModelScope.launch {
            // Optimistic update
            _groomingReminders.value = _groomingReminders.value.map {
                if (it.id == id) it.copy(status = newStatus) else it
            }
            GroomingCacheStore.updateStatus(getApplication(), id, newStatus)

            if (newStatus.equals("Completed", ignoreCase = true)) {
                GroomingNotificationScheduler.cancelReminder(getApplication(), id)
            }

            repository.updateGroomingReminderStatus(id, newStatus).onSuccess { updated ->
                if (!isCurrentSession(reqUserId, reqGen)) {
                    onDone?.invoke(true, null)
                    return@onSuccess
                }
                _groomingReminders.value = _groomingReminders.value.map { if (it.id == id) updated else it }
                GroomingCacheStore.upsertReminder(getApplication(), updated)
                if (updated.notificationEnabled && !updated.isCompleted && session.isAppointmentNotifEnabled()) {
                    GroomingNotificationScheduler.clearTriggered(getApplication(), id)
                    GroomingNotificationScheduler.scheduleReminder(getApplication(), updated, reqUserId)
                } else {
                    GroomingNotificationScheduler.cancelReminder(getApplication(), id)
                }
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_APPOINTMENTS,
                    session.isAppointmentNotifEnabled()
                )
                refreshDashboard()
                onDone?.invoke(true, null)
            }.onFailure { err ->
                if (isCurrentSession(reqUserId, reqGen)) {
                    loadGroomingReminders()
                }
                onDone?.invoke(false, err.message ?: "Failed to update status")
            }
        }
    }

    fun deleteGroomingReminder(id: Int, onDone: ((Boolean, String?) -> Unit)? = null) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        viewModelScope.launch {
            GroomingNotificationScheduler.cancelReminder(getApplication(), id)
            _groomingReminders.value = _groomingReminders.value.filter { it.id != id }
            GroomingCacheStore.removeReminder(getApplication(), id)

            repository.deleteGroomingReminder(id).onSuccess {
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_APPOINTMENTS,
                    session.isAppointmentNotifEnabled()
                )
                if (isCurrentSession(reqUserId, reqGen)) {
                    refreshDashboard()
                }
                onDone?.invoke(true, null)
            }.onFailure { err ->
                if (isCurrentSession(reqUserId, reqGen)) {
                    loadGroomingReminders()
                }
                onDone?.invoke(false, err.message ?: "Failed to delete reminder")
            }
        }
    }

    // ----------------------------------------------------
    // Meal Operations & Feeding Schedules
    // ----------------------------------------------------
    fun loadMealSchedules(petId: Int? = null) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        val targetPetId = petId ?: _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        if (!isCurrentSession(reqUserId, reqGen) || targetPetId <= 0) {
            _mealSchedules.value = emptyList()
            return
        }
        val petName = _activePet.value.name

        // Instant local cache load
        val cached = FeedingScheduleStore.getSchedules(getApplication(), targetPetId)
        if (cached.isNotEmpty()) {
            _mealSchedules.value = cached
        }

        viewModelScope.launch {
            repository.getMealSchedule(targetPetId).onSuccess { list ->
                if (!isCurrentSession(reqUserId, reqGen)) return@onSuccess
                val verified = list.filter { it.petId == targetPetId && session.isPetOwnedByCurrentUser(it.petId) }
                _mealSchedules.value = verified
                FeedingScheduleStore.saveSchedules(getApplication(), targetPetId, verified, petName)
                MealNotificationScheduler.rescheduleAllForPet(getApplication(), targetPetId, petName, verified, reqUserId)
            }
            if (isCurrentSession(reqUserId, reqGen)) {
                loadDietSummary(targetPetId)
            }
        }
    }

    fun loadDietSummary(petId: Int? = null) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        val targetPetId = petId ?: _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        if (!isCurrentSession(reqUserId, reqGen) || targetPetId <= 0) return
        viewModelScope.launch {
            repository.getDietSummary(targetPetId).onSuccess { summary ->
                if (!isCurrentSession(reqUserId, reqGen)) return@onSuccess
                _dietSummary.value = summary
            }
        }
    }

    fun createMealSchedule(
        mealName: String,
        scheduledTime: String,
        foodName: String?,
        foodQuantity: String?,
        instructions: String?,
        calories: Int,
        isReminderEnabled: Int = 1,
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        val targetPetId = _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        if (!isCurrentSession(reqUserId, reqGen) || targetPetId <= 0) {
            onError?.invoke("Please select an active pet profile first.")
            return
        }
        val petName = _activePet.value.name
        viewModelScope.launch {
            _isLoading.value = true
            val request = CreateMealScheduleRequest(
                petId = targetPetId,
                mealName = mealName,
                scheduledTime = scheduledTime,
                foodName = foodName,
                foodQuantity = foodQuantity,
                mealDescription = foodName,
                instructions = instructions,
                calories = calories,
                isReminderEnabled = isReminderEnabled
            )
            val result = repository.createMealSchedule(request)
            _isLoading.value = false
            result.onSuccess { created ->
                if (!isCurrentSession(reqUserId, reqGen)) {
                    onSuccess?.invoke()
                    return@onSuccess
                }
                val updatedList = _mealSchedules.value + created
                _mealSchedules.value = updatedList
                FeedingScheduleStore.updateScheduleInCache(getApplication(), targetPetId, created)
                if (created.isReminderEnabled == 1) {
                    MealNotificationScheduler.scheduleMealReminder(getApplication(), created, petName, targetPetId, reqUserId)
                }
                loadDietSummary()
                onSuccess?.invoke()
            }.onFailure { err ->
                onError?.invoke(err.message ?: "Failed to add meal schedule")
            }
        }
    }

    fun updateMealSchedule(
        id: Int,
        mealName: String?,
        scheduledTime: String?,
        foodName: String?,
        foodQuantity: String?,
        instructions: String?,
        calories: Int?,
        isReminderEnabled: Int?,
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        val targetPetId = _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        if (!isCurrentSession(reqUserId, reqGen) || targetPetId <= 0) {
            onError?.invoke("Session expired or no active pet.")
            return
        }
        val petName = _activePet.value.name
        viewModelScope.launch {
            _isLoading.value = true
            val request = UpdateMealScheduleRequest(
                mealName = mealName,
                scheduledTime = scheduledTime,
                foodName = foodName,
                foodQuantity = foodQuantity,
                mealDescription = foodName,
                instructions = instructions,
                calories = calories,
                isReminderEnabled = isReminderEnabled
            )
            val result = repository.updateMealSchedule(id, request)
            _isLoading.value = false
            result.onSuccess { updated ->
                if (!isCurrentSession(reqUserId, reqGen)) {
                    onSuccess?.invoke()
                    return@onSuccess
                }
                val updatedList = _mealSchedules.value.map { if (it.id == id) updated else it }
                _mealSchedules.value = updatedList
                FeedingScheduleStore.updateScheduleInCache(getApplication(), targetPetId, updated)
                if (updated.isReminderEnabled == 1) {
                    MealNotificationScheduler.scheduleMealReminder(getApplication(), updated, petName, targetPetId, reqUserId)
                } else {
                    MealNotificationScheduler.cancelMealReminder(getApplication(), targetPetId, updated.id)
                }
                loadDietSummary()
                onSuccess?.invoke()
            }.onFailure { err ->
                onError?.invoke(err.message ?: "Failed to update meal schedule")
            }
        }
    }

    fun deleteMealSchedule(id: Int, onSuccess: (() -> Unit)? = null, onError: ((String) -> Unit)? = null) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        val targetPetId = _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        viewModelScope.launch {
            _isLoading.value = true
            val result = repository.deleteMealSchedule(id)
            _isLoading.value = false
            result.onSuccess {
                if (isCurrentSession(reqUserId, reqGen)) {
                    _mealSchedules.value = _mealSchedules.value.filter { it.id != id }
                    FeedingScheduleStore.deleteScheduleFromCache(getApplication(), targetPetId, id)
                    loadDietSummary()
                }
                MealNotificationScheduler.cancelMealReminder(getApplication(), targetPetId, id)
                onSuccess?.invoke()
            }.onFailure { err ->
                onError?.invoke(err.message ?: "Failed to delete meal schedule")
            }
        }
    }

    fun toggleMealReminder(id: Int, onDone: ((Boolean) -> Unit)? = null) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        val targetPetId = _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        if (!isCurrentSession(reqUserId, reqGen) || targetPetId <= 0) {
            onDone?.invoke(false)
            return
        }
        val petName = _activePet.value.name
        val current = _mealSchedules.value.find { it.id == id } ?: return
        val newStatus = if (current.isReminderEnabled == 1) 0 else 1

        // Optimistic UI update
        val optimistic = current.copy(isReminderEnabled = newStatus)
        _mealSchedules.value = _mealSchedules.value.map { if (it.id == id) optimistic else it }
        FeedingScheduleStore.updateScheduleInCache(getApplication(), targetPetId, optimistic)

        if (newStatus == 1) {
            MealNotificationScheduler.scheduleMealReminder(getApplication(), optimistic, petName, targetPetId, reqUserId)
        } else {
            MealNotificationScheduler.cancelMealReminder(getApplication(), targetPetId, id)
        }

        viewModelScope.launch {
            val result = repository.toggleMealReminder(id)
            result.onSuccess { updated ->
                if (!isCurrentSession(reqUserId, reqGen)) {
                    onDone?.invoke(true)
                    return@onSuccess
                }
                _mealSchedules.value = _mealSchedules.value.map { if (it.id == id) updated else it }
                FeedingScheduleStore.updateScheduleInCache(getApplication(), targetPetId, updated)
                onDone?.invoke(true)
            }.onFailure {
                if (!isCurrentSession(reqUserId, reqGen)) {
                    onDone?.invoke(false)
                    return@onFailure
                }
                // Revert on failure
                _mealSchedules.value = _mealSchedules.value.map { if (it.id == id) current else it }
                FeedingScheduleStore.updateScheduleInCache(getApplication(), targetPetId, current)
                if (current.isReminderEnabled == 1) {
                    MealNotificationScheduler.scheduleMealReminder(getApplication(), current, petName, targetPetId, reqUserId)
                } else {
                    MealNotificationScheduler.cancelMealReminder(getApplication(), targetPetId, id)
                }
                onDone?.invoke(false)
            }
        }
    }

    // ----------------------------------------------------
    // Dynamic Food Analysis & Persistent Meal History CRUD
    // ----------------------------------------------------
    fun clearFoodAnalysis() {
        _foodAnalysis.value = null
        _foodAnalysisError.value = null
        _isAnalyzingFood.value = false
    }

    fun analyzeFood(foodName: String, quantity: Double, unit: String, species: String? = null) {
        val trimmed = foodName.trim()
        if (trimmed.isBlank() || quantity <= 0.0) {
            _foodAnalysis.value = null
            _foodAnalysisError.value = null
            _isAnalyzingFood.value = false
            return
        }
        val petId = _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        val targetSpecies = species ?: _activePet.value.type

        viewModelScope.launch {
            _isAnalyzingFood.value = true
            _foodAnalysisError.value = null
            val result = repository.analyzeFood(
                foodName = trimmed,
                quantity = quantity,
                unit = unit,
                species = targetSpecies,
                petId = petId
            )
            _isAnalyzingFood.value = false
            result.onSuccess { analysis ->
                _foodAnalysis.value = analysis
            }.onFailure { err ->
                _foodAnalysisError.value = err.message ?: "Unable to check food nutrition & safety"
            }
        }
    }

    suspend fun analyzeFoodDirect(foodName: String, quantity: Double, unit: String, species: String? = null): Result<FoodAnalysisDto> {
        val petId = _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        val targetSpecies = species ?: _activePet.value.type
        return repository.analyzeFood(
            foodName = foodName.trim(),
            quantity = quantity,
            unit = unit,
            species = targetSpecies,
            petId = petId
        )
    }

    fun loadMealHistory(petId: Int? = null, dateFilter: String? = null) {
        val targetPetId = petId ?: _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        if (targetPetId <= 0) return

        if (dateFilter.isNullOrBlank()) {
            val cached = WeightMealCacheStore.getMealHistory(getApplication(), targetPetId)
            _mealHistory.value = cached
            _meals.value = cached.map {
                MealEntry(
                    id = it.id.toString(),
                    mealName = it.foodItem,
                    calories = it.calories ?: 0,
                    time = it.mealTime
                )
            }
        }

        viewModelScope.launch {
            _isLoadingMeals.value = true
            _mealHistoryError.value = null
            repository.getLoggedMeals(targetPetId, dateFilter).onSuccess { list ->
                _isLoadingMeals.value = false
                _mealHistoryError.value = null
                _mealHistory.value = list
                _meals.value = list.map {
                    MealEntry(
                        id = it.id.toString(),
                        mealName = it.foodItem,
                        calories = it.calories ?: 0,
                        time = it.mealTime
                    )
                }
                if (dateFilter.isNullOrBlank()) {
                    WeightMealCacheStore.saveMealHistory(getApplication(), targetPetId, list)
                }
            }.onFailure { err ->
                _isLoadingMeals.value = false
                _mealHistoryError.value = err.message ?: "Unable to load food safety history. Please check your connection."
            }
        }
    }

    fun saveMealEntry(
        foodItem: String,
        portionQuantity: Double,
        portionUnit: String,
        calories: Int?,
        safetyStatus: String,
        safetyWarning: String?,
        mealDate: String,
        mealTime: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val pet = _activePet.value
        val targetPetId = pet.id.toIntOrNull() ?: session.getActivePetId()
        val qtyStr = if (portionQuantity % 1.0 == 0.0) {
            portionQuantity.toInt().toString()
        } else {
            String.format(java.util.Locale.US, "%.2f", portionQuantity).trimEnd('0').trimEnd('.')
        }
        val portionDisplay = "$qtyStr $portionUnit"

        viewModelScope.launch {
            val req = LogMealRequest(
                petId = targetPetId,
                petName = pet.name,
                petSpecies = pet.type,
                foodItem = foodItem.trim(),
                portionSize = portionDisplay,
                portionQuantity = portionQuantity,
                portionUnit = portionUnit,
                calories = calories,
                safetyStatus = safetyStatus,
                safetyWarning = safetyWarning,
                mealDate = mealDate,
                mealTime = mealTime
            )
            val result = repository.logMeal(req)
            result.onSuccess { saved ->
                val updated = listOf(saved) + _mealHistory.value.filter { it.id != saved.id }
                _mealHistory.value = updated
                _meals.value = updated.map {
                    MealEntry(it.id.toString(), it.foodItem, it.calories ?: 0, it.mealTime)
                }
                WeightMealCacheStore.saveMealHistory(getApplication(), targetPetId, updated)
                loadDietSummary()
                onResult(true, "Meal entry saved successfully")
            }.onFailure { err ->
                onResult(false, err.message ?: "Failed to save meal entry")
            }
        }
    }

    fun updateMealEntry(
        id: Int,
        foodItem: String,
        portionQuantity: Double,
        portionUnit: String,
        calories: Int?,
        safetyStatus: String,
        safetyWarning: String?,
        mealDate: String,
        mealTime: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val pet = _activePet.value
        val targetPetId = pet.id.toIntOrNull() ?: session.getActivePetId()
        val qtyStr = if (portionQuantity % 1.0 == 0.0) {
            portionQuantity.toInt().toString()
        } else {
            String.format(java.util.Locale.US, "%.2f", portionQuantity).trimEnd('0').trimEnd('.')
        }
        val portionDisplay = "$qtyStr $portionUnit"

        viewModelScope.launch {
            val req = UpdateMealRequest(
                foodItem = foodItem.trim(),
                portionSize = portionDisplay,
                portionQuantity = portionQuantity,
                portionUnit = portionUnit,
                petSpecies = pet.type,
                calories = calories,
                safetyStatus = safetyStatus,
                safetyWarning = safetyWarning,
                mealDate = mealDate,
                mealTime = mealTime
            )
            val result = repository.updateLoggedMeal(id, req)
            result.onSuccess { updatedItem ->
                val updatedList = _mealHistory.value.map { if (it.id == id) updatedItem else it }
                _mealHistory.value = updatedList
                _meals.value = updatedList.map {
                    MealEntry(it.id.toString(), it.foodItem, it.calories ?: 0, it.mealTime)
                }
                WeightMealCacheStore.saveMealHistory(getApplication(), targetPetId, updatedList)
                loadDietSummary()
                onResult(true, "Meal entry updated")
            }.onFailure { err ->
                onResult(false, err.message ?: "Failed to update meal entry")
            }
        }
    }

    fun deleteMealEntry(id: Int, onResult: (Boolean, String) -> Unit) {
        val targetPetId = _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        viewModelScope.launch {
            val result = repository.deleteLoggedMeal(id)
            result.onSuccess {
                val remaining = _mealHistory.value.filter { it.id != id }
                _mealHistory.value = remaining
                _meals.value = remaining.map {
                    MealEntry(it.id.toString(), it.foodItem, it.calories ?: 0, it.mealTime)
                }
                WeightMealCacheStore.saveMealHistory(getApplication(), targetPetId, remaining)
                loadDietSummary()
                onResult(true, "Meal entry deleted")
            }.onFailure { err ->
                onResult(false, err.message ?: "Failed to delete meal entry")
            }
        }
    }

    // ----------------------------------------------------
    // Persistent Weight Tracker Operations (CRUD + Target)
    // ----------------------------------------------------
    // ----------------------------------------------------
    // Weight Tracker (Asia/Kolkata recorded_date DESC ordering)
    // ----------------------------------------------------
    private fun normalizeWeightOverview(overview: com.kavya.petcare.data.models.WeightOverviewDto): com.kavya.petcare.data.models.WeightOverviewDto {
        val sortedHistory = sortWeightEntriesDescending(overview.history)
        val latestWeight = sortedHistory.firstOrNull()?.weightKg ?: overview.currentWeight
        return overview.copy(
            currentWeight = latestWeight,
            history = sortedHistory
        )
    }

    fun loadWeightHistory(petId: Int? = null) {
        val targetPetId = petId ?: _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        if (targetPetId <= 0) return

        val cached = WeightMealCacheStore.getWeightOverview(getApplication(), targetPetId)
        if (cached != null) {
            val normalized = normalizeWeightOverview(cached)
            _weightOverview.value = normalized
            _weightEntries.value = normalized.history
            _weightHistory.value = normalized.history.map { WeightEntry(it.recordedDate, it.weightKg.toFloat()) }
        } else {
            _weightOverview.value = WeightOverviewDto(currentWeight = null, targetWeight = null, status = "No Records", history = emptyList())
            _weightEntries.value = emptyList()
            _weightHistory.value = emptyList()
        }

        viewModelScope.launch {
            repository.getPetWeights(targetPetId).onSuccess { rawOverview ->
                val overview = normalizeWeightOverview(rawOverview)
                _weightOverview.value = overview
                _weightEntries.value = overview.history
                _weightHistory.value = overview.history.map { WeightEntry(it.recordedDate, it.weightKg.toFloat()) }
                WeightMealCacheStore.saveWeightOverview(getApplication(), targetPetId, overview)
                overview.currentWeight?.let { latest ->
                    _activePet.value = _activePet.value.copy(weight = "$latest kg")
                }
            }
        }
    }

    fun addWeightEntry(
        date: String,
        weightKg: Float,
        notes: String? = null,
        onResult: (Boolean, String) -> Unit
    ) {
        val targetPetId = _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        viewModelScope.launch {
            val result = repository.addWeight(targetPetId, weightKg.toDouble(), date, notes)
            result.onSuccess {
                repository.getPetWeights(targetPetId).onSuccess { rawOverview ->
                    val overview = normalizeWeightOverview(rawOverview)
                    _weightOverview.value = overview
                    _weightEntries.value = overview.history
                    _weightHistory.value = overview.history.map { WeightEntry(it.recordedDate, it.weightKg.toFloat()) }
                    WeightMealCacheStore.saveWeightOverview(getApplication(), targetPetId, overview)
                    overview.currentWeight?.let { latest ->
                        _activePet.value = _activePet.value.copy(weight = "$latest kg")
                    }
                }
                refreshDashboard()
                onResult(true, "Weight recorded successfully")
            }.onFailure { err ->
                onResult(false, err.message ?: "Failed to save weight record")
            }
        }
    }

    fun updateWeightEntry(
        weightId: Int,
        weightKg: Float,
        date: String,
        notes: String? = null,
        onResult: (Boolean, String) -> Unit
    ) {
        val targetPetId = _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        viewModelScope.launch {
            val result = repository.updateWeight(targetPetId, weightId, weightKg.toDouble(), date, notes)
            result.onSuccess {
                repository.getPetWeights(targetPetId).onSuccess { rawOverview ->
                    val overview = normalizeWeightOverview(rawOverview)
                    _weightOverview.value = overview
                    _weightEntries.value = overview.history
                    _weightHistory.value = overview.history.map { WeightEntry(it.recordedDate, it.weightKg.toFloat()) }
                    WeightMealCacheStore.saveWeightOverview(getApplication(), targetPetId, overview)
                    overview.currentWeight?.let { latest ->
                        _activePet.value = _activePet.value.copy(weight = "$latest kg")
                    }
                }
                refreshDashboard()
                onResult(true, "Weight record updated")
            }.onFailure { err ->
                onResult(false, err.message ?: "Failed to update weight record")
            }
        }
    }

    fun deleteWeightEntry(weightId: Int, onResult: (Boolean, String) -> Unit) {
        val targetPetId = _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        viewModelScope.launch {
            val result = repository.deleteWeight(targetPetId, weightId)
            result.onSuccess {
                repository.getPetWeights(targetPetId).onSuccess { rawOverview ->
                    val overview = normalizeWeightOverview(rawOverview)
                    _weightOverview.value = overview
                    _weightEntries.value = overview.history
                    _weightHistory.value = overview.history.map { WeightEntry(it.recordedDate, it.weightKg.toFloat()) }
                    WeightMealCacheStore.saveWeightOverview(getApplication(), targetPetId, overview)
                    val latest = overview.currentWeight
                    if (latest != null) {
                        _activePet.value = _activePet.value.copy(weight = "$latest kg")
                    }
                }
                refreshDashboard()
                onResult(true, "Weight record deleted")
            }.onFailure { err ->
                onResult(false, err.message ?: "Failed to delete weight record")
            }
        }
    }

    fun updateTargetWeight(targetKg: Double?, onResult: (Boolean, String) -> Unit) {
        val targetPetId = _activePet.value.id.toIntOrNull() ?: session.getActivePetId()
        viewModelScope.launch {
            val result = repository.updateTargetWeight(targetPetId, targetKg)
            result.onSuccess {
                repository.getPetWeights(targetPetId).onSuccess { rawOverview ->
                    val overview = normalizeWeightOverview(rawOverview)
                    _weightOverview.value = overview
                    _weightEntries.value = overview.history
                    WeightMealCacheStore.saveWeightOverview(getApplication(), targetPetId, overview)
                }
                refreshDashboard()
                onResult(true, if (targetKg != null) "Target weight updated" else "Target weight cleared")
            }.onFailure { err ->
                onResult(false, err.message ?: "Failed to update target weight")
            }
        }
    }

    // ----------------------------------------------------
    // Health & Diagnostics
    // ----------------------------------------------------
    fun loadConditionDetail(id: Int = 1) {
        viewModelScope.launch {
            repository.getConditionDetail(id).onSuccess { guide ->
                _conditionDetail.value = guide
            }
        }
    }

    fun saveReport(title: String, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.saveHealthReport(title)
            onSaved()
        }
    }

    // ----------------------------------------------------
    // Guides & Safe Foods
    // ----------------------------------------------------
    fun loadSafeToxicFoods() {
        viewModelScope.launch {
            repository.getSafeToxicFoods().onSuccess { foods ->
                if (foods.isNotEmpty()) {
                    _safeToxicFoods.value = foods
                }
            }
        }
    }

    fun loadCalendarTasks() {
        viewModelScope.launch {
            repository.getCalendarSchedule().onSuccess { tasks ->
                if (tasks.isNotEmpty()) {
                    _calendarTasks.value = tasks
                }
            }
        }
    }

    fun loadGroomingGuides() {
        viewModelScope.launch {
            repository.getGroomingGuides().onSuccess { guides ->
                if (guides.isNotEmpty()) {
                    _groomingGuides.value = guides
                }
            }
        }
    }

    // ----------------------------------------------------
    // Dynamic Pet Health Score Operations
    // ----------------------------------------------------
    fun loadHealthScore(petId: Int? = null, onDone: (() -> Unit)? = null) {
        viewModelScope.launch {
            _isLoadingHealthScore.value = true
            val targetPetId = petId ?: _activePet.value.id.toIntOrNull()?.takeIf { it > 0 } ?: session.getActivePetId()
            if (targetPetId <= 0) {
                _isLoadingHealthScore.value = false
                onDone?.invoke()
                return@launch
            }

            repository.getPetHealthScore(targetPetId).onSuccess { overview ->
                _healthScoreOverview.value = overview
                _isLoadingHealthScore.value = false
                val computedScore = overview.score ?: -1
                _activePet.value = _activePet.value.copy(healthScore = computedScore)
                session.setActivePetHealthScore(computedScore)
                onDone?.invoke()
            }.onFailure {
                _isLoadingHealthScore.value = false
                onDone?.invoke()
            }
        }
    }

    private fun syncCategoryIfEnabled(category: String, enabled: Boolean) {
        val uid = session.getUserId()
        if (uid > 0 && session.isLoggedIn()) {
            com.kavya.petcare.notifications.AccountNotificationManager.applyCategoryPreference(
                context = getApplication(),
                userId = uid,
                category = category,
                enabled = enabled,
                repository = repository,
                scope = viewModelScope
            )
        }
    }

    fun addHealthRecord(petId: Int, request: CreateHealthRecordRequest, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isLoadingHealthScore.value = true
            repository.addPetHealthRecord(petId, request).onSuccess {
                if (request.recordType.equals("Medication", ignoreCase = true)) {
                    syncCategoryIfEnabled(
                        com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_MEDICATION,
                        session.isMedicationNotifEnabled()
                    )
                }
                loadHealthScore(petId) {
                    refreshDashboard()
                    _isLoadingHealthScore.value = false
                    onDone(true, null)
                }
            }.onFailure { err ->
                _isLoadingHealthScore.value = false
                onDone(false, err.message ?: "Failed to add health record")
            }
        }
    }

    fun updateHealthRecord(petId: Int, recordId: Int, request: CreateHealthRecordRequest, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isLoadingHealthScore.value = true
            repository.updatePetHealthRecord(petId, recordId, request).onSuccess {
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_MEDICATION,
                    session.isMedicationNotifEnabled()
                )
                loadHealthScore(petId) {
                    refreshDashboard()
                    _isLoadingHealthScore.value = false
                    onDone(true, null)
                }
            }.onFailure { err ->
                _isLoadingHealthScore.value = false
                onDone(false, err.message ?: "Failed to update health record")
            }
        }
    }

    fun deleteHealthRecord(petId: Int, recordId: Int, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isLoadingHealthScore.value = true
            repository.deletePetHealthRecord(petId, recordId).onSuccess {
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_MEDICATION,
                    session.isMedicationNotifEnabled()
                )
                loadHealthScore(petId) {
                    refreshDashboard()
                    _isLoadingHealthScore.value = false
                    onDone(true, null)
                }
            }.onFailure { err ->
                _isLoadingHealthScore.value = false
                onDone(false, err.message ?: "Failed to delete health record")
            }
        }
    }

    // ----------------------------------------------------
    // Dynamic Pet Vaccination Operations
    // ----------------------------------------------------
    fun loadVaccinationCatalogue(species: String? = null, petId: Int? = null) {
        viewModelScope.launch {
            repository.getVaccinationCatalogue(species = species, petId = petId).onSuccess { cat ->
                _vaccinationCatalogue.value = cat
            }
        }
    }

    fun loadVaccinations(petId: Int? = null, onDone: (() -> Unit)? = null) {
        viewModelScope.launch {
            _isLoadingVaccines.value = true
            val targetPetId = petId ?: _activePet.value.id.toIntOrNull()?.takeIf { it > 0 } ?: session.getActivePetId()
            if (targetPetId <= 0) {
                _isLoadingVaccines.value = false
                onDone?.invoke()
                return@launch
            }

            repository.getPetVaccinations(targetPetId).onSuccess { overview ->
                _vaccinationOverview.value = overview
                _isLoadingVaccines.value = false
                _activePet.value = _activePet.value.copy(vaccinationStatus = overview.overallStatus)
                session.setActivePetVaccinationStatus(overview.overallStatus)
                onDone?.invoke()
            }.onFailure {
                _isLoadingVaccines.value = false
                onDone?.invoke()
            }
        }
    }

    fun addVaccination(petId: Int, request: CreateVaccinationRequest, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isLoadingVaccines.value = true
            repository.addPetVaccination(petId, request).onSuccess {
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_VACCINATION,
                    session.isVaccinationNotifEnabled()
                )
                loadVaccinations(petId)
                loadAllVaccinationReminders()
                loadHealthScore(petId)
                refreshDashboard()
                _isLoadingVaccines.value = false
                onDone(true, null)
            }.onFailure { err ->
                _isLoadingVaccines.value = false
                onDone(false, err.message ?: "Failed to add vaccination record")
            }
        }
    }

    fun updateVaccination(petId: Int, vaccineId: Int, request: CreateVaccinationRequest, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isLoadingVaccines.value = true
            repository.updatePetVaccination(petId, vaccineId, request).onSuccess {
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_VACCINATION,
                    session.isVaccinationNotifEnabled()
                )
                loadVaccinations(petId)
                loadAllVaccinationReminders()
                loadHealthScore(petId)
                refreshDashboard()
                _isLoadingVaccines.value = false
                onDone(true, null)
            }.onFailure { err ->
                _isLoadingVaccines.value = false
                onDone(false, err.message ?: "Failed to update vaccination record")
            }
        }
    }

    fun completeVaccination(
        petId: Int,
        vaccineId: Int,
        request: CompleteVaccinationRequest,
        onDone: (Boolean, String?) -> Unit
    ) {
        viewModelScope.launch {
            _isLoadingVaccines.value = true
            repository.completePetVaccination(petId, vaccineId, request).onSuccess {
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_VACCINATION,
                    session.isVaccinationNotifEnabled()
                )
                loadVaccinations(petId)
                loadAllVaccinationReminders()
                loadHealthScore(petId)
                refreshDashboard()
                _isLoadingVaccines.value = false
                onDone(true, null)
            }.onFailure { err ->
                _isLoadingVaccines.value = false
                onDone(false, err.message ?: "Failed to update vaccination completion")
            }
        }
    }

    fun deleteVaccination(petId: Int, vaccineId: Int, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isLoadingVaccines.value = true
            repository.deletePetVaccination(petId, vaccineId).onSuccess {
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_VACCINATION,
                    session.isVaccinationNotifEnabled()
                )
                loadVaccinations(petId)
                loadAllVaccinationReminders()
                loadHealthScore(petId)
                refreshDashboard()
                _isLoadingVaccines.value = false
                onDone(true, null)
            }.onFailure { err ->
                _isLoadingVaccines.value = false
                onDone(false, err.message ?: "Failed to delete vaccination record")
            }
        }
    }

    // ----------------------------------------------------
    // Dedicated Reminder Management (Vaccination, Medication, Appointments)
    // ----------------------------------------------------
    fun loadAllVaccinationReminders(petId: Int? = null, onDone: (() -> Unit)? = null) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        if (!isCurrentSession(reqUserId, reqGen)) {
            _allVaccinationReminders.value = emptyList()
            onDone?.invoke()
            return
        }
        viewModelScope.launch {
            _isLoadingCategoryReminders.value = true
            repository.getAllVaccinations(petId).onSuccess { list ->
                if (isCurrentSession(reqUserId, reqGen)) {
                    _allVaccinationReminders.value = list.filter { it.userId <= 0 || it.userId == reqUserId }
                }
                _isLoadingCategoryReminders.value = false
                onDone?.invoke()
            }.onFailure {
                _isLoadingCategoryReminders.value = false
                onDone?.invoke()
            }
        }
    }

    fun saveVaccinationReminder(
        editVaccineId: Int? = null,
        request: CreateVaccinationRequest,
        onDone: (Boolean, String?) -> Unit
    ) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        if (!isCurrentSession(reqUserId, reqGen)) {
            onDone(false, "Session expired")
            return
        }
        viewModelScope.launch {
            _isLoadingCategoryReminders.value = true
            val result = if (editVaccineId != null && editVaccineId > 0) {
                repository.updateVaccinationReminder(editVaccineId, request)
            } else {
                repository.createVaccinationReminder(request)
            }
            result.onSuccess {
                if (request.notificationEnabled && !session.isVaccinationNotifEnabled()) {
                    session.saveNotificationPreferences(
                        vaccination = true,
                        medication = session.isMedicationNotifEnabled(),
                        appointments = session.isAppointmentNotifEnabled()
                    )
                    _preferences.value = _preferences.value.copy(notifVaccination = true)
                    repository.updatePreferences(UpdatePreferencesRequest(notifVaccination = true))
                }
                if (editVaccineId != null && editVaccineId > 0) {
                    com.kavya.petcare.notifications.CategoryReminderCacheStore.clearTriggeredForRecord(
                        getApplication(),
                        com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_VACCINATION,
                        editVaccineId
                    )
                }
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_VACCINATION,
                    session.isVaccinationNotifEnabled()
                )
                loadAllVaccinationReminders()
                request.petId?.let { loadVaccinations(it); loadHealthScore(it) }
                refreshDashboard()
                _isLoadingCategoryReminders.value = false
                onDone(true, null)
            }.onFailure { err ->
                _isLoadingCategoryReminders.value = false
                onDone(false, err.message ?: "Failed to save vaccination reminder")
            }
        }
    }

    fun toggleVaccinationReminderNotification(
        item: EligibleVaccinationDto,
        enabled: Boolean,
        onDone: (Boolean, String?) -> Unit
    ) {
        saveVaccinationReminder(
            editVaccineId = item.vaccineId,
            request = CreateVaccinationRequest(
                petId = item.petId,
                vaccineName = item.vaccineName,
                vaccinationStatus = item.vaccinationStatus,
                scheduledDate = item.scheduledDate,
                completedDate = item.completedDate,
                vaccinationDate = item.vaccinationDate.ifBlank { null },
                nextDueDate = item.nextDueDate.ifBlank { null },
                reminderDate = item.reminderDate,
                reminderTime = item.reminderTime,
                batchNumber = item.batchNumber,
                clinicName = item.clinicName,
                notes = item.notes,
                veterinarianNotes = item.veterinarianNotes,
                notificationEnabled = enabled
            ),
            onDone = onDone
        )
    }

    fun deleteVaccinationReminder(vaccineId: Int, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isLoadingCategoryReminders.value = true
            val uid = session.getUserId()
            if (uid > 0) {
                com.kavya.petcare.notifications.CategoryReminderScheduler.cancelRequestCode(
                    getApplication(),
                    com.kavya.petcare.notifications.CategoryReminderScheduler.getRequestCode(
                        uid,
                        com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_VACCINATION,
                        vaccineId,
                        "vaccine"
                    )
                )
            }
            repository.deleteVaccinationReminder(vaccineId).onSuccess {
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_VACCINATION,
                    session.isVaccinationNotifEnabled()
                )
                loadAllVaccinationReminders()
                loadVaccinations()
                loadHealthScore()
                refreshDashboard()
                _isLoadingCategoryReminders.value = false
                onDone(true, null)
            }.onFailure { err ->
                _isLoadingCategoryReminders.value = false
                onDone(false, err.message ?: "Failed to delete vaccination reminder")
            }
        }
    }

    fun loadAllMedicationReminders(petId: Int? = null, onDone: (() -> Unit)? = null) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        if (!isCurrentSession(reqUserId, reqGen)) {
            _allMedicationReminders.value = emptyList()
            onDone?.invoke()
            return
        }
        viewModelScope.launch {
            _isLoadingCategoryReminders.value = true
            repository.getAllMedications(petId).onSuccess { list ->
                if (isCurrentSession(reqUserId, reqGen)) {
                    _allMedicationReminders.value = list.filter { it.userId <= 0 || it.userId == reqUserId }
                }
                _isLoadingCategoryReminders.value = false
                onDone?.invoke()
            }.onFailure {
                _isLoadingCategoryReminders.value = false
                onDone?.invoke()
            }
        }
    }

    fun saveMedicationReminder(
        petId: Int,
        editMedId: Int? = null,
        request: CreateMedicationRequest,
        onDone: (Boolean, String?) -> Unit
    ) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        if (!isCurrentSession(reqUserId, reqGen)) {
            onDone(false, "Session expired")
            return
        }
        viewModelScope.launch {
            _isLoadingCategoryReminders.value = true
            val result = if (editMedId != null && editMedId > 0) {
                repository.updateMedication(editMedId, request.copy(petId = petId))
            } else {
                repository.createPetMedication(petId, request.copy(petId = petId))
            }
            result.onSuccess {
                if (request.notificationEnabled && request.status.equals("Active", ignoreCase = true) && !session.isMedicationNotifEnabled()) {
                    session.saveNotificationPreferences(
                        vaccination = session.isVaccinationNotifEnabled(),
                        medication = true,
                        appointments = session.isAppointmentNotifEnabled()
                    )
                    _preferences.value = _preferences.value.copy(notifMedication = true)
                    repository.updatePreferences(UpdatePreferencesRequest(notifMedication = true))
                }
                if (editMedId != null && editMedId > 0) {
                    com.kavya.petcare.notifications.CategoryReminderScheduler.cancelMedicationSlots(
                        getApplication(),
                        reqUserId,
                        editMedId
                    )
                }
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_MEDICATION,
                    session.isMedicationNotifEnabled()
                )
                loadAllMedicationReminders()
                refreshDashboard()
                _isLoadingCategoryReminders.value = false
                onDone(true, null)
            }.onFailure { err ->
                _isLoadingCategoryReminders.value = false
                onDone(false, err.message ?: "Failed to save medication reminder")
            }
        }
    }

    fun updateMedicationReminderStatus(medId: Int, status: String, onDone: (Boolean, String?) -> Unit) {
        val uid = session.getUserId()
        viewModelScope.launch {
            _isLoadingCategoryReminders.value = true
            repository.updateMedicationStatus(medId, status).onSuccess {
                if (uid > 0 && status.equals("Completed", ignoreCase = true)) {
                    com.kavya.petcare.notifications.CategoryReminderScheduler.cancelMedicationSlots(
                        getApplication(),
                        uid,
                        medId
                    )
                }
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_MEDICATION,
                    session.isMedicationNotifEnabled()
                )
                loadAllMedicationReminders()
                refreshDashboard()
                _isLoadingCategoryReminders.value = false
                onDone(true, null)
            }.onFailure { err ->
                _isLoadingCategoryReminders.value = false
                onDone(false, err.message ?: "Failed to update medication status")
            }
        }
    }

    fun toggleMedicationReminderNotification(
        item: EligibleMedicationDto,
        enabled: Boolean,
        onDone: (Boolean, String?) -> Unit
    ) {
        saveMedicationReminder(
            petId = item.petId,
            editMedId = item.id,
            request = CreateMedicationRequest(
                petId = item.petId,
                medicineName = item.medicineName,
                dosage = item.dosage,
                frequency = item.frequency,
                scheduledTime = item.scheduledTime,
                additionalTimes = item.additionalTimes,
                startDate = item.startDate,
                endDate = item.endDate,
                notes = item.notes,
                status = item.status,
                notificationEnabled = enabled
            ),
            onDone = onDone
        )
    }

    fun deleteMedicationReminder(medId: Int, onDone: (Boolean, String?) -> Unit) {
        val uid = session.getUserId()
        viewModelScope.launch {
            _isLoadingCategoryReminders.value = true
            if (uid > 0) {
                com.kavya.petcare.notifications.CategoryReminderScheduler.cancelMedicationSlots(
                    getApplication(),
                    uid,
                    medId
                )
            }
            repository.deleteMedicationById(medId).onSuccess {
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_MEDICATION,
                    session.isMedicationNotifEnabled()
                )
                loadAllMedicationReminders()
                refreshDashboard()
                _isLoadingCategoryReminders.value = false
                onDone(true, null)
            }.onFailure { err ->
                _isLoadingCategoryReminders.value = false
                onDone(false, err.message ?: "Failed to delete medication reminder")
            }
        }
    }

    fun loadAllAppointments(petId: Int? = null, onDone: (() -> Unit)? = null) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        if (!isCurrentSession(reqUserId, reqGen)) {
            _allAppointments.value = emptyList()
            onDone?.invoke()
            return
        }
        viewModelScope.launch {
            _isLoadingCategoryReminders.value = true
            repository.getAppointments(petId).onSuccess { list ->
                if (isCurrentSession(reqUserId, reqGen)) {
                    _allAppointments.value = list.filter { it.userId <= 0 || it.userId == reqUserId }
                }
                _isLoadingCategoryReminders.value = false
                onDone?.invoke()
            }.onFailure {
                _isLoadingCategoryReminders.value = false
                onDone?.invoke()
            }
        }
    }

    fun saveAppointmentReminder(
        editId: Int? = null,
        request: CreateAppointmentRequest,
        onDone: (Boolean, String?) -> Unit
    ) {
        val reqUserId = session.getUserId()
        val reqGen = session.getSessionGeneration()
        if (!isCurrentSession(reqUserId, reqGen)) {
            onDone(false, "Session expired")
            return
        }
        viewModelScope.launch {
            _isLoadingCategoryReminders.value = true
            val result = if (editId != null && editId > 0) {
                repository.updateAppointment(editId, request)
            } else {
                repository.createAppointment(request)
            }
            result.onSuccess {
                if (request.notificationEnabled && request.status.equals("Scheduled", ignoreCase = true) && !session.isAppointmentNotifEnabled()) {
                    session.saveNotificationPreferences(
                        vaccination = session.isVaccinationNotifEnabled(),
                        medication = session.isMedicationNotifEnabled(),
                        appointments = true
                    )
                    _preferences.value = _preferences.value.copy(notifAppointments = true)
                    repository.updatePreferences(UpdatePreferencesRequest(notifAppointments = true))
                }
                if (editId != null && editId > 0) {
                    com.kavya.petcare.notifications.CategoryReminderCacheStore.clearTriggeredForRecord(
                        getApplication(),
                        com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_APPOINTMENTS,
                        editId
                    )
                }
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_APPOINTMENTS,
                    session.isAppointmentNotifEnabled()
                )
                loadAllAppointments()
                refreshDashboard()
                _isLoadingCategoryReminders.value = false
                onDone(true, null)
            }.onFailure { err ->
                _isLoadingCategoryReminders.value = false
                onDone(false, err.message ?: "Failed to save appointment")
            }
        }
    }

    fun updateAppointmentReminderStatus(id: Int, status: String, onDone: (Boolean, String?) -> Unit) {
        val uid = session.getUserId()
        viewModelScope.launch {
            _isLoadingCategoryReminders.value = true
            repository.updateAppointmentStatus(id, status).onSuccess {
                if (uid > 0 && !status.equals("Scheduled", ignoreCase = true)) {
                    com.kavya.petcare.notifications.CategoryReminderScheduler.cancelRequestCode(
                        getApplication(),
                        com.kavya.petcare.notifications.CategoryReminderScheduler.getRequestCode(
                            uid,
                            com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_APPOINTMENTS,
                            id,
                            "vet_appointment"
                        )
                    )
                }
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_APPOINTMENTS,
                    session.isAppointmentNotifEnabled()
                )
                loadAllAppointments()
                refreshDashboard()
                _isLoadingCategoryReminders.value = false
                onDone(true, null)
            }.onFailure { err ->
                _isLoadingCategoryReminders.value = false
                onDone(false, err.message ?: "Failed to update appointment status")
            }
        }
    }

    fun toggleAppointmentReminderNotification(
        item: EligibleAppointmentDto,
        enabled: Boolean,
        onDone: (Boolean, String?) -> Unit
    ) {
        saveAppointmentReminder(
            editId = item.id,
            request = CreateAppointmentRequest(
                petId = item.petId,
                appointmentType = item.appointmentType,
                title = item.title,
                clinicOrVet = item.clinicOrVet,
                clinicAddress = item.clinicAddress,
                appointmentDate = item.appointmentDate,
                appointmentTime = item.appointmentTime,
                status = item.status,
                notes = item.notes,
                notificationEnabled = enabled,
                remindBeforeMinutes = item.remindBeforeMinutes
            ),
            onDone = onDone
        )
    }

    fun deleteAppointmentReminder(id: Int, onDone: (Boolean, String?) -> Unit) {
        val uid = session.getUserId()
        viewModelScope.launch {
            _isLoadingCategoryReminders.value = true
            if (uid > 0) {
                com.kavya.petcare.notifications.CategoryReminderScheduler.cancelRequestCode(
                    getApplication(),
                    com.kavya.petcare.notifications.CategoryReminderScheduler.getRequestCode(
                        uid,
                        com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_APPOINTMENTS,
                        id,
                        "vet_appointment"
                    )
                )
            }
            repository.deleteAppointment(id).onSuccess {
                syncCategoryIfEnabled(
                    com.kavya.petcare.notifications.CategoryReminderScheduler.CAT_APPOINTMENTS,
                    session.isAppointmentNotifEnabled()
                )
                loadAllAppointments()
                refreshDashboard()
                _isLoadingCategoryReminders.value = false
                onDone(true, null)
            }.onFailure { err ->
                _isLoadingCategoryReminders.value = false
                onDone(false, err.message ?: "Failed to delete appointment")
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    // Companion object for simple access across activities
    companion object {
        @Volatile
        private var sharedViewModel: PetViewModel? = null

        fun getShared(context: Context): PetViewModel {
            return sharedViewModel ?: synchronized(this) {
                sharedViewModel ?: PetViewModel(context.applicationContext as Application).also {
                    sharedViewModel = it
                }
            }
        }

        fun resetShared() {
            sharedViewModel = null
        }
    }
}
