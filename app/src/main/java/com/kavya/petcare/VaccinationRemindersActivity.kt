package com.kavya.petcare

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.window.Dialog
import com.kavya.petcare.data.models.CreateVaccinationRequest
import com.kavya.petcare.data.models.EligibleVaccinationDto
import com.kavya.petcare.data.models.PetDto
import com.kavya.petcare.ui.*
import com.kavya.petcare.ui.theme.PetCareTheme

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

@Composable
fun VaccinationRemindersScreen(
    viewModel: PetViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val allPets by viewModel.allPets.collectAsState()
    val activePet by viewModel.activePet.collectAsState()
    val vaccinations by viewModel.allVaccinationReminders.collectAsState()
    val isLoading by viewModel.isLoadingCategoryReminders.collectAsState()

    var selectedFilterPetId by remember { mutableStateOf<Int?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<EligibleVaccinationDto?>(null) }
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

    val filtered = remember(vaccinations, selectedFilterPetId) {
        if (selectedFilterPetId == null) vaccinations
        else vaccinations.filter { it.petId == selectedFilterPetId }
    }

    val overdueCount = filtered.count { it.reminderStatus.equals("Overdue", ignoreCase = true) || it.status.equals("OVERDUE", ignoreCase = true) }
    val dueSoonCount = filtered.count { it.reminderStatus.equals("Due Soon", ignoreCase = true) || it.status.equals("DUE SOON", ignoreCase = true) }
    val upcomingCount = filtered.size - overdueCount - dueSoonCount

    Scaffold(
        topBar = {
            PetModernTopBar(
                title = "Vaccination Reminders",
                subtitle = "Schedule booster dates & push alerts",
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        if (allPets.isEmpty()) {
                            Toast.makeText(context, "Please add a pet profile first.", Toast.LENGTH_SHORT).show()
                        } else {
                            editingItem = null
                            showFormDialog = true
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Default.AddCircleOutline,
                            contentDescription = "Add Vaccination Reminder",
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
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ReminderPetFilterBar(
                pets = allPets,
                selectedPetId = selectedFilterPetId,
                includeAllOption = true,
                onSelectPet = { selectedFilterPetId = it }
            )

            // Status Summary Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VacStatBox("Upcoming", upcomingCount.toString(), EmeraldPrimary, MintSoft, Modifier.weight(1f))
                VacStatBox("Due Soon", dueSoonCount.toString(), AmberAccent, AmberSoft, Modifier.weight(1f))
                VacStatBox("Overdue", overdueCount.toString(), AlertRose, AlertRoseSoft, Modifier.weight(1f))
            }

            if (isLoading && filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MintSage)
                }
            } else if (filtered.isEmpty()) {
                ReminderEmptyStateCard(
                    icon = Icons.Default.Vaccines,
                    title = "No Vaccination Reminders",
                    description = "Add your pet's vaccination dates and reminder alerts to stay ahead of booster shots.",
                    buttonText = "Add Vaccination Reminder",
                    onAddClick = {
                        if (allPets.isEmpty()) {
                            Toast.makeText(context, "Please add a pet profile first.", Toast.LENGTH_SHORT).show()
                        } else {
                            editingItem = null
                            showFormDialog = true
                        }
                    }
                )
            } else {
                filtered.forEach { item ->
                    VaccinationReminderCard(
                        item = item,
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
                            showFormDialog = true
                        },
                        onDelete = { deletingItem = item }
                    )
                }
            }
        }
    }

    if (showFormDialog) {
        val defaultPetId = editingItem?.petId
            ?: selectedFilterPetId
            ?: activePet.id.toIntOrNull()?.takeIf { it > 0 }
            ?: allPets.firstOrNull()?.id
            ?: 0

        VaccinationReminderFormDialog(
            pets = allPets,
            initialPetId = defaultPetId,
            existing = editingItem,
            onDismiss = { showFormDialog = false },
            onSave = { req ->
                val doSave = {
                    viewModel.saveVaccinationReminder(editingItem?.vaccineId, req) { ok, err ->
                        if (ok) {
                            showFormDialog = false
                            Toast.makeText(
                                context,
                                if (editingItem != null) "Vaccination reminder updated" else "Vaccination reminder saved",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(context, err ?: "Failed to save reminder", Toast.LENGTH_LONG).show()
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

    deletingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = { Text("Delete Vaccination Reminder?", fontWeight = FontWeight.Bold, color = EmeraldDark) },
            text = { Text("Remove ${item.vaccineName} for ${item.petName}? Its scheduled notification will also be cancelled.", fontSize = 13.sp, color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteVaccinationReminder(item.vaccineId) { ok, err ->
                            deletingItem = null
                            Toast.makeText(context, if (ok) "Vaccination reminder deleted" else (err ?: "Failed"), Toast.LENGTH_SHORT).show()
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
private fun VacStatBox(label: String, count: String, tint: Color, bg: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(count, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = tint)
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = tint)
    }
}

@Composable
private fun VaccinationReminderCard(
    item: EligibleVaccinationDto,
    onToggleNotif: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val statusDisplay = when {
        item.reminderStatus.equals("Overdue", ignoreCase = true) || item.status.equals("OVERDUE", ignoreCase = true) -> "Overdue"
        item.reminderStatus.equals("Due Soon", ignoreCase = true) || item.status.equals("DUE SOON", ignoreCase = true) -> "Due Soon"
        else -> "Upcoming"
    }
    val (statusTint, statusBg) = when (statusDisplay) {
        "Overdue" -> AlertRose to AlertRoseSoft
        "Due Soon" -> AmberAccent to AmberSoft
        else -> EmeraldPrimary to MintSoft
    }

    PetModernCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(statusBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Vaccines, contentDescription = null, tint = statusTint, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(item.vaccineName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Pets, contentDescription = null, tint = MintSage, modifier = Modifier.size(13.dp))
                            Text(item.petName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MintSage)
                        }
                    }
                }
                PetBadge(text = statusDisplay, color = statusBg, textColor = statusTint)
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Vaccinated On: ${item.vaccinationDate}", fontSize = 12.sp, color = TextSecondary)
                Text("Next Due Date: ${item.nextDueDate}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                val remDate = item.reminderDate?.takeIf { it.isNotBlank() } ?: item.nextDueDate
                val remTime = item.reminderTime?.takeIf { it.isNotBlank() } ?: "09:00 AM"
                Text("Reminder Scheduled: $remDate at $remTime", fontSize = 12.sp, color = EmeraldPrimary, fontWeight = FontWeight.SemiBold)
                if (!item.clinicName.isNullOrBlank()) {
                    Text("Clinic: ${item.clinicName}", fontSize = 12.sp, color = TextMuted)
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

@Composable
private fun VaccinationReminderFormDialog(
    pets: List<PetDto>,
    initialPetId: Int,
    existing: EligibleVaccinationDto?,
    onDismiss: () -> Unit,
    onSave: (CreateVaccinationRequest) -> Unit
) {
    val context = LocalContext.current
    var selectedPetId by remember { mutableStateOf(initialPetId) }
    var vaccineName by remember { mutableStateOf(existing?.vaccineName ?: "") }
    var vaccinationDate by remember { mutableStateOf(existing?.vaccinationDate ?: todayIsoDate()) }
    var nextDueDate by remember { mutableStateOf(existing?.nextDueDate ?: "") }
    var reminderDate by remember { mutableStateOf(existing?.reminderDate ?: existing?.nextDueDate ?: "") }
    var reminderTime by remember { mutableStateOf(existing?.reminderTime ?: "09:00 AM") }
    var clinicName by remember { mutableStateOf(existing?.clinicName ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var notifEnabled by remember { mutableStateOf(existing?.notificationEnabled ?: true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = WarmPearl,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (existing != null) "Edit Vaccination Reminder" else "New Vaccination Reminder",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldDark
                )

                if (errorMsg != null) {
                    Text(errorMsg ?: "", fontSize = 12.sp, color = AlertRose, fontWeight = FontWeight.SemiBold)
                }

                Text("Select Pet", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
                ReminderPetFilterBar(
                    pets = pets,
                    selectedPetId = selectedPetId,
                    includeAllOption = false,
                    onSelectPet = { pid -> if (pid != null) selectedPetId = pid }
                )

                OutlinedTextField(
                    value = vaccineName,
                    onValueChange = { vaccineName = it; errorMsg = null },
                    label = { Text("Vaccine Name *") },
                    placeholder = { Text("e.g., Rabies, DHPP, FVRCP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ReminderPickerField(
                        label = "Vaccination Date *",
                        value = vaccinationDate,
                        placeholder = "Select date",
                        icon = Icons.Default.Event,
                        onClick = { showReminderDatePicker(context, vaccinationDate) { vaccinationDate = it; errorMsg = null } },
                        modifier = Modifier.weight(1f)
                    )
                    ReminderPickerField(
                        label = "Next Due Date *",
                        value = nextDueDate,
                        placeholder = "Select date",
                        icon = Icons.Default.EventAvailable,
                        onClick = {
                            showReminderDatePicker(context, nextDueDate) { picked ->
                                nextDueDate = picked
                                if (reminderDate.isBlank()) reminderDate = picked
                                errorMsg = null
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ReminderPickerField(
                        label = "Reminder Date *",
                        value = reminderDate,
                        placeholder = "Select date",
                        icon = Icons.Default.NotificationsActive,
                        onClick = { showReminderDatePicker(context, reminderDate.ifBlank { nextDueDate }) { reminderDate = it; errorMsg = null } },
                        modifier = Modifier.weight(1f)
                    )
                    ReminderPickerField(
                        label = "Reminder Time *",
                        value = reminderTime,
                        placeholder = "09:00 AM",
                        icon = Icons.Default.Schedule,
                        onClick = { showReminderTimePicker(context, reminderTime) { reminderTime = it } },
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = clinicName,
                    onValueChange = { clinicName = it },
                    label = { Text("Clinic / Vet (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                ReminderNotificationToggleCard(
                    enabled = notifEnabled,
                    onCheckedChange = { notifEnabled = it }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            when {
                                selectedPetId <= 0 -> errorMsg = "Please select a pet."
                                vaccineName.isBlank() -> errorMsg = "Vaccine name is required."
                                vaccinationDate.isBlank() -> errorMsg = "Vaccination date is required."
                                nextDueDate.isBlank() -> errorMsg = "Next due date is required."
                                else -> onSave(
                                    CreateVaccinationRequest(
                                        petId = selectedPetId,
                                        vaccineName = vaccineName.trim(),
                                        vaccinationDate = vaccinationDate.trim(),
                                        nextDueDate = nextDueDate.trim(),
                                        reminderDate = reminderDate.ifBlank { nextDueDate.trim() },
                                        reminderTime = reminderTime.ifBlank { "09:00 AM" },
                                        clinicName = clinicName.trim().takeIf { it.isNotEmpty() },
                                        notes = notes.trim().takeIf { it.isNotEmpty() },
                                        notificationEnabled = notifEnabled
                                    )
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text(if (existing != null) "Update" else "Save", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
