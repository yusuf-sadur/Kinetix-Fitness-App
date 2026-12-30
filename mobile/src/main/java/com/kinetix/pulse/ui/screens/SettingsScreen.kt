package com.kinetix.pulse.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kinetix.pulse.BuildConfig
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.shared.model.UserProfile
import com.kinetix.pulse.ui.ExpressiveModeColors
import com.kinetix.pulse.ui.KinetixMobileUiState
import com.kinetix.pulse.ui.rememberYskHaptics
import com.kinetix.pulse.update.AppUpdateChecker
import com.kinetix.pulse.update.ReleaseInfo
import com.kinetix.pulse.update.UpdateCheckResult
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val SETTINGS_SYNC_TODAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")
private val SETTINGS_SYNC_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d · h:mm a")

@Composable
fun SettingsScreen(
    uiState: KinetixMobileUiState,
    contentPadding: PaddingValues,
    onUpdateUserProfile: (UserProfile) -> Unit,
    onToggleReminders: () -> Unit,
    onRequestHealthPermissions: () -> Unit,
    onSyncHealthConnect: () -> Unit,
    onRefreshWatch: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberYskHaptics()
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var permCheckNonce by remember { mutableIntStateOf(0) }
    var showProfileDialog by remember { mutableStateOf(false) }

    // GitHub Releases OTA Update state
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var awaitingInstallPermission by remember { mutableStateOf(false) }

    // Refresh permissions & auto-resume pending OTA update when returning from Android Settings
    DisposableEffect(lifecycleOwner, awaitingInstallPermission, availableRelease) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permCheckNonce++
                if (awaitingInstallPermission &&
                    availableRelease != null &&
                    AppUpdateChecker.canInstallPackages(context)
                ) {
                    val pending = availableRelease!!
                    awaitingInstallPermission = false
                    if (!isDownloadingUpdate) {
                        scope.launch {
                            isDownloadingUpdate = true
                            downloadProgress = 0
                            updateStatus = "Downloading v${pending.versionName}…"
                            val result = AppUpdateChecker.downloadAndInstall(
                                context = context,
                                release = pending,
                                onProgress = { pct ->
                                    downloadProgress = pct
                                    updateStatus = "Downloading v${pending.versionName}… $pct%"
                                }
                            )
                            updateStatus = result.fold(
                                onSuccess = { "Ready to install v${pending.versionName}" },
                                onFailure = { "Download failed: ${it.message}" }
                            )
                            isDownloadingUpdate = false
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permCheckNonce++ }

    val notifGranted = remember(permCheckNonce) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
    val installPermGranted = remember(permCheckNonce) {
        AppUpdateChecker.canInstallPackages(context)
    }

    val lastSyncLabel = remember(uiState.lastHealthSyncEpochMs, uiState.healthSnapshot.hasPermissions) {
        formatSettingsLastSync(uiState.lastHealthSyncEpochMs, uiState.healthSnapshot.hasPermissions)
    }

    val profile = uiState.userProfile
    val bmrKcalDay = remember(profile) {
        (CalorieAndTimerEngine.bmrKcalPerMinute(profile) * 1440.0).roundToInt()
    }

    if (showProfileDialog) {
        BodyProfileEditDialog(
            initial = profile,
            onDismiss = { showProfileDialog = false },
            onSave = { updated ->
                onUpdateUserProfile(updated)
                showProfileDialog = false
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 14.dp,
                bottom = contentPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Editorial Header
            item(key = "settings_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "PREFERENCES & UPDATES",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // 2. App Updates (GitHub Releases OTA)
            item(key = "settings_updates") {
                SettingsSectionHeader("App Updates")
                SettingsCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.SystemUpdate,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "YSK Fitness v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = updateStatus ?: "Check GitHub Releases for the latest version.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (availableRelease != null) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }

                        if (isDownloadingUpdate) {
                            LinearProgressIndicator(
                                progress = { (downloadProgress / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                                strokeCap = StrokeCap.Round
                            )
                        }

                        val pending = availableRelease
                        if (pending != null) {
                            if (pending.notes.isNotBlank()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "WHAT'S NEW IN v${pending.versionName}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.8.sp
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = pending.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    haptics.confirm()
                                    if (!isDownloadingUpdate) {
                                        if (!AppUpdateChecker.canInstallPackages(context)) {
                                            awaitingInstallPermission = true
                                            updateStatus = "Allow installs from YSK Fitness — update will resume automatically."
                                            AppUpdateChecker.openInstallPermissionSettings(context)
                                        } else {
                                            scope.launch {
                                                isDownloadingUpdate = true
                                                downloadProgress = 0
                                                updateStatus = "Downloading v${pending.versionName}…"
                                                val result = AppUpdateChecker.downloadAndInstall(
                                                    context = context,
                                                    release = pending,
                                                    onProgress = { pct ->
                                                        downloadProgress = pct
                                                        updateStatus = "Downloading v${pending.versionName}… $pct%"
                                                    }
                                                )
                                                updateStatus = result.fold(
                                                    onSuccess = { "Ready to install v${pending.versionName}" },
                                                    onFailure = { "Download failed: ${it.message}" }
                                                )
                                                isDownloadingUpdate = false
                                            }
                                        }
                                    }
                                },
                                enabled = !isDownloadingUpdate,
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isDownloadingUpdate) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Downloading $downloadProgress%…")
                                } else {
                                    Text("Download & Install v${pending.versionName}", fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        haptics.confirm()
                                        if (!isCheckingUpdate) {
                                            scope.launch {
                                                isCheckingUpdate = true
                                                updateStatus = "Checking GitHub Releases…"
                                                when (val res = AppUpdateChecker.checkForUpdate()) {
                                                    is UpdateCheckResult.UpToDate -> {
                                                        availableRelease = null
                                                        updateStatus = "You're on the latest version."
                                                    }
                                                    is UpdateCheckResult.UpdateAvailable -> {
                                                        availableRelease = res.release
                                                        updateStatus = "Update v${res.release.versionName} is available!"
                                                    }
                                                    is UpdateCheckResult.Error -> {
                                                        availableRelease = null
                                                        updateStatus = res.message
                                                    }
                                                }
                                                isCheckingUpdate = false
                                            }
                                        }
                                    },
                                    enabled = !isCheckingUpdate,
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isCheckingUpdate) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Checking…")
                                    } else {
                                        Text("Check for updates", fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        haptics.tap()
                                        val releasesUrl = "https://github.com/${BuildConfig.GITHUB_REPO}/releases"
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(releasesUrl))
                                            )
                                        }
                                    },
                                    shape = CircleShape
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "Open GitHub Releases",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Source: github.com/${BuildConfig.GITHUB_REPO}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            // 3. Body Profile & Calorie Engine
            item(key = "settings_profile") {
                SettingsSectionHeader("Body Profile & Calorie Model")
                SettingsCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.tap()
                                showProfileDialog = true
                            }
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${formatCleanKg(profile.weightKg)} · ${profile.heightCm.roundToInt()} cm · ${profile.ageYears} yrs",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${if (profile.isMale) "Male" else "Female"} · Est. BMR ~${String.format(Locale.US, "%,d", bmrKcalDay)} kcal/day (excluded from Active Energy)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Edit profile",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 4. Connected Devices & Health Sync
            item(key = "settings_sync") {
                SettingsSectionHeader("Watch & Google Health")
                SettingsCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Watch,
                                contentDescription = null,
                                tint = if (uiState.connectedWatchName != null) {
                                    ExpressiveModeColors.Completed
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiState.connectedWatchName ?: "Pixel Watch 4",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (uiState.connectedWatchName != null) {
                                        "Connected · Manual rep tracking & native 25m swim"
                                    } else {
                                        "Not detected nearby · Tap refresh to check"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalIconButton(
                                onClick = {
                                    haptics.tap()
                                    onRefreshWatch()
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh watch",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MonitorHeart,
                                contentDescription = null,
                                tint = if (uiState.healthSnapshot.hasPermissions) {
                                    ExpressiveModeColors.Completed
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Google Health Connect",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = uiState.healthSyncStatusText ?: lastSyncLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = {
                                    haptics.tap()
                                    if (uiState.healthSnapshot.hasPermissions) onSyncHealthConnect()
                                    else onRequestHealthPermissions()
                                },
                                enabled = !uiState.isSyncingHealthConnect,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                if (uiState.isSyncingHealthConnect) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (uiState.healthSnapshot.hasPermissions) "Sync" else "Connect",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }

                        if (uiState.healthSnapshot.isAvailable) {
                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    runCatching {
                                        context.startActivity(
                                            HealthConnectClient.getHealthConnectManageDataIntent(context)
                                        )
                                    }
                                },
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("View Synced Workouts in Health Connect")
                            }
                        }
                    }
                }
            }

            // 5. Training & Reminders
            item(key = "settings_training") {
                SettingsSectionHeader("Training & Reminders")
                SettingsCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Smart Workout Reminders",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (uiState.remindersEnabled) {
                                        "Active for your Mon–Fri training rotation"
                                    } else {
                                        "Paused · Turn on for daily workout nudges"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.remindersEnabled,
                                onCheckedChange = {
                                    haptics.confirm()
                                    onToggleReminders()
                                }
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FitnessCenter,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Default Workout Protocol",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Mon Upper A · Tue Lower+Core · Wed Cardio/Swim · Thu Upper B · Fri Lower+Core · Manual sets · 25m native pool swim",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 6. Permissions & Reliability
            item(key = "settings_permissions") {
                SettingsSectionHeader("Permissions")
                SettingsCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingsPermissionRow(
                            title = "Notifications",
                            subtitle = "Workout reminders & live session controls.",
                            granted = notifGranted,
                            actionLabel = "Allow",
                            onAction = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                }
                            }
                        )
                        SettingsPermissionRow(
                            title = "Health Connect",
                            subtitle = "Two-way sync for workouts, Active Energy & steps.",
                            granted = uiState.healthSnapshot.hasPermissions,
                            actionLabel = "Connect",
                            onAction = onRequestHealthPermissions
                        )
                        SettingsPermissionRow(
                            title = "Install App Updates",
                            subtitle = "Required to install downloaded GitHub Release APKs.",
                            granted = installPermGranted,
                            actionLabel = "Allow",
                            onAction = { AppUpdateChecker.openInstallPermissionSettings(context) }
                        )
                    }
                }
            }

            // 7. Footer
            item(key = "settings_footer") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "YSK Fitness · Built for Pixel 9 Pro XL & Pixel Watch 4",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                    Text(
                        text = "Crafted with care by Yusuf Sadurdeen",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // Solid top status-bar scrim matching Home, Workouts & Progress
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(MaterialTheme.colorScheme.background)
                .align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun SettingsSectionHeader(text: String) {
    Text(
        text = text.uppercase(Locale.getDefault()),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        content()
    }
}

@Composable
private fun SettingsPermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = if (granted) ExpressiveModeColors.Completed else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!granted) {
            val haptics = rememberYskHaptics()
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = {
                    haptics.tap()
                    onAction()
                },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun BodyProfileEditDialog(
    initial: UserProfile,
    onDismiss: () -> Unit,
    onSave: (UserProfile) -> Unit
) {
    val haptics = rememberYskHaptics()
    var weightKg by remember(initial) { mutableDoubleStateOf(initial.weightKg) }
    var heightCm by remember(initial) { mutableDoubleStateOf(initial.heightCm) }
    var ageYears by remember(initial) { mutableIntStateOf(initial.ageYears) }
    var isMale by remember(initial) { mutableStateOf(initial.isMale) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Body Profile", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Used by the ACSM & Keytel calorie engine and daily Active Energy target.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                ProfileStepperRow(
                    label = "Body Weight",
                    valueText = formatCleanKg(weightKg),
                    onMinus = { weightKg = ((weightKg - 0.5).coerceAtLeast(35.0) * 2.0).roundToInt() / 2.0 },
                    onPlus = { weightKg = ((weightKg + 0.5).coerceAtMost(220.0) * 2.0).roundToInt() / 2.0 }
                )
                ProfileStepperRow(
                    label = "Height",
                    valueText = "${heightCm.roundToInt()} cm",
                    onMinus = { heightCm = (heightCm - 1.0).coerceAtLeast(120.0) },
                    onPlus = { heightCm = (heightCm + 1.0).coerceAtMost(230.0) }
                )
                ProfileStepperRow(
                    label = "Age",
                    valueText = "$ageYears yrs",
                    onMinus = { ageYears = (ageYears - 1).coerceAtLeast(14) },
                    onPlus = { ageYears = (ageYears + 1).coerceAtMost(95) }
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = isMale,
                        onClick = {
                            haptics.tabSelect()
                            isMale = true
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        label = { Text("Male") }
                    )
                    SegmentedButton(
                        selected = !isMale,
                        onClick = {
                            haptics.tabSelect()
                            isMale = false
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        label = { Text("Female") }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    haptics.confirm()
                    onSave(
                        UserProfile(
                            weightKg = weightKg,
                            heightCm = heightCm,
                            ageYears = ageYears,
                            isMale = isMale
                        )
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    haptics.tap()
                    onDismiss()
                }
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ProfileStepperRow(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    val haptics = rememberYskHaptics()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalIconButton(
                onClick = {
                    haptics.tick()
                    onMinus()
                },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label", modifier = Modifier.size(16.dp))
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            FilledTonalIconButton(
                onClick = {
                    haptics.tick()
                    onPlus()
                },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase $label", modifier = Modifier.size(16.dp))
            }
        }
    }
}

private fun formatCleanKg(weightKg: Double): String {
    val rounded = (weightKg * 2.0).roundToInt() / 2.0
    return if (rounded % 1.0 == 0.0) "${rounded.toInt()} kg" else String.format(Locale.US, "%.1f kg", rounded)
}

private fun formatSettingsLastSync(epochMs: Long, hasPermissions: Boolean): String {
    if (!hasPermissions) return "Not connected · Grant access to sync"
    if (epochMs <= 0L) return "Connected · Not synced yet"
    val diffSec = ((System.currentTimeMillis() - epochMs) / 1000L).coerceAtLeast(0L)
    if (diffSec < 60L) return "Last synced just now"
    val zone = ZoneId.systemDefault()
    val syncedDt = Instant.ofEpochMilli(epochMs).atZone(zone)
    val today = LocalDate.now(zone)
    return when (syncedDt.toLocalDate()) {
        today -> "Last synced at ${syncedDt.format(SETTINGS_SYNC_TODAY_FMT)}"
        today.minusDays(1) -> "Last synced Yesterday · ${syncedDt.format(SETTINGS_SYNC_TODAY_FMT)}"
        else -> "Last synced ${syncedDt.format(SETTINGS_SYNC_DATE_FMT)}"
    }
}
