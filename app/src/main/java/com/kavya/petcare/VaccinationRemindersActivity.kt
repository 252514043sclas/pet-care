package com.kavya.petcare

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kavya.petcare.data.models.CompleteVaccinationRequest
import com.kavya.petcare.data.models.EligibleVaccinationDto
import com.kavya.petcare.data.models.PetVaccinationDto
import com.kavya.petcare.data.models.VaccinationSummaryDto
import com.kavya.petcare.ui.*
import com.kavya.petcare.ui.theme.PetCareTheme
import java.util.Calendar

class VaccinationRemindersActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PetCareTheme {
                val viewModel = PetViewModel.getShared(this)
                VaccinationRemindersScreen(
                    viewModel = viewModel,
                    onBack = { finish() }
                )
            }
        }
    }
}

private fun EligibleVaccinationDto.toPetVaccinationDto(): PetVaccinationDto =
    PetVaccinationDto(
        id = if (vaccineId > 0) vaccineId else 0,
        petId = petId,
        vaccineName = vaccineName,
        scheduledDate = scheduledDate,
        vaccinationStatus = vaccinationStatus,
        completedDate = completedDate,
        vaccinationDate = vaccinationDate.ifBlank { null },
        nextDueDate = nextDueDate.ifBlank { null },
        reminderDate = reminderDate,
        reminderTime = reminderTime,
        batchNumber = batchNumber,
        clinicName = clinicName,
        notes = notes,
        veterinarianNotes = veterinarianNotes ?: notes,
        notificationEnabled = notificationEnabled,
        daysUntilDue = daysUntilDue,
        status = status,
        reminderStatus = reminderStatus,
        dueDescription = dueDescription
    )

