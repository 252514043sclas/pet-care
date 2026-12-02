package com.kavya.petcare

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.kavya.petcare.data.models.PetDto
import com.kavya.petcare.ui.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

fun todayIsoDate(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)

fun showReminderDatePicker(context: Context, initialDate: String, onPicked: (String) -> Unit) {
    val cal = Calendar.getInstance()
    if (initialDate.isNotBlank()) {
        try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(initialDate.trim())?.let { cal.time = it }
        } catch (_: Exception) {}
    }
    DatePickerDialog(
        context,
        { _, year, month, day ->
            val picked = Calendar.getInstance().apply { set(year, month, day) }
            onPicked(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(picked.time))
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    ).show()
}

fun showReminderTimePicker(context: Context, initialTime: String, onPicked: (String) -> Unit) {
    val cal = Calendar.getInstance()
    if (initialTime.isNotBlank()) {
        val patterns = listOf("hh:mm a", "h:mm a", "HH:mm")
        for (p in patterns) {
            try {
                val parsedDate = SimpleDateFormat(p, Locale.US).parse(initialTime.trim())
                if (parsedDate != null) {
                    cal.time = parsedDate
                    break
                }
            } catch (_: Exception) {}
        }
    }
    TimePickerDialog(
        context,
        { _, hourOfDay, minute ->
            val picked = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hourOfDay)
                set(Calendar.MINUTE, minute)
            }
            onPicked(SimpleDateFormat("hh:mm a", Locale.US).format(picked.time))
        },
        cal.get(Calendar.HOUR_OF_DAY),
        cal.get(Calendar.MINUTE),
        false
    ).show()
}

fun requestPostNotifPermissionIfNeeded(
    context: Context,
    launcher: ManagedActivityResultLauncher<String, Boolean>,
    onAlreadyGranted: () -> Unit
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
    }
    onAlreadyGranted()
}

@Composable
fun ReminderPetFilterBar(
    pets: List<PetDto>,
    selectedPetId: Int?,
    includeAllOption: Boolean = true,
    onSelectPet: (Int?) -> Unit
) {
    if (pets.isEmpty()) return
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (includeAllOption) {
            item {
                val selected = selectedPetId == null
                FilterChip(
                    selected = selected,
                    onClick = { onSelectPet(null) },
                    label = {
                        Text(
                            "All Pets",
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Pets, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MintSage,
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = Color.White,
                        containerColor = WarmPearl,
                        labelColor = TextPrimary
                    )
                )
            }
        }
        items(pets, key = { it.id }) { pet ->
            val selected = selectedPetId == pet.id
            FilterChip(
                selected = selected,
                onClick = { onSelectPet(pet.id) },
                label = {
                    Text(
                        pet.name,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MintSage,
                    selectedLabelColor = Color.White,
                    containerColor = WarmPearl,
                    labelColor = TextPrimary
                )
            )
        }
    }
}

@Composable
fun ReminderPickerField(
    label: String,
    value: String,
    placeholder: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextSecondary,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SoftBackground)
                .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                .clickable { onClick() }
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MintSage, modifier = Modifier.size(18.dp))
            Text(
                text = value.ifBlank { placeholder },
                fontSize = 13.sp,
                color = if (value.isBlank()) TextMuted else TextPrimary,
                fontWeight = if (value.isBlank()) FontWeight.Normal else FontWeight.Medium
            )
        }
    }
}

@Composable
fun ReminderNotificationToggleCard(
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) MintSoft else SoftBackground)
            .border(1.dp, if (enabled) MintSage.copy(alpha = 0.4f) else BorderSubtle, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (enabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                contentDescription = null,
                tint = if (enabled) EmeraldPrimary else TextMuted,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = if (enabled) "Notifications Enabled" else "Notifications Disabled",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) EmeraldDark else TextSecondary
                )
                Text(
                    text = if (enabled) "Will send push alerts at scheduled time" else "Saved without triggering alerts",
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }
        }
        Switch(
            checked = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MintSage,
                uncheckedTrackColor = BorderSubtle
            )
        )
    }
}

@Composable
fun ReminderEmptyStateCard(
    icon: ImageVector,
    title: String,
    description: String,
    buttonText: String,
    onAddClick: () -> Unit
) {
    PetModernCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MintSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(30.dp))
            }
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = EmeraldDark, textAlign = TextAlign.Center)
            Text(description, fontSize = 13.sp, color = TextSecondary, textAlign = TextAlign.Center, lineHeight = 19.sp)
            Spacer(Modifier.height(4.dp))
            PetGradientButton(
                text = buttonText,
                icon = Icons.Default.Add,
                onClick = onAddClick
            )
        }
    }
}

@Composable
fun ReminderCardFooterActions(
    notificationEnabled: Boolean,
    onToggleNotification: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    extraActionLabel: String? = null,
    extraActionIcon: ImageVector? = null,
    onExtraAction: (() -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = BorderSubtle)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onToggleNotification(!notificationEnabled) }
                    .background(if (notificationEnabled) MintSoft else SoftBackground)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (notificationEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                    contentDescription = null,
                    tint = if (notificationEnabled) EmeraldPrimary else TextMuted,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (notificationEnabled) "Notif ON" else "Notif OFF",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (notificationEnabled) EmeraldDark else TextMuted
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (extraActionLabel != null && onExtraAction != null) {
                    OutlinedButton(
                        onClick = onExtraAction,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        if (extraActionIcon != null) {
                            Icon(extraActionIcon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(extraActionLabel, fontSize = 11.sp, color = EmeraldPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(SkySoft)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = SkyBlue, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(AlertRoseSoft)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AlertRose, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
