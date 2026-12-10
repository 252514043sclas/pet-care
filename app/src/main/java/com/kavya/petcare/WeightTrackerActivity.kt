package com.kavya.petcare

import android.app.DatePickerDialog
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kavya.petcare.data.models.WeightEntryDto
import com.kavya.petcare.ui.*
import com.kavya.petcare.ui.theme.PetCareTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToLong

class WeightTrackerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PetCareTheme {
                val viewModel = PetViewModel.getShared(this)
                WeightTrackerScreen(
                    viewModel = viewModel,
                    onBack = { finish() }
                )
            }
        }
    }
}

@Composable
fun WeightTrackerScreen(
    viewModel: PetViewModel = PetViewModel.getShared(LocalContext.current),
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activePet by viewModel.activePet.collectAsState()
    val weightOverview by viewModel.weightOverview.collectAsState()
    val weightEntries by viewModel.weightEntries.collectAsState()

    var weightInput by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(kolkataTodayDisplay()) }
    var weightError by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    var editingEntry by remember { mutableStateOf<WeightEntryDto?>(null) }
    var deletingEntry by remember { mutableStateOf<WeightEntryDto?>(null) }
    var showTargetDialog by remember { mutableStateOf(false) }

    LaunchedEffect(activePet.id) {
        viewModel.loadWeightHistory()
    }

    val sortedEntries = remember(weightEntries) { sortWeightEntriesDescending(weightEntries) }
    val latestRecordedWeight: Double? = sortedEntries.firstOrNull()?.weightKg ?: weightOverview?.currentWeight
    val targetWeight: Double? = weightOverview?.targetWeight
    val statusText: String = remember(latestRecordedWeight, targetWeight) {
        when {
            latestRecordedWeight == null -> "No Records"
            targetWeight == null -> "Tracked"
            else -> {
                val diffRatio = (latestRecordedWeight - targetWeight) / targetWeight.coerceAtLeast(0.01)
                when {
                    kotlin.math.abs(diffRatio) <= 0.05 -> "On Target"
                    diffRatio > 0.05 -> "Above Target"
                    else -> "Below Target"
                }
            }
        }
    }

    val statusBgColor = when (statusText) {
        "On Target", "Tracked" -> MintSoft
        "Above Target", "Below Target" -> AmberSoft
        else -> SoftBackground
    }
    val statusFgColor = when (statusText) {
        "On Target", "Tracked" -> EmeraldPrimary
        "Above Target", "Below Target" -> AmberAccent
        else -> TextSecondary
    }

    Scaffold(
        topBar = {
            PetModernTopBar(
                title = "Weight Tracker",
                subtitle = "Weight trends & milestones",
                onBack = onBack
            )
        },
        containerColor = SoftBackground
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Current Weight Card
            PetModernCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = WarmPearl
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${activePet.name}'s Weight",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .clickable { showTargetDialog = true }
                            ) {
                                Text(
                                    text = if (targetWeight != null) {
                                        "Target: ${formatWeightValue(targetWeight)} kg"
                                    } else {
                                        "Target: Not set (tap to set)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (targetWeight != null) TextSecondary else MintSage,
                                    fontWeight = if (targetWeight != null) FontWeight.Normal else FontWeight.Medium
                                )
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Edit Target Weight",
                                    tint = MintSage,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        PetBadge(
                            text = statusText,
                            containerColor = statusBgColor,
                            contentColor = statusFgColor
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = if (latestRecordedWeight != null) {
                                    formatWeightValue(latestRecordedWeight)
                                } else {
                                    "--"
                                },
                                fontSize = 40.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (latestRecordedWeight != null) EmeraldPrimary else TextMuted
                            )
                            Text(
                                text = " kg",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextSecondary,
                                modifier = Modifier.padding(bottom = 6.dp, start = 4.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MintSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MonitorWeight,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    if (latestRecordedWeight != null && sortedEntries.isNotEmpty()) {
                        val diffText = if (targetWeight != null && targetWeight > 0.0) {
                            val diff = latestRecordedWeight - targetWeight
                            val sign = if (diff > 0) "+" else if (diff < 0) "-" else ""
                            " • Diff: $sign${formatWeightValue(abs(diff))} kg"
                        } else {
                            ""
                        }
                        Text(
                            text = "Latest recorded on ${sortedEntries.first().recordedDate}$diffText",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }

            WeightTrendChartCard(
                petName = activePet.name,
                entriesAsc = sortedEntries.reversed(),
                currentWeight = latestRecordedWeight,
                targetWeight = targetWeight?.takeIf { it > 0.0 }
            )

            PetSectionHeader(title = "Log New Weight")

            PetModernCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = WarmPearl
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = weightInput,
                        onValueChange = { raw ->
                            val filtered = filterDecimalInput(raw)
                            weightInput = filtered
                            weightError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Weight in kg") },
                        placeholder = { Text("Enter weight (e.g., 2.15)", color = TextMuted) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                contentDescription = null,
                                tint = EmeraldPrimary
                            )
                        },
                        singleLine = true,
                        isError = weightError != null,
                        supportingText = if (weightError != null) {
                            { Text(weightError!!, color = AlertRose) }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = TextStyle(
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = MintSage,
                            unfocusedBorderColor = BorderSubtle,
                            focusedLabelColor = EmeraldDark,
                            unfocusedLabelColor = TextSecondary,
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            errorBorderColor = AlertRose,
                            errorLabelColor = AlertRose
                        )
                    )

                    OutlinedButton(
                        onClick = {
                            showWeightDatePicker(context, selectedDate) { picked, err ->
                                if (err != null) {
                                    weightError = err
                                } else if (picked != null) {
                                    selectedDate = picked
                                    weightError = null
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Date: $selectedDate",
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp
                            )
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = "Select Weight Date",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    PetGradientButton(
                        text = "Record Weight",
                        enabled = weightInput.isNotBlank() && !isSubmitting,
                        isLoading = isSubmitting,
                        onClick = {
                            val parsed = weightInput.trim().toFloatOrNull()
                            when {
                                parsed == null -> {
                                    weightError = "Please enter a valid number."
                                }
                                parsed <= 0f -> {
                                    weightError = "Weight must be greater than 0 kg."
                                }
                                parsed > 500f -> {
                                    weightError = "Please enter a realistic weight (under 500 kg)."
                                }
                                isFutureWeightDate(selectedDate) -> {
                                    weightError = "Future dates are not allowed. Please select today's date or a previous date."
                                }
                                else -> {
                                    weightError = null
                                    isSubmitting = true
                                    viewModel.addWeightEntry(
                                        date = selectedDate,
                                        weightKg = parsed
                                    ) { success, message ->
                                        isSubmitting = false
                                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                        if (success) {
                                            weightInput = ""
                                            selectedDate = kolkataTodayDisplay()
                                        }
                                    }
                                }
                            }
                        }
                    )
                }
            }

            PetSectionHeader(title = "Recent History")

            if (sortedEntries.isEmpty()) {
                PetModernCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = WarmPearl
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(SoftBackground),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MonitorWeight,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = "No weight records yet. Record your first weight to track progress.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                            lineHeight = 20.sp
                        )
                    }
                }
            } else {
                sortedEntries.forEach { entry ->
                    WeightHistoryCard(
                        entry = entry,
                        onEdit = { editingEntry = entry },
                        onDelete = { deletingEntry = entry }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    editingEntry?.let { entry ->
        EditWeightDialog(
            entry = entry,
            onDismiss = { editingEntry = null },
            onSave = { newWeight, newDate ->
                viewModel.updateWeightEntry(
                    weightId = entry.id,
                    weightKg = newWeight,
                    date = newDate,
                    notes = entry.notes
                ) { success, message ->
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    if (success) {
                        editingEntry = null
                    }
                }
            }
        )
    }

    deletingEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { deletingEntry = null },
            title = {
                Text(
                    text = "Delete Weight Record?",
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = "Remove ${formatWeightValue(entry.weightKg)} kg recorded on ${entry.recordedDate}? This cannot be undone.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteWeightEntry(entry.id) { success, message ->
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                            if (success) {
                                deletingEntry = null
                            }
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = AlertRose)
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingEntry = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
            containerColor = WarmPearl,
            shape = RoundedCornerShape(18.dp)
        )
    }

    if (showTargetDialog) {
        TargetWeightDialog(
            currentTarget = targetWeight,
            onDismiss = { showTargetDialog = false },
            onSave = { newTarget ->
                viewModel.updateTargetWeight(newTarget) { success, message ->
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    if (success) {
                        showTargetDialog = false
                    }
                }
            }
        )
    }
}

@Composable
private fun WeightHistoryCard(
    entry: WeightEntryDto,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    PetModernCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = WarmPearl
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(SoftBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                        contentDescription = null,
                        tint = MintSage,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = entry.recordedDate,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    if (!entry.notes.isNullOrBlank()) {
                        Text(
                            text = entry.notes,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PetBadge(
                    text = "${formatWeightValue(entry.weightKg)} kg",
                    containerColor = MintSoft,
                    contentColor = EmeraldPrimary
                )

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit weight",
                        tint = MintSage,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete weight",
                        tint = AlertRose.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EditWeightDialog(
    entry: WeightEntryDto,
    onDismiss: () -> Unit,
    onSave: (weightKg: Float, date: String) -> Unit
) {
    val context = LocalContext.current
    var weightText by remember { mutableStateOf(formatWeightValue(entry.weightKg)) }
    var dateText by remember { mutableStateOf(entry.recordedDate) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .imePadding()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Edit Weight Record",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF123F32)
                    )

                    OutlinedTextField(
                        value = weightText,
                        onValueChange = {
                            weightText = filterDecimalInput(it)
                            errorMsg = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Weight (kg)") },
                        singleLine = true,
                        isError = errorMsg != null,
                        supportingText = if (errorMsg != null) {
                            { Text(errorMsg!!, color = AlertRose) }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = TextStyle(color = Color(0xFF1C2925), fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF1C2925),
                            unfocusedTextColor = Color(0xFF1C2925),
                            focusedBorderColor = Color(0xFF123F32),
                            unfocusedBorderColor = Color(0xFFDFE8E3),
                            focusedLabelColor = Color(0xFF123F32),
                            unfocusedLabelColor = Color(0xFF53645D),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        )
                    )

                    OutlinedButton(
                        onClick = {
                            showWeightDatePicker(context, dateText) { picked, err ->
                                if (err != null) {
                                    errorMsg = err
                                } else if (picked != null) {
                                    dateText = picked
                                    errorMsg = null
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFFDFE8E3))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dateText,
                                color = Color(0xFF1C2925),
                                fontWeight = FontWeight.Medium
                            )
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = "Select Date",
                                tint = Color(0xFF123F32),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFFDFE8E3))
                        ) {
                            Text("Cancel", color = Color(0xFF123F32), fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = {
                                val parsed = weightText.trim().toFloatOrNull()
                                val finalDate = dateText.ifBlank { entry.recordedDate }
                                if (parsed == null || parsed <= 0f || parsed > 500f) {
                                    errorMsg = "Enter a valid positive weight (0.01 - 500 kg)."
                                } else if (isFutureWeightDate(finalDate)) {
                                    errorMsg = "Future dates are not allowed. Please select today's date or a previous date."
                                } else {
                                    onSave(parsed, finalDate)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF123F32))
                        ) {
                            Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetWeightDialog(
    currentTarget: Double?,
    onDismiss: () -> Unit,
    onSave: (Double?) -> Unit
) {
    var targetInput by remember { mutableStateOf(currentTarget?.let { formatWeightValue(it) } ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Set Target Weight",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF123F32)
                )
                Text(
                    text = "Target weight is tracked independently from your recorded weights.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF53645D)
                )

                OutlinedTextField(
                    value = targetInput,
                    onValueChange = {
                        targetInput = filterDecimalInput(it)
                        errorMsg = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Target Weight (kg)") },
                    placeholder = { Text("Leave blank to clear", color = Color(0xFF53645D)) },
                    singleLine = true,
                    isError = errorMsg != null,
                    supportingText = if (errorMsg != null) {
                        { Text(errorMsg!!, color = AlertRose) }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = TextStyle(color = Color(0xFF1C2925), fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color(0xFF1C2925),
                        unfocusedTextColor = Color(0xFF1C2925),
                        focusedBorderColor = Color(0xFF123F32),
                        unfocusedBorderColor = Color(0xFFDFE8E3),
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFDFE8E3))
                    ) {
                        Text("Cancel", color = Color(0xFF123F32), fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            val trimmed = targetInput.trim()
                            if (trimmed.isEmpty()) {
                                onSave(null)
                            } else {
                                val parsed = trimmed.toDoubleOrNull()
                                if (parsed == null || parsed <= 0.0 || parsed > 500.0) {
                                    errorMsg = "Enter a valid positive weight."
                                } else {
                                    onSave(parsed)
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF123F32))
                    ) {
                        Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun filterDecimalInput(raw: String): String {
    var dotSeen = false
    val sb = StringBuilder()
    for (ch in raw) {
        if (ch.isDigit()) {
            sb.append(ch)
        } else if (ch == '.' && !dotSeen) {
            dotSeen = true
            sb.append(ch)
        }
    }
    return sb.toString()
}

private data class AndroidWeightChartScale(
    val minWeight: Double,
    val maxWeight: Double,
    val step: Double,
    val ticks: List<Double>
)

private val NICE_WEIGHT_MANTISSAS = listOf(1.0, 1.25, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 7.5, 10.0)

private fun roundKgVal(v: Double): Double = (v * 1000.0).roundToLong() / 1000.0

private fun computeAndroidWeightChartScale(
    weights: List<Double>,
    targetWeight: Double?,
    intervals: Int = 4
): AndroidWeightChartScale {
    val valid = weights.filter { it.isFinite() && it > 0.0 }
    val allValues = if (targetWeight != null && targetWeight.isFinite() && targetWeight > 0.0) {
        valid + targetWeight
    } else {
        valid
    }
    if (allValues.isEmpty()) {
        return AndroidWeightChartScale(0.0, 4.0, 1.0, listOf(0.0, 1.0, 2.0, 3.0, 4.0))
    }

    val rawMin = allValues.minOrNull() ?: 0.0
    val rawMax = allValues.maxOrNull() ?: rawMin

    if (rawMax == rawMin) {
        val pad = max(0.4, roundKgVal(rawMin * 0.15))
        val rawSpan = pad * 2.0
        val minExp = floor(log10(rawSpan / intervals))
        val base = 10.0.pow(minExp)
        var step = rawSpan / intervals
        for (m in NICE_WEIGHT_MANTISSAS) {
            val candidate = roundKgVal(m * base)
            if (candidate >= (rawSpan / intervals) - 1e-9) {
                step = candidate
                break
            }
        }
        val halfSpan = (step * intervals) / 2.0
        var minW = max(0.0, roundKgVal(floor((rawMin - halfSpan) / step) * step))
        if (minW > rawMin) minW = max(0.0, roundKgVal(rawMin - step))
        var maxW = roundKgVal(minW + step * intervals)
        while (maxW <= rawMax) {
            minW = max(0.0, roundKgVal(minW - step * 0.5))
            maxW = roundKgVal(minW + step * intervals)
        }
        val ticks = (0..intervals).map { i -> roundKgVal(minW + i * step) }
        return AndroidWeightChartScale(minW, maxW, step, ticks)
    }

    val rawRange = rawMax - rawMin
    val paddedMin = max(0.0, rawMin - rawRange * 0.1)
    val paddedMax = rawMax + rawRange * 0.1
    val roughStep = (paddedMax - paddedMin) / intervals

    var chosenMin = 0.0
    var chosenStep = 1.0
    val startExp = floor(log10(max(0.01, roughStep))).toInt() - 1
    var found = false

    for (exp in startExp..(startExp + 4)) {
        val scale = 10.0.pow(exp)
        for (m in NICE_WEIGHT_MANTISSAS) {
            val step = roundKgVal(m * scale)
            if (step < roughStep - 1e-9) continue
            val snap = when {
                step >= 1.0 -> 0.5
                step >= 0.2 -> 0.1
                else -> step
            }
            var candidateMin = max(0.0, roundKgVal(floor(paddedMin / snap) * snap))
            if (candidateMin > rawMin - 1e-9) {
                candidateMin = max(0.0, roundKgVal(floor(rawMin / snap) * snap - snap))
            }
            val candidateMax = roundKgVal(candidateMin + step * intervals)
            if (candidateMin <= rawMin + 1e-9 && candidateMax >= rawMax + rawRange * 0.04) {
                chosenMin = candidateMin
                chosenStep = step
                found = true
                break
            }
        }
        if (found) break
    }

    val maxW = roundKgVal(chosenMin + chosenStep * intervals)
    val ticks = (0..intervals).map { i -> roundKgVal(chosenMin + i * chosenStep) }
    return AndroidWeightChartScale(chosenMin, maxW, chosenStep, ticks)
}

private fun formatShortAndroidChartDate(dateStr: String, createdAt: String?): String {
    val cal = parseWeightDateCal(dateStr, createdAt) ?: return dateStr
    return SimpleDateFormat("MMM d", Locale.US).apply { timeZone = weightKolkataTz }.format(cal.time)
}

@Composable
private fun WeightTrendChartCard(
    petName: String,
    entriesAsc: List<WeightEntryDto>,
    currentWeight: Double?,
    targetWeight: Double?
) {
    var selectedIdx by remember(entriesAsc) { mutableStateOf<Int?>(null) }
    val scale = remember(entriesAsc, targetWeight) {
        computeAndroidWeightChartScale(entriesAsc.map { it.weightKg }, targetWeight, 4)
    }

    PetModernCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = WarmPearl
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Weight Trend ($petName)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    val summaryLine = buildString {
                        append("Current: ")
                        append(if (currentWeight != null) "${formatWeightValue(currentWeight)} kg" else "--")
                        if (targetWeight != null) {
                            append(" • Goal: ${formatWeightValue(targetWeight)} kg")
                        }
                    }
                    Text(
                        text = summaryLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                    contentDescription = null,
                    tint = MintSage,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (entriesAsc.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SoftBackground)
                        .padding(vertical = 22.dp, horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No weight records yet. Record a weight to plot the chart.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                selectedIdx?.let { idx ->
                    entriesAsc.getOrNull(idx)?.let { sel ->
                        Surface(
                            color = EmeraldPrimary,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${sel.recordedDate}: ${formatWeightValue(sel.weightKg)} kg",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 10.dp)
                            )
                        }
                    }
                }

                var chartOffsets by remember { mutableStateOf<List<Offset>>(emptyList()) }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .pointerInput(entriesAsc) {
                            detectTapGestures { tap ->
                                var bestIdx: Int? = null
                                var bestDist = 48f
                                chartOffsets.forEachIndexed { idx, pt ->
                                    val d = hypot(tap.x - pt.x, tap.y - pt.y)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestIdx = idx
                                    }
                                }
                                selectedIdx = if (selectedIdx == bestIdx) null else bestIdx
                            }
                        }
                ) {
                    val leftPad = 128f
                    val rightPad = 24f
                    val topPad = 28f
                    val bottomPad = 48f
                    val chartLeft = leftPad
                    val chartRight = (size.width - rightPad).coerceAtLeast(chartLeft + 40f)
                    val chartTop = topPad
                    val chartBottom = (size.height - bottomPad).coerceAtLeast(chartTop + 40f)
                    val chartWidth = chartRight - chartLeft
                    val chartHeight = chartBottom - chartTop
                    val span = max(0.0001, scale.maxWeight - scale.minWeight)

                    fun toY(w: Double): Float {
                        val ratio = ((w - scale.minWeight) / span).toFloat()
                        return chartBottom - ratio * chartHeight
                    }

                    fun toX(i: Int): Float {
                        return if (entriesAsc.size <= 1) {
                            chartLeft + chartWidth / 2f
                        } else {
                            chartLeft + (i.toFloat() / (entriesAsc.size - 1).toFloat()) * chartWidth
                        }
                    }

                    val axisPaint = android.graphics.Paint().apply {
                        color = android.graphics.Color.parseColor("#64748B")
                        textSize = 27f
                        textAlign = android.graphics.Paint.Align.RIGHT
                        isAntiAlias = true
                    }
                    val xPaint = android.graphics.Paint().apply {
                        color = android.graphics.Color.parseColor("#64748B")
                        textSize = 26f
                        textAlign = android.graphics.Paint.Align.CENTER
                        isAntiAlias = true
                    }
                    val goalTextPaint = android.graphics.Paint().apply {
                        color = android.graphics.Color.parseColor("#2563EB")
                        textSize = 27f
                        textAlign = android.graphics.Paint.Align.RIGHT
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                        isAntiAlias = true
                    }

                    // Y-axis gridlines & labels
                    scale.ticks.forEachIndexed { idx, tick ->
                        val y = toY(tick)
                        drawLine(
                            color = Color(0xFFE2ECE8),
                            start = Offset(chartLeft, y),
                            end = Offset(chartRight, y),
                            strokeWidth = 2f,
                            pathEffect = if (idx == 0) null else PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            "${formatWeightValue(tick)} kg",
                            chartLeft - 14f,
                            y + 9f,
                            axisPaint
                        )
                    }

                    // Axes
                    drawLine(Color(0xFFCBD8D2), Offset(chartLeft, chartTop), Offset(chartLeft, chartBottom), strokeWidth = 2.5f)
                    drawLine(Color(0xFFCBD8D2), Offset(chartLeft, chartBottom), Offset(chartRight, chartBottom), strokeWidth = 2.5f)

                    // Target Weight dashed blue line
                    if (targetWeight != null) {
                        val goalY = toY(targetWeight)
                        drawLine(
                            color = Color(0xFF2563EB),
                            start = Offset(chartLeft, goalY),
                            end = Offset(chartRight, goalY),
                            strokeWidth = 4f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f))
                        )
                        val labelY = max(chartTop + 22f, goalY - 12f)
                        drawContext.canvas.nativeCanvas.drawText(
                            "Goal: ${formatWeightValue(targetWeight)} kg",
                            chartRight,
                            labelY,
                            goalTextPaint
                        )
                    }

                    // Actual Weight polyline + points
                    val pts = entriesAsc.mapIndexed { i, entry -> Offset(toX(i), toY(entry.weightKg)) }
                    chartOffsets = pts

                    if (pts.size >= 2) {
                        val linePath = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            for (i in 1 until pts.size) {
                                lineTo(pts[i].x, pts[i].y)
                            }
                        }
                        drawPath(
                            path = linePath,
                            color = Color(0xFF168F80),
                            style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    val labelStep = if (entriesAsc.size <= 5) 1 else ((entriesAsc.size - 1) / 4).coerceAtLeast(1)
                    pts.forEachIndexed { i, pt ->
                        val isSel = selectedIdx == i
                        drawCircle(color = Color.White, radius = if (isSel) 15f else 11f, center = pt)
                        drawCircle(color = Color(0xFF168F80), radius = if (isSel) 11f else 8f, center = pt)

                        if (i == 0 || i == entriesAsc.lastIndex || i % labelStep == 0) {
                            val shortDate = formatShortAndroidChartDate(entriesAsc[i].recordedDate, entriesAsc[i].createdAt)
                            drawContext.canvas.nativeCanvas.drawText(
                                shortDate,
                                pt.x,
                                chartBottom + 36f,
                                xPaint
                            )
                        }
                    }
                }

                // Legend row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(3.dp)
                                .background(Color(0xFF168F80), RoundedCornerShape(2.dp))
                        )
                        Text("Actual Weight", fontSize = 11.sp, color = TextSecondary, fontWeight = FontWeight.Medium)
                    }
                    if (targetWeight != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(18.dp)
                                    .height(3.dp)
                                    .background(Color(0xFF2563EB), RoundedCornerShape(2.dp))
                            )
                            Text("Target Weight (${formatWeightValue(targetWeight)} kg)", fontSize = 11.sp, color = TextSecondary, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

private fun formatWeightValue(weight: Double): String {
    return if (weight % 1.0 == 0.0) {
        String.format(Locale.US, "%.1f", weight)
    } else {
        String.format(Locale.US, "%.2f", weight).trimEnd('0').trimEnd('.')
    }
}

private val weightKolkataTz: TimeZone
    get() = TimeZone.getTimeZone("Asia/Kolkata")

private fun kolkataTodayIso(): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = weightKolkataTz }
    return sdf.format(Calendar.getInstance(weightKolkataTz).time)
}

internal fun kolkataTodayDisplay(): String {
    return kolkataTodayIso()
}

private fun parseWeightSortKey(dateStr: String, createdAt: String?): String {
    val cal = parseWeightDateCal(dateStr, createdAt)
    if (cal != null) {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = weightKolkataTz }.format(cal.time)
    }
    return createdAt?.take(10) ?: ""
}

internal fun sortWeightEntriesDescending(entries: List<com.kavya.petcare.data.models.WeightEntryDto>): List<com.kavya.petcare.data.models.WeightEntryDto> {
    return entries.sortedWith(
        compareByDescending<com.kavya.petcare.data.models.WeightEntryDto> {
            parseWeightSortKey(it.recordedDate, it.createdAt)
        }
            .thenByDescending { it.createdAt ?: "" }
            .thenByDescending { it.id }
    )
}

private fun parseWeightDateCal(dateStr: String, createdAt: String? = null): Calendar? {
    val clean = dateStr.trim()
    if (clean.isEmpty()) return null
    val tz = weightKolkataTz
    for (pat in listOf("yyyy-MM-dd", "MMM d, yyyy", "MMM dd, yyyy", "dd MMM yyyy", "yyyy/MM/dd")) {
        try {
            val sdf = SimpleDateFormat(pat, Locale.US).apply {
                isLenient = false
                timeZone = tz
            }
            val parsed = sdf.parse(clean)
            if (parsed != null) {
                return Calendar.getInstance(tz).apply { time = parsed }
            }
        } catch (_: Exception) {
        }
    }
    // Legacy month-day format (e.g., "Nov 17")
    if (Regex("^[A-Za-z]{3}\\s+\\d{1,2}$").matches(clean)) {
        val yr = createdAt?.take(4)?.toIntOrNull() ?: Calendar.getInstance(tz).get(Calendar.YEAR)
        try {
            val sdf = SimpleDateFormat("MMM d, yyyy", Locale.US).apply {
                isLenient = false
                timeZone = tz
            }
            val parsed = sdf.parse("$clean, $yr")
            if (parsed != null) {
                return Calendar.getInstance(tz).apply { time = parsed }
            }
        } catch (_: Exception) {
        }
    }
    return null
}

private fun isFutureWeightDate(dateStr: String): Boolean {
    val parsedCal = parseWeightDateCal(dateStr) ?: return false
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = weightKolkataTz }
    return sdf.format(parsedCal.time) > kolkataTodayIso()
}

private fun kolkataEndOfTodayMillis(): Long {
    return Calendar.getInstance(weightKolkataTz).apply {
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis
}

private fun showWeightDatePicker(
    context: Context,
    initialDateStr: String = "",
    onResult: (pickedDate: String?, error: String?) -> Unit
) {
    val tz = weightKolkataTz
    val todayCal = Calendar.getInstance(tz)
    val initialCal = parseWeightDateCal(initialDateStr)?.let { parsed ->
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        if (sdf.format(parsed.time) > kolkataTodayIso()) todayCal else parsed
    } ?: todayCal

    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            val picked = Calendar.getInstance(tz).apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, dayOfMonth)
            }
            val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.format(picked.time)
            if (iso > kolkataTodayIso()) {
                onResult(null, "Future dates are not allowed. Please select today's date or a previous date.")
            } else {
                onResult(iso, null)
            }
        },
        initialCal.get(Calendar.YEAR),
        initialCal.get(Calendar.MONTH),
        initialCal.get(Calendar.DAY_OF_MONTH)
    ).apply {
        // Allow previous dates and today's date, block future dates
        datePicker.maxDate = kolkataEndOfTodayMillis()
    }.show()
}
