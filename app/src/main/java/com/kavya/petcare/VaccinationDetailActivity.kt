package com.kavya.petcare

import android.app.DatePickerDialog
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.kavya.petcare.data.models.CompleteVaccinationRequest
import com.kavya.petcare.data.models.CreateVaccinationRequest
import com.kavya.petcare.data.models.PetVaccinationDto
import com.kavya.petcare.data.models.VaccinationCatalogueItemDto
import com.kavya.petcare.data.models.VaccinationSummaryDto
import com.kavya.petcare.ui.*
import com.kavya.petcare.ui.theme.PetCareTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class VaccinationDetailActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PetCareTheme {
                val viewModel = PetViewModel.getShared(this)
                VaccinationDetailScreen(
                    viewModel = viewModel,
                    onBack = { finish() }
                )
            }
        }
    }
}

internal fun localTodayIso(): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return sdf.format(Calendar.getInstance().time)
}

internal fun localTodayStartMillis(): Long {
    return Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

internal fun parseIsoToStartMillis(iso: String): Long? {
    if (!Regex("""^\d{4}-\d{2}-\d{2}$""").matches(iso.trim())) return null
    val parts = iso.trim().split("-").mapNotNull { it.toIntOrNull() }
    if (parts.size != 3) return null
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, parts[0])
        set(Calendar.MONTH, parts[1] - 1)
        set(Calendar.DAY_OF_MONTH, parts[2])
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

internal fun isValidIsoDate(iso: String): Boolean {
    val trimmed = iso.trim()
    if (!Regex("""^\d{4}-\d{2}-\d{2}$""").matches(trimmed)) return false
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        sdf.parse(trimmed) != null
    } catch (_: Exception) {
        false
    }
}

private fun formatStatusLabel(status: String): String = when (status.lowercase()) {
    "completed" -> "Completed"
    "upcoming" -> "Upcoming"
    else -> "Not Scheduled"
}

