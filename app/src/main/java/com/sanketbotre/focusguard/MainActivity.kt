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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import com.sanketbotre.focusguard.data.ProtectionPolicyResolver
import com.sanketbotre.focusguard.data.StrictLockScope
import com.sanketbotre.focusguard.data.StrictUnlockMethod
import com.sanketbotre.focusguard.rules.RuleRegistry
import com.sanketbotre.focusguard.tile.FocusGuardTileService
import com.sanketbotre.focusguard.ui.components.AboutPrivacyCard
import com.sanketbotre.focusguard.ui.components.AccessibilityConsentDialog
import com.sanketbotre.focusguard.ui.components.AppTogglesCard
import com.sanketbotre.focusguard.ui.components.BatteryOptimizationCard
import com.sanketbotre.focusguard.ui.components.CustomFocusDurationDialog
import com.sanketbotre.focusguard.ui.components.FocusSessionCard
import com.sanketbotre.focusguard.ui.components.MindfulAllowanceCard
import com.sanketbotre.focusguard.ui.components.PauseDurationDialog
import com.sanketbotre.focusguard.ui.components.PrivacyGuaranteeCard
import com.sanketbotre.focusguard.ui.components.RestrictedSettingsCard
import com.sanketbotre.focusguard.ui.components.SetupGuideCard
import com.sanketbotre.focusguard.ui.components.SetupStrictPinDialog
import com.sanketbotre.focusguard.ui.components.StatsCard
import com.sanketbotre.focusguard.ui.components.StatusBanner
import com.sanketbotre.focusguard.ui.components.StrictModeCard
import com.sanketbotre.focusguard.ui.components.StrictModeChallengeDialog
import com.sanketbotre.focusguard.ui.components.StudyScheduleCard
import com.sanketbotre.focusguard.ui.components.WiringStatusCard
import com.sanketbotre.focusguard.ui.theme.FocusGuardTheme
import com.sanketbotre.focusguard.util.AccessibilityUtils
import com.sanketbotre.focusguard.util.BatteryOptimizationUtils
import com.sanketbotre.focusguard.util.InstallSourceUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.Instant
import java.time.ZoneId