@Composable
fun VaccinationRemindersScreen(
    viewModel: PetViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val allPets by viewModel.allPets.collectAsState()
    val activePet by viewModel.activePet.collectAsState()
    val vaccinations by viewModel.allVaccinationReminders.collectAsState()
    val vacCatalogue by viewModel.vaccinationCatalogue.collectAsState()
    val isLoading by viewModel.isLoadingCategoryReminders.collectAsState()

    val todayIso = remember { localTodayIso() }
    val initCal = remember { Calendar.getInstance() }
    var calYear by remember { mutableIntStateOf(initCal.get(Calendar.YEAR)) }
    var calMonth by remember { mutableIntStateOf(initCal.get(Calendar.MONTH)) }
    var selectedDate by remember { mutableStateOf(todayIso) }

    var selectedFilterPetId by remember { mutableStateOf<Int?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var presetVaccineName by remember { mutableStateOf("") }
    var editingItem by remember { mutableStateOf<EligibleVaccinationDto?>(null) }
    var completingItem by remember { mutableStateOf<EligibleVaccinationDto?>(null) }
    var deletingItem by remember { mutableStateOf<EligibleVaccinationDto?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (!isGranted) {
            Toast.makeText(context, "Allow notification permission to receive vaccination alerts.", Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadAllPets()
        viewModel.loadAllVaccinationReminders()
    }

    val targetPet = remember(selectedFilterPetId, allPets, activePet) {
        if (selectedFilterPetId != null) {
            allPets.find { it.id == selectedFilterPetId }
        } else {
            val activeId = activePet.id.toIntOrNull()
            allPets.find { it.id == activeId } ?: allPets.firstOrNull()
        }
    }
    val targetSpecies = targetPet?.species?.ifBlank { activePet.type } ?: activePet.type
    val targetPetId = targetPet?.id ?: (activePet.id.toIntOrNull() ?: 0)

    LaunchedEffect(targetPetId, targetSpecies) {
        if (targetSpecies.isNotBlank()) {
            viewModel.loadVaccinationCatalogue(
                species = targetSpecies,
                petId = targetPetId.takeIf { it > 0 }
            )
        }
    }

    val filtered = remember(vaccinations, selectedFilterPetId) {
        if (selectedFilterPetId == null) vaccinations
        else vaccinations.filter { it.petId == selectedFilterPetId }
    }

    val summary = remember(filtered) {
        VaccinationSummaryDto(
            total = filtered.size,
            completed = filtered.count { it.vaccinationStatus.equals("completed", ignoreCase = true) },
            upcoming = filtered.count { it.vaccinationStatus.equals("upcoming", ignoreCase = true) },
            notScheduled = filtered.count { it.vaccinationStatus.equals("not_scheduled", ignoreCase = true) }
        )
    }

    val overallStatus = remember(filtered) {
        when {
            filtered.isEmpty() -> "NO RECORDS"
            filtered.any { it.status.equals("OVERDUE", true) || it.reminderStatus.equals("Overdue", true) } -> "OVERDUE"
            filtered.any { it.status.equals("DUE SOON", true) || it.reminderStatus.equals("Due Soon", true) } -> "DUE SOON"
            filtered.any { it.vaccinationStatus.equals("completed", true) } -> "UP TO DATE"
            filtered.any { it.vaccinationStatus.equals("upcoming", true) } -> "UPCOMING"
            else -> "NOT SCHEDULED"
        }
    }

    val filteredAsDtos = remember(filtered) {
        filtered.map { it.toPetVaccinationDto() }
    }

    Scaffold(
        topBar = {
            PetModernTopBar(
                title = "Vaccination & Reminders",
                subtitle = "Overview, progress chart, catalogue & alerts",
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        if (allPets.isEmpty()) {
                            Toast.makeText(context, "Please add a pet profile first.", Toast.LENGTH_SHORT).show()
                        } else {
                            editingItem = null
                            presetVaccineName = ""
                            showFormDialog = true
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Default.AddCircleOutline,
                            contentDescription = "Add Vaccination",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            )
        },
        containerColor = SoftBackground
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ReminderPetFilterBar(
                pets = allPets,
                selectedPetId = selectedFilterPetId,
                includeAllOption = true,
                onSelectPet = { selectedFilterPetId = it }
            )

            // A. Vaccination Overview Strip
            VaccinationOverviewStrip(summary = summary, overallStatus = overallStatus)

            // B. Vaccination Progress Doughnut Chart
            VaccinationDoughnutCard(summary = summary)

            // C. Species-Specific Vaccination Catalogue
            SpeciesCatalogueSection(
                species = vacCatalogue?.species?.ifBlank { targetSpecies } ?: targetSpecies,
                advisoryNote = vacCatalogue?.advisoryNote
                    ?: "Recommended schedules depend on veterinary guidance, breed, health condition, and local availability.",
                items = vacCatalogue?.items ?: emptyList(),
                onScheduleItem = { vaccineName ->
                    if (allPets.isEmpty()) {
                        Toast.makeText(context, "Please add a pet profile first.", Toast.LENGTH_SHORT).show()
                    } else {
                        editingItem = null
                        presetVaccineName = vaccineName
                        showFormDialog = true
                    }
                }
            )

            if (isLoading && filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MintSage)
                }
            } else if (filtered.isEmpty()) {
                ReminderEmptyStateCard(
                    icon = Icons.Default.Vaccines,
                    title = "No Vaccination Records",
                    description = "Schedule or log vaccinations above to view progress, due alerts, and calendar highlights.",
                    buttonText = "Schedule Vaccination",
                    onAddClick = {
                        if (allPets.isEmpty()) {
                            Toast.makeText(context, "Please add a pet profile first.", Toast.LENGTH_SHORT).show()
                        } else {
                            editingItem = null
                            presetVaccineName = ""
                            showFormDialog = true
                        }
                    }
                )
            } else {
                PetSectionHeader(title = "Vaccination Schedule & Alerts (${filtered.size})")
                filtered.forEach { item ->
                    VaccinationReminderCard(
                        item = item,
                        onToggleComplete = {
                            if (item.vaccinationStatus.equals("completed", ignoreCase = true)) {
                                viewModel.completeVaccination(
                                    item.petId,
                                    item.vaccineId,
                                    CompleteVaccinationRequest(completed = false, clientToday = localTodayIso())
                                ) { ok, msg ->
                                    Toast.makeText(context, if (ok) "Marked as not vaccinated" else (msg ?: "Failed"), Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                completingItem = item
                            }
                        },
                        onToggleNotif = { enabled ->
                            if (enabled) {
                                requestPostNotifPermissionIfNeeded(context, notifPermissionLauncher) {
                                    viewModel.toggleVaccinationReminderNotification(item, true) { ok, msg ->
                                        Toast.makeText(context, if (ok) "Notifications enabled" else (msg ?: "Failed"), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } else {
                                viewModel.toggleVaccinationReminderNotification(item, false) { ok, msg ->
                                    Toast.makeText(context, if (ok) "Notifications disabled" else (msg ?: "Failed"), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onEdit = {
                            editingItem = item
                            presetVaccineName = ""
                            showFormDialog = true
                        },
                        onDelete = { deletingItem = item }
                    )
                }
            }

            // D. Monthly Vaccination Calendar View
            VaccinationCalendarCard(
                calYear = calYear,
                calMonth = calMonth,
                selectedDate = selectedDate,
                todayIso = todayIso,
                vaccines = filteredAsDtos,
                onPrevMonth = {
                    if (calMonth == 0) {
                        calMonth = 11; calYear -= 1
                    } else {
                        calMonth -= 1
                    }
                },
                onNextMonth = {
                    if (calMonth == 11) {
                        calMonth = 0; calYear += 1
                    } else {
                        calMonth += 1
                    }
                },
                onSelectDate = { selectedDate = it }
            )

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showFormDialog) {
        val defaultPetId = editingItem?.petId
            ?: selectedFilterPetId
            ?: activePet.id.toIntOrNull()?.takeIf { it > 0 }
            ?: allPets.firstOrNull()?.id
            ?: 0
        val dialogSpecies = allPets.find { it.id == defaultPetId }?.species ?: targetSpecies

        AddEditVaccineDialog(
            species = dialogSpecies,
            catalogueItems = vacCatalogue?.items ?: emptyList(),
            presetName = presetVaccineName,
            initialVaccine = editingItem?.toPetVaccinationDto(),
            onDismiss = { showFormDialog = false },
            onSave = { req ->
                val doSave = {
                    viewModel.saveVaccinationReminder(
                        editingItem?.vaccineId,
                        req.copy(petId = defaultPetId)
                    ) { ok, err ->
                        if (ok) {
                            showFormDialog = false
                            Toast.makeText(
                                context,
                                if (editingItem != null) "Vaccination updated" else "Vaccination saved",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(context, err ?: "Failed to save vaccination", Toast.LENGTH_LONG).show()
                        }
                    }
                }
                if (req.notificationEnabled) {
                    requestPostNotifPermissionIfNeeded(context, notifPermissionLauncher) { doSave() }
                } else {
                    doSave()
                }
            }
        )
    }

    if (completingItem != null) {
        CompleteVaccinationDialog(
            vaccine = completingItem!!.toPetVaccinationDto(),
            onDismiss = { completingItem = null },
            onConfirm = { completedDate, nextDueDate, vetNotes ->
                viewModel.completeVaccination(
                    completingItem!!.petId,
                    completingItem!!.vaccineId,
                    CompleteVaccinationRequest(
                        completed = true,
                        completedDate = completedDate,
                        nextDueDate = nextDueDate,
                        veterinarianNotes = vetNotes,
                        clientToday = localTodayIso()
                    )
                ) { ok, err ->
                    if (ok) {
                        completingItem = null
                        Toast.makeText(context, "Vaccination marked completed!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, err ?: "Update failed", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    deletingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = { Text("Delete Vaccination Record?", fontWeight = FontWeight.Bold, color = EmeraldDark) },
            text = { Text("Remove ${item.vaccineName} for ${item.petName}? Overview chart, calendar, and scheduled alerts will refresh.", fontSize = 13.sp, color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteVaccinationReminder(item.vaccineId) { ok, err ->
                            deletingItem = null
                            Toast.makeText(context, if (ok) "Vaccination deleted" else (err ?: "Failed"), Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRose)
                ) { Text("Delete", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }
}

@Composable
private fun VaccinationReminderCard(
    item: EligibleVaccinationDto,
    onToggleComplete: () -> Unit,
    onToggleNotif: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isCompleted = item.vaccinationStatus.equals("completed", ignoreCase = true)
    val statusDisplay = when {
        isCompleted -> "Completed"
        item.vaccinationStatus.equals("upcoming", ignoreCase = true) -> "Upcoming"
        else -> "Not Scheduled"
    }
    val (statusTint, statusBg) = when (statusDisplay) {
        "Completed" -> Color(0xFF16A34A) to Color(0xFFDCFCE7)
        "Upcoming" -> Color(0xFFD97706) to AmberSoft
        else -> Color(0xFF64748B) to Color(0xFFF1F5F9)
    }

    PetModernCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Checkbox(
                        checked = isCompleted,
                        onCheckedChange = { onToggleComplete() },
                        colors = CheckboxDefaults.colors(checkedColor = Color(0xFF16A34A))
                    )
                    Column {
                        Text(item.vaccineName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Pets, contentDescription = null, tint = MintSage, modifier = Modifier.size(13.dp))
                            Text("${item.petName} (${item.petSpecies})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MintSage)
                        }
                    }
                }
                PetBadge(text = statusDisplay, color = statusBg, textColor = statusTint)
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val dueDisplay = item.nextDueDate.ifBlank {
                    if (item.vaccinationStatus.equals("upcoming", ignoreCase = true)) {
                        item.scheduledDate?.ifBlank { "—" } ?: "—"
                    } else {
                        "—"
                    }
                }
                Text("Scheduled Date: ${item.scheduledDate?.ifBlank { "—" } ?: "—"}", fontSize = 12.sp, color = TextSecondary)
                Text("Completed Date: ${item.completedDate?.ifBlank { "—" } ?: "—"}", fontSize = 12.sp, color = TextSecondary)
                Text("Next Due Date: $dueDisplay", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                if (!item.veterinarianNotes.isNullOrBlank() || !item.notes.isNullOrBlank()) {
                    Text("Notes: ${item.veterinarianNotes ?: item.notes}", fontSize = 12.sp, color = TextMuted)
                }
            }

            ReminderCardFooterActions(
                notificationEnabled = item.notificationEnabled,
                onToggleNotification = onToggleNotif,
                onEdit = onEdit,
                onDelete = onDelete
            )
        }
    }
}