@Composable
fun VaccinationDetailScreen(
    viewModel: PetViewModel = PetViewModel.getShared(LocalContext.current),
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activePet by viewModel.activePet.collectAsState()
    val vacOverview by viewModel.vaccinationOverview.collectAsState()
    val vacCatalogue by viewModel.vaccinationCatalogue.collectAsState()
    val isLoading by viewModel.isLoadingVaccines.collectAsState()

    val todayIso = remember { localTodayIso() }

    var showAddDialog by remember { mutableStateOf(false) }
    var presetVaccineName by remember { mutableStateOf("") }
    var vaccineToEdit by remember { mutableStateOf<PetVaccinationDto?>(null) }
    var vaccineToComplete by remember { mutableStateOf<PetVaccinationDto?>(null) }
    var vaccineToDelete by remember { mutableStateOf<PetVaccinationDto?>(null) }

    // Monthly calendar state
    val initCal = remember { Calendar.getInstance() }
    var calYear by remember { mutableIntStateOf(initCal.get(Calendar.YEAR)) }
    var calMonth by remember { mutableIntStateOf(initCal.get(Calendar.MONTH)) }
    var selectedDate by remember { mutableStateOf(todayIso) }

    val petId = activePet.id.toIntOrNull() ?: 0

    LaunchedEffect(activePet.id, activePet.type) {
        if (petId > 0) {
            viewModel.loadVaccinations(petId)
            viewModel.loadVaccinationCatalogue(species = activePet.type, petId = petId)
        }
    }

    val overallStatus = vacOverview?.overallStatus ?: "NO RECORDS"
    val vaccines = vacOverview?.vaccinations ?: emptyList()
    val summary = vacOverview?.summary ?: VaccinationSummaryDto(
        total = vaccines.size,
        completed = vaccines.count { it.vaccinationStatus.equals("completed", ignoreCase = true) },
        upcoming = vaccines.count { it.vaccinationStatus.equals("upcoming", ignoreCase = true) },
        notScheduled = vaccines.count { it.vaccinationStatus.equals("not_scheduled", ignoreCase = true) }
    )

    Scaffold(
        topBar = {
            PetModernTopBar(
                title = "Vaccination Manager",
                subtitle = "${activePet.name} (${activePet.type})",
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        presetVaccineName = ""
                        showAddDialog = true
                    }) {
                        Icon(
                            imageVector = Icons.Default.AddCircleOutline,
                            contentDescription = "Schedule Vaccine",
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isLoading && vaccines.isEmpty()) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                    color = EmeraldPrimary
                )
            }

            // A. Vaccination Overview Card
            VaccinationOverviewStrip(summary = summary, overallStatus = overallStatus)

            // B. Vaccination Progress Doughnut Chart
            VaccinationDoughnutCard(summary = summary)

            // C. Species-Specific Vaccination Catalogue
            SpeciesCatalogueSection(
                species = vacCatalogue?.species?.ifBlank { activePet.type } ?: activePet.type,
                advisoryNote = vacCatalogue?.advisoryNote
                    ?: "Recommended schedules depend on veterinary guidance, breed, health condition, and local availability.",
                items = vacCatalogue?.items ?: emptyList(),
                onScheduleItem = { vaccineName ->
                    presetVaccineName = vaccineName
                    showAddDialog = true
                }
            )

            // D. Vaccination Schedule Table (Name, Vaccinated Checkbox, Scheduled, Completed, Next Due, Actions)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PetSectionHeader(title = "Vaccination Schedule (${vaccines.size})")
                TextButton(onClick = {
                    presetVaccineName = ""
                    showAddDialog = true
                }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = EmeraldPrimary)
                    Spacer(Modifier.width(4.dp))
                    Text("Add / Schedule", color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                }
            }

            if (vaccines.isEmpty()) {
                EmptyVaccinationCard(
                    petName = activePet.name,
                    onAddClick = {
                        presetVaccineName = ""
                        showAddDialog = true
                    }
                )
            } else {
                VaccinationScheduleTableCard(
                    vaccines = vaccines,
                    onToggleComplete = { vac ->
                        if (vac.vaccinationStatus.equals("completed", ignoreCase = true)) {
                            viewModel.completeVaccination(
                                petId,
                                vac.id,
                                CompleteVaccinationRequest(completed = false, clientToday = todayIso)
                            ) { ok, err ->
                                if (ok) {
                                    Toast.makeText(context, "Marked as not vaccinated", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, err ?: "Update failed", Toast.LENGTH_LONG).show()
                                }
                            }
                        } else {
                            vaccineToComplete = vac
                        }
                    },
                    onEdit = { vaccineToEdit = it },
                    onDelete = { vaccineToDelete = it }
                )
            }

            // E. Interactive Calendar View
            VaccinationCalendarCard(
                calYear = calYear,
                calMonth = calMonth,
                selectedDate = selectedDate,
                todayIso = todayIso,
                vaccines = vaccines,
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

    // Add / Schedule Vaccine Dialog
    if (showAddDialog) {
        AddEditVaccineDialog(
            species = activePet.type,
            catalogueItems = vacCatalogue?.items ?: emptyList(),
            presetName = presetVaccineName,
            initialVaccine = null,
            onDismiss = { showAddDialog = false },
            onSave = { request ->
                viewModel.addVaccination(petId, request) { success, err ->
                    if (success) {
                        Toast.makeText(context, "Vaccination saved!", Toast.LENGTH_SHORT).show()
                        showAddDialog = false
                    } else {
                        Toast.makeText(context, err ?: "Failed to save vaccination", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    // Edit Vaccine Dialog
    if (vaccineToEdit != null) {
        AddEditVaccineDialog(
            species = activePet.type,
            catalogueItems = vacCatalogue?.items ?: emptyList(),
            presetName = "",
            initialVaccine = vaccineToEdit,
            onDismiss = { vaccineToEdit = null },
            onSave = { request ->
                viewModel.updateVaccination(petId, vaccineToEdit!!.id, request) { success, err ->
                    if (success) {
                        Toast.makeText(context, "Vaccination updated!", Toast.LENGTH_SHORT).show()
                        vaccineToEdit = null
                    } else {
                        Toast.makeText(context, err ?: "Failed to update vaccination", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    // Complete Vaccination Date Dialog (Historical dates allowed!)
    if (vaccineToComplete != null) {
        CompleteVaccinationDialog(
            vaccine = vaccineToComplete!!,
            onDismiss = { vaccineToComplete = null },
            onConfirm = { completedDate, nextDueDate, vetNotes ->
                viewModel.completeVaccination(
                    petId,
                    vaccineToComplete!!.id,
                    CompleteVaccinationRequest(
                        completed = true,
                        completedDate = completedDate,
                        nextDueDate = nextDueDate,
                        veterinarianNotes = vetNotes,
                        clientToday = localTodayIso()
                    )
                ) { ok, err ->
                    if (ok) {
                        Toast.makeText(context, "Vaccination marked completed!", Toast.LENGTH_SHORT).show()
                        vaccineToComplete = null
                    } else {
                        Toast.makeText(context, err ?: "Failed to mark completed", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    // Delete Confirmation Dialog
    if (vaccineToDelete != null) {
        AlertDialog(
            onDismissRequest = { vaccineToDelete = null },
            title = { Text("Delete Vaccination Record?", fontWeight = FontWeight.Bold, color = TextPrimary) },
            text = {
                Text(
                    "Remove '${vaccineToDelete!!.vaccineName}'? Overview counts, chart, and calendar will refresh immediately.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = vaccineToDelete!!.id
                        vaccineToDelete = null
                        viewModel.deleteVaccination(petId, id) { success, err ->
                            if (success) {
                                Toast.makeText(context, "Vaccination deleted.", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, err ?: "Delete failed", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRose)
                ) { Text("Delete") }
            },
            dismissButton = {
                OutlinedButton(onClick = { vaccineToDelete = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
            containerColor = WarmPearl,
            shape = RoundedCornerShape(18.dp)
        )
    }
}

@Composable
internal fun VaccinationOverviewStrip(summary: VaccinationSummaryDto, overallStatus: String) {
    PetModernCard(modifier = Modifier.fillMaxWidth(), containerColor = WarmPearl) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Vaccination Overview", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = EmeraldDark)
                val (badgeColor, badgeBg) = when (overallStatus.uppercase()) {
                    "UP TO DATE" -> Pair(Color(0xFF16A34A), Color(0xFFDCFCE7))
                    "OVERDUE" -> Pair(AlertRose, AlertRoseSoft)
                    "DUE SOON", "UPCOMING" -> Pair(Color(0xFFD97706), AmberSoft)
                    else -> Pair(TextSecondary, SoftBackground)
                }
                PetBadge(text = overallStatus, containerColor = badgeBg, contentColor = badgeColor)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OverviewTile("Total", summary.total.toString(), EmeraldDark, SoftBackground, Modifier.weight(1f))
                OverviewTile("Completed", summary.completed.toString(), Color(0xFF16A34A), Color(0xFFDCFCE7), Modifier.weight(1f))
                OverviewTile("Upcoming", summary.upcoming.toString(), Color(0xFFD97706), AmberSoft, Modifier.weight(1f))
                OverviewTile("Unscheduled", summary.notScheduled.toString(), Color(0xFF64748B), Color(0xFFF1F5F9), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun OverviewTile(label: String, value: String, color: Color, bg: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = color)
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}

@Composable
internal fun VaccinationDoughnutCard(summary: VaccinationSummaryDto) {
    val total = summary.total
    val green = Color(0xFF16A34A)
    val orange = Color(0xFFF59E0B)
    val grey = Color(0xFF94A3B8)
    val track = Color(0xFFE2E8F0)

    PetModernCard(modifier = Modifier.fillMaxWidth(), containerColor = WarmPearl) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Vaccination Progress", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = EmeraldDark)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Box(modifier = Modifier.size(128.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.size(120.dp)) {
                        val stroke = Stroke(width = 22.dp.toPx(), cap = StrokeCap.Butt)
                        if (total <= 0) {
                            drawArc(color = track, startAngle = 0f, sweepAngle = 360f, useCenter = false, style = stroke)
                        } else {
                            var startAngle = -90f
                            val segments = listOf(
                                summary.completed to green,
                                summary.upcoming to orange,
                                summary.notScheduled to grey
                            )
                            segments.forEach { (count, segColor) ->
                                if (count > 0) {
                                    val sweep = (count.toFloat() / total.toFloat()) * 360f
                                    drawArc(
                                        color = segColor,
                                        startAngle = startAngle,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        style = stroke
                                    )
                                    startAngle += sweep
                                }
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(total.toString(), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = EmeraldDark)
                        Text("Total", fontSize = 11.sp, color = TextMuted)
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChartLegendRow("Completed", summary.completed, green)
                    ChartLegendRow("Upcoming", summary.upcoming, orange)
                    ChartLegendRow("Not Scheduled", summary.notScheduled, grey)
                }
            }
        }
    }
}

@Composable
private fun ChartLegendRow(label: String, count: Int, dotColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SoftBackground)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(dotColor))
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        }
        Text(count.toString(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
    }
}

@Composable
internal fun SpeciesCatalogueSection(
    species: String,
    advisoryNote: String,
    items: List<VaccinationCatalogueItemDto>,
    onScheduleItem: (String) -> Unit
) {
    PetModernCard(modifier = Modifier.fillMaxWidth(), containerColor = WarmPearl) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("$species Vaccination Catalogue", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = EmeraldDark)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MintSoft)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Info, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                Text(advisoryNote, fontSize = 11.sp, color = TextSecondary, lineHeight = 15.sp)
            }

            items.forEach { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SoftBackground)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.vaccineName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = EmeraldDark)
                            Text(item.category, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = EmeraldPrimary)
                        }
                        if (item.isRoutine) {
                            OutlinedButton(
                                onClick = { onScheduleItem(item.vaccineName) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Schedule", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                            }
                        }
                    }
                    Text(item.veterinaryGuidance, fontSize = 12.sp, color = TextSecondary, lineHeight = 16.sp)
                }
            }
        }
    }
}

@Composable
private fun EmptyVaccinationCard(petName: String, onAddClick: () -> Unit) {
    PetModernCard(modifier = Modifier.fillMaxWidth(), containerColor = WarmPearl) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.Shield, contentDescription = null, tint = MintSage, modifier = Modifier.size(36.dp))
            Text("No vaccination records yet", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
            Text(
                "Schedule or record $petName's vaccinations to track completion status, next due dates, and calendar alerts.",
                fontSize = 12.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            Button(onClick = onAddClick, colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)) {
                Text("Schedule Vaccination", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun VaccinationScheduleTableCard(
    vaccines: List<PetVaccinationDto>,
    onToggleComplete: (PetVaccinationDto) -> Unit,
    onEdit: (PetVaccinationDto) -> Unit,
    onDelete: (PetVaccinationDto) -> Unit
) {
    PetModernCard(modifier = Modifier.fillMaxWidth(), containerColor = WarmPearl) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Table Header Row
            Row(
                modifier = Modifier
                    .background(SoftBackground, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Vaccination Name", Modifier.width(150.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                Text("Vaccinated", Modifier.width(80.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted, textAlign = TextAlign.Center)
                Text("Scheduled Date", Modifier.width(110.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                Text("Completed Date", Modifier.width(110.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                Text("Next Due Date", Modifier.width(110.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                Text("Action", Modifier.width(84.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted, textAlign = TextAlign.End)
            }

            vaccines.forEach { vac ->
                val isCompleted = vac.vaccinationStatus.equals("completed", ignoreCase = true)
                Row(
                    modifier = Modifier
                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.width(150.dp)) {
                        Text(vac.vaccineName, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                        Text(formatStatusLabel(vac.vaccinationStatus), fontSize = 10.sp, color = TextMuted)
                    }
                    Box(Modifier.width(80.dp), contentAlignment = Alignment.Center) {
                        Checkbox(
                            checked = isCompleted,
                            onCheckedChange = { onToggleComplete(vac) },
                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF16A34A))
                        )
                    }
                    val dueDisplay = vac.nextDueDate?.ifBlank { null }
                        ?: if (vac.vaccinationStatus.equals("upcoming", ignoreCase = true)) {
                            vac.scheduledDate?.ifBlank { null } ?: "—"
                        } else {
                            "—"
                        }
                    Text(vac.scheduledDate?.ifBlank { "—" } ?: "—", Modifier.width(110.dp), fontSize = 12.sp, color = TextPrimary)
                    Text(vac.completedDate?.ifBlank { "—" } ?: "—", Modifier.width(110.dp), fontSize = 12.sp, color = TextPrimary)
                    Text(dueDisplay, Modifier.width(110.dp), fontSize = 12.sp, color = TextPrimary)
                    Row(Modifier.width(84.dp), horizontalArrangement = Arrangement.End) {
                        IconButton(onClick = { onEdit(vac) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit ${vac.vaccineName}", tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onDelete(vac) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete ${vac.vaccineName}", tint = AlertRose, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun VaccinationCalendarCard(
    calYear: Int,
    calMonth: Int,
    selectedDate: String,
    todayIso: String,
    vaccines: List<PetVaccinationDto>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (String) -> Unit
) {
    val cal = remember(calYear, calMonth) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, calYear)
            set(Calendar.MONTH, calMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val monthTitle = remember(calYear, calMonth) {
        SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time)
    }
    val firstDayOffset = cal.get(Calendar.DAY_OF_WEEK) - 1
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

    val eventsByDate = remember(vaccines) {
        val map = mutableMapOf<String, MutableList<PetVaccinationDto>>()
        vaccines.forEach { v ->
            listOfNotNull(v.scheduledDate, v.completedDate, v.nextDueDate)
                .filter { it.isNotBlank() }
                .toSet()
                .forEach { d ->
                    map.getOrPut(d) { mutableListOf() }.add(v)
                }
        }
        map
    }

    val selectedRecords = eventsByDate[selectedDate] ?: emptyList()

    PetModernCard(modifier = Modifier.fillMaxWidth(), containerColor = WarmPearl) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Vaccination Calendar", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = EmeraldDark)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrevMonth, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Month")
                    }
                    Text(monthTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                    IconButton(onClick = onNextMonth, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Next Month")
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { d ->
                    Text(d, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                }
            }

            val totalCells = firstDayOffset + daysInMonth
            val rows = (totalCells + 6) / 7
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (r in 0 until rows) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (c in 0..6) {
                            val cellIndex = r * 7 + c
                            val dayNum = cellIndex - firstDayOffset + 1
                            if (dayNum < 1 || dayNum > daysInMonth) {
                                Spacer(modifier = Modifier.weight(1f).height(38.dp))
                            } else {
                                val dateIso = String.format(Locale.US, "%04d-%02d-%02d", calYear, calMonth + 1, dayNum)
                                val dayEvents = eventsByDate[dateIso].orEmpty()
                                val isSel = dateIso == selectedDate
                                val isToday = dateIso == todayIso
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            when {
                                                isSel -> EmeraldPrimary
                                                isToday -> MintSoft
                                                else -> SoftBackground
                                            }
                                        )
                                        .clickable { onSelectDate(dateIso) },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSel) Color.White else TextPrimary
                                    )
                                    if (dayEvents.isNotEmpty()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            if (dayEvents.any { it.vaccinationStatus.equals("completed", true) }) {
                                                Box(Modifier.size(5.dp).clip(CircleShape).background(Color(0xFF16A34A)))
                                            }
                                            if (dayEvents.any { it.vaccinationStatus.equals("upcoming", true) }) {
                                                Box(Modifier.size(5.dp).clip(CircleShape).background(Color(0xFFF59E0B)))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Selected Date Details Panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SoftBackground)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Date Details: $selectedDate", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = EmeraldDark)
                if (selectedRecords.isEmpty()) {
                    Text("No vaccination scheduled or completed on this date.", fontSize = 12.sp, color = TextMuted)
                } else {
                    selectedRecords.forEach { rec ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(WarmPearl)
                                .padding(8.dp)
                        ) {
                            Text(
                                "${rec.vaccineName} • ${formatStatusLabel(rec.vaccinationStatus)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            if (!rec.scheduledDate.isNullOrBlank()) {
                                Text("Scheduled: ${rec.scheduledDate}", fontSize = 11.sp, color = TextSecondary)
                            }
                            if (!rec.completedDate.isNullOrBlank()) {
                                Text("Completed: ${rec.completedDate}", fontSize = 11.sp, color = Color(0xFF16A34A))
                            }
                            if (!rec.nextDueDate.isNullOrBlank()) {
                                Text("Next Due: ${rec.nextDueDate}", fontSize = 11.sp, color = TextMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AddEditVaccineDialog(
    species: String,
    catalogueItems: List<VaccinationCatalogueItemDto>,
    presetName: String,
    initialVaccine: PetVaccinationDto?,
    onDismiss: () -> Unit,
    onSave: (CreateVaccinationRequest) -> Unit
) {
    val context = LocalContext.current
    val isEdit = initialVaccine != null
    val todayIso = remember { localTodayIso() }

    val routineNames = remember(catalogueItems, species) {
        val fromServer = catalogueItems.filter { it.isRoutine }.map { it.vaccineName }
        if (fromServer.isNotEmpty()) fromServer
        else listOf("Rabies", "Core Vaccine")
    }

    var vaccineName by remember { mutableStateOf(initialVaccine?.vaccineName ?: presetName) }
    var lifecycleStatus by remember {
        mutableStateOf(
            initialVaccine?.vaccinationStatus?.lowercase()?.takeIf { it in listOf("upcoming", "not_scheduled", "completed") }
                ?: "upcoming"
        )
    }
    var scheduledDate by remember { mutableStateOf(initialVaccine?.scheduledDate ?: todayIso) }
    var completedDate by remember { mutableStateOf(initialVaccine?.completedDate ?: todayIso) }
    var nextDueDate by remember {
        mutableStateOf(
            if (initialVaccine?.vaccinationStatus.equals("completed", ignoreCase = true)) {
                initialVaccine?.nextDueDate ?: ""
            } else {
                ""
            }
        )
    }
    var vetNotes by remember { mutableStateOf(initialVaccine?.veterinarianNotes ?: initialVaccine?.notes ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun openScheduleDatePicker() {
        val parts = scheduledDate.split("-").mapNotNull { it.toIntOrNull() }
        val cal = Calendar.getInstance()
        val initY = parts.getOrNull(0) ?: cal.get(Calendar.YEAR)
        val initM = (parts.getOrNull(1)?.minus(1)) ?: cal.get(Calendar.MONTH)
        val initD = parts.getOrNull(2) ?: cal.get(Calendar.DAY_OF_MONTH)

        DatePickerDialog(
            context,
            { _, year, month, day ->
                val picked = Calendar.getInstance().apply { set(year, month, day) }
                val pickedIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(picked.time)
                if (pickedIso < localTodayIso()) {
                    errorMsg = "Scheduled date cannot be in the past."
                } else {
                    scheduledDate = pickedIso
                    errorMsg = null
                }
            },
            initY, initM, initD
        ).apply {
            // Dynamically restrict minimum date to user's current local date (rejects yesterday/past)
            datePicker.minDate = localTodayStartMillis()
        }.show()
    }

    fun openHistoricalCompletedDatePicker() {
        val parts = completedDate.split("-").mapNotNull { it.toIntOrNull() }
        val cal = Calendar.getInstance()
        val initY = parts.getOrNull(0) ?: cal.get(Calendar.YEAR)
        val initM = (parts.getOrNull(1)?.minus(1)) ?: cal.get(Calendar.MONTH)
        val initD = parts.getOrNull(2) ?: cal.get(Calendar.DAY_OF_MONTH)

        DatePickerDialog(
            context,
            { _, year, month, day ->
                val picked = Calendar.getInstance().apply { set(year, month, day) }
                completedDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(picked.time)
                errorMsg = null
            },
            initY, initM, initD
        ).apply {
            // Historical completed dates are allowed in the past; disallow future completed dates
            datePicker.maxDate = System.currentTimeMillis()
        }.show()
    }

    fun openNextDueDatePicker(minIsoDate: String) {
        val seedIso = nextDueDate.trim().takeIf { isValidIsoDate(it) && it >= minIsoDate } ?: minIsoDate
        val parts = seedIso.split("-").mapNotNull { it.toIntOrNull() }
        val cal = Calendar.getInstance()
        val initY = parts.getOrNull(0) ?: cal.get(Calendar.YEAR)
        val initM = (parts.getOrNull(1)?.minus(1)) ?: cal.get(Calendar.MONTH)
        val initD = parts.getOrNull(2) ?: cal.get(Calendar.DAY_OF_MONTH)

        DatePickerDialog(
            context,
            { _, year, month, day ->
                val picked = Calendar.getInstance().apply { set(year, month, day) }
                val pickedIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(picked.time)
                if (pickedIso < minIsoDate) {
                    errorMsg = "Next due date cannot be earlier than the completion date."
                } else {
                    nextDueDate = pickedIso
                    errorMsg = null
                }
            },
            initY, initM, initD
        ).apply {
            parseIsoToStartMillis(minIsoDate)?.let { datePicker.minDate = it }
        }.show()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = WarmPearl, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isEdit) "Edit Vaccination" else "Schedule / Add Vaccination",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldDark
                )

                Text("Quick Select ($species):", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(routineNames) { preset ->
                        FilterChip(
                            selected = vaccineName.equals(preset, ignoreCase = true),
                            onClick = { vaccineName = preset },
                            label = { Text(preset, fontSize = 12.sp) }
                        )
                    }
                }

                PetTextField(
                    value = vaccineName,
                    onValueChange = { vaccineName = it; errorMsg = null },
                    label = "Vaccination Name",
                    placeholder = "e.g., DHPP, Rabies, FVRCP",
                    leadingIcon = Icons.Default.Vaccines
                )

                Text("Status", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "upcoming" to "Upcoming",
                        "not_scheduled" to "Unscheduled",
                        "completed" to "Completed"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = lifecycleStatus == key,
                            onClick = {
                                if (key == "completed" && lifecycleStatus != "completed" && !initialVaccine?.vaccinationStatus.equals("completed", ignoreCase = true)) {
                                    nextDueDate = ""
                                }
                                lifecycleStatus = key
                                errorMsg = null
                            },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                if (lifecycleStatus == "upcoming") {
                    Column {
                        Text("Scheduled Date (Today or Future Only)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SoftBackground,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openScheduleDatePicker() }
                                .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(scheduledDate, fontWeight = FontWeight.Medium, color = TextPrimary)
                                Icon(Icons.Default.CalendarToday, contentDescription = "Pick Date", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                if (lifecycleStatus == "completed") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column {
                            Text("Completed Vaccination Date (Past Allowed)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                            Spacer(Modifier.height(4.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SoftBackground,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openHistoricalCompletedDatePicker() }
                                    .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(completedDate, fontWeight = FontWeight.Medium, color = TextPrimary)
                                    Icon(Icons.Default.EventAvailable, contentDescription = "Pick Completed Date", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            PetTextField(
                                value = nextDueDate,
                                onValueChange = { nextDueDate = it; errorMsg = null },
                                label = "Next Due Date (Optional)",
                                placeholder = "YYYY-MM-DD (leave blank if none)",
                                leadingIcon = Icons.Default.EventRepeat
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { openNextDueDatePicker(completedDate) },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pick Next Due Date", fontSize = 12.sp)
                                }
                                if (nextDueDate.isNotBlank()) {
                                    TextButton(onClick = { nextDueDate = ""; errorMsg = null }) {
                                        Text("Clear", fontSize = 12.sp, color = AlertRose)
                                    }
                                }
                            }
                            Text(
                                "Not auto-assigned. Enter or pick a date on or after $completedDate.",
                                fontSize = 11.sp,
                                color = TextMuted
                            )
                        }
                    }
                }

                PetTextField(
                    value = vetNotes,
                    onValueChange = { vetNotes = it },
                    label = "Veterinarian Notes (Optional)",
                    placeholder = "Clinic notes or instructions...",
                    leadingIcon = Icons.Default.Description
                )

                if (errorMsg != null) {
                    Text(errorMsg!!, fontSize = 12.sp, color = AlertRose, fontWeight = FontWeight.SemiBold)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                        Text("Cancel", color = TextSecondary)
                    }
                    Button(
                        onClick = {
                            val today = localTodayIso()
                            if (vaccineName.isBlank()) {
                                errorMsg = "Vaccination name is required."
                                return@Button
                            }
                            if (lifecycleStatus == "upcoming" && scheduledDate < today) {
                                errorMsg = "Scheduled date cannot be in the past. Choose today or a future date."
                                return@Button
                            }
                            val trimmedNextDue = nextDueDate.trim()
                            if (lifecycleStatus == "completed" && completedDate > today) {
                                errorMsg = "Completed date cannot be in the future."
                                return@Button
                            }
                            if (lifecycleStatus == "completed" && trimmedNextDue.isNotEmpty()) {
                                if (!isValidIsoDate(trimmedNextDue)) {
                                    errorMsg = "Please enter a valid next due date in YYYY-MM-DD format."
                                    return@Button
                                }
                                if (trimmedNextDue < completedDate) {
                                    errorMsg = "Next due date cannot be earlier than the completion date."
                                    return@Button
                                }
                            }
                            val resolvedNextDue = when (lifecycleStatus) {
                                "upcoming" -> scheduledDate
                                "completed" -> trimmedNextDue.ifEmpty { null }
                                else -> null
                            }
                            onSave(
                                CreateVaccinationRequest(
                                    vaccineName = vaccineName.trim(),
                                    vaccinationStatus = lifecycleStatus,
                                    scheduledDate = if (lifecycleStatus == "upcoming") scheduledDate else null,
                                    completedDate = if (lifecycleStatus == "completed") completedDate else null,
                                    vaccinationDate = if (lifecycleStatus == "completed") completedDate else null,
                                    nextDueDate = resolvedNextDue,
                                    veterinarianNotes = vetNotes.trim().ifEmpty { null },
                                    notes = vetNotes.trim().ifEmpty { null },
                                    clientToday = today
                                )
                            )
                        },
                        modifier = Modifier.weight(1.2f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text(if (isEdit) "Save Changes" else "Save", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun CompleteVaccinationDialog(
    vaccine: PetVaccinationDto,
    onDismiss: () -> Unit,
    onConfirm: (String, String?, String?) -> Unit
) {
    val context = LocalContext.current
    var completedDate by remember { mutableStateOf(localTodayIso()) }
    var nextDueDate by remember { mutableStateOf("") }
    var vetNotes by remember { mutableStateOf(vaccine.veterinarianNotes ?: vaccine.notes ?: "") }
    var errMsg by remember { mutableStateOf<String?>(null) }

    fun pickDate() {
        val parts = completedDate.split("-").mapNotNull { it.toIntOrNull() }
        val cal = Calendar.getInstance()
        val initY = parts.getOrNull(0) ?: cal.get(Calendar.YEAR)
        val initM = (parts.getOrNull(1)?.minus(1)) ?: cal.get(Calendar.MONTH)
        val initD = parts.getOrNull(2) ?: cal.get(Calendar.DAY_OF_MONTH)
        DatePickerDialog(
            context,
            { _, y, m, d ->
                val c = Calendar.getInstance().apply { set(y, m, d) }
                completedDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
                errMsg = null
            },
            initY, initM, initD
        ).apply {
            // Historical completed dates allowed; prevent future completion dates
            datePicker.maxDate = System.currentTimeMillis()
        }.show()
    }

    fun pickNextDueDate() {
        val seedIso = nextDueDate.trim().takeIf { isValidIsoDate(it) && it >= completedDate } ?: completedDate
        val parts = seedIso.split("-").mapNotNull { it.toIntOrNull() }
        val cal = Calendar.getInstance()
        val initY = parts.getOrNull(0) ?: cal.get(Calendar.YEAR)
        val initM = (parts.getOrNull(1)?.minus(1)) ?: cal.get(Calendar.MONTH)
        val initD = parts.getOrNull(2) ?: cal.get(Calendar.DAY_OF_MONTH)
        DatePickerDialog(
            context,
            { _, y, m, d ->
                val c = Calendar.getInstance().apply { set(y, m, d) }
                val pickedIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
                if (pickedIso < completedDate) {
                    errMsg = "Next due date cannot be earlier than the completion date."
                } else {
                    nextDueDate = pickedIso
                    errMsg = null
                }
            },
            initY, initM, initD
        ).apply {
            parseIsoToStartMillis(completedDate)?.let { datePicker.minDate = it }
        }.show()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = WarmPearl, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Mark '${vaccine.vaccineName}' Completed", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = EmeraldDark)
                Text("Select the actual date this vaccination was given (past historical dates allowed).", fontSize = 12.sp, color = TextSecondary)

                Column {
                    Text("Completed Date", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SoftBackground,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pickDate() }
                            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(completedDate, fontWeight = FontWeight.Medium, color = TextPrimary)
                            Icon(Icons.Default.CalendarToday, contentDescription = "Pick Date", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PetTextField(
                        value = nextDueDate,
                        onValueChange = { nextDueDate = it; errMsg = null },
                        label = "Next Due Date (Optional)",
                        placeholder = "YYYY-MM-DD (leave blank if none)",
                        leadingIcon = Icons.Default.EventRepeat
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { pickNextDueDate() },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pick Next Due Date", fontSize = 12.sp)
                        }
                        if (nextDueDate.isNotBlank()) {
                            TextButton(onClick = { nextDueDate = ""; errMsg = null }) {
                                Text("Clear", fontSize = 12.sp, color = AlertRose)
                            }
                        }
                    }
                    Text(
                        "Not auto-assigned. Enter or pick a date on or after $completedDate.",
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }

                PetTextField(
                    value = vetNotes,
                    onValueChange = { vetNotes = it },
                    label = "Veterinarian Notes (Optional)",
                    placeholder = "Clinic, batch number...",
                    leadingIcon = Icons.Default.Description
                )

                if (errMsg != null) {
                    Text(errMsg!!, fontSize = 12.sp, color = AlertRose)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Cancel", color = TextSecondary)
                    }
                    Button(
                        onClick = {
                            if (completedDate > localTodayIso()) {
                                errMsg = "Completed date cannot be in the future."
                                return@Button
                            }
                            val trimmedNextDue = nextDueDate.trim()
                            if (trimmedNextDue.isNotEmpty()) {
                                if (!isValidIsoDate(trimmedNextDue)) {
                                    errMsg = "Please enter a valid next due date in YYYY-MM-DD format."
                                    return@Button
                                }
                                if (trimmedNextDue < completedDate) {
                                    errMsg = "Next due date cannot be earlier than the completion date."
                                    return@Button
                                }
                            }
                            onConfirm(
                                completedDate,
                                trimmedNextDue.ifEmpty { null },
                                vetNotes.trim().ifEmpty { null }
                            )
                        },
                        modifier = Modifier.weight(1.2f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text("Confirm", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
