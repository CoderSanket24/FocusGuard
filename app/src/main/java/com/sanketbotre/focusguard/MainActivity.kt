package com.sanketbotre.focusguard

import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sanketbotre.focusguard.data.PrefsManager
import com.sanketbotre.focusguard.rules.RuleRegistry
import com.sanketbotre.focusguard.tile.FocusGuardTileService
import com.sanketbotre.focusguard.ui.components.AboutPrivacyCard
import com.sanketbotre.focusguard.ui.components.AccessibilityConsentDialog
import com.sanketbotre.focusguard.ui.components.AppTogglesCard
import com.sanketbotre.focusguard.ui.components.BatteryOptimizationCard
import com.sanketbotre.focusguard.ui.components.PrivacyGuaranteeCard
import com.sanketbotre.focusguard.ui.components.RestrictedSettingsCard
import com.sanketbotre.focusguard.ui.components.SetupGuideCard
import com.sanketbotre.focusguard.ui.components.StatsCard
import com.sanketbotre.focusguard.ui.components.StatusBanner
import com.sanketbotre.focusguard.ui.components.StudyScheduleCard
import com.sanketbotre.focusguard.ui.components.WiringStatusCard
import com.sanketbotre.focusguard.ui.theme.FocusGuardTheme
import com.sanketbotre.focusguard.util.AccessibilityUtils
import com.sanketbotre.focusguard.util.BatteryOptimizationUtils
import com.sanketbotre.focusguard.util.InstallSourceUtils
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
    val isSideloaded = remember(context) { InstallSourceUtils.isSideloaded(context) }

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
    var appBlockCounts by remember {
        mutableStateOf(prefsManager.getAllAppBlockCounts())
    }
    var isWithinSchedule by remember {
        mutableStateOf(studySchedule.isBlockingAllowed(LocalTime.now()))
    }
    var showConsentDialog by remember { mutableStateOf(false) }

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
        appBlockCounts = prefsManager.getAllAppBlockCounts()
    }

    fun launchAccessibilitySettingsWithConsent() {
        if (prefsManager.hasAcceptedAccessibilityDisclosure()) {
            BatteryOptimizationUtils.safeStartActivity(
                context,
                AccessibilityUtils.getAccessibilitySettingsIntent()
            )
        } else {
            showConsentDialog = true
        }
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
            appBlockCounts = prefsManager.getAllAppBlockCounts()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        prefsManager.registerListener(prefListener)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            prefsManager.unregisterListener(prefListener)
        }
    }

    if (showConsentDialog) {
        AccessibilityConsentDialog(
            onConfirm = {
                prefsManager.setAccessibilityDisclosureAccepted(true)
                showConsentDialog = false
                BatteryOptimizationUtils.safeStartActivity(
                    context,
                    AccessibilityUtils.getAccessibilitySettingsIntent()
                )
            },
            onDismiss = {
                showConsentDialog = false
            }
        )
    }

    val enabledCount = RuleRegistry.allRules.count { ruleStates[it.prefKey] ?: true }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(11.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_shield_tile),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.app_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(2.dp))

            // Main Service Status Banner (with Pause/Resume + Accessibility quick jump)
            StatusBanner(
                isServiceEnabled = isServiceActive,
                isProtectionPaused = isProtectionPaused,
                isWithinSchedule = isWithinSchedule,
                onEnableServiceClick = ::launchAccessibilitySettingsWithConsent,
                onTogglePauseClick = {
                    val nextPaused = !isProtectionPaused
                    prefsManager.setProtectionPaused(nextPaused)
                    isProtectionPaused = nextPaused
                    FocusGuardTileService.requestTileUpdate(context)
                },
                onOpenAccessibilitySettingsClick = {
                    BatteryOptimizationUtils.safeStartActivity(
                        context,
                        AccessibilityUtils.getAccessibilitySettingsIntent()
                    )
                }
            )

            // Guided Setup Checklist shown until core permissions are completed
            AnimatedVisibility(
                visible = !isServiceActive || !isBatteryExempt,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                SetupGuideCard(
                    isServiceEnabled = isServiceActive,
                    isBatteryExempt = isBatteryExempt,
                    enabledAppsCount = enabledCount,
                    onAccessibilityClick = ::launchAccessibilitySettingsWithConsent,
                    onBatteryClick = {
                        BatteryOptimizationUtils.openBatteryOptimizationExemption(context)
                    }
                )
            }

            // Restricted Settings Guide (only shown when sideloaded outside app stores)
            AnimatedVisibility(
                visible = !isServiceActive && isSideloaded,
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

            // Daily, All-Time & Per-App Blocks Prevented Stats
            StatsCard(
                dailyBlocksCount = dailyBlocksCount,
                totalBlocksCount = totalBlocksCount,
                rules = RuleRegistry.allRules,
                appBlockCounts = appBlockCounts,
                onResetDailyClick = {
                    prefsManager.resetDailyBlocksCount(LocalDate.now())
                    dailyBlocksCount = 0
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

            // OEM Battery Optimization Hardening Card
            BatteryOptimizationCard(
                isExempt = isBatteryExempt,
                onRequestExemptionClick = {
                    BatteryOptimizationUtils.openBatteryOptimizationExemption(context)
                }
            )

            // Privacy Guarantee Card
            PrivacyGuaranteeCard()

            // Developer Diagnostics in Debug builds; Consumer About Card in Release builds
            if (BuildConfig.DEBUG) {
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
            } else {
                AboutPrivacyCard(
                    onViewDisclosureClick = { showConsentDialog = true }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