private data class PendingStrictAction(
    val description: String,
    val onUnlocked: () -> Unit
)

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

    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val nowDateTime = Instant.ofEpochMilli(nowEpochMs)
        .atZone(ZoneId.systemDefault())
        .toLocalDateTime()
    val todayDate = nowDateTime.toLocalDate()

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
    var pauseState by remember {
        mutableStateOf(prefsManager.getPauseState(nowEpochMs))
    }
    var focusSession by remember {
        mutableStateOf(prefsManager.getFocusSessionState(nowEpochMs))
    }
    var strictConfig by remember {
        mutableStateOf(prefsManager.getStrictModeConfig())
    }
    var dailyAllowance by remember {
        mutableStateOf(prefsManager.getDailyAllowanceState(todayDate))
    }
    var studySchedule by remember {
        mutableStateOf(prefsManager.getStudySchedule())
    }
    var dailyBlocksCount by remember {
        mutableIntStateOf(prefsManager.getDailyBlocksCount(todayDate))
    }
    var totalBlocksCount by remember {
        mutableIntStateOf(prefsManager.getTotalBlocksCount())
    }
    var appBlockCounts by remember {
        mutableStateOf(prefsManager.getAllAppBlockCounts())
    }

    var showConsentDialog by remember { mutableStateOf(false) }
    var showPauseDurationDialog by remember { mutableStateOf(false) }
    var showCustomFocusDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var pendingStrictAction by remember { mutableStateOf<PendingStrictAction?>(null) }

    fun syncUiState() {
        val currentMs = System.currentTimeMillis()
        val currentDate = Instant.ofEpochMilli(currentMs)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()

        nowEpochMs = currentMs
        isServiceActive = AccessibilityUtils.isServiceEnabled(context)
        isBatteryExempt = BatteryOptimizationUtils.isIgnoringBatteryOptimizations(context)
        ruleStates = prefsManager.getAllRuleStates()
        isDryRun = prefsManager.isDryRunMode()
        pauseState = prefsManager.getPauseState(currentMs)
        focusSession = prefsManager.getFocusSessionState(currentMs)
        strictConfig = prefsManager.getStrictModeConfig()
        dailyAllowance = prefsManager.getDailyAllowanceState(currentDate)
        studySchedule = prefsManager.getStudySchedule()
        dailyBlocksCount = prefsManager.getDailyBlocksCount(currentDate)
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

    val effectiveStatus = ProtectionPolicyResolver.resolve(
        pauseState = pauseState,
        focusSession = focusSession,
        studySchedule = studySchedule,
        dailyAllowance = dailyAllowance,
        nowEpochMs = nowEpochMs,
        nowDateTime = nowDateTime
    )
    val isStrictLocked = isServiceActive && strictConfig.isCurrentlyEnforced(effectiveStatus.isBlockingWindowActive)

    fun runWithStrictGuard(
        description: String,
        requiresGuard: Boolean = true,
        action: () -> Unit
    ) {
        if (!requiresGuard || !isStrictLocked) {
            action()
        } else {
            pendingStrictAction = PendingStrictAction(description, action)
        }
    }

    // Live 1s countdown updates while timed pause or Focus Sprint is active
    val hasActiveCountdown = pauseState.isTimed || focusSession.isActive(nowEpochMs)
    LaunchedEffect(hasActiveCountdown, studySchedule.enabled) {
        if (!hasActiveCountdown && !studySchedule.enabled) return@LaunchedEffect
        val intervalMs = if (hasActiveCountdown) 1_000L else 30_000L
        while (isActive) {
            delay(intervalMs)
            val tickMs = System.currentTimeMillis()
            val prevPaused = pauseState.isPaused
            val prevFocusActive = focusSession.untilEpochMs > 0L

            nowEpochMs = tickMs
            val refreshedPause = prefsManager.getPauseState(tickMs)
            val refreshedFocus = prefsManager.getFocusSessionState(tickMs)
            pauseState = refreshedPause
            focusSession = refreshedFocus

            if ((prevPaused && !refreshedPause.isPaused) ||
                (prevFocusActive && refreshedFocus.untilEpochMs == 0L)
            ) {
                FocusGuardTileService.requestTileUpdate(context)
            }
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
            syncUiState()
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
            onDismiss = { showConsentDialog = false }
        )
    }

    if (showPauseDurationDialog) {
        PauseDurationDialog(
            onSelectDurationMinutes = { minutes ->
                showPauseDurationDialog = false
                if (minutes > 0) {
                    prefsManager.pauseForDuration(minutes)
                } else {
                    prefsManager.setProtectionPaused(true)
                }
                syncUiState()
                FocusGuardTileService.requestTileUpdate(context)
            },
            onDismiss = { showPauseDurationDialog = false }
        )
    }

    if (showCustomFocusDialog) {
        CustomFocusDurationDialog(
            onStartMinutes = { minutes ->
                showCustomFocusDialog = false
                prefsManager.startFocusSession(minutes)
                syncUiState()
                FocusGuardTileService.requestTileUpdate(context)
            },
            onDismiss = { showCustomFocusDialog = false }
        )
    }

    if (showPinSetupDialog) {
        SetupStrictPinDialog(
            onSavePin = { pin ->
                showPinSetupDialog = false
                prefsManager.setStrictPin(pin)
                syncUiState()
            },
            onDismiss = { showPinSetupDialog = false }
        )
    }

    val currentStrictAction = pendingStrictAction
    if (currentStrictAction != null) {
        StrictModeChallengeDialog(
            actionDescription = currentStrictAction.description,
            strictConfig = strictConfig,
            onVerifyPin = { pin -> prefsManager.verifyStrictPin(pin) },
            onUnlockConfirmed = {
                pendingStrictAction = null
                currentStrictAction.onUnlocked()
                syncUiState()
                FocusGuardTileService.requestTileUpdate(context)
            },
            onDismiss = { pendingStrictAction = null }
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

            // Main Service Status Banner (Timed Auto-Pause + Deep Focus + Strict Status)
            StatusBanner(
                isServiceEnabled = isServiceActive,
                isProtectionPaused = effectiveStatus.isEffectivelyPaused,
                isWithinSchedule = effectiveStatus.isBlockingWindowActive,
                pauseRemainingMs = effectiveStatus.pauseRemainingMs,
                isFocusSessionActive = effectiveStatus.isFocusSessionActive,
                focusSessionRemainingMs = effectiveStatus.focusSessionRemainingMs,
                remainingAllowanceMs = effectiveStatus.remainingAllowanceMsNow,
                isStrictLocked = isStrictLocked,
                onEnableServiceClick = ::launchAccessibilitySettingsWithConsent,
                onTogglePauseClick = {
                    if (effectiveStatus.isEffectivelyPaused) {
                        prefsManager.resumeProtection()
                        syncUiState()
                        FocusGuardTileService.requestTileUpdate(context)
                    } else {
                        runWithStrictGuard("Pause distraction protection") {
                            showPauseDurationDialog = true
                        }
                    }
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

            // One-Tap Deep Focus Timer (Pomodoro / Focus Sprint)
            FocusSessionCard(
                focusSession = focusSession,
                nowEpochMs = nowEpochMs,
                isServiceActive = isServiceActive,
                isStrictLocked = isStrictLocked,
                onStartSession = { minutes ->
                    prefsManager.startFocusSession(minutes)
                    syncUiState()
                    FocusGuardTileService.requestTileUpdate(context)
                },
                onRequestCustomSession = { showCustomFocusDialog = true },
                onStopSession = {
                    runWithStrictGuard("End Deep Focus session early") {
                        prefsManager.stopFocusSession()
                        syncUiState()
                        FocusGuardTileService.requestTileUpdate(context)
                    }
                }
            )

            // Daily, All-Time & Per-App Blocks Prevented Stats
            StatsCard(
                dailyBlocksCount = dailyBlocksCount,
                totalBlocksCount = totalBlocksCount,
                rules = RuleRegistry.allRules,
                appBlockCounts = appBlockCounts,
                onResetDailyClick = {
                    prefsManager.resetDailyBlocksCount(todayDate)
                    dailyBlocksCount = 0
                }
            )

            // Per-App Toggles Section
            AppTogglesCard(
                rules = RuleRegistry.allRules,
                ruleStates = ruleStates,
                isServiceActive = isServiceActive && !effectiveStatus.isEffectivelyPaused,
                isStrictLocked = isStrictLocked,
                onRuleToggle = { rule, enabled ->
                    runWithStrictGuard(
                        description = "Disable ${rule.appName} blocker",
                        requiresGuard = !enabled
                    ) {
                        prefsManager.setRuleEnabled(rule, enabled)
                        syncUiState()
                        FocusGuardTileService.requestTileUpdate(context)
                    }
                }
            )

            // Daily Mindful Allowance Card
            MindfulAllowanceCard(
                allowanceState = dailyAllowance,
                onSelectLimitMinutes = { newLimit ->
                    val isRelaxingQuota = newLimit > dailyAllowance.dailyLimitMinutes
                    runWithStrictGuard(
                        description = "Increase daily allowance to ${newLimit}m",
                        requiresGuard = isRelaxingQuota
                    ) {
                        prefsManager.setDailyAllowanceLimitMinutes(newLimit)
                        syncUiState()
                    }
                },
                onStrictInFocusSessionChange = { strict ->
                    runWithStrictGuard(
                        description = "Allow daily quota during Deep Focus Timer",
                        requiresGuard = !strict
                    ) {
                        prefsManager.setStrictInFocusSession(strict)
                        syncUiState()
                    }
                },
                onResetUsageToday = {
                    runWithStrictGuard("Reset today's used quota") {
                        prefsManager.resetAllowanceUsage(todayDate)
                        syncUiState()
                    }
                }
            )

            // Strict Mode Anti-Impulse Lock Card
            StrictModeCard(
                strictConfig = strictConfig,
                isCurrentlyLocked = isStrictLocked,
                onToggleEnabled = { enabled ->
                    runWithStrictGuard(
                        description = "Turn off Strict Mode",
                        requiresGuard = !enabled
                    ) {
                        prefsManager.setStrictModeEnabled(enabled)
                        syncUiState()
                        FocusGuardTileService.requestTileUpdate(context)
                    }
                },
                onSelectUnlockMethod = { method ->
                    when (method) {
                        StrictUnlockMethod.WAIT_DELAY -> {
                            runWithStrictGuard(
                                description = "Switch Strict unlock to 15s Wait",
                                requiresGuard = strictConfig.effectiveUnlockMethod() == StrictUnlockMethod.PIN_LOCK
                            ) {
                                prefsManager.setStrictUnlockMethod(StrictUnlockMethod.WAIT_DELAY)
                                syncUiState()
                            }
                        }
                        StrictUnlockMethod.PIN_LOCK -> {
                            if (strictConfig.hasPinConfigured) {
                                prefsManager.setStrictUnlockMethod(StrictUnlockMethod.PIN_LOCK)
                                syncUiState()
                            } else {
                                showPinSetupDialog = true
                            }
                        }
                    }
                },
                onSelectLockScope = { scope ->
                    val isWeakeningScope = scope == StrictLockScope.DURING_ACTIVE_FOCUS &&
                        strictConfig.lockScope == StrictLockScope.ALWAYS
                    runWithStrictGuard(
                        description = "Change Strict lock scope to ${scope.label}",
                        requiresGuard = isWeakeningScope
                    ) {
                        prefsManager.setStrictLockScope(scope)
                        syncUiState()
                        FocusGuardTileService.requestTileUpdate(context)
                    }
                },
                onConfigurePinClick = {
                    runWithStrictGuard("Change Strict Mode PIN") {
                        showPinSetupDialog = true
                    }
                }
            )

            // Study-Hour Schedule Card with Day-of-Week support
            StudyScheduleCard(
                schedule = studySchedule,
                isWithinSchedule = effectiveStatus.isWithinSchedule,
                onScheduleEnabledChange = { enabled ->
                    runWithStrictGuard(
                        description = "Disable Study-Hour Schedule",
                        requiresGuard = !enabled
                    ) {
                        prefsManager.setScheduleEnabled(enabled)
                        syncUiState()
                        FocusGuardTileService.requestTileUpdate(context)
                    }
                },
                onTimesChanged = { start, end ->
                    runWithStrictGuard("Modify Study-Hour Schedule hours") {
                        prefsManager.setScheduleTimes(start, end)
                        syncUiState()
                        FocusGuardTileService.requestTileUpdate(context)
                    }
                },
                onDaysChanged = { nextDays ->
                    val isRemovingDays = !nextDays.containsAll(studySchedule.activeDays)
                    runWithStrictGuard(
                        description = "Remove active days from Study Schedule",
                        requiresGuard = isRemovingDays
                    ) {
                        prefsManager.setScheduleDays(nextDays)
                        syncUiState()
                        FocusGuardTileService.requestTileUpdate(context)
                    }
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
                    enabledPackageCount = if (effectiveStatus.isEffectivelyPaused) 0 else enabledCount,
                    isDryRun = isDryRun,
                    onDryRunToggle = { enabled ->
                        runWithStrictGuard(
                            description = "Enable diagnostic dry-run mode",
                            requiresGuard = enabled
                        ) {
                            prefsManager.setDryRunMode(enabled)
                            syncUiState()
                        }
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
