package com.kavya.petcare

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import com.kavya.petcare.data.models.CreateAppointmentRequest
import com.kavya.petcare.data.models.EligibleAppointmentDto
import com.kavya.petcare.data.models.PetDto
import com.kavya.petcare.ui.*
import com.kavya.petcare.ui.theme.PetCareTheme

class AppointmentRemindersActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PetCareTheme {
                val viewModel = PetViewModel.getShared(this)
                AppointmentRemindersScreen(
                    viewModel = viewModel,
                    onBack = { finish() }
                )
            }
        }
    }
}

private val LEAD_TIME_OPTIONS = listOf(
    0 to "At time",
    15 to "15 min before",
    30 to "30 min before",
    60 to "1 hr before",
    180 to "3 hrs before",
    1440 to "1 day before"
)

private fun formatLeadMinutes(minutes: Int): String {
    return LEAD_TIME_OPTIONS.firstOrNull { it.first == minutes }?.second
        ?: if (minutes <= 0) "At appointment time" else "$minutes min before"
}

@Composable
fun AppointmentRemindersScreen(
    viewModel: PetViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val allPets by viewModel.allPets.collectAsState()
    val activePet by viewModel.activePet.collectAsState()
    val appointments by viewModel.allAppointments.collectAsState()
    val isLoading by viewModel.isLoadingCategoryReminders.collectAsState()

    var selectedFilterPetId by remember { mutableStateOf<Int?>(null) }
    var statusFilter by remember { mutableStateOf("All") } // All, Scheduled, Completed
    var showFormDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<EligibleAppointmentDto?>(null) }
    var deletingItem by remember { mutableStateOf<EligibleAppointmentDto?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (!isGranted) {
            Toast.makeText(context, "Allow notification permission to receive appointment alerts.", Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadAllPets()
        viewModel.loadAllAppointments()
    }

    val filtered = remember(appointments, selectedFilterPetId, statusFilter) {
        appointments.filter { item ->
            val petOk = selectedFilterPetId == null || item.petId == selectedFilterPetId
            val statusOk = when (statusFilter) {
                "Scheduled" -> item.status.equals("Scheduled", ignoreCase = true)
                "Completed" -> !item.status.equals("Scheduled", ignoreCase = true)
                else -> true
            }
            petOk && statusOk
        }
    }

    Scaffold(
        topBar = {
            PetModernTopBar(
                title = "Appointment Reminders",
                subtitle = "Manage vet visits, clinics & advance alerts",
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
                            contentDescription = "Add Appointment",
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
                listOf("All", "Scheduled", "Completed").forEach { tab ->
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
                    icon = Icons.Default.LocalHospital,
                    title = "No Appointment Reminders",
                    description = "Schedule vet clinic visits with custom lead-time reminders so you never miss a checkup.",
                    buttonText = "Add Appointment Reminder",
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
                    AppointmentReminderCard(
                        item = item,
                        onToggleNotif = { enabled ->
                            if (enabled) {
                                requestPostNotifPermissionIfNeeded(context, notifPermissionLauncher) {
                                    viewModel.toggleAppointmentReminderNotification(item, true) { ok, err ->
                                        Toast.makeText(context, if (ok) "Notifications enabled" else (err ?: "Failed"), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } else {
                                viewModel.toggleAppointmentReminderNotification(item, false) { ok, err ->
                                    Toast.makeText(context, if (ok) "Notifications disabled" else (err ?: "Failed"), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onComplete = {
                            val nextStatus = if (item.status.equals("Scheduled", ignoreCase = true)) "Completed" else "Scheduled"
                            viewModel.updateAppointmentReminderStatus(item.id, nextStatus) { ok, err ->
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

        AppointmentReminderFormDialog(
            pets = allPets,
            initialPetId = defaultPetId,
            existing = editingItem,
            onDismiss = { showFormDialog = false },
            onSave = { req ->
                val doSave = {
                    viewModel.saveAppointmentReminder(editingItem?.id, req) { ok, err ->
                        if (ok) {
                            showFormDialog = false
                            Toast.makeText(
                                context,
                                if (editingItem != null) "Appointment updated" else "Appointment scheduled",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(context, err ?: "Failed to save appointment", Toast.LENGTH_LONG).show()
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
            title = { Text("Delete Appointment?", fontWeight = FontWeight.Bold, color = EmeraldDark) },
            text = { Text("Delete \"${item.title}\" for ${item.petName}? Its notification will also be cancelled.", fontSize = 13.sp, color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteAppointmentReminder(item.id) { ok, err ->
                            deletingItem = null
                            Toast.makeText(context, if (ok) "Appointment deleted" else (err ?: "Failed"), Toast.LENGTH_SHORT).show()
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
private fun AppointmentReminderCard(
    item: EligibleAppointmentDto,
    onToggleNotif: (Boolean) -> Unit,
    onComplete: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isScheduled = item.status.equals("Scheduled", ignoreCase = true)
    val (statusTint, statusBg) = when {
        isScheduled -> EmeraldPrimary to MintSoft
        item.status.equals("Cancelled", ignoreCase = true) -> AlertRose to AlertRoseSoft
        else -> TextSecondary to SoftBackground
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
                            .background(if (isScheduled) MintSoft else SoftBackground),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.LocalHospital, contentDescription = null, tint = statusTint, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(item.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Pets, contentDescription = null, tint = MintSage, modifier = Modifier.size(13.dp))
                            Text(item.petName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MintSage)
                        }
                    }
                }
                PetBadge(text = item.status, color = statusBg, textColor = statusTint)
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${item.appointmentDate} at ${item.appointmentTime}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = EmeraldPrimary)
                if (!item.clinicOrVet.isNullOrBlank()) {
                    Text("Vet / Hospital: ${item.clinicOrVet}", fontSize = 12.sp, color = TextPrimary)
                }
                if (!item.clinicAddress.isNullOrBlank()) {
                    Text("Location: ${item.clinicAddress}", fontSize = 12.sp, color = TextSecondary)
                }
                Text("Alert Timing: ${formatLeadMinutes(item.remindBeforeMinutes)}", fontSize = 12.sp, color = SkyBlue, fontWeight = FontWeight.SemiBold)
            }

            ReminderCardFooterActions(
                notificationEnabled = item.notificationEnabled,
                onToggleNotification = onToggleNotif,
                onEdit = onEdit,
                onDelete = onDelete,
                extraActionLabel = if (isScheduled) "Complete" else "Reopen",
                extraActionIcon = if (isScheduled) Icons.Default.CheckCircleOutline else Icons.Default.Refresh,
                onExtraAction = onComplete
            )
        }
    }
}

@Composable
private fun AppointmentReminderFormDialog(
    pets: List<PetDto>,
    initialPetId: Int,
    existing: EligibleAppointmentDto?,
    onDismiss: () -> Unit,
    onSave: (CreateAppointmentRequest) -> Unit
) {
    val context = LocalContext.current
    var selectedPetId by remember { mutableStateOf(initialPetId) }
    var clinicOrVet by remember { mutableStateOf(existing?.clinicOrVet ?: "") }
    var purposeTitle by remember { mutableStateOf(existing?.title ?: "") }
    var appointmentDate by remember { mutableStateOf(existing?.appointmentDate?.takeIf { it.isNotBlank() } ?: todayIsoDate()) }
    var appointmentTime by remember { mutableStateOf(existing?.appointmentTime?.takeIf { it.isNotBlank() } ?: "10:00 AM") }
    var clinicAddress by remember { mutableStateOf(existing?.clinicAddress ?: "") }
    var remindBeforeMinutes by remember { mutableStateOf(existing?.remindBeforeMinutes ?: 60) }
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
                    text = if (existing != null) "Edit Appointment Reminder" else "New Appointment Reminder",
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
                    value = clinicOrVet,
                    onValueChange = { clinicOrVet = it; errorMsg = null },
                    label = { Text("Veterinarian / Hospital Name *") },
                    placeholder = { Text("e.g., Dr. Sharma / Paws Care Hospital") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = purposeTitle,
                    onValueChange = { purposeTitle = it; errorMsg = null },
                    label = { Text("Appointment Purpose *") },
                    placeholder = { Text("e.g., Annual Checkup, Dental, Follow-up") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ReminderPickerField(
                        label = "Appointment Date *",
                        value = appointmentDate,
                        placeholder = "Select date",
                        icon = Icons.Default.Event,
                        onClick = { showReminderDatePicker(context, appointmentDate) { appointmentDate = it; errorMsg = null } },
                        modifier = Modifier.weight(1f)
                    )
                    ReminderPickerField(
                        label = "Appointment Time *",
                        value = appointmentTime,
                        placeholder = "10:00 AM",
                        icon = Icons.Default.Schedule,
                        onClick = { showReminderTimePicker(context, appointmentTime) { appointmentTime = it; errorMsg = null } },
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = clinicAddress,
                    onValueChange = { clinicAddress = it },
                    label = { Text("Clinic Address / Location (Optional)") },
                    placeholder = { Text("e.g., 12 Green Park Rd") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Notify Before Appointment", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LEAD_TIME_OPTIONS) { (mins, label) ->
                        val selected = remindBeforeMinutes == mins
                        FilterChip(
                            selected = selected,
                            onClick = { remindBeforeMinutes = mins },
                            label = { Text(label, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MintSage,
                                selectedLabelColor = Color.White,
                                containerColor = SoftBackground,
                                labelColor = TextPrimary
                            )
                        )
                    }
                }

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
                                clinicOrVet.isBlank() -> errorMsg = "Veterinarian or hospital name is required."
                                purposeTitle.isBlank() -> errorMsg = "Appointment purpose is required."
                                appointmentDate.isBlank() -> errorMsg = "Appointment date is required."
                                appointmentTime.isBlank() -> errorMsg = "Appointment time is required."
                                else -> onSave(
                                    CreateAppointmentRequest(
                                        petId = selectedPetId,
                                        appointmentType = "Veterinary Appointment",
                                        title = purposeTitle.trim(),
                                        clinicOrVet = clinicOrVet.trim(),
                                        clinicAddress = clinicAddress.trim().takeIf { it.isNotEmpty() },
                                        appointmentDate = appointmentDate.trim(),
                                        appointmentTime = appointmentTime.trim(),
                                        status = existing?.status ?: "Scheduled",
                                        notes = notes.trim().takeIf { it.isNotEmpty() },
                                        notificationEnabled = notifEnabled,
                                        remindBeforeMinutes = remindBeforeMinutes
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
