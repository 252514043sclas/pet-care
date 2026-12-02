package com.kavya.petcare

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import com.kavya.petcare.data.models.CreateMedicationRequest
import com.kavya.petcare.data.models.EligibleMedicationDto
import com.kavya.petcare.data.models.PetDto
import com.kavya.petcare.notifications.CategoryReminderScheduler
import com.kavya.petcare.ui.*
import com.kavya.petcare.ui.theme.PetCareTheme

class MedicationRemindersActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PetCareTheme {
                val viewModel = PetViewModel.getShared(this)
                MedicationRemindersScreen(
                    viewModel = viewModel,
                    onBack = { finish() }
                )
            }
        }
    }
}

@Composable
fun MedicationRemindersScreen(
    viewModel: PetViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val allPets by viewModel.allPets.collectAsState()
    val activePet by viewModel.activePet.collectAsState()
    val medications by viewModel.allMedicationReminders.collectAsState()
    val isLoading by viewModel.isLoadingCategoryReminders.collectAsState()

    var selectedFilterPetId by remember { mutableStateOf<Int?>(null) }
    var statusFilter by remember { mutableStateOf("All") } // All, Active, Completed
    var showFormDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<EligibleMedicationDto?>(null) }
    var deletingItem by remember { mutableStateOf<EligibleMedicationDto?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (!isGranted) {
            Toast.makeText(context, "Allow notification permission to receive medication dose alerts.", Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadAllPets()
        viewModel.loadAllMedicationReminders()
    }

    val filtered = remember(medications, selectedFilterPetId, statusFilter) {
        medications.filter { item ->
            val petOk = selectedFilterPetId == null || item.petId == selectedFilterPetId
            val statusOk = when (statusFilter) {
                "Active" -> item.status.equals("Active", ignoreCase = true) && item.isActive
                "Completed" -> item.status.equals("Completed", ignoreCase = true) || !item.isActive
                else -> true
            }
            petOk && statusOk
        }
    }

    Scaffold(
        topBar = {
            PetModernTopBar(
                title = "Medication Reminders",
                subtitle = "Manage prescriptions, dosages & dose alerts",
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
                            contentDescription = "Add Medication Reminder",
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

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Active", "Completed").forEach { tab ->
                    val selected = statusFilter == tab
                    FilterChip(
                        selected = selected,
                        onClick = { statusFilter = tab },
                        label = { Text(tab, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldPrimary,
                            selectedLabelColor = Color.White,
                            containerColor = WarmPearl,
                            labelColor = TextPrimary
                        )
                    )
                }
            }

            if (isLoading && filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MintSage)
                }
            } else if (filtered.isEmpty()) {
                ReminderEmptyStateCard(
                    icon = Icons.Default.Medication,
                    title = "No Medication Reminders",
                    description = "Track daily dosages, frequencies, and automated prescription alerts for your pets.",
                    buttonText = "Add Medication Reminder",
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
                    MedicationReminderCard(
                        item = item,
                        onToggleNotif = { enabled ->
                            if (enabled) {
                                requestPostNotifPermissionIfNeeded(context, notifPermissionLauncher) {
                                    viewModel.toggleMedicationReminderNotification(item, true) { ok, err ->
                                        Toast.makeText(context, if (ok) "Notifications enabled" else (err ?: "Failed"), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } else {
                                viewModel.toggleMedicationReminderNotification(item, false) { ok, err ->
                                    Toast.makeText(context, if (ok) "Notifications disabled" else (err ?: "Failed"), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onToggleStatus = {
                            val nextStatus = if (item.status.equals("Completed", ignoreCase = true) || !item.isActive) "Active" else "Completed"
                            viewModel.updateMedicationReminderStatus(item.id, nextStatus) { ok, err ->
                                Toast.makeText(context, if (ok) "Marked as $nextStatus" else (err ?: "Failed"), Toast.LENGTH_SHORT).show()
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

        MedicationReminderFormDialog(
            pets = allPets,
            initialPetId = defaultPetId,
            existing = editingItem,
            onDismiss = { showFormDialog = false },
            onSave = { petId, req ->
                val doSave = {
                    viewModel.saveMedicationReminder(petId, editingItem?.id, req) { ok, err ->
                        if (ok) {
                            showFormDialog = false
                            Toast.makeText(
                                context,
                                if (editingItem != null) "Medication reminder updated" else "Medication reminder saved",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(context, err ?: "Failed to save medication reminder", Toast.LENGTH_LONG).show()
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
            title = { Text("Delete Medication Reminder?", fontWeight = FontWeight.Bold, color = EmeraldDark) },
            text = { Text("Remove ${item.medicineName} (${item.dosage}) for ${item.petName}? All scheduled notifications for this medication will be cancelled.", fontSize = 13.sp, color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteMedicationReminder(item.id) { ok, err ->
                            deletingItem = null
                            Toast.makeText(context, if (ok) "Medication reminder deleted" else (err ?: "Failed"), Toast.LENGTH_SHORT).show()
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
private fun MedicationReminderCard(
    item: EligibleMedicationDto,
    onToggleNotif: (Boolean) -> Unit,
    onToggleStatus: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isCompleted = item.status.equals("Completed", ignoreCase = true) || !item.isActive
    val statusLabel = if (isCompleted) "Completed" else "Active"
    val (statusTint, statusBg) = if (isCompleted) TextSecondary to SoftBackground else EmeraldPrimary to MintSoft
    val times = CategoryReminderScheduler.parseMedicationTimes(item.scheduledTime, item.additionalTimes)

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
                            .background(if (isCompleted) SoftBackground else SkySoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Medication, contentDescription = null, tint = if (isCompleted) TextMuted else SkyBlue, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(item.medicineName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Pets, contentDescription = null, tint = MintSage, modifier = Modifier.size(13.dp))
                            Text("${item.petName} • ${item.dosage}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MintSage)
                        }
                    }
                }
                PetBadge(text = statusLabel, color = statusBg, textColor = statusTint)
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Frequency: ${item.frequency}", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text("Scheduled Time(s): ${times.joinToString(" • ")}", fontSize = 12.sp, color = EmeraldPrimary, fontWeight = FontWeight.SemiBold)
                val endDisplay = item.endDate?.takeIf { it.isNotBlank() } ?: "Ongoing"
                Text("Duration: ${item.startDate} to $endDisplay", fontSize = 12.sp, color = TextSecondary)
                if (!item.notes.isNullOrBlank()) {
                    Text("Notes: ${item.notes}", fontSize = 12.sp, color = TextMuted)
                }
            }

            ReminderCardFooterActions(
                notificationEnabled = item.notificationEnabled,
                onToggleNotification = onToggleNotif,
                onEdit = onEdit,
                onDelete = onDelete,
                extraActionLabel = if (isCompleted) "Reactivate" else "Complete",
                extraActionIcon = if (isCompleted) Icons.Default.Refresh else Icons.Default.CheckCircleOutline,
                onExtraAction = onToggleStatus
            )
        }
    }
}

@Composable
private fun MedicationReminderFormDialog(
    pets: List<PetDto>,
    initialPetId: Int,
    existing: EligibleMedicationDto?,
    onDismiss: () -> Unit,
    onSave: (Int, CreateMedicationRequest) -> Unit
) {
    val context = LocalContext.current
    var selectedPetId by remember { mutableStateOf(initialPetId) }
    var medicineName by remember { mutableStateOf(existing?.medicineName ?: "") }
    var dosage by remember { mutableStateOf(existing?.dosage ?: "") }
    var startDate by remember { mutableStateOf(existing?.startDate?.takeIf { it.isNotBlank() } ?: todayIsoDate()) }
    var endDate by remember { mutableStateOf(existing?.endDate ?: "") }

    val freqOptions = listOf("Once Daily", "Twice Daily", "Custom")
    val initialFreq = when {
        existing == null -> "Once Daily"
        existing.frequency.equals("Daily", ignoreCase = true) || existing.frequency.equals("Once Daily", ignoreCase = true) -> "Once Daily"
        existing.frequency.equals("Twice Daily", ignoreCase = true) -> "Twice Daily"
        else -> "Custom"
    }
    var frequency by remember { mutableStateOf(initialFreq) }

    val existingTimes = remember(existing) {
        if (existing == null) listOf("09:00 AM")
        else CategoryReminderScheduler.parseMedicationTimes(existing.scheduledTime, existing.additionalTimes)
    }
    var time1 by remember { mutableStateOf(existingTimes.getOrNull(0) ?: "09:00 AM") }
    var time2 by remember { mutableStateOf(existingTimes.getOrNull(1) ?: "09:00 PM") }
    var customTimes by remember {
        mutableStateOf(
            if (initialFreq == "Custom" && existingTimes.isNotEmpty()) existingTimes else listOf("09:00 AM", "02:00 PM")
        )
    }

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
                    text = if (existing != null) "Edit Medication Reminder" else "New Medication Reminder",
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
                    value = medicineName,
                    onValueChange = { medicineName = it; errorMsg = null },
                    label = { Text("Medication Name *") },
                    placeholder = { Text("e.g., Amoxicillin, Apoquel") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = dosage,
                    onValueChange = { dosage = it; errorMsg = null },
                    label = { Text("Dosage *") },
                    placeholder = { Text("e.g., 1 tablet, 5 ml") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ReminderPickerField(
                        label = "Start Date *",
                        value = startDate,
                        placeholder = "Select date",
                        icon = Icons.Default.Event,
                        onClick = { showReminderDatePicker(context, startDate) { startDate = it; errorMsg = null } },
                        modifier = Modifier.weight(1f)
                    )
                    ReminderPickerField(
                        label = "End Date (Optional)",
                        value = endDate,
                        placeholder = "Ongoing",
                        icon = Icons.Default.EventAvailable,
                        onClick = { showReminderDatePicker(context, endDate.ifBlank { startDate }) { endDate = it } },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (endDate.isNotBlank()) {
                    TextButton(
                        onClick = { endDate = "" },
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.align(Alignment.End).height(24.dp)
                    ) {
                        Text("Clear End Date", fontSize = 11.sp, color = TextMuted)
                    }
                }

                Text("Frequency", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    freqOptions.forEach { opt ->
                        val selected = frequency == opt
                        FilterChip(
                            selected = selected,
                            onClick = { frequency = opt },
                            label = { Text(opt, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MintSage,
                                selectedLabelColor = Color.White,
                                containerColor = SoftBackground,
                                labelColor = TextPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                when (frequency) {
                    "Once Daily" -> {
                        ReminderPickerField(
                            label = "Reminder Time *",
                            value = time1,
                            placeholder = "09:00 AM",
                            icon = Icons.Default.Schedule,
                            onClick = { showReminderTimePicker(context, time1) { time1 = it } }
                        )
                    }
                    "Twice Daily" -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            ReminderPickerField(
                                label = "Dose 1 Time *",
                                value = time1,
                                placeholder = "09:00 AM",
                                icon = Icons.Default.WbSunny,
                                onClick = { showReminderTimePicker(context, time1) { time1 = it } },
                                modifier = Modifier.weight(1f)
                            )
                            ReminderPickerField(
                                label = "Dose 2 Time *",
                                value = time2,
                                placeholder = "09:00 PM",
                                icon = Icons.Default.NightsStay,
                                onClick = { showReminderTimePicker(context, time2) { time2 = it } },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Custom Schedule Times", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
                                OutlinedButton(
                                    onClick = {
                                        showReminderTimePicker(context, "12:00 PM") { newTime ->
                                            if (customTimes.none { it.equals(newTime, ignoreCase = true) }) {
                                                customTimes = customTimes + newTime
                                            }
                                        }
                                    },
                                    border = BorderStroke(1.dp, MintSage),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = MintSage, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Time", fontSize = 11.sp, color = MintSage, fontWeight = FontWeight.Bold)
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(customTimes) { t ->
                                    InputChip(
                                        selected = true,
                                        onClick = {
                                            showReminderTimePicker(context, t) { edited ->
                                                customTimes = customTimes.map { if (it == t) edited else it }.distinct()
                                            }
                                        },
                                        label = { Text(t, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                        trailingIcon = {
                                            if (customTimes.size > 1) {
                                                IconButton(
                                                    onClick = { customTimes = customTimes.filter { it != t } },
                                                    modifier = Modifier.size(16.dp)
                                                ) {
                                                    Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp))
                                                }
                                            }
                                        },
                                        colors = InputChipDefaults.inputChipColors(
                                            selectedContainerColor = MintSoft,
                                            selectedLabelColor = EmeraldDark
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Instructions / Notes (Optional)") },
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
                            val primaryTime = when (frequency) {
                                "Once Daily" -> time1
                                "Twice Daily" -> time1
                                else -> customTimes.firstOrNull() ?: "09:00 AM"
                            }
                            val extraTimes = when (frequency) {
                                "Once Daily" -> null
                                "Twice Daily" -> time2
                                else -> customTimes.drop(1).takeIf { it.isNotEmpty() }?.joinToString(",")
                            }
                            when {
                                selectedPetId <= 0 -> errorMsg = "Please select a pet."
                                medicineName.isBlank() -> errorMsg = "Medication name is required."
                                dosage.isBlank() -> errorMsg = "Dosage is required."
                                startDate.isBlank() -> errorMsg = "Start date is required."
                                else -> onSave(
                                    selectedPetId,
                                    CreateMedicationRequest(
                                        petId = selectedPetId,
                                        medicineName = medicineName.trim(),
                                        dosage = dosage.trim(),
                                        frequency = frequency,
                                        scheduledTime = primaryTime,
                                        additionalTimes = extraTimes,
                                        startDate = startDate.trim(),
                                        endDate = endDate.trim().takeIf { it.isNotEmpty() },
                                        notes = notes.trim().takeIf { it.isNotEmpty() },
                                        status = existing?.status ?: "Active",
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
