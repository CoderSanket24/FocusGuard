package com.sanketbotre.focusguard

import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sanketbotre.focusguard.data.PrefsManager
import com.sanketbotre.focusguard.rules.RuleRegistry
import com.sanketbotre.focusguard.tile.FocusGuardTileService
import com.sanketbotre.focusguard.ui.components.AppTogglesCard
import com.sanketbotre.focusguard.ui.components.BatteryOptimizationCard
import com.sanketbotre.focusguard.ui.components.PrivacyGuaranteeCard
import com.sanketbotre.focusguard.ui.components.RestrictedSettingsCard
import com.sanketbotre.focusguard.ui.components.StatsCard
import com.sanketbotre.focusguard.ui.components.StatusBanner
import com.sanketbotre.focusguard.ui.components.StudyScheduleCard
import com.sanketbotre.focusguard.ui.components.WiringStatusCard
import com.sanketbotre.focusguard.ui.theme.FocusGuardTheme
import com.sanketbotre.focusguard.util.AccessibilityUtils
import com.sanketbotre.focusguard.util.BatteryOptimizationUtils
import java.time.LocalDate
import java.time.LocalTime

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FocusGuardTheme {
                FocusGuardApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusGuardApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefsManager = remember(context) { PrefsManager.getInstance(context) }

    var isServiceActive by remember {
        mutableStateOf(AccessibilityUtils.isServiceEnabled(context))
    }
    var isBatteryExempt by remember {
        mutableStateOf(BatteryOptimizationUtils.isIgnoringBatteryOptimizations(context))
    }
    var ruleStates by remember {
        mutableStateOf(prefsManager.getAllRuleStates())
    }
    var isDryRun by remember {
        mutableStateOf(prefsManager.isDryRunMode())
    }
    var isProtectionPaused by remember {
        mutableStateOf(prefsManager.isProtectionPaused())
    }
    var studySchedule by remember {
        mutableStateOf(prefsManager.getStudySchedule())
    }
    var dailyBlocksCount by remember {
        mutableIntStateOf(prefsManager.getDailyBlocksCount(LocalDate.now()))
    }
    var totalBlocksCount by remember {
        mutableIntStateOf(prefsManager.getTotalBlocksCount())
    }
    var isWithinSchedule by remember {
        mutableStateOf(studySchedule.isBlockingAllowed(LocalTime.now()))
    }

    fun syncUiState() {
        isServiceActive = AccessibilityUtils.isServiceEnabled(context)
        isBatteryExempt = BatteryOptimizationUtils.isIgnoringBatteryOptimizations(context)
        ruleStates = prefsManager.getAllRuleStates()
        isDryRun = prefsManager.isDryRunMode()
        isProtectionPaused = prefsManager.isProtectionPaused()
        val loadedSchedule = prefsManager.getStudySchedule()
        studySchedule = loadedSchedule
        isWithinSchedule = loadedSchedule.isBlockingAllowed(LocalTime.now())
        dailyBlocksCount = prefsManager.getDailyBlocksCount(LocalDate.now())
        totalBlocksCount = prefsManager.getTotalBlocksCount()
    }

    // Automatically re-query service, battery exemption, schedule, stats, and prefs on resume
    DisposableEffect(lifecycleOwner, prefsManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                syncUiState()
                FocusGuardTileService.requestTileUpdate(context)
            }
        }
        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            ruleStates = prefsManager.getAllRuleStates()
            isDryRun = prefsManager.isDryRunMode()
            isProtectionPaused = prefsManager.isProtectionPaused()
            val updatedSchedule = prefsManager.getStudySchedule()
            studySchedule = updatedSchedule
            isWithinSchedule = updatedSchedule.isBlockingAllowed(LocalTime.now())
            dailyBlocksCount = prefsManager.getDailyBlocksCount(LocalDate.now())
            totalBlocksCount = prefsManager.getTotalBlocksCount()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        prefsManager.registerListener(prefListener)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            prefsManager.unregisterListener(prefListener)
        }
    }

    val enabledCount = RuleRegistry.allRules.count { ruleStates[it.prefKey] ?: true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                        Text(
                            text = "Privacy-First Feed Blocker",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // Main Service Status Banner (with Pause/Resume control synced with QS Tile)
            StatusBanner(
                isServiceEnabled = isServiceActive,
                isProtectionPaused = isProtectionPaused,
                isWithinSchedule = isWithinSchedule,
                onEnableServiceClick = {
                    BatteryOptimizationUtils.safeStartActivity(
                        context,
                        AccessibilityUtils.getAccessibilitySettingsIntent()
                    )
                },
                onTogglePauseClick = {
                    val nextPaused = !isProtectionPaused
                    prefsManager.setProtectionPaused(nextPaused)
                    isProtectionPaused = nextPaused
                    FocusGuardTileService.requestTileUpdate(context)
                }
            )

            // Restricted Settings Guide for Android 13+
            AnimatedVisibility(
                visible = !isServiceActive,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                RestrictedSettingsCard(
                    onOpenAppInfoClick = {
                        BatteryOptimizationUtils.safeStartActivity(
                            context,
                            AccessibilityUtils.getAppDetailsSettingsIntent(context.packageName)
                        )
                    }
                )
            }

            // Daily & All-Time Blocks Prevented Stats
            StatsCard(
                dailyBlocksCount = dailyBlocksCount,
                totalBlocksCount = totalBlocksCount,
                onResetDailyClick = {
                    prefsManager.resetDailyBlocksCount(LocalDate.now())
                    dailyBlocksCount = 0
                }
            )

            // Study-Hour Schedule Card
            StudyScheduleCard(
                schedule = studySchedule,
                isWithinSchedule = isWithinSchedule,
                onScheduleEnabledChange = { enabled ->
                    prefsManager.setScheduleEnabled(enabled)
                    val updated = prefsManager.getStudySchedule()
                    studySchedule = updated
                    isWithinSchedule = updated.isBlockingAllowed(LocalTime.now())
                    FocusGuardTileService.requestTileUpdate(context)
                },
                onTimesChanged = { start, end ->
                    prefsManager.setScheduleTimes(start, end)
                    val updated = prefsManager.getStudySchedule()
                    studySchedule = updated
                    isWithinSchedule = updated.isBlockingAllowed(LocalTime.now())
                    FocusGuardTileService.requestTileUpdate(context)
                }
            )

            // Per-App Toggles Section
            AppTogglesCard(
                rules = RuleRegistry.allRules,
                ruleStates = ruleStates,
                isServiceActive = isServiceActive && !isProtectionPaused,
                onRuleToggle = { rule, enabled ->
                    prefsManager.setRuleEnabled(rule, enabled)
                    ruleStates = prefsManager.getAllRuleStates()
                    FocusGuardTileService.requestTileUpdate(context)
                }
            )

            // OEM Battery Optimization Hardening Card
            BatteryOptimizationCard(
                isExempt = isBatteryExempt,
                onRequestExemptionClick = {
                    BatteryOptimizationUtils.openBatteryOptimizationExemption(context)
                }
            )

            // Privacy Guarantee Card
            PrivacyGuaranteeCard()

            // Engine & Diagnostics Card
            WiringStatusCard(
                isActive = isServiceActive,
                isBatteryExempt = isBatteryExempt,
                enabledPackageCount = if (isProtectionPaused) 0 else enabledCount,
                isDryRun = isDryRun,
                onDryRunToggle = { enabled ->
                    prefsManager.setDryRunMode(enabled)
                    isDryRun = enabled
                }
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
