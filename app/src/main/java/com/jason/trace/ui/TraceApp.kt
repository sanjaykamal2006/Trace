package com.jason.trace.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt as PlatformBiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.jason.trace.MainActivity
import com.jason.trace.core.AppLock
import com.jason.trace.core.BankDetector
import com.jason.trace.core.BudgetAlert
import com.jason.trace.core.BudgetAlerts
import com.jason.trace.core.BudgetStatus
import com.jason.trace.core.Categories
import com.jason.trace.core.CsvExport
import com.jason.trace.core.Direction
import com.jason.trace.core.HomeHeaderStyle
import com.jason.trace.core.Insights
import com.jason.trace.core.ListDensity
import com.jason.trace.core.MerchantMemory
import com.jason.trace.core.MerchantRule
import com.jason.trace.core.MerchantRuleCodec
import com.jason.trace.core.Money
import com.jason.trace.core.MonthSummary
import com.jason.trace.core.MonthlySummary
import com.jason.trace.core.NavBarStyle
import com.jason.trace.core.NotificationParser
import com.jason.trace.core.RowBadgeStyle
import com.jason.trace.core.SmsParser
import com.jason.trace.core.TransactionFilter
import com.jason.trace.core.TxSnapshot
import com.jason.trace.data.TraceDatabase
import com.jason.trace.data.TraceRepository
import com.jason.trace.data.TransactionEntity
import com.jason.trace.data.UnparsedSmsEntity
import com.jason.trace.ocr.ReceiptOcrHelper
import com.jason.trace.sms.ImportResult
import com.jason.trace.sms.SmsHistoryImporter
import com.jason.trace.widget.TraceWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal sealed interface ImportState {
    data class Running(val checked: Int) : ImportState
    data class Done(val result: ImportResult) : ImportState
}

internal enum class Screen { HOME, SUMMARY, SPLITS, ADD, ABOUT, REVIEW }

internal data class SplitPrefill(
    val title: String,
    val amountPaise: Long,
    val category: String
)

private fun TransactionEntity.toSnapshot() = TxSnapshot(
    amountPaise = amountPaise,
    merchant = merchant,
    category = category,
    direction = Direction.fromName(direction),
    timestampMillis = timestampMillis,
    note = note,
    source = source,
    mode = mode
)

private fun TransactionEntity.detectedAccountLabel(): String? =
    BankDetector.detectAccountLabel(sourceSender, sourceBody, accountLast4, mode)

private fun TransactionEntity.isAtmTransaction(): Boolean =
    mode.equals("ATM", ignoreCase = true) || SmsParser.isAtmWithdrawal(sourceBody.lowercase()) ||
        merchant.equals("Atm Cash Withdrawal", ignoreCase = true)

internal suspend fun copyImageToAppStorage(
    context: android.content.Context,
    uri: Uri,
    subDir: String,
    prefix: String
): String? = withContext(Dispatchers.IO) {
    runCatching {
        val dir = java.io.File(context.filesDir, subDir).apply { mkdirs() }
        val dest = java.io.File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")
        val resolver = context.contentResolver
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
        val maxDim = 1600
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
            android.graphics.BitmapFactory.decodeStream(stream, null, opts)
        }
        if (decoded != null) {
            val scale = minOf(1f, maxDim.toFloat() / maxOf(decoded.width, decoded.height))
            val scaled = if (scale < 1f) {
                android.graphics.Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                ).also { if (it !== decoded) decoded.recycle() }
            } else {
                decoded
            }
            dest.outputStream().use { out ->
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, out)
            }
            scaled.recycle()
        } else {
            resolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { out -> input.copyTo(out) }
            } ?: return@withContext null
        }
        Uri.fromFile(dest).toString()
    }.getOrNull()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TraceApp(
    repository: TraceRepository,
    externalRoute: String? = null,
    externalCategory: String? = null,
    externalImageUri: String? = null,
    onConsumeExternalRoute: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val scope = rememberCoroutineScope()
    var screenStack by remember { mutableStateOf(listOf(Screen.HOME)) }
    val screen = screenStack.last()
    var navBarVisible by remember { mutableStateOf(true) }
    var editing by remember { mutableStateOf<TransactionEntity?>(null) }
    var reviewPrefill by remember { mutableStateOf<UnparsedSmsEntity?>(null) }
    var preselectedCategory by remember { mutableStateOf<String?>(null) }
    var pendingScanImageUri by remember { mutableStateOf<String?>(null) }
    var autoLaunchScanner by remember { mutableStateOf(false) }
    var splitPrefill by remember { mutableStateOf<SplitPrefill?>(null) }
    var onboardingDone by remember { mutableStateOf<Boolean?>(null) }
    var showOnboardingGuide by remember { mutableStateOf(false) }
    var smsBlockedHint by remember { mutableStateOf(false) }
    var restrictedGuideFeature by remember { mutableStateOf<String?>(null) }
    var locked by remember { mutableStateOf<Boolean?>(null) }
    var lockError by remember { mutableStateOf<String?>(null) }
    var backgroundedAt by remember { mutableStateOf<Long?>(null) }
    var importState by remember { mutableStateOf<ImportState?>(null) }

    val pendingReview by repository.pendingReview.collectAsState(initial = emptyList())
    val autoTrackingText by repository
        .observeSetting(TraceDatabase.KEY_AUTO_TRACKING)
        .collectAsState(initial = null)
    val appLockText by repository
        .observeSetting(TraceDatabase.KEY_APP_LOCK)
        .collectAsState(initial = null)
    val appLockEnabled = appLockText == "true"

    LaunchedEffect(Unit) {
        val done = repository.isOnboardingDone()
        onboardingDone = done
        locked = AppLock.lockOnColdStart(repository.isAppLockEnabled(), done)
        withContext(Dispatchers.IO) {
            runCatching {
                repository.cleanupPromoAndActivationRows()
                repository.cleanupExactDuplicates()
                TraceWidgetProvider.refreshAll(context.applicationContext)
            }
        }
    }

    fun selectRootTab(tab: Screen) {
        navBarVisible = true
        editing = null
        reviewPrefill = null
        preselectedCategory = null
        pendingScanImageUri = null
        autoLaunchScanner = false
        splitPrefill = null
        screenStack = if (tab == Screen.HOME) listOf(Screen.HOME) else listOf(Screen.HOME, tab)
    }

    fun pushScreen(next: Screen) {
        navBarVisible = true
        if (screenStack.lastOrNull() != next) {
            screenStack = screenStack + next
        }
    }

    fun popScreen() {
        navBarVisible = true
        val leaving = screenStack.lastOrNull()
        when (leaving) {
            Screen.ADD -> {
                editing = null
                reviewPrefill = null
                preselectedCategory = null
                pendingScanImageUri = null
                autoLaunchScanner = false
            }
            Screen.SPLITS -> splitPrefill = null
            else -> {
                editing = null
                reviewPrefill = null
                preselectedCategory = null
                pendingScanImageUri = null
                autoLaunchScanner = false
                splitPrefill = null
            }
        }
        if (screenStack.size > 1) {
            screenStack = screenStack.dropLast(1)
        }
    }

    LaunchedEffect(externalRoute, externalCategory, externalImageUri, onboardingDone, locked) {
        if (externalRoute != null && onboardingDone == true && locked == false) {
            when (externalRoute) {
                MainActivity.ROUTE_ADD_EXPENSE -> {
                    editing = null
                    reviewPrefill = null
                    preselectedCategory = externalCategory
                    pendingScanImageUri = null
                    autoLaunchScanner = false
                    pushScreen(Screen.ADD)
                }
                MainActivity.ROUTE_SCAN_RECEIPT -> {
                    editing = null
                    reviewPrefill = null
                    preselectedCategory = null
                    pendingScanImageUri = externalImageUri
                    autoLaunchScanner = externalImageUri == null
                    pushScreen(Screen.ADD)
                }
                MainActivity.ROUTE_SUMMARY -> selectRootTab(Screen.SUMMARY)
                MainActivity.ROUTE_SPLITS -> pushScreen(Screen.SPLITS)
            }
            onConsumeExternalRoute()
        }
    }

    val pinFallbackLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            locked = false
            lockError = null
        } else {
            lockError = "Authentication cancelled"
        }
    }

    BackHandler(enabled = showOnboardingGuide || screenStack.size > 1) {
        if (showOnboardingGuide) {
            showOnboardingGuide = false
        } else {
            popScreen()
        }
    }

    fun authenticate(title: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        val act = activity ?: return
        val executor = ContextCompat.getMainExecutor(act)
        if (Build.VERSION.SDK_INT >= 30) {
            val bm = act.getSystemService(BiometricManager::class.java)
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            val canAuth = bm.canAuthenticate(authenticators)
            if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
                onError("Set a fingerprint or screen lock in phone settings first")
                return
            }
            val prompt = PlatformBiometricPrompt.Builder(act)
                .setTitle(title)
                .setAllowedAuthenticators(authenticators)
                .build()
            prompt.authenticate(
                CancellationSignal(),
                executor,
                object : PlatformBiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: PlatformBiometricPrompt.AuthenticationResult?
                    ) = onSuccess()

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        onError(errString?.toString() ?: "Authentication cancelled")
                    }
                }
            )
        } else {
            @Suppress("DEPRECATION")
            val km = act.getSystemService(android.content.Context.KEYGUARD_SERVICE)
                as android.app.KeyguardManager
            @Suppress("DEPRECATION")
            val intent = km.createConfirmDeviceCredentialIntent(title, null)
            if (intent == null) {
                onError("Set a screen lock in phone settings first")
            } else {
                pinFallbackLauncher.launch(intent)
            }
        }
    }

    fun unlock() {
        authenticate(
            "Unlock Trace",
            onSuccess = { locked = false; lockError = null },
            onError = { lockError = it }
        )
    }

    val lockEnabledNow by rememberUpdatedState(appLockEnabled)
    val onboardingNow by rememberUpdatedState(onboardingDone == true)
    DisposableEffect(activity) {
        val act = activity ?: return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP ->
                    backgroundedAt = System.currentTimeMillis()
                Lifecycle.Event.ON_START -> {
                    if (AppLock.shouldRelock(
                            lockEnabledNow, onboardingNow,
                            backgroundedAt, System.currentTimeMillis()
                        )
                    ) {
                        locked = true
                    }
                    backgroundedAt = null
                }
                else -> {}
            }
        }
        act.lifecycle.addObserver(observer)
        onDispose { act.lifecycle.removeObserver(observer) }
    }

    fun toggleAppLock(enable: Boolean) {
        if (enable && !hasScreenLock(context)) {
            Toast.makeText(
                context,
                "Set a fingerprint or screen lock on this phone first",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        authenticate(
            if (enable) "Turn on app lock" else "Turn off app lock",
            onSuccess = {
                scope.launch { repository.setAppLockEnabled(enable) }
                Toast.makeText(
                    context,
                    if (enable) "App lock on" else "App lock off",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onError = {
                Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            }
        )
    }

    val runImport: () -> Unit = {
        if (importState !is ImportState.Running) {
            scope.launch {
                importState = ImportState.Running(0)
                val result = SmsHistoryImporter.importFromInbox(context, repository) { checked ->
                    importState = ImportState.Running(checked)
                }
                importState = ImportState.Done(result)
            }
        }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.RECEIVE_SMS] == true &&
            result[Manifest.permission.READ_SMS] == true
        scope.launch {
            repository.setAutoTrackingEnabled(granted)
            if (granted) {
                smsBlockedHint = false
                restrictedGuideFeature = null
                runImport()
            } else {
                smsBlockedHint = true
                restrictedGuideFeature = "SMS auto-tracking"
            }
        }
    }

    fun requestSmsPermission() {
        smsPermissionLauncher.launch(
            arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)
        )
    }

    fun finishOnboarding(budgetPaise: Long?, smsGranted: Boolean) {
        scope.launch {
            repository.setOnboardingDone()
            repository.setAutoTrackingEnabled(smsGranted)
            if (budgetPaise != null && budgetPaise > 0L) {
                repository.setMonthlyBudgetPaise(budgetPaise)
            }
            if (smsGranted && !repository.hasImportedHistory()) {
                runImport()
            }
            onboardingDone = true
            showOnboardingGuide = false
        }
    }

    fun openAdd() {
        editing = null
        reviewPrefill = null
        pushScreen(Screen.ADD)
    }

    val nowMonthCal = remember { Calendar.getInstance() }
    val defaultHomeYm = remember(nowMonthCal) {
        TransactionFilter.YearMonthKey(
            nowMonthCal.get(Calendar.YEAR),
            nowMonthCal.get(Calendar.MONTH) + 1
        )
    }
    var homeSelectedMonth by remember { mutableStateOf<TransactionFilter.YearMonthKey?>(defaultHomeYm) }
    var showHomeMonthSheet by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val homeListState = rememberLazyListState()
    val splitsListState = rememberLazyListState()
    val homeFabExpanded by remember {
        derivedStateOf {
            homeListState.firstVisibleItemIndex == 0 &&
                homeListState.firstVisibleItemScrollOffset < 80
        }
    }
    val splitsFabExpanded by remember {
        derivedStateOf {
            splitsListState.firstVisibleItemIndex == 0 &&
                splitsListState.firstVisibleItemScrollOffset < 80
        }
    }
    var showSplitBuilderSheet by remember { mutableStateOf(false) }
    var summaryExportAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val navScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -8f) navBarVisible = false
                else if (available.y > 8f) navBarVisible = true
                return Offset.Zero
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val done = onboardingDone
        when {
            done == null || locked == null -> Unit
            locked == true -> {
                LockScreen(error = lockError, onUnlock = ::unlock)
                LaunchedEffect(Unit) { unlock() }
            }
            !done || showOnboardingGuide -> {
                OnboardingScreen(
                    repository = repository,
                    smsBlockedHint = smsBlockedHint,
                    onDismissSmsBlockedHint = { smsBlockedHint = false },
                    onRequestSmsPermission = ::requestSmsPermission,
                    onOpenRestrictedGuide = { feature -> restrictedGuideFeature = feature },
                    onFinish = ::finishOnboarding,
                    isReplay = showOnboardingGuide && done
                )
            }
            else -> {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            navigationIcon = {
                                if (screen == Screen.ADD || screen == Screen.REVIEW || screen == Screen.SPLITS) {
                                    IconButton(onClick = ::popScreen) {
                                        TraceVectorIcon(
                                            kind = if (screen == Screen.ADD) TraceIconKind.CLOSE else TraceIconKind.BACK,
                                            size = 24.dp
                                        )
                                    }
                                }
                            },
                            title = {
                                val isDetailScreen = screen == Screen.ADD || screen == Screen.REVIEW || screen == Screen.SPLITS
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        when (screen) {
                                            Screen.ADD -> if (editing == null) "Add expense" else "Edit expense"
                                            Screen.REVIEW -> "Review queue"
                                            Screen.SPLITS -> "Split a bill"
                                            else -> "Trace"
                                        },
                                        style = if (isDetailScreen) {
                                            MaterialTheme.typography.titleLarge
                                        } else {
                                            MaterialTheme.typography.headlineMedium
                                        }
                                    )
                                    if (!isDetailScreen) {
                                        Text(
                                            ".",
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = LocalTraceBrandDotColor.current
                                        )
                                    }
                                }
                            },
                            actions = {
                                if (screen == Screen.HOME) {
                                    val homeMonthLabel = remember(homeSelectedMonth) {
                                        homeSelectedMonth?.let { ym ->
                                            val c = Calendar.getInstance().apply { set(ym.year, ym.month - 1, 1) }
                                            SimpleDateFormat("MMM yyyy", Locale.ENGLISH).format(c.time)
                                        } ?: "All months"
                                    }
                                    Surface(
                                        onClick = { showHomeMonthSheet = true },
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.padding(end = 8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                homeMonthLabel,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                            TraceVectorIcon(kind = TraceIconKind.CHEVRON_DOWN, size = 16.dp)
                                        }
                                    }
                                }
                                if (screen == Screen.HOME && pendingReview.isNotEmpty()) {
                                    IconButton(onClick = { pushScreen(Screen.REVIEW) }) {
                                        BadgedBox(
                                            badge = {
                                                Badge {
                                                    Text(pendingReview.size.toString())
                                                }
                                            }
                                        ) {
                                            TraceVectorIcon(kind = TraceIconKind.REVIEW, size = 24.dp)
                                        }
                                    }
                                }
                                if (screen == Screen.SUMMARY && summaryExportAction != null) {
                                    IconButton(
                                        onClick = { summaryExportAction?.invoke() }
                                    ) {
                                        TraceVectorIcon(kind = TraceIconKind.DOWNLOAD, size = 24.dp)
                                    }
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    val screenSpatial = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
                    val screenEffects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
                    val layoutCfg = LocalTraceLayout.current
                    val haptics = LocalTraceHaptics.current
                    val effectiveNavVisible = !layoutCfg.navAutoHide || navBarVisible
                    val showRootNav = screen == Screen.HOME || screen == Screen.SUMMARY || screen == Screen.ABOUT
                    val rootTabs = remember { listOf(Screen.HOME, Screen.SUMMARY, Screen.ABOUT) }
                    val pagerState = rememberPagerState(initialPage = 0) { rootTabs.size }
                    val rootIndex = rootTabs.indexOf(screen)
                    LaunchedEffect(rootIndex) {
                        if (rootIndex >= 0 && pagerState.currentPage != rootIndex) {
                            pagerState.animateScrollToPage(rootIndex)
                        }
                    }
                    LaunchedEffect(pagerState, showRootNav) {
                        if (!showRootNav) return@LaunchedEffect
                        snapshotFlow { pagerState.settledPage }
                            .collect { pageIdx ->
                                val tab = rootTabs[pageIdx]
                                val cur = screenStack.lastOrNull()
                                if (cur in rootTabs && cur != tab) {
                                    haptics.perform(TraceHapticKind.TAB)
                                    selectRootTab(tab)
                                }
                            }
                    }
                    val fabBottomOffset by animateDpAsState(
                        targetValue = when {
                            !showRootNav || !effectiveNavVisible -> 16.dp
                            layoutCfg.navBarStyle == NavBarStyle.COMPACT -> 88.dp
                            else -> 104.dp
                        },
                        label = "fabOffset"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = innerPadding.calculateTopPadding())
                            .nestedScroll(navScrollConnection)
                    ) {
                        AnimatedContent(
                            targetState = if (showRootNav) Screen.HOME else screen,
                            modifier = Modifier.fillMaxSize(),
                            transitionSpec = {
                                (fadeIn(screenEffects) + slideInHorizontally(screenSpatial) { it / 16 })
                                    .togetherWith(fadeOut(screenEffects) + slideOutHorizontally(screenSpatial) { -it / 16 })
                            },
                            label = "screenTransition"
                        ) { layerScreen ->
                            if (layerScreen == Screen.HOME) {
                                HorizontalPager(
                                    state = pagerState,
                                    userScrollEnabled = showRootNav && layoutCfg.swipeTabsEnabled,
                                    beyondViewportPageCount = 0,
                                    modifier = Modifier.fillMaxSize()
                                ) { page ->
                                    when (rootTabs[page]) {
                                        Screen.HOME -> HomeScreen(
                                            repository = repository,
                                            listState = homeListState,
                                            selectedMonth = homeSelectedMonth,
                                            showMonthSheet = showHomeMonthSheet,
                                            onDismissMonthSheet = { showHomeMonthSheet = false },
                                            onSelectMonth = { homeSelectedMonth = it },
                                            pendingReviewItems = pendingReview,
                                            autoTrackingEnabled = autoTrackingText == "true",
                                            onOpenReview = { pushScreen(Screen.REVIEW) },
                                            onEnableAutoTracking = ::requestSmsPermission,
                                            onOpenGuide = { showOnboardingGuide = true },
                                            onAdd = ::openAdd,
                                            onEdit = { editing = it; reviewPrefill = null; pushScreen(Screen.ADD) },
                                            onSplitTransaction = { tx ->
                                                splitPrefill = SplitPrefill(
                                                    title = tx.merchant.takeIf { it.isNotBlank() && !MerchantMemory.isSentinel(it) } ?: "Shared bill",
                                                    amountPaise = tx.amountPaise,
                                                    category = tx.category
                                                )
                                                showSplitBuilderSheet = true
                                                pushScreen(Screen.SPLITS)
                                            },
                                            onDeleteTransaction = { deleted ->
                                                scope.launch {
                                                    repository.deleteTransaction(deleted)
                                                    val result = snackbarHostState.showSnackbar(
                                                        message = "Deleted ${deleted.merchant.ifBlank { "entry" }}",
                                                        actionLabel = "Undo",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                    if (result == SnackbarResult.ActionPerformed) {
                                                        repository.addTransaction(deleted)
                                                    } else {
                                                        repository.deleteMergedChildren(deleted.id, deleted.receiptUri)
                                                    }
                                                }
                                            }
                                        )
                                        Screen.SUMMARY -> SummaryScreen(
                                            repository = repository,
                                            onBindExportAction = { summaryExportAction = it }
                                        )
                                        Screen.ABOUT -> AboutScreen(
                                            repository = repository,
                                            autoTrackingEnabled = autoTrackingText?.toBooleanStrictOrNull(),
                                            pendingReviewCount = pendingReview.size,
                                            importState = importState,
                                            smsBlockedHint = smsBlockedHint,
                                            onEnableAutoTracking = ::requestSmsPermission,
                                            onImportSms = runImport,
                                            onOpenReview = { pushScreen(Screen.REVIEW) },
                                            onOpenSplits = { pushScreen(Screen.SPLITS) },
                                            onOpenRestrictedGuide = { feature -> restrictedGuideFeature = feature },
                                            onOpenGuide = { showOnboardingGuide = true },
                                            appLockEnabled = appLockEnabled,
                                            onToggleAppLock = ::toggleAppLock
                                        )
                                        else -> Unit
                                    }
                                }
                            } else {
                                when (layerScreen) {
                                    Screen.SPLITS -> SplitsScreen(
                                        repository = repository,
                                        listState = splitsListState,
                                        showCreateSheet = showSplitBuilderSheet,
                                        prefill = splitPrefill,
                                        onConsumePrefill = { splitPrefill = null },
                                        onDismissCreateSheet = { showSplitBuilderSheet = false },
                                        onOpenCreateSheet = { showSplitBuilderSheet = true }
                                    )
                                    Screen.ADD -> AddEditScreen(
                                        repository = repository,
                                        existing = editing,
                                        reviewPrefill = reviewPrefill,
                                        preselectedCategory = preselectedCategory,
                                        externalImageUri = pendingScanImageUri,
                                        autoLaunchScanner = autoLaunchScanner,
                                        onConsumeScannerRequest = {
                                            pendingScanImageUri = null
                                            autoLaunchScanner = false
                                        },
                                        onSaved = reviewPrefill?.let { item ->
                                            {
                                                scope.launch { repository.markUnparsedAdded(item.id) }
                                                reviewPrefill = null
                                            }
                                        },
                                        onDeleted = { deleted ->
                                            scope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = "Deleted ${deleted.merchant}",
                                                    actionLabel = "Undo",
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    repository.addTransaction(deleted)
                                                } else {
                                                    repository.deleteMergedChildren(deleted.id, deleted.receiptUri)
                                                }
                                            }
                                        },
                                        onSplitTransaction = { tx ->
                                            splitPrefill = SplitPrefill(
                                                title = tx.merchant.takeIf { it.isNotBlank() && it != "(unknown)" } ?: "Shared bill",
                                                amountPaise = tx.amountPaise,
                                                category = tx.category
                                            )
                                            showSplitBuilderSheet = true
                                            pushScreen(Screen.SPLITS)
                                        },
                                        onDone = ::popScreen
                                    )
                                    Screen.REVIEW -> ReviewScreen(
                                        repository = repository,
                                        onAddManually = { item ->
                                            editing = null
                                            reviewPrefill = item
                                            pushScreen(Screen.ADD)
                                        },
                                        onBack = ::popScreen
                                    )
                                    else -> Unit
                                }
                            }
                        }

                        if (screen == Screen.HOME) {
                            FloatingActionButton(
                                onClick = {
                                    haptics.perform(TraceHapticKind.CONFIRM)
                                    openAdd()
                                },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .navigationBarsPadding()
                                    .padding(end = 16.dp, bottom = fabBottomOffset)
                            ) {
                                TraceVectorIcon(kind = TraceIconKind.ADD, size = 24.dp)
                            }
                        } else if (screen == Screen.SPLITS) {
                            ExtendedFloatingActionButton(
                                onClick = {
                                    haptics.perform(TraceHapticKind.CONFIRM)
                                    showSplitBuilderSheet = true
                                },
                                expanded = splitsFabExpanded,
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                icon = { TraceVectorIcon(kind = TraceIconKind.ADD, size = 24.dp) },
                                text = { Text("Split a bill", fontWeight = FontWeight.Bold) },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .navigationBarsPadding()
                                    .padding(end = 16.dp, bottom = 16.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = showRootNav && effectiveNavVisible,
                            enter = fadeIn(screenEffects) + slideInVertically(screenSpatial) { it + 48 },
                            exit = fadeOut(screenEffects) + slideOutVertically(screenSpatial) { it + 48 },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 16.dp)
                        ) {
                            FloatingPillNavBar(
                                current = screen,
                                style = layoutCfg.navBarStyle,
                                onSelect = ::selectRootTab
                            )
                        }
                    }
                }
            }
        }
        restrictedGuideFeature?.let { feature ->
            RestrictedSettingsSheet(
                featureName = feature,
                onOpenAppInfo = { openAppInfoSettings(context) },
                onRetry = {
                    val f = restrictedGuideFeature
                    restrictedGuideFeature = null
                    if (f?.contains("SMS", ignoreCase = true) == true) {
                        requestSmsPermission()
                    } else {
                        openNotificationListenerSettings(context)
                    }
                },
                onDismiss = { restrictedGuideFeature = null }
            )
        }
    }
}

@Composable
private fun FloatingPillNavBar(
    current: Screen,
    style: NavBarStyle,
    onSelect: (Screen) -> Unit
) {
    val tabs = listOf(
        Triple(Screen.HOME, TraceIconKind.HOME, "Home"),
        Triple(Screen.SUMMARY, TraceIconKind.SUMMARY, "Summary"),
        Triple(Screen.ABOUT, TraceIconKind.PROFILE, "Profile")
    )
    val tabWidth = when (style) {
        NavBarStyle.COMPACT -> 56.dp
        NavBarStyle.ROOMY -> 72.dp
        NavBarStyle.LABELED -> 88.dp
    }
    val tabHeight = when (style) {
        NavBarStyle.COMPACT -> 48.dp
        NavBarStyle.ROOMY, NavBarStyle.LABELED -> 56.dp
    }
    val showLabels = style == NavBarStyle.LABELED

    val haptics = LocalTraceHaptics.current
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
        tonalElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { (tab, icon, desc) ->
                val selected = current == tab
                Surface(
                    onClick = {
                        haptics.perform(TraceHapticKind.TAB)
                        onSelect(tab)
                    },
                    shape = RoundedCornerShape(50),
                    color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(width = tabWidth, height = tabHeight)
                        .semantics { contentDescription = desc }
                ) {
                    if (showLabels) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            TraceVectorIcon(
                                kind = icon,
                                size = 24.dp,
                                filled = selected
                            )
                            Text(
                                desc,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            TraceVectorIcon(
                                kind = icon,
                                size = 24.dp,
                                filled = selected
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SectionLabel(
    text: String,
    color: Color = MaterialTheme.colorScheme.primary
) {
    Text(
        text,
        color = color,
        style = MaterialTheme.typography.titleSmall
    )
}

@Composable
internal fun ExportCsvButton(
    transactions: List<TransactionEntity>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val rows = transactions.map { it.toSnapshot() }
            val csv = CsvExport.toCsv(rows)
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    } ?: error("no stream")
                }.isSuccess
            }
            Toast.makeText(
                context,
                if (ok) "Exported ${rows.size} transactions"
                else "Could not save CSV here",
                Toast.LENGTH_LONG
            ).show()
        }
    }
    val launchExport = {
        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        launcher.launch("trace-expenses-$stamp.csv")
    }
    if (modifier == Modifier) {
        ExpressiveQuickActionTile(
            label = "Export",
            onClick = launchExport,
            modifier = Modifier.fillMaxWidth()
        ) {
            TraceVectorIcon(kind = TraceIconKind.EXPORT, size = 24.dp)
        }
    } else {
        ExpressiveTonalPillButton(
            onClick = launchExport,
            modifier = modifier
        ) {
            TraceVectorIcon(kind = TraceIconKind.DOWNLOAD, size = 16.dp)
            Spacer(Modifier.width(8.dp))
            Text("Export CSV (${transactions.size})")
        }
    }
}

private fun dayLabel(millis: Long): String {
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val txCal = Calendar.getInstance().apply { timeInMillis = millis }
    return when {
        txCal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            txCal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "Today"
        txCal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
            txCal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR) -> "Yesterday"
        else -> SimpleDateFormat("d MMMM", Locale.ENGLISH).format(Date(millis))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeScreen(
    repository: TraceRepository,
    listState: LazyListState,
    selectedMonth: TransactionFilter.YearMonthKey?,
    showMonthSheet: Boolean,
    onDismissMonthSheet: () -> Unit,
    onSelectMonth: (TransactionFilter.YearMonthKey?) -> Unit,
    pendingReviewItems: List<UnparsedSmsEntity>,
    autoTrackingEnabled: Boolean,
    onOpenReview: () -> Unit,
    onEnableAutoTracking: () -> Unit,
    onOpenGuide: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (TransactionEntity) -> Unit,
    onSplitTransaction: (TransactionEntity) -> Unit,
    onDeleteTransaction: (TransactionEntity) -> Unit
) {
    val transactions by repository.transactions.collectAsState(initial = emptyList())
    val budgetText by repository.monthlyBudgetPaise.collectAsState(initial = null)
    val excludeAtmText by repository.observeSetting(TraceDatabase.KEY_EXCLUDE_ATM_SPEND)
        .collectAsState(initial = null)
    val merchantRulesRaw by repository.observeSetting(TraceDatabase.KEY_MERCHANT_RULES)
        .collectAsState(initial = null)
    val dismissedRecurringRaw by repository.observeSetting(TraceDatabase.KEY_DISMISSED_RECURRING)
        .collectAsState(initial = null)
    val excludeAtmFromSpend = excludeAtmText == "true"
    val manualRecurring = remember(merchantRulesRaw) {
        MerchantRuleCodec.decode(merchantRulesRaw).filter { it.markRecurring }
            .mapNotNull { it.alias?.ifBlank { null } ?: it.pattern }.toSet()
    }
    val dismissedRecurring = remember(dismissedRecurringRaw) {
        dismissedRecurringRaw?.split("\u001E")?.map { it.trim().lowercase() }?.filter { it.isNotEmpty() }?.toSet().orEmpty()
    }
    val budgetPaise = budgetText?.toLongOrNull()
    val ignoredUnnamedBeforeRaw by repository.observeSetting(TraceDatabase.KEY_IGNORED_UNNAMED_BEFORE_MS)
        .collectAsState(initial = null)
    val ignoredUnnamedIdsRaw by repository.observeSetting(TraceDatabase.KEY_IGNORED_UNNAMED_IDS)
        .collectAsState(initial = null)
    val heroShowSpentRaw by repository.observeSetting(TraceDatabase.KEY_HOME_HERO_SHOW_SPENT)
        .collectAsState(initial = null)
    val showSpentMetric = heroShowSpentRaw == "true"
    val ignoredBeforeMs = ignoredUnnamedBeforeRaw?.toLongOrNull() ?: 0L
    val ignoredIds = remember(ignoredUnnamedIdsRaw) {
        ignoredUnnamedIdsRaw?.split(",")?.mapNotNull { it.trim().toLongOrNull() }?.toSet().orEmpty()
    }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showSubscriptionsSheet by remember { mutableStateOf(false) }
    var quickNamingTxn by remember { mutableStateOf<TransactionEntity?>(null) }
    var quickActionsTxn by remember { mutableStateOf<TransactionEntity?>(null) }
    val homeScope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var datePreset by remember { mutableStateOf(TransactionFilter.DatePreset.ALL) }
    var selectedMode by remember { mutableStateOf<String?>(null) }
    var selectedAccount by remember { mutableStateOf<String?>(null) }
    var minText by remember { mutableStateOf("") }
    var maxText by remember { mutableStateOf("") }
    var showFilters by remember { mutableStateOf(false) }

    val now = Calendar.getInstance()
    val currentYm = TransactionFilter.YearMonthKey(
        now.get(Calendar.YEAR),
        now.get(Calendar.MONTH) + 1
    )
    val snapshots = remember(transactions, excludeAtmFromSpend) {
        transactions.map { tx ->
            val rawSnap = tx.toSnapshot()
            if (excludeAtmFromSpend && tx.isAtmTransaction()) {
                rawSnap.copy(direction = Direction.SELF_TRANSFER)
            } else rawSnap
        }
    }
    val subscriptionRadar = remember(snapshots, manualRecurring, dismissedRecurring) {
        Insights.subscriptionRadar(
            transactions = snapshots,
            nowMillis = System.currentTimeMillis(),
            manualRecurringMerchants = manualRecurring,
            dismissedMerchants = dismissedRecurring
        )
    }
    val monthsAvailable = remember(snapshots, currentYm) {
        val present = TransactionFilter.monthsPresent(snapshots)
        if (currentYm in present || present.isEmpty()) present else listOf(currentYm) + present
    }
    val effectiveMonth = selectedMonth
    val isCurrentSelectedMonth = effectiveMonth == currentYm
    val summary = remember(snapshots, effectiveMonth) {
        if (effectiveMonth != null) {
            val daysElapsed = if (effectiveMonth == currentYm) {
                now.get(Calendar.DAY_OF_MONTH)
            } else {
                Calendar.getInstance().apply {
                    set(effectiveMonth.year, effectiveMonth.month - 1, 1)
                }.getActualMaximum(Calendar.DAY_OF_MONTH)
            }
            MonthlySummary.summarise(
                snapshots,
                year = effectiveMonth.year,
                month = effectiveMonth.month,
                daysElapsed = daysElapsed
            )
        } else {
            val spentAll = snapshots.sumOf { it.spendContributionPaise }
            val byCat = snapshots.groupBy { it.category }.map { (cat, txs) ->
                val net = txs.sumOf { it.spendContributionPaise }
                com.jason.trace.core.CategorySpend(
                    cat, net, if (spentAll > 0) net.toDouble() / spentAll else 0.0
                )
            }.filter { it.netPaise != 0L }.sortedByDescending { it.netPaise }
            val oldest = snapshots.minOfOrNull { it.timestampMillis } ?: System.currentTimeMillis()
            val spanDays = (((System.currentTimeMillis() - oldest) / 86_400_000L) + 1L)
                .toInt().coerceAtLeast(1)
            MonthSummary(
                totalSpentPaise = spentAll,
                transactionCount = snapshots.size,
                averagePerDayPaise = spentAll / spanDays,
                topCategory = byCat.firstOrNull { it.netPaise > 0 },
                byCategory = byCat
            )
        }
    }
    val budgetStatus = BudgetAlerts.evaluate(summary.totalSpentPaise, budgetPaise)
    val trueSafeSummary = remember(budgetPaise, summary.totalSpentPaise, subscriptionRadar, isCurrentSelectedMonth) {
        if (isCurrentSelectedMonth) {
            Insights.trueSafeToSpend(budgetPaise, summary.totalSpentPaise, subscriptionRadar)
        } else null
    }
    val monthFmt = remember { SimpleDateFormat("MMMM yyyy", Locale.ENGLISH) }
    fun formatYm(ym: TransactionFilter.YearMonthKey): String {
        val c = Calendar.getInstance().apply { set(ym.year, ym.month - 1, 1) }
        return monthFmt.format(c.time)
    }
    val periodLabel = effectiveMonth?.let { formatYm(it) } ?: "All months"

    val receivedPaise = remember(snapshots, effectiveMonth) {
        val range = effectiveMonth?.let {
            TransactionFilter.monthBounds(it.year, it.month)
        }
        snapshots.filter { tx ->
            tx.direction == Direction.CREDIT &&
                (range == null || tx.timestampMillis in range.first until range.second)
        }.sumOf { it.amountPaise }
    }

    val presentCategories = remember(snapshots) {
        TransactionFilter.categoriesPresent(snapshots)
    }
    val effectiveCategory = selectedCategory?.takeIf { it in presentCategories }
    val presentModes = remember(snapshots) {
        TransactionFilter.modesPresent(snapshots)
    }
    val effectiveMode = selectedMode?.takeIf { it in presentModes }
    val presentAccounts = remember(transactions) {
        transactions.mapNotNull { it.detectedAccountLabel() }.distinct().sorted()
    }
    val effectiveAccount = selectedAccount?.takeIf { it in presentAccounts }
    val filteredSnapshots = remember(
        snapshots, effectiveMonth, query, effectiveCategory, datePreset,
        effectiveMode, minText, maxText
    ) {
        val (from, to) = when {
            datePreset != TransactionFilter.DatePreset.ALL ->
                TransactionFilter.dateRange(datePreset, System.currentTimeMillis())
            effectiveMonth != null ->
                TransactionFilter.monthBounds(effectiveMonth.year, effectiveMonth.month)
            else -> null to null
        }
        TransactionFilter.filter(
            snapshots, query, effectiveCategory,
            fromMillis = from, toMillis = to,
            minPaise = Money.parseRupeesToPaise(minText),
            maxPaise = Money.parseRupeesToPaise(maxText),
            mode = effectiveMode
        )
    }
    val filtered = remember(transactions, filteredSnapshots, effectiveAccount) {
        val queues = transactions.groupBy { it.toSnapshot() }
            .mapValues { ArrayDeque(it.value) }
        val base = filteredSnapshots.mapNotNull { queues[it]?.removeFirstOrNull() }
        if (effectiveAccount == null) base
        else base.filter { it.detectedAccountLabel() == effectiveAccount }
    }
    val isFiltering = query.isNotBlank() || effectiveCategory != null ||
        datePreset != TransactionFilter.DatePreset.ALL ||
        effectiveMode != null || effectiveAccount != null ||
        minText.isNotBlank() || maxText.isNotBlank()
    val currentMonthStartMillis = remember(currentYm) {
        TransactionFilter.monthBounds(currentYm.year, currentYm.month).first
    }
    val unnamedTransactions = remember(transactions, ignoredBeforeMs, ignoredIds) {
        transactions.filter { tx ->
            MerchantMemory.isSentinel(tx.merchant) &&
                tx.timestampMillis >= ignoredBeforeMs &&
                tx.id !in ignoredIds
        }
    }
    val pastUnnamedCount = remember(unnamedTransactions, currentMonthStartMillis) {
        unnamedTransactions.count { it.timestampMillis < currentMonthStartMillis }
    }
    val pastReviewCount = remember(pendingReviewItems, currentMonthStartMillis) {
        pendingReviewItems.count { it.timestampMillis < currentMonthStartMillis }
    }
    val customCategoryEntities by repository.customCategories
        .collectAsState(initial = emptyList())
    val allCategories = remember(customCategoryEntities) {
        (Categories.builtIn + customCategoryEntities.map { it.name })
            .distinctBy { it.lowercase() }
    }
    val recentNamedMerchants = remember(transactions) {
        transactions
            .asSequence()
            .map { it.merchant.trim() }
            .filter { it.isNotEmpty() && !MerchantMemory.isSentinel(it) }
            .distinctBy { it.lowercase() }
            .take(8)
            .toList()
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item {
            HomeOverviewCard(
                periodLabel = periodLabel,
                spentPaise = summary.totalSpentPaise,
                transactionCount = summary.transactionCount,
                averagePerDayPaise = summary.averagePerDayPaise,
                receivedPaise = receivedPaise,
                budgetPaise = budgetPaise,
                budgetStatus = budgetStatus,
                trueSafe = trueSafeSummary,
                upcomingHike = subscriptionRadar.firstOrNull { it.priceHikePercent != null },
                showDailySafe = isCurrentSelectedMonth,
                showSpentMetric = showSpentMetric,
                onToggleHeroMetric = { next ->
                    homeScope.launch { repository.setHomeHeroShowSpent(next) }
                },
                onOpenSubscriptions = { showSubscriptionsSheet = true },
                onChangeBudget = { showBudgetDialog = true }
            )
            if (unnamedTransactions.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                val onlyPastUnnamed = pastUnnamedCount > 0 && pastUnnamedCount == unnamedTransactions.size
                val alertCopy = when {
                    onlyPastUnnamed -> "$pastUnnamedCount past-month need${if (pastUnnamedCount == 1) "s" else ""} a name"
                    pastUnnamedCount > 0 -> "${unnamedTransactions.size} need a name ($pastUnnamedCount past)"
                    else -> "${unnamedTransactions.size} need${if (unnamedTransactions.size == 1) "s" else ""} a name · Tap to tag"
                }
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { quickNamingTxn = unnamedTransactions.first() }
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                        )
                        Text(
                            text = alertCopy,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = {
                                homeScope.launch {
                                    if (pastUnnamedCount > 0) {
                                        repository.ignoreUnnamedBefore(currentMonthStartMillis)
                                    } else {
                                        repository.ignoreUnnamedTransactionIds(unnamedTransactions.map { it.id })
                                    }
                                }
                            },
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = if (pastUnnamedCount > 0 && !onlyPastUnnamed) "Ignore past" else "Ignore",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
            if (pendingReviewItems.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                val onlyPastReview = pastReviewCount > 0 && pastReviewCount == pendingReviewItems.size
                val reviewCopy = when {
                    onlyPastReview -> "$pastReviewCount past alert${if (pastReviewCount == 1) "" else "s"} need review"
                    pastReviewCount > 0 -> "${pendingReviewItems.size} alerts need review ($pastReviewCount past)"
                    else -> "${pendingReviewItems.size} alert${if (pendingReviewItems.size == 1) "" else "s"} need review"
                }
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onOpenReview() }
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TraceVectorIcon(kind = TraceIconKind.REVIEW, size = 16.dp)
                        Text(
                            reviewCopy,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = {
                                homeScope.launch {
                                    if (pastReviewCount > 0) {
                                        repository.ignorePendingUnparsedBefore(currentMonthStartMillis)
                                    } else {
                                        repository.ignoreAllPendingUnparsed()
                                    }
                                }
                            },
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = if (pastReviewCount > 0 && !onlyPastReview) "Ignore past" else "Ignore",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
            if (transactions.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel("Transactions")
                    if (isFiltering) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                "${filtered.size} of ${transactions.size}",
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else if (monthsAvailable.size > 1) {
                        Text(
                            "$periodLabel (${filtered.size})",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search merchant, note or category") },
                        leadingIcon = {
                            TraceVectorIcon(
                                kind = TraceIconKind.SEARCH,
                                size = 24.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                TextButton(onClick = { query = "" }) { Text("Clear") }
                            }
                        } else null,
                        modifier = Modifier.weight(1f)
                    )
                    val advancedActive = datePreset != TransactionFilter.DatePreset.ALL ||
                        effectiveMode != null || effectiveAccount != null ||
                        minText.isNotBlank() || maxText.isNotBlank()
                    Surface(
                        onClick = { showFilters = !showFilters },
                        shape = CircleShape,
                        color = if (showFilters || advancedActive) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (showFilters || advancedActive) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            TraceVectorIcon(kind = TraceIconKind.FILTER, size = 24.dp)
                            if (advancedActive) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showFilters,
                enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
                exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut()
            ) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SectionLabel("Date range")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(TransactionFilter.DatePreset.entries) { preset ->
                                CategoryChip(
                                    label = preset.label,
                                    color = null,
                                    selected = datePreset == preset
                                ) { datePreset = preset }
                            }
                        }
                        if (presentModes.isNotEmpty()) {
                            SectionLabel("Payment mode")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    CategoryChip(
                                        label = "All apps",
                                        color = null,
                                        selected = effectiveMode == null
                                    ) { selectedMode = null }
                                }
                                items(presentModes) { mode ->
                                    CategoryChip(
                                        label = mode,
                                        color = null,
                                        selected = effectiveMode == mode
                                    ) {
                                        selectedMode =
                                            if (effectiveMode == mode) null else mode
                                    }
                                }
                            }
                        }
                        if (presentAccounts.isNotEmpty()) {
                            SectionLabel("Bank / account")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    CategoryChip(
                                        label = "All accounts",
                                        color = null,
                                        selected = effectiveAccount == null
                                    ) { selectedAccount = null }
                                }
                                items(presentAccounts) { account ->
                                    CategoryChip(
                                        label = account,
                                        color = null,
                                        selected = effectiveAccount == account
                                    ) {
                                        selectedAccount =
                                            if (effectiveAccount == account) null else account
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PixelTonalTextField(
                                value = minText,
                                onValueChange = { minText = it },
                                placeholder = "Min ₹",
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            PixelTonalTextField(
                                value = maxText,
                                onValueChange = { maxText = it },
                                placeholder = "Max ₹",
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (transactions.isNotEmpty() && presentCategories.isNotEmpty()) {
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    item {
                        CategoryChip(
                            label = "All",
                            color = null,
                            selected = effectiveCategory == null
                        ) { selectedCategory = null }
                    }
                    items(presentCategories) { category ->
                        CategoryChip(
                            label = category,
                            color = CategoryColors.forCategory(category),
                            selected = effectiveCategory == category
                        ) {
                            selectedCategory =
                                if (effectiveCategory == category) null else category
                        }
                    }
                }
            }
        }

        if (transactions.isEmpty()) {
            item {
                Spacer(Modifier.height(16.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExpressivePolygonBadge(size = 72.dp, vertices = 8) {
                            TraceVectorIcon(kind = TraceIconKind.ADD, size = 32.dp)
                        }
                        Text(
                            "Nothing here yet",
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "Log an expense manually or turn on auto-tracking to import your bank & UPI alerts.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExpressivePillButton(onClick = onAdd) {
                                Text("Add expense")
                            }
                            if (!autoTrackingEnabled) {
                                ExpressiveTonalPillButton(onClick = onEnableAutoTracking) {
                                    Text("Allow SMS")
                                }
                            }
                        }
                        if (!autoTrackingEnabled) {
                            TextButton(onClick = onOpenGuide) {
                                Text("How Trace works")
                            }
                        }
                    }
                }
            }
        } else if (filtered.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "No matching transactions",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Nothing matched" +
                                (if (query.isNotBlank()) " \"$query\"" else "") +
                                (effectiveCategory?.let { " in $it" } ?: "") + ".",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(16.dp))
                        ExpressiveTonalPillButton(
                            onClick = {
                                query = ""; selectedCategory = null
                                datePreset = TransactionFilter.DatePreset.ALL
                                selectedMode = null; minText = ""; maxText = ""
                            }
                        ) { Text("Clear search and filters") }
                    }
                }
            }
        }

        val grouped = filtered.groupBy { dayLabel(it.timestampMillis) }
        grouped.forEach { (label, dayTxs) ->
            item(key = "day-$label") {
                Spacer(Modifier.height(24.dp))
                Text(
                    label,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
            itemsIndexed(dayTxs, key = { _, tx -> tx.id }) { index, tx ->
                val suppressAlert = tx.timestampMillis < ignoredBeforeMs || tx.id in ignoredIds
                TransactionRow(
                    tx = tx,
                    dayGroupLabel = label,
                    suppressUnknownAlert = suppressAlert,
                    shape = segmentedShape(index, dayTxs.size),
                    modifier = Modifier.animateItem(
                        fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                        placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
                    ),
                    onClick = {
                        if (MerchantMemory.isSentinel(tx.merchant)) {
                            quickNamingTxn = tx
                        } else {
                            onEdit(tx)
                        }
                    },
                    onLongClick = { quickActionsTxn = tx }
                )
            }
        }
    }

    if (showBudgetDialog) {
        BudgetDialog(
            currentPaise = budgetPaise,
            onDismiss = { showBudgetDialog = false },
            onSave = { paise ->
                showBudgetDialog = false
                saveBudget(repository, paise)
            }
        )
    }

    if (showSubscriptionsSheet) {
        SubscriptionsRadarSheet(
            subscriptions = subscriptionRadar,
            dismissedMerchants = dismissedRecurring,
            onDismissItem = { merch ->
                homeScope.launch { repository.setRecurringDismissed(merch, true) }
            },
            onRestoreAll = {
                homeScope.launch {
                    dismissedRecurring.forEach { repository.setRecurringDismissed(it, false) }
                }
            },
            onDismissRequest = { showSubscriptionsSheet = false }
        )
    }

    if (showMonthSheet) {
        PixelBottomSheet(
            onDismissRequest = onDismissMonthSheet,
            title = "Select month",
            subtitle = "Switch months or view all history"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val monthOptions: List<TransactionFilter.YearMonthKey?> = listOf(null) + monthsAvailable
                monthOptions.forEachIndexed { idx, ym ->
                    val selected = selectedMonth == ym
                    val label = ym?.let { formatYm(it) } ?: "All months"
                    val count = remember(snapshots, ym) {
                        if (ym == null) snapshots.size
                        else {
                            val (s, e) = TransactionFilter.monthBounds(ym.year, ym.month)
                            snapshots.count { it.timestampMillis in s until e }
                        }
                    }
                    Surface(
                        onClick = {
                            onSelectMonth(ym)
                            if (ym != null && datePreset != TransactionFilter.DatePreset.ALL) {
                                datePreset = TransactionFilter.DatePreset.ALL
                            }
                            onDismissMonthSheet()
                        },
                        color = if (selected) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer,
                        shape = segmentedShape(idx, monthOptions.size),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "$count entr${if (count == 1) "y" else "ies"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (selected) {
                                    TraceVectorIcon(
                                        kind = TraceIconKind.CHECK,
                                        size = 16.dp,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    quickNamingTxn?.let { target ->
        QuickNameSheet(
            transaction = target,
            recentMerchants = recentNamedMerchants,
            categories = allCategories,
            onDismiss = { quickNamingTxn = null },
            onIgnore = {
                quickNamingTxn = null
                homeScope.launch { repository.ignoreUnnamedTransactionIds(listOf(target.id)) }
            },
            onOpenFullEdit = {
                quickNamingTxn = null
                onEdit(target)
            },
            onSave = { pickedMerchant, pickedCategory, saveRule ->
                val cleanName = Categories.normaliseMerchant(pickedMerchant)
                quickNamingTxn = null
                homeScope.launch {
                    repository.updateTransaction(
                        target.copy(
                            merchant = cleanName,
                            category = pickedCategory,
                            manuallyEdited = true
                        )
                    )
                    repository.rememberMerchantCategory(cleanName, pickedCategory, applyToExisting = false)
                    if (saveRule) {
                        val pattern = Categories.merchantInText(target.sourceBody)?.ifBlank { null } ?: cleanName
                        repository.upsertMerchantRule(
                            MerchantRule(
                                pattern = pattern,
                                alias = cleanName,
                                category = pickedCategory
                            ),
                            applyToHistory = false
                        )
                    }
                }
            }
        )
    }

    quickActionsTxn?.let { target ->
        QuickRowActionsSheet(
            transaction = target,
            onDismiss = { quickActionsTxn = null },
            onEdit = {
                quickActionsTxn = null
                onEdit(target)
            },
            onSplit = {
                quickActionsTxn = null
                onSplitTransaction(target)
            },
            onDelete = {
                quickActionsTxn = null
                onDeleteTransaction(target)
            }
        )
    }
}

@Composable
private fun BudgetMetricPillToggle(
    showSpent: Boolean,
    activeColor: Color,
    activeContentColor: Color,
    onSelectSpent: (Boolean) -> Unit
) {
    val haptics = LocalTraceHaptics.current
    val thumbOffset by animateDpAsState(
        targetValue = if (showSpent) 24.dp else 0.dp,
        animationSpec = spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioNoBouncy
        ),
        label = "budgetMetricPillOffset"
    )
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier
            .width(64.dp)
            .clip(RoundedCornerShape(999.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .offset(y = thumbOffset)
                    .fillMaxWidth()
                    .height(24.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(activeColor)
            )
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            haptics.perform(TraceHapticKind.TICK)
                            onSelectSpent(false)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Left",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (!showSpent) activeContentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            haptics.perform(TraceHapticKind.TICK)
                            onSelectSpent(true)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Spent",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (showSpent) activeContentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeOverviewCard(
    periodLabel: String,
    spentPaise: Long,
    transactionCount: Int,
    averagePerDayPaise: Long,
    receivedPaise: Long,
    budgetPaise: Long?,
    budgetStatus: BudgetStatus,
    trueSafe: Insights.TrueSafeSummary?,
    upcomingHike: Insights.SubscriptionRadarItem?,
    showDailySafe: Boolean,
    showSpentMetric: Boolean,
    onToggleHeroMetric: (Boolean) -> Unit,
    onOpenSubscriptions: () -> Unit,
    onChangeBudget: () -> Unit
) {
    val dark = LocalTraceDarkTheme.current
    val layout = LocalTraceLayout.current
    val cardRadius = layout.shapeStyle.outerRadiusDp.dp
    val warningColor = if (dark) BudgetWarningDark else BudgetWarning
    val warningBg = if (dark) BudgetWarningBgDark else BudgetWarningBg
    val overColor = if (dark) BudgetOverDark else BudgetOver
    val overBg = MaterialTheme.colorScheme.errorContainer
    val overContent = MaterialTheme.colorScheme.onErrorContainer
    val barColor = when {
        budgetStatus.alert == BudgetAlert.OVER -> overColor
        budgetStatus.alert == BudgetAlert.WARNING -> warningColor
        else -> MaterialTheme.colorScheme.primary
    }
    val hasBudget = budgetPaise != null && budgetPaise > 0L && budgetStatus.leftPaise != null
    val left = budgetStatus.leftPaise ?: 0L
    val percent = budgetStatus.percentUsed ?: 0.0
    val percentText = formatPercent(percent)
    val nowCal = Calendar.getInstance()
    val daysInMonth = nowCal.getActualMaximum(Calendar.DAY_OF_MONTH).coerceAtLeast(1)
    val dayOfMonth = nowCal.get(Calendar.DAY_OF_MONTH).coerceIn(1, daysInMonth)
    val daysLeft = (daysInMonth - dayOfMonth + 1).coerceAtLeast(1)
    val paceFraction = dayOfMonth.toDouble() / daysInMonth.toDouble()
    val isPacingHot = hasBudget && showDailySafe && left > 0L &&
        (percent >= 65.0 || (percent / 100.0) > paceFraction + 0.12)
    val activeAccent = when {
        budgetStatus.alert == BudgetAlert.OVER -> overColor
        budgetStatus.alert == BudgetAlert.WARNING || isPacingHot -> warningColor
        else -> MaterialTheme.colorScheme.primary
    }
    val hasUpcomingBills = trueSafe != null && trueSafe.upcomingBillsCount > 0 && trueSafe.upcomingBillsPaise > 0L
    val safePerDayText = if (hasBudget && left > 0L && showDailySafe) {
        if (hasUpcomingBills) {
            val freeOver = trueSafe!!.trueFreeLeftPaise < 0L
            if (freeOver) "${Money.formatPaise(-trueSafe.trueFreeLeftPaise)} short"
            else "${Money.formatPaise(trueSafe.trueDailySafePaise)}/day"
        } else {
            "${Money.formatPaise(left / daysLeft)}/day"
        }
    } else null
    val safeFooterCopy = if (hasBudget && left > 0L && showDailySafe) {
        if (hasUpcomingBills) {
            val freeOver = trueSafe!!.trueFreeLeftPaise < 0L
            if (freeOver) "${Money.formatPaise(-trueSafe.trueFreeLeftPaise)} short after ${Money.formatPaise(trueSafe.upcomingBillsPaise)} bills"
            else "${Money.formatPaise(trueSafe.trueDailySafePaise)}/day safe · after ${Money.formatPaise(trueSafe.upcomingBillsPaise)} bills"
        } else {
            "${Money.formatPaise(left / daysLeft)}/day safe"
        }
    } else null

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        shape = RoundedCornerShape(cardRadius),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = periodLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = activeAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hasBudget && (isPacingHot || budgetStatus.alert != BudgetAlert.NONE)) {
                        Surface(
                            color = if (budgetStatus.alert == BudgetAlert.OVER) overBg else warningBg,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = when {
                                    budgetStatus.alert == BudgetAlert.OVER -> "Over budget"
                                    budgetStatus.alert == BudgetAlert.WARNING -> "$percentText% used"
                                    else -> "Watch pace"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (budgetStatus.alert == BudgetAlert.OVER) overContent else warningColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                ExpressiveTonalPillButton(
                    onClick = onChangeBudget,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (budgetPaise != null && budgetPaise > 0L) "Change budget" else "Set budget",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            val pillActiveColor = if (budgetStatus.alert == BudgetAlert.OVER) overBg else MaterialTheme.colorScheme.primary
            val pillActiveContent = if (budgetStatus.alert == BudgetAlert.OVER) overContent else MaterialTheme.colorScheme.onPrimary

            when (layout.headerStyle) {
                HomeHeaderStyle.RING -> {
                    val ringTrack = MaterialTheme.colorScheme.surfaceContainerHighest
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(96.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val sweepFrac = if (hasBudget) (percent.coerceIn(0.0, 100.0) / 100.0).toFloat() else 0.30f
                            Canvas(Modifier.fillMaxSize()) {
                                val sw = 16.dp.toPx()
                                drawArc(
                                    color = ringTrack,
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = Stroke(width = sw, cap = StrokeCap.Round)
                                )
                                drawArc(
                                    color = if (hasBudget) activeAccent else ringTrack,
                                    startAngle = -90f,
                                    sweepAngle = 360f * sweepFrac,
                                    useCenter = false,
                                    style = Stroke(width = sw, cap = StrokeCap.Round)
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (hasBudget) "$percentText%" else "$transactionCount",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (hasBudget && budgetStatus.alert == BudgetAlert.OVER) overColor
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (hasBudget) "used" else "entries",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = when {
                                    hasBudget && showSpentMetric -> "Spent this month"
                                    hasBudget && left >= 0L -> "Left this month"
                                    hasBudget -> "Over budget by"
                                    else -> "Spent this month"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = activeAccent
                            )
                            Text(
                                text = when {
                                    hasBudget && showSpentMetric -> Money.formatPaise(spentPaise)
                                    hasBudget -> Money.formatPaise(if (left >= 0L) left else -left)
                                    else -> Money.formatPaise(spentPaise)
                                },
                                style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (hasBudget && !showSpentMetric && left < 0L) overColor
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    hasBudget && showSpentMetric -> if (left >= 0L) {
                                        "of ${Money.formatPaise(budgetPaise!!)} · ${Money.formatPaise(left)} left"
                                    } else {
                                        "of ${Money.formatPaise(budgetPaise!!)} · ${Money.formatPaise(-left)} over"
                                    }
                                    hasBudget -> "${Money.formatPaise(spentPaise)} spent of ${Money.formatPaise(budgetPaise!!)}"
                                    else -> "${Money.formatPaise(averagePerDayPaise)}/day avg"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (receivedPaise > 0L || !hasBudget) {
                                Text(
                                    text = if (receivedPaise > 0L) "$transactionCount entries · +${Money.formatPaise(receivedPaise)} in"
                                    else "$transactionCount entr${if (transactionCount == 1) "y" else "ies"}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (hasBudget) {
                            BudgetMetricPillToggle(
                                showSpent = showSpentMetric,
                                activeColor = pillActiveColor,
                                activeContentColor = pillActiveContent,
                                onSelectSpent = onToggleHeroMetric
                            )
                        }
                    }
                    if (safeFooterCopy != null) {
                        Surface(
                            onClick = onOpenSubscriptions,
                            color = when {
                                hasUpcomingBills && (trueSafe?.trueFreeLeftPaise ?: 0L) < 0L -> overBg
                                isPacingHot -> warningBg
                                else -> MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val footColor = when {
                                    hasUpcomingBills && (trueSafe?.trueFreeLeftPaise ?: 0L) < 0L -> overContent
                                    isPacingHot -> warningColor
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                Text(
                                    text = safeFooterCopy,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = footColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "$daysLeft ${if (daysLeft == 1) "day" else "days"} left",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = footColor.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
                HomeHeaderStyle.SPEEDOMETER -> {
                    if (hasBudget) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BudgetGauge(
                                percentUsed = percent,
                                centreText = if (showSpentMetric) {
                                    Money.formatPaise(spentPaise)
                                } else if (left >= 0L) {
                                    Money.formatPaise(left)
                                } else {
                                    "-${Money.formatPaise(-left)}"
                                },
                                subText = if (showSpentMetric) {
                                    "spent of ${Money.formatPaise(budgetPaise!!)}"
                                } else if (left >= 0L) {
                                    "left of ${Money.formatPaise(budgetPaise!!)}"
                                } else {
                                    "over budget"
                                },
                                arcColor = activeAccent,
                                gaugeWidth = 224.dp,
                                gaugeHeight = 120.dp,
                                modifier = Modifier.weight(1f)
                            )
                            BudgetMetricPillToggle(
                                showSpent = showSpentMetric,
                                activeColor = pillActiveColor,
                                activeContentColor = pillActiveContent,
                                onSelectSpent = onToggleHeroMetric
                            )
                        }
                    } else {
                        Text(
                            Money.formatPaise(spentPaise),
                            style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                    Surface(
                        onClick = onOpenSubscriptions,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    hasBudget && showSpentMetric -> if (left >= 0L) {
                                        "${Money.formatPaise(left)} left · $transactionCount txns"
                                    } else {
                                        "${Money.formatPaise(-left)} over · $transactionCount txns"
                                    }
                                    else -> "Spent ${Money.formatPaise(spentPaise)} · $transactionCount txns"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = safePerDayText?.let { "$it safe · ${daysLeft}d" } ?: "${Money.formatPaise(averagePerDayPaise)}/d",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = activeAccent
                            )
                        }
                    }
                }
                HomeHeaderStyle.BENTO -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = when {
                                    hasBudget && showSpentMetric -> "${Money.formatPaise(spentPaise)} spent"
                                    hasBudget && left >= 0L -> "${Money.formatPaise(left)} left"
                                    hasBudget -> "${Money.formatPaise(-left)} over"
                                    else -> Money.formatPaise(spentPaise)
                                },
                                style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (hasBudget && !showSpentMetric && left < 0L) overColor
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    hasBudget && showSpentMetric -> "out of ${Money.formatPaise(budgetPaise!!)}"
                                    hasBudget -> "${Money.formatPaise(spentPaise)} spent of ${Money.formatPaise(budgetPaise!!)}"
                                    else -> "total spent"
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (hasBudget) {
                            BudgetMetricPillToggle(
                                showSpent = showSpentMetric,
                                activeColor = pillActiveColor,
                                activeContentColor = pillActiveContent,
                                onSelectSpent = onToggleHeroMetric
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    if (hasBudget && showSpentMetric) (if (left >= 0L) "Left" else "Over") else "Spent",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    if (hasBudget && showSpentMetric) {
                                        Money.formatPaise(if (left >= 0L) left else -left)
                                    } else {
                                        Money.formatPaise(spentPaise)
                                    },
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (hasBudget && showSpentMetric && left < 0L) overColor
                                    else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    if (receivedPaise > 0L) "$transactionCount txns · +${Money.formatPaise(receivedPaise)}"
                                    else "$transactionCount entr${if (transactionCount == 1) "y" else "ies"}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            onClick = onOpenSubscriptions,
                            color = when {
                                hasBudget && budgetStatus.alert == BudgetAlert.OVER -> overBg
                                isPacingHot -> warningBg
                                else -> MaterialTheme.colorScheme.primaryContainer
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val tileFg = when {
                                    hasBudget && budgetStatus.alert == BudgetAlert.OVER -> overContent
                                    isPacingHot -> warningColor
                                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                                }
                                Text(
                                    text = if (hasBudget) (if (left >= 0L) "Safe pace" else "Over") else "Daily avg",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tileFg.copy(alpha = 0.85f)
                                )
                                Text(
                                    text = when {
                                        safePerDayText != null -> safePerDayText
                                        hasBudget -> "$percentText%"
                                        else -> Money.formatPaise(averagePerDayPaise)
                                    },
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tileFg,
                                    maxLines = 1
                                )
                                Text(
                                    text = if (hasBudget) "$percentText% used · ${daysLeft}d left" else "Per day",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = tileFg.copy(alpha = 0.88f)
                                )
                            }
                        }
                    }
                    if (hasBudget) {
                        ExpressiveWavyProgressBar(
                            progress = (percent.coerceIn(0.0, 100.0) / 100.0).toFloat(),
                            color = activeAccent,
                            height = 16.dp,
                            wavy = budgetStatus.alert != BudgetAlert.NONE || isPacingHot,
                            animateWave = budgetStatus.alert != BudgetAlert.NONE
                        )
                    }
                }
                HomeHeaderStyle.METER -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = when {
                                    hasBudget && showSpentMetric -> "Spent this month · $percentText%"
                                    hasBudget && left >= 0L -> "Left this month · $percentText%"
                                    hasBudget -> "Over budget · $percentText%"
                                    else -> "Spent this month"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = activeAccent
                            )
                            Text(
                                text = when {
                                    hasBudget && showSpentMetric -> Money.formatPaise(spentPaise)
                                    hasBudget -> Money.formatPaise(if (left >= 0L) left else -left)
                                    else -> Money.formatPaise(spentPaise)
                                },
                                style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (hasBudget && !showSpentMetric && left < 0L) overColor
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (hasBudget) {
                            BudgetMetricPillToggle(
                                showSpent = showSpentMetric,
                                activeColor = pillActiveColor,
                                activeContentColor = pillActiveContent,
                                onSelectSpent = onToggleHeroMetric
                            )
                        }
                    }
                    if (hasBudget) {
                        ExpressiveWavyProgressBar(
                            progress = (percent.coerceIn(0.0, 100.0) / 100.0).toFloat(),
                            color = activeAccent,
                            height = 16.dp,
                            wavy = budgetStatus.alert != BudgetAlert.NONE || isPacingHot,
                            animateWave = budgetStatus.alert != BudgetAlert.NONE
                        )
                    }
                    Surface(
                        onClick = onOpenSubscriptions,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    hasBudget && showSpentMetric -> "of ${Money.formatPaise(budgetPaise!!)} · ${if (left >= 0L) "${Money.formatPaise(left)} left" else "${Money.formatPaise(-left)} over"}"
                                    hasBudget -> "${Money.formatPaise(spentPaise)} of ${Money.formatPaise(budgetPaise!!)}"
                                    else -> "$transactionCount entries · ${Money.formatPaise(averagePerDayPaise)}/d"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = safePerDayText?.let { "$it safe · ${daysLeft}d" } ?: "${Money.formatPaise(receivedPaise)} in",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = activeAccent
                            )
                        }
                    }
                }
                HomeHeaderStyle.COMPACT -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = when {
                                    hasBudget && showSpentMetric -> "${Money.formatPaise(spentPaise)} spent"
                                    hasBudget && left >= 0L -> "${Money.formatPaise(left)} left"
                                    hasBudget -> "${Money.formatPaise(-left)} over"
                                    else -> Money.formatPaise(spentPaise)
                                },
                                style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (hasBudget && !showSpentMetric && left < 0L) overColor
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    hasBudget && showSpentMetric -> if (left >= 0L) {
                                        "of ${Money.formatPaise(budgetPaise!!)} · ${Money.formatPaise(left)} left"
                                    } else {
                                        "of ${Money.formatPaise(budgetPaise!!)} · ${Money.formatPaise(-left)} over"
                                    }
                                    hasBudget -> "$percentText% · ${Money.formatPaise(spentPaise)} of ${Money.formatPaise(budgetPaise!!)}"
                                    else -> "$transactionCount txns · ${Money.formatPaise(averagePerDayPaise)}/d"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (hasBudget) {
                            BudgetMetricPillToggle(
                                showSpent = showSpentMetric,
                                activeColor = pillActiveColor,
                                activeContentColor = pillActiveContent,
                                onSelectSpent = onToggleHeroMetric
                            )
                        }
                    }
                    if (hasBudget) {
                        ExpressiveWavyProgressBar(
                            progress = (percent.coerceIn(0.0, 100.0) / 100.0).toFloat(),
                            color = activeAccent,
                            height = 8.dp,
                            wavy = false,
                            animateWave = false
                        )
                    }
                }
            }

            if (hasBudget) {
                if (upcomingHike != null && showDailySafe) {
                    Surface(
                        onClick = onOpenSubscriptions,
                        color = warningBg,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Bill hike: ${upcomingHike.merchant} +${formatPercent(upcomingHike.priceHikePercent ?: 0.0)}% · Tap to view",
                            color = warningColor,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
                if (budgetStatus.alert != BudgetAlert.NONE) {
                    Surface(
                        color = if (budgetStatus.alert == BudgetAlert.OVER) overBg else warningBg,
                        contentColor = if (budgetStatus.alert == BudgetAlert.OVER) overContent else warningColor,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TraceVectorIcon(kind = TraceIconKind.WARNING, size = 16.dp)
                            Text(
                                when (budgetStatus.alert) {
                                    BudgetAlert.WARNING -> "Heads up — $percentText% of budget used."
                                    BudgetAlert.OVER -> "Budget exceeded ($percentText% used)."
                                    BudgetAlert.NONE -> ""
                                },
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            } else {
                Text(
                    "Set a monthly budget to track 80% & 100% alerts.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

internal fun formatPercent(percent: Double): String =
    if (percent % 1.0 == 0.0) percent.toInt().toString()
    else String.format(Locale.US, "%.1f", percent)

@Composable
internal fun CategoryChip(
    label: String,
    color: Color?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val haptics = LocalTraceHaptics.current
    FilterChip(
        selected = selected,
        onClick = {
            haptics.perform(TraceHapticKind.TICK)
            onClick()
        },
        leadingIcon = if (selected) {
            { TraceVectorIcon(kind = TraceIconKind.CHECK, size = 16.dp) }
        } else if (color != null) {
            { Box(Modifier.size(8.dp).clip(CircleShape).background(color)) }
        } else null,
        label = {
            Text(
                label,
                maxLines = 1,
                softWrap = false,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
            )
        },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            labelColor = MaterialTheme.colorScheme.onSurface
        ),
        border = null
    )
}

@Composable
private fun BudgetCard(
    budgetPaise: Long?,
    spentPaise: Long,
    status: BudgetStatus,
    periodTitle: String = "Monthly budget",
    showDailySafe: Boolean = true,
    onChangeBudget: () -> Unit
) {
    val dark = LocalTraceDarkTheme.current
    val cardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val cardText = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val warningColor = if (dark) BudgetWarningDark else BudgetWarning
    val warningBg = if (dark) BudgetWarningBgDark else BudgetWarningBg
    val overColor = if (dark) BudgetOverDark else BudgetOver
    val overBg = MaterialTheme.colorScheme.errorContainer
    val overContent = MaterialTheme.colorScheme.onErrorContainer
    val safeGreen = if (dark) TracePositiveDark else TracePositive
    val safeBg = if (dark) TracePositiveBgDark else TracePositiveBg
    val barColor = when (status.alert) {
        BudgetAlert.NONE -> accent
        BudgetAlert.WARNING -> warningColor
        BudgetAlert.OVER -> overColor
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = cardBg, contentColor = cardText
        ),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel(periodTitle)
                if (budgetPaise != null && budgetPaise > 0L) {
                    TextButton(onClick = onChangeBudget) {
                        Text("Change", fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (budgetPaise == null || budgetPaise <= 0L || status.leftPaise == null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "No budget set yet",
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Set one and Trace will warn you here at 80% and 100%.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(16.dp))
                ExpressivePillButton(
                    onClick = onChangeBudget,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Set monthly budget")
                }
            } else {
                val left = status.leftPaise
                val percent = status.percentUsed ?: 0.0
                val percentText = formatPercent(percent)
                BudgetGauge(
                    percentUsed = percent,
                    centreText = if (left >= 0) Money.formatPaise(left)
                    else Money.formatPaise(-left),
                    subText = if (left >= 0) "left of ${Money.formatPaise(budgetPaise)}"
                    else "over ${Money.formatPaise(budgetPaise)}",
                    arcColor = barColor
                )
                Text(
                    "${Money.formatPaise(spentPaise)} spent · $percentText% used",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                if (left > 0 && showDailySafe) {
                    val nowCal = Calendar.getInstance()
                    val daysInMonth = nowCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                    val daysLeft = (daysInMonth - nowCal.get(Calendar.DAY_OF_MONTH) + 1)
                        .coerceAtLeast(1)
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = safeBg,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            "${Money.formatPaise(left / daysLeft)}/day safe to spend " +
                                "· $daysLeft ${if (daysLeft == 1) "day" else "days"} left",
                            color = safeGreen,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                ExpressiveWavyProgressBar(
                    progress = (percent.coerceIn(0.0, 100.0) / 100.0).toFloat(),
                    color = barColor,
                    height = 16.dp,
                    wavy = status.alert != BudgetAlert.NONE,
                    animateWave = status.alert != BudgetAlert.NONE
                )
                if (status.alert != BudgetAlert.NONE) {
                    Spacer(Modifier.height(16.dp))
                    Surface(
                        color = if (status.alert == BudgetAlert.OVER) overBg else warningBg,
                        contentColor = if (status.alert == BudgetAlert.OVER) overContent else warningColor,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            TraceVectorIcon(kind = TraceIconKind.WARNING, size = 16.dp)
                            Text(
                                when (status.alert) {
                                    BudgetAlert.WARNING ->
                                        "Heads up — you've used $percentText% of this " +
                                            "month's budget."
                                    BudgetAlert.OVER ->
                                        "Budget reached — you're at $percentText% of this " +
                                            "month's budget."
                                    BudgetAlert.NONE -> ""
                                },
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun saveBudget(repository: TraceRepository, paise: Long) {
    kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
        repository.setMonthlyBudgetPaise(paise)
    }
}

@Composable
internal fun BudgetDialog(
    currentPaise: Long?,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit,
    title: String = "Monthly budget",
    subtitle: String = "Set 0 to clear your monthly budget.",
    placeholder: String = "Monthly limit in ₹"
) {
    var text by remember {
        mutableStateOf(currentPaise?.let { Money.paiseToEditableText(it) } ?: "")
    }
    PixelBottomSheet(
        onDismissRequest = onDismiss,
        title = title,
        subtitle = subtitle
    ) {
        PixelTonalTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = placeholder,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (currentPaise != null && currentPaise > 0L) {
                TextButton(onClick = { onSave(0L) }) {
                    Text(
                        "Clear",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Spacer(Modifier.width(8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                ExpressivePillButton(
                    onClick = {
                        val trimmed = text.trim()
                        if (trimmed == "0") {
                            onSave(0L)
                        } else {
                            Money.parseRupeesToPaise(trimmed)?.let(onSave)
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                ) { Text("Save") }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransactionRow(
    tx: TransactionEntity,
    dayGroupLabel: String,
    suppressUnknownAlert: Boolean = false,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val dark = LocalTraceDarkTheme.current
    val direction = Direction.fromName(tx.direction)
    val sign = when (direction) {
        Direction.DEBIT -> "-"
        Direction.CREDIT, Direction.REFUND -> "+"
        Direction.SELF_TRANSFER -> ""
    }
    val positiveColor = if (dark) TracePositiveDark else TracePositive
    val amountColor = when (direction) {
        Direction.CREDIT, Direction.REFUND -> positiveColor
        Direction.SELF_TRANSFER -> MaterialTheme.colorScheme.onSurfaceVariant
        Direction.DEBIT -> MaterialTheme.colorScheme.onSurface
    }
    val datePattern = if (dayGroupLabel == "Today" || dayGroupLabel == "Yesterday") "h:mm a" else "d MMM, h:mm a"
    val date = SimpleDateFormat(datePattern, Locale.ENGLISH).format(Date(tx.timestampMillis))
    val isUnknownSentinel = MerchantMemory.isSentinel(tx.merchant)
    val isUnknown = isUnknownSentinel && !suppressUnknownAlert
    val categoryColor = if (isUnknown) MaterialTheme.colorScheme.error else CategoryColors.forCategory(tx.category)
    val initial = Categories.smartInitial(tx.merchant)

    val layout = LocalTraceLayout.current
    val haptics = LocalTraceHaptics.current
    val compactRow = layout.listDensity == ListDensity.DENSE
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onClick = {
                    haptics.perform(TraceHapticKind.TICK)
                    onClick()
                },
                onLongClick = {
                    haptics.perform(TraceHapticKind.CONFIRM)
                    onLongClick()
                }
            ),
        shape = shape,
        color = if (isUnknown) MaterialTheme.colorScheme.surfaceContainerHigh
        else MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = if (compactRow) 8.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(if (compactRow) 32.dp else 40.dp)
                        .clip(RoundedCornerShape(if (compactRow) 8.dp else 16.dp))
                        .background(
                            if (isUnknown) MaterialTheme.colorScheme.errorContainer
                            else categoryColor.copy(alpha = 0.14f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isUnknown) {
                        TraceVectorIcon(
                            kind = TraceIconKind.HELP_UNKNOWN,
                            size = if (compactRow) 16.dp else 24.dp,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                    } else if (layout.rowBadgeStyle == RowBadgeStyle.ICONS) {
                        TraceVectorIcon(
                            kind = categoryIconKind(tx.category),
                            size = if (compactRow) 16.dp else 24.dp,
                            tint = categoryColor
                        )
                    } else {
                        Text(
                            initial,
                            color = categoryColor,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (compactRow) 14.sp else 16.sp
                        )
                    }
                }
                if (isUnknown) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                    )
                }
            }
            Spacer(Modifier.width(if (compactRow) 8.dp else 16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = when {
                        isUnknown -> "Needs name · Tap to tag"
                        isUnknownSentinel -> "Unnamed"
                        else -> tx.merchant.ifBlank { "Needs name" }
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isUnknown) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val acctLabel = tx.detectedAccountLabel()
                val upiApp = BankDetector.detectPaymentAppName(tx.sourceSender, tx.sourceBody, tx.mode)
                    ?.takeIf { acctLabel == null || !acctLabel.equals(it, ignoreCase = true) }
                val metaParts = buildList {
                    add(tx.category)
                    when (direction) {
                        Direction.REFUND -> add(direction.label)
                        Direction.SELF_TRANSFER -> add("Transfer")
                        Direction.DEBIT, Direction.CREDIT -> Unit
                    }
                    if (acctLabel != null) add(acctLabel)
                    if (upiApp != null) add(upiApp)
                    add(date)
                    if (tx.mergedCount > 0) add("merged ×${tx.mergedCount}")
                    if (tx.manuallyEdited) add("edited")
                }
                Text(
                    metaParts.joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "$sign${Money.formatPaise(tx.amountPaise)}",
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.ExtraBold,
                color = amountColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

// ---------------------------------------------------------------- Monthly summary

@Composable
private fun SummaryScreen(
    repository: TraceRepository,
    onBindExportAction: ((() -> Unit)?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val transactions by repository.transactions.collectAsState(initial = emptyList())
    val customCategories by repository.customCategories.collectAsState(initial = emptyList())
    val latestTx by rememberUpdatedState(transactions)
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val rows = latestTx.map { it.toSnapshot() }
            val csv = CsvExport.toCsv(rows)
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    } ?: error("no stream")
                }.isSuccess
            }
            Toast.makeText(
                context,
                if (ok) "Exported ${rows.size} transactions" else "Could not save CSV here",
                Toast.LENGTH_LONG
            ).show()
        }
    }
    DisposableEffect(exportLauncher) {
        onBindExportAction {
            val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            exportLauncher.launch("trace-expenses-$stamp.csv")
        }
        onDispose { onBindExportAction(null) }
    }

    var editingBudgetCategory by remember { mutableStateOf<String?>(null) }
    var showManageBudgetsSheet by remember { mutableStateOf(false) }
    var showSubscriptionsSheet by remember { mutableStateOf(false) }
    var selectedTrendMonths by remember { mutableStateOf(6) }
    var monthOffset by remember { mutableStateOf(0) }
    val excludeAtmText by repository.observeSetting(TraceDatabase.KEY_EXCLUDE_ATM_SPEND)
        .collectAsState(initial = null)
    val merchantRulesRaw by repository.observeSetting(TraceDatabase.KEY_MERCHANT_RULES)
        .collectAsState(initial = null)
    val dismissedRecurringRaw by repository.observeSetting(TraceDatabase.KEY_DISMISSED_RECURRING)
        .collectAsState(initial = null)
    val excludeAtmFromSpend = excludeAtmText == "true"
    val manualRecurring = remember(merchantRulesRaw) {
        MerchantRuleCodec.decode(merchantRulesRaw).filter { it.markRecurring }
            .mapNotNull { it.alias?.ifBlank { null } ?: it.pattern }.toSet()
    }
    val dismissedRecurring = remember(dismissedRecurringRaw) {
        dismissedRecurringRaw?.split("\u001E")?.map { it.trim().lowercase() }?.filter { it.isNotEmpty() }?.toSet().orEmpty()
    }
    val cal = remember(monthOffset) {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, monthOffset)
        }
    }
    val targetYear = cal.get(Calendar.YEAR)
    val targetMonth = cal.get(Calendar.MONTH) + 1
    val daysElapsed = if (monthOffset == 0) {
        Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
    } else {
        cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
    val snapshots = remember(transactions, excludeAtmFromSpend) {
        transactions.map { tx ->
            val rawSnap = tx.toSnapshot()
            if (excludeAtmFromSpend && tx.isAtmTransaction()) {
                rawSnap.copy(direction = Direction.SELF_TRANSFER)
            } else rawSnap
        }
    }
    val trendPoints = remember(snapshots, selectedTrendMonths, targetYear, targetMonth) {
        Insights.multiMonthTrend(snapshots, selectedTrendMonths, targetYear, targetMonth)
    }
    val subscriptionRadar = remember(snapshots, manualRecurring, dismissedRecurring) {
        Insights.subscriptionRadar(
            transactions = snapshots,
            manualRecurringMerchants = manualRecurring,
            dismissedMerchants = dismissedRecurring
        )
    }
    val summary: MonthSummary = remember(snapshots, targetYear, targetMonth, daysElapsed) {
        MonthlySummary.summarise(
            snapshots,
            year = targetYear,
            month = targetMonth,
            daysElapsed = daysElapsed
        )
    }
    val monthName = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(cal.time)
    val maxNet = summary.byCategory.maxOfOrNull { it.netPaise } ?: 0L
    val daily = remember(transactions, targetYear, targetMonth) {
        dailySpendForMonth(transactions, targetYear, targetMonth)
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    monthName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { monthOffset -= 1 },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        TraceVectorIcon(kind = TraceIconKind.BACK, size = 16.dp)
                    }
                }
                Surface(
                    onClick = { if (monthOffset < 0) monthOffset += 1 },
                    enabled = monthOffset < 0,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                        alpha = if (monthOffset < 0) 1f else 0.45f
                    ),
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        TraceVectorIcon(kind = TraceIconKind.CHEVRON_RIGHT, size = 16.dp)
                    }
                }
            }
        }
        Text(
            Money.formatPaise(summary.totalSpentPaise),
            style = MaterialTheme.typography.displayLarge
        )
        Text(
            if (monthOffset == 0) "net spent so far this month" else "net spent in $monthName",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard(
                label = "Transactions",
                value = summary.transactionCount.toString(),
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Average / day",
                value = Money.formatPaise(summary.averagePerDayPaise),
                modifier = Modifier.weight(1f)
            )
        }
        StatCard(
            label = "Top category",
            value = summary.topCategory?.let {
                "${it.category} · ${Money.formatPaise(it.netPaise)}"
            } ?: "—",
            modifier = Modifier.fillMaxWidth()
        )

        CategoryDonutCard(summary.byCategory, summary.totalSpentPaise)
        DailySpendBarsCard(
            dailyPaise = daily,
            highlightIndex = if (monthOffset == 0) daily.lastIndex else -1,
            endLabel = if (monthOffset == 0) "Today" else "Day ${daily.size}"
        )
        MultiMonthTrendCard(
            points = trendPoints,
            selectedRangeMonths = selectedTrendMonths,
            onSelectRange = { selectedTrendMonths = it }
        )

        if (summary.byCategory.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel("Where it went")
                    Text(
                        "No spending recorded this month yet. Add a transaction " +
                            "or turn on auto-tracking in Profile, and the breakdown " +
                            "will appear here.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionLabel("Where it went")
                        TextButton(
                            onClick = { showManageBudgetsSheet = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("Manage budgets", fontWeight = FontWeight.Bold)
                        }
                    }
                    summary.byCategory.forEach { spend ->
                        val color = CategoryColors.forCategory(spend.category)
                        val catBudgetText by repository.observeCategoryBudget(spend.category)
                            .collectAsState(initial = null)
                        val catBudgetPaise = catBudgetText?.toLongOrNull()?.takeIf { it > 0L }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { editingBudgetCategory = spend.category }
                                .padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier.size(8.dp).clip(CircleShape)
                                            .background(color)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        spend.category,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                Text(
                                    "${Money.formatPaise(spend.netPaise)} · " +
                                        "${(spend.shareOfTotal * 100).toInt()}%",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            val fraction = if (maxNet > 0) {
                                (spend.netPaise.coerceAtLeast(0).toFloat() / maxNet)
                            } else 0f
                            ExpressiveWavyProgressBar(
                                progress = fraction,
                                color = color,
                                height = 8.dp,
                                wavy = true,
                                animateWave = false
                            )
                            if (catBudgetPaise != null) {
                                Spacer(Modifier.height(4.dp))
                                val left = catBudgetPaise - spend.netPaise
                                Text(
                                    if (left >= 0) {
                                        "Budget ${Money.formatPaise(catBudgetPaise)} · ${Money.formatPaise(left)} left"
                                    } else {
                                        "Budget ${Money.formatPaise(catBudgetPaise)} · ${Money.formatPaise(-left)} over"
                                    },
                                    color = if (left >= 0) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        val walletInputs = remember(transactions, targetYear, targetMonth, excludeAtmFromSpend) {
            val calAcct = Calendar.getInstance()
            transactions.mapNotNull { tx ->
                calAcct.timeInMillis = tx.timestampMillis
                if (calAcct.get(Calendar.YEAR) != targetYear ||
                    calAcct.get(Calendar.MONTH) != targetMonth - 1
                ) return@mapNotNull null
                val rawDir = Direction.fromName(tx.direction)
                val isAtm = tx.isAtmTransaction()
                val isCcBill = rawDir == Direction.SELF_TRANSFER &&
                    SmsParser.isCreditCardBillPayment(tx.sourceBody.ifBlank { tx.merchant }.lowercase())
                val label = tx.detectedAccountLabel()
                    ?: if (tx.mode.equals("Cash", ignoreCase = true) || tx.note.contains("cash", ignoreCase = true)) {
                        "Cash Wallet"
                    } else if (isAtm) "ATM / Cash" else return@mapNotNull null
                val effectiveDir = if (excludeAtmFromSpend && isAtm) Direction.SELF_TRANSFER else rawDir
                Insights.AccountTxInput(
                    accountLabel = label,
                    direction = effectiveDir,
                    amountPaise = tx.amountPaise,
                    isAtm = isAtm,
                    isCardRepayment = isCcBill
                )
            }
        }
        val walletStats = remember(walletInputs) { Insights.accountWalletSummary(walletInputs) }
        if (walletStats.isNotEmpty()) {
            val maxAcct = walletStats.maxOf { maxOf(it.netSpentPaise, it.creditPaise, it.cardRepaymentPaise, 1L) }.coerceAtLeast(1L)
            val totalAcct = walletStats.sumOf { it.netSpentPaise }.coerceAtLeast(1L)
            val totalAtm = walletStats.sumOf { it.atmWithdrawnPaise }
            val totalCcBill = walletStats.sumOf { it.cardRepaymentPaise }
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionLabel("Banks & wallets")
                    if (totalAtm > 0L || totalCcBill > 0L) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (totalAtm > 0L) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        "ATM cash ${Money.formatPaise(totalAtm)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (totalCcBill > 0L) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        "Card bill ${Money.formatPaise(totalCcBill)} (excluded)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                    walletStats.forEach { acct ->
                        val pct = ((acct.netSpentPaise.toDouble() / totalAcct.toDouble()) * 100).toInt()
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${acct.label} · ${acct.txCount}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (acct.netSpentPaise > 0L) "${Money.formatPaise(acct.netSpentPaise)} · $pct%"
                                    else "+${Money.formatPaise(acct.creditPaise)} in",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            ExpressiveWavyProgressBar(
                                progress = (acct.netSpentPaise.toFloat() / maxAcct.toFloat()).coerceIn(0f, 1f),
                                color = MaterialTheme.colorScheme.primary,
                                height = 8.dp,
                                wavy = false,
                                animateWave = false
                            )
                        }
                    }
                    if (totalAtm > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Exclude ATM cash from spend totals",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            PixelSwitch(
                                checked = excludeAtmFromSpend,
                                onCheckedChange = { enabled ->
                                    scope.launch { repository.setExcludeAtmFromSpend(enabled) }
                                }
                            )
                        }
                    }
                }
            }
        }

        val topMerchants = remember(snapshots, targetYear, targetMonth) {
            Insights.topMerchants(snapshots, targetYear, targetMonth)
        }
        val momPercent = remember(snapshots, targetYear, targetMonth, monthOffset) {
            Insights.monthOverMonthPercent(
                snapshots,
                targetYear,
                targetMonth,
                asOfDay = if (monthOffset == 0) Calendar.getInstance().get(Calendar.DAY_OF_MONTH) else null
            )
        }
        val weekendPace = remember(snapshots, targetYear, targetMonth) {
            Insights.weekendVsWeekdayPace(snapshots, targetYear, targetMonth)
        }
        val categoryDeltas = remember(snapshots, targetYear, targetMonth) {
            Insights.categoryDeltas(snapshots, targetYear, targetMonth, limit = 3)
        }
        if (topMerchants.isNotEmpty() || momPercent != null || subscriptionRadar.isNotEmpty() || weekendPace != null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionLabel("Insights")
                    momPercent?.let { percent ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (percent >= 0) {
                                    "Spending is ${formatPercent(percent)}% higher than last month so far."
                                } else {
                                    "Spending is ${formatPercent(-percent)}% lower than last month so far."
                                },
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                    weekendPace?.let { pace ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Mon–Fri avg", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        "${Money.formatPaise(pace.weekdayDailyAvgPaise)}/d",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Sat–Sun avg", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        "${Money.formatPaise(pace.weekendDailyAvgPaise)}/d",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                    if (categoryDeltas.isNotEmpty()) {
                        Text(
                            "Category shifts vs last month",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            categoryDeltas.take(2).forEach { delta ->
                                val up = delta.deltaPaise > 0L
                                Surface(
                                    color = if (up) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            delta.category,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (up) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            if (up) "+${Money.formatPaise(delta.deltaPaise)}" else "-${Money.formatPaise(-delta.deltaPaise)}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (up) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (topMerchants.isNotEmpty()) {
                        Text(
                            "Top merchants",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        topMerchants.forEach { merchant ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${merchant.merchant} ×${merchant.count}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    Money.formatPaise(merchant.netPaise),
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                    }
                    if (subscriptionRadar.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Subscriptions & recurring bills",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = { showSubscriptionsSheet = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("Manage (${subscriptionRadar.size})", fontWeight = FontWeight.Bold)
                            }
                        }
                        subscriptionRadar.take(4).forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { showSubscriptionsSheet = true }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.merchant,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        buildString {
                                            append(if (item.paidThisMonth) "Paid this month" else "Due ${SimpleDateFormat("d MMM", Locale.ENGLISH).format(Date(item.nextDueMillis))}")
                                            item.priceHikePercent?.let { append(" · +${formatPercent(it)}% hike") }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (item.priceHikePercent != null) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    "${Money.formatPaise(item.typicalPaise)}${item.cadence.shortLabel}",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                    }
                }
            }
        }

        Text(
            "Refunds reduce their category's spending. Money received " +
                "and self-transfers don't count as spending.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(Modifier.height(96.dp))
    }

    if (showManageBudgetsSheet) {
        val budgetCategories = Categories.builtIn + customCategories.map { it.name }
        PixelBottomSheet(
            onDismissRequest = { showManageBudgetsSheet = false },
            title = "Category budgets",
            subtitle = "Tap any category to set or clear a monthly cap."
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                budgetCategories.forEachIndexed { idx, cat ->
                    val catBudgetText by repository.observeCategoryBudget(cat).collectAsState(initial = null)
                    val catBudgetPaise = catBudgetText?.toLongOrNull()?.takeIf { it > 0L }
                    Surface(
                        onClick = { editingBudgetCategory = cat },
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = segmentedShape(idx, budgetCategories.size),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    Modifier.size(8.dp).clip(CircleShape)
                                        .background(CategoryColors.forCategory(cat))
                                )
                                Text(
                                    cat,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                catBudgetPaise?.let { Money.formatPaise(it) } ?: "Set cap",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = if (catBudgetPaise != null) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    editingBudgetCategory?.let { cat ->
        val catBudgetText by repository.observeCategoryBudget(cat).collectAsState(initial = null)
        val catBudgetPaise = catBudgetText?.toLongOrNull()?.takeIf { it > 0L }
        BudgetDialog(
            currentPaise = catBudgetPaise,
            onDismiss = { editingBudgetCategory = null },
            onSave = { paise ->
                editingBudgetCategory = null
                scope.launch { repository.setCategoryBudgetPaise(cat, paise) }
            },
            title = "$cat budget",
            subtitle = "Set a monthly spending cap for $cat (0 to clear).",
            placeholder = "Category limit in ₹"
        )
    }

    if (showSubscriptionsSheet) {
        SubscriptionsRadarSheet(
            subscriptions = subscriptionRadar,
            dismissedMerchants = dismissedRecurring,
            onDismissItem = { merch ->
                scope.launch { repository.setRecurringDismissed(merch, true) }
            },
            onRestoreAll = {
                scope.launch {
                    dismissedRecurring.forEach { repository.setRecurringDismissed(it, false) }
                }
            },
            onDismissRequest = { showSubscriptionsSheet = false }
        )
    }
}

@Composable
private fun CategoryBudgetRow(
    repository: TraceRepository,
    category: String,
    spentPaise: Long
) {
    val scope = rememberCoroutineScope()
    val budgetText by repository.observeCategoryBudget(category)
        .collectAsState(initial = null)
    val budgetPaise = budgetText?.toLongOrNull()?.takeIf { it > 0 }
    var showDialog by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            budgetPaise?.let {
                val left = it - spentPaise
                if (left >= 0) {
                    "Budget ${Money.formatPaise(it)} · " +
                        "${Money.formatPaise(left)} left"
                } else {
                    "Budget ${Money.formatPaise(it)} · " +
                        "${Money.formatPaise(-left)} over"
                }
            } ?: "No category budget",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        TextButton(onClick = { showDialog = true }) {
            Text(
                if (budgetPaise == null) "Set budget" else "Change",
                fontWeight = FontWeight.Bold
            )
        }
    }
    if (showDialog) {
        BudgetDialog(
            currentPaise = budgetPaise,
            onDismiss = { showDialog = false },
            onSave = { paise ->
                showDialog = false
                scope.launch {
                    repository.setCategoryBudgetPaise(category, paise)
                }
            },
            title = "$category budget",
            subtitle = "Set a monthly spending cap for $category (0 to clear).",
            placeholder = "Category limit in ₹"
        )
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(24.dp),
        modifier = modifier
    ) {
        Column(Modifier.padding(16.dp)) {
            SectionLabel(label)
            Spacer(Modifier.height(8.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ---------------------------------------------------------------- Add / Edit

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddEditScreen(
    repository: TraceRepository,
    existing: TransactionEntity?,
    reviewPrefill: UnparsedSmsEntity? = null,
    preselectedCategory: String? = null,
    externalImageUri: String? = null,
    autoLaunchScanner: Boolean = false,
    onConsumeScannerRequest: () -> Unit = {},
    onSaved: (() -> Unit)? = null,
    onDeleted: ((TransactionEntity) -> Unit)? = null,
    onSplitTransaction: ((TransactionEntity) -> Unit)? = null,
    onDone: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val customCategories by repository.customCategories.collectAsState(initial = emptyList())

    val reviewParsed = remember(reviewPrefill?.id) {
        reviewPrefill?.let { SmsParser.parse(it.body) }
    }
    val initialAmountText = remember(existing?.id, reviewPrefill?.id) {
        existing?.let { Money.paiseToEditableText(it.amountPaise) }
            ?: reviewParsed?.amountPaise?.let { Money.paiseToEditableText(it) }
            ?: reviewPrefill?.let { item ->
                val stripped = SmsParser.stripBalanceTail(item.body)
                val match = Regex("""(?:₹|Rs\.?|INR)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)
                    .find(stripped)?.groupValues?.get(1)
                match?.let { Money.parseRupeesToPaise(it)?.let { p -> Money.paiseToEditableText(p) } }
            } ?: ""
    }
    val initialMerchant = remember(existing?.id, reviewPrefill?.id) {
        existing?.merchant
            ?: reviewParsed?.merchant
            ?: reviewPrefill?.let { Categories.merchantInText(it.body) }
            ?: ""
    }
    val initialCategory = remember(existing?.id, reviewPrefill?.id, preselectedCategory) {
        existing?.category
            ?: reviewPrefill?.let { Categories.categoriseFromText(initialMerchant, it.body) }
            ?: preselectedCategory?.takeIf { it.isNotBlank() }
            ?: Categories.UNCATEGORISED
    }
    val initialDirection = remember(existing?.id, reviewPrefill?.id) {
        existing?.let { Direction.fromName(it.direction) }
            ?: reviewParsed?.direction
            ?: reviewPrefill?.let { item ->
                val lower = item.body.lowercase()
                when {
                    "refund" in lower -> Direction.REFUND
                    "credited" in lower || "received" in lower -> Direction.CREDIT
                    else -> Direction.DEBIT
                }
            } ?: Direction.DEBIT
    }
    val initialNote = remember(existing?.id, reviewPrefill?.id) {
        existing?.note ?: ""
    }

    var amountText by remember(existing?.id, reviewPrefill?.id) { mutableStateOf(initialAmountText) }
    var merchant by remember(existing?.id, reviewPrefill?.id) { mutableStateOf(initialMerchant) }
    var category by remember(existing?.id, reviewPrefill?.id) { mutableStateOf(initialCategory) }
    var categoryTouched by remember(existing?.id, reviewPrefill?.id) { mutableStateOf(existing != null) }
    var applyCategoryToPast by remember(existing?.id, reviewPrefill?.id) { mutableStateOf(false) }
    var saveAsMerchantRule by remember(existing?.id, reviewPrefill?.id) { mutableStateOf(false) }
    var markRecurringRule by remember(existing?.id, reviewPrefill?.id) { mutableStateOf(false) }
    var ocrBusy by remember { mutableStateOf(false) }
    var ocrStatus by remember { mutableStateOf<String?>(null) }
    var direction by remember(existing?.id, reviewPrefill?.id) { mutableStateOf(initialDirection) }
    var note by remember(existing?.id, reviewPrefill?.id) { mutableStateOf(initialNote) }
    var error by remember { mutableStateOf<String?>(null) }
    var newCustomCategory by remember { mutableStateOf("") }
    var showDateTimeSheet by remember { mutableStateOf(false) }
    var showAllCategoriesSheet by remember { mutableStateOf(false) }
    var showOriginalMessageSheet by remember { mutableStateOf(false) }
    var showSourcePickerSheet by remember { mutableStateOf(false) }
    val initSourceSender = existing?.sourceSender?.takeIf { it.isNotBlank() } ?: reviewPrefill?.sender.orEmpty()
    val initSourceBody = existing?.sourceBody?.takeIf { it.isNotBlank() } ?: reviewPrefill?.body.orEmpty()
    var selectedBankTag by remember(existing?.id, reviewPrefill?.id) {
        mutableStateOf(
            BankDetector.detectBankName(
                sourceSender = initSourceSender,
                sourceBody = initSourceBody,
                accountLast4 = existing?.accountLast4,
                mode = existing?.mode
            )
        )
    }
    var selectedLast4 by remember(existing?.id, reviewPrefill?.id) {
        mutableStateOf(existing?.accountLast4)
    }
    var selectedPaymentMode by remember(existing?.id, reviewPrefill?.id) {
        mutableStateOf(
            BankDetector.detectPaymentAppName(
                sourceSender = initSourceSender,
                sourceBody = initSourceBody,
                mode = existing?.mode
            ) ?: existing?.mode
        )
    }
    var managingCategories by remember { mutableStateOf(false) }
    var renamingCategory by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var timestampMillis by remember(existing?.id, reviewPrefill?.id) {
        mutableStateOf(existing?.timestampMillis ?: reviewPrefill?.timestampMillis ?: System.currentTimeMillis())
    }
    var receiptUri by remember(existing?.id, reviewPrefill?.id) {
        mutableStateOf(existing?.receiptUri ?: "")
    }
    val context = LocalContext.current
    fun scanReceiptImage(uri: Uri) {
        scope.launch {
            ocrBusy = true
            ocrStatus = "Scanning receipt / UPI screenshot offline…"
            val copied = copyImageToAppStorage(context, uri, "receipts", "rcpt")
            if (copied != null) {
                receiptUri = copied
            }
            val parsedOcr = ReceiptOcrHelper.scanUri(context, uri)
            ocrBusy = false
            if (parsedOcr != null) {
                parsedOcr.amountPaise?.let { p ->
                    if (amountText.isBlank()) amountText = Money.paiseToEditableText(p)
                }
                parsedOcr.merchant?.let { m ->
                    if (merchant.isBlank()) merchant = m
                }
                if (!categoryTouched && parsedOcr.category != Categories.UNCATEGORISED) {
                    category = parsedOcr.category
                }
                direction = parsedOcr.direction
                parsedOcr.timestampMillis?.let { ts -> timestampMillis = ts }
                if (note.isBlank() && parsedOcr.noteHint.isNotBlank()) note = parsedOcr.noteHint
                ocrStatus = buildString {
                    append("Scanned: ")
                    parsedOcr.amountPaise?.let { append(Money.formatPaise(it)) }
                    parsedOcr.merchant?.let { append(" · $it") }
                }
            } else {
                ocrStatus = "Image attached — enter amount if not visible"
            }
        }
    }

    val ocrScannerPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) scanReceiptImage(uri)
    }

    LaunchedEffect(externalImageUri, autoLaunchScanner) {
        if (externalImageUri != null) {
            runCatching { Uri.parse(externalImageUri) }.getOrNull()?.let { scanReceiptImage(it) }
            onConsumeScannerRequest()
        } else if (autoLaunchScanner) {
            ocrScannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            onConsumeScannerRequest()
        }
    }

    val receiptPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val copied = copyImageToAppStorage(context, uri, "receipts", "rcpt")
                if (copied != null) {
                    receiptUri = copied
                } else {
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(
                            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    receiptUri = uri.toString()
                }
            }
        }
    }
    val receiptBitmap by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = null,
        key1 = receiptUri
    ) {
        value = if (receiptUri.isBlank()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                context.contentResolver.openInputStream(Uri.parse(receiptUri))?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null, opts)?.asImageBitmap()
                }
            }.getOrNull()
        }
    }

    val allCategories = Categories.builtIn + customCategories.map { it.name }
    val quickCategories = remember(allCategories, category) {
        val base = allCategories.filter { it != Categories.UNCATEGORISED }.take(6)
        if (category in base) base else (base.take(5) + category).distinct()
    }

    fun submitExpense() {
        val paise = Money.parseRupeesToPaise(amountText)
        if (paise == null) {
            error = "Enter a valid amount greater than ₹0."
            return
        }
        val normalisedMerchant = Categories.normaliseMerchant(merchant)
        scope.launch {
            if (existing == null) {
                val resolvedSource = when {
                    reviewPrefill == null -> "MANUAL"
                    '.' in reviewPrefill.sender -> "NOTIFICATION"
                    else -> "SMS"
                }
                val finalSender = reviewPrefill?.sender?.ifBlank { selectedBankTag.orEmpty() }
                    ?: selectedBankTag.orEmpty()
                repository.addTransaction(
                    TransactionEntity(
                        amountPaise = paise,
                        merchant = normalisedMerchant,
                        category = category,
                        direction = direction.name,
                        timestampMillis = timestampMillis,
                        note = note.trim(),
                        source = resolvedSource,
                        accountLast4 = selectedLast4,
                        mode = selectedPaymentMode,
                        sourceSender = finalSender,
                        sourceBody = reviewPrefill?.body.orEmpty(),
                        receiptUri = receiptUri
                    )
                )
            } else {
                val updatedSender = existing.sourceSender.ifBlank { selectedBankTag.orEmpty() }
                repository.updateTransaction(
                    existing.copy(
                        amountPaise = paise,
                        merchant = normalisedMerchant,
                        category = category,
                        direction = direction.name,
                        timestampMillis = timestampMillis,
                        note = note.trim(),
                        accountLast4 = selectedLast4,
                        mode = selectedPaymentMode,
                        sourceSender = updatedSender,
                        receiptUri = receiptUri,
                        manuallyEdited = existing.manuallyEdited ||
                            paise != existing.amountPaise
                    )
                )
            }
            repository.rememberMerchantCategory(
                normalisedMerchant,
                category,
                applyToExisting = applyCategoryToPast
            )
            if (saveAsMerchantRule || markRecurringRule) {
                val pattern = existing?.merchant?.takeIf { it.isNotBlank() && it != "(unknown)" }
                    ?: reviewPrefill?.let { Categories.merchantInText(it.body) }
                    ?: normalisedMerchant
                if (pattern.isNotBlank()) {
                    repository.upsertMerchantRule(
                        MerchantRule(
                            pattern = pattern,
                            alias = normalisedMerchant.takeIf { it.isNotBlank() },
                            category = category.takeIf { it != Categories.UNCATEGORISED },
                            direction = if (existing != null && direction != Direction.fromName(existing.direction)) direction else null,
                            markRecurring = markRecurringRule
                        ),
                        applyToHistory = applyCategoryToPast
                    )
                }
            }
            onSaved?.invoke()
            onDone()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val originalBody = existing?.sourceBody?.takeIf { it.isNotBlank() }
            ?: reviewPrefill?.body.orEmpty()
        val originalSender = existing?.sourceSender?.takeIf { it.isNotBlank() }
            ?: reviewPrefill?.sender.orEmpty()
        val originalSource = existing?.source ?: if (reviewPrefill != null) {
            if ('.' in originalSender) "NOTIFICATION" else "SMS"
        } else ""
        val originalIcon = when {
            originalSource == "SMS" -> TraceIconKind.SMS
            originalSource == "EMAIL" || originalSender in NotificationParser.EMAIL_APPS ->
                TraceIconKind.MAIL
            else -> TraceIconKind.NOTIFICATIONS
        }
        val detectedAccount = BankDetector.detectAccountLabel(
            sourceSender = originalSender,
            sourceBody = originalBody,
            accountLast4 = existing?.accountLast4,
            mode = existing?.mode
        )
        val originalSourceLabel = listOfNotNull(
            when {
                originalSource == "SMS" && originalSender.isNotBlank() -> "SMS · $originalSender"
                originalSource == "SMS" -> "SMS alert"
                originalSource == "EMAIL" && originalSender.isNotBlank() -> "Email · $originalSender"
                originalSource == "EMAIL" -> "Email alert"
                originalSender in NotificationParser.EMAIL_APPS ->
                    "${NotificationParser.EMAIL_APPS[originalSender]} alert"
                originalSender in NotificationParser.PAYMENT_APPS ->
                    "${NotificationParser.PAYMENT_APPS[originalSender]} alert"
                originalSender.isNotBlank() -> originalSender
                else -> if (originalBody.isNotBlank()) "Captured alert" else null
            },
            detectedAccount
        ).joinToString(" · ")

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        PaymentSourceHeaderCard(
            bankName = selectedBankTag,
            accountLast4 = selectedLast4,
            paidWithApp = selectedPaymentMode,
            onTapEditSource = { showSourcePickerSheet = true }
        )

        if (originalBody.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        TraceVectorIcon(
                            kind = originalIcon,
                            size = 24.dp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        SectionLabel("Source alert")
                        Text(
                            originalSourceLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    ExpressiveTonalPillButton(
                        onClick = { showOriginalMessageSheet = true },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text("View message")
                    }
                }
            }
        }

        if (showSourcePickerSheet) {
            BankAndUpiPickerSheet(
                initialBank = selectedBankTag,
                initialLast4 = selectedLast4,
                initialApp = selectedPaymentMode,
                onDismiss = { showSourcePickerSheet = false },
                onApply = { bankTag, last4, paidApp ->
                    selectedBankTag = bankTag
                    selectedLast4 = last4
                    selectedPaymentMode = paidApp
                    showSourcePickerSheet = false
                }
            )
        }

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (existing == null) {
                    ExpressiveTonalPillButton(
                        onClick = {
                            ocrScannerPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !ocrBusy,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        TraceVectorIcon(kind = TraceIconKind.PHOTO_CAMERA, size = 16.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(if (ocrBusy) "Scanning offline…" else "Scan UPI screenshot or receipt")
                    }
                    ocrStatus?.let { msg ->
                        Text(
                            msg,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    "Amount",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "₹",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PixelTonalTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        placeholder = "0.00",
                        textStyle = MaterialTheme.typography.headlineMedium,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    "Paid to / received from",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PixelTonalTextField(
                    value = merchant,
                    onValueChange = {
                        merchant = it
                        if (!categoryTouched) category = Categories.categorise(it)
                    },
                    placeholder = "Store, service, or person",
                    modifier = Modifier.fillMaxWidth()
                )
                if (existing == null) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(100L, 250L, 500L, 1000L)) { quickRupees ->
                            CategoryChip(
                                label = "+₹$quickRupees",
                                color = null,
                                selected = false
                            ) {
                                val base = Money.parseRupeesToPaise(amountText) ?: 0L
                                amountText = Money.paiseToEditableText(base + quickRupees * 100)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Date & time",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        SimpleDateFormat("EEE, d MMM yyyy · h:mm a", Locale.ENGLISH).format(Date(timestampMillis)),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                val dateStr = dayLabel(timestampMillis)
                val dateKey = when (dateStr) {
                    "Today" -> "today"
                    "Yesterday" -> "yesterday"
                    else -> "custom"
                }
                ExpressiveSegmentedRow(
                    options = listOf("today", "yesterday", "custom"),
                    selected = dateKey,
                    label = {
                        when (it) {
                            "today" -> "Today"
                            "yesterday" -> "Yesterday"
                            else -> "Custom"
                        }
                    },
                    onSelect = { chosen ->
                        when (chosen) {
                            "today" -> {
                                val nowCal = Calendar.getInstance()
                                val old = Calendar.getInstance().apply { timeInMillis = timestampMillis }
                                nowCal.set(Calendar.HOUR_OF_DAY, old.get(Calendar.HOUR_OF_DAY))
                                nowCal.set(Calendar.MINUTE, old.get(Calendar.MINUTE))
                                timestampMillis = nowCal.timeInMillis
                            }
                            "yesterday" -> {
                                val yCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                                val old = Calendar.getInstance().apply { timeInMillis = timestampMillis }
                                yCal.set(Calendar.HOUR_OF_DAY, old.get(Calendar.HOUR_OF_DAY))
                                yCal.set(Calendar.MINUTE, old.get(Calendar.MINUTE))
                                timestampMillis = yCal.timeInMillis
                            }
                            else -> showDateTimeSheet = true
                        }
                    }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionLabel("Type")
                ExpressiveSegmentedRow(
                    options = Direction.entries,
                    selected = direction,
                    label = {
                        when (it) {
                            Direction.DEBIT -> "Spent"
                            Direction.CREDIT -> "Income"
                            Direction.REFUND -> "Refund"
                            Direction.SELF_TRANSFER -> "Transfer"
                        }
                    },
                    onSelect = { direction = it }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel("Category")
                    TextButton(
                        onClick = { showAllCategoriesSheet = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("All & custom", fontWeight = FontWeight.Bold)
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickCategories.forEach { option ->
                        CategoryChip(
                            label = option,
                            color = CategoryColors.forCategory(option),
                            selected = category == option
                        ) {
                            category = option
                            categoryTouched = true
                        }
                    }
                    CategoryChip(
                        label = "+ More",
                        color = null,
                        selected = false
                    ) {
                        showAllCategoriesSheet = true
                    }
                }
                if (merchant.isNotBlank() && category != Categories.UNCATEGORISED) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Apply \"$category\" to all past ${merchant.trim()} transactions",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        PixelSwitch(
                            checked = applyCategoryToPast,
                            onCheckedChange = { applyCategoryToPast = it }
                        )
                    }
                }
                if (merchant.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Remember alias & auto-rule for ${merchant.trim()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        PixelSwitch(
                            checked = saveAsMerchantRule,
                            onCheckedChange = { saveAsMerchantRule = it }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Mark ${merchant.trim()} as recurring bill",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        PixelSwitch(
                            checked = markRecurringRule,
                            onCheckedChange = { markRecurringRule = it }
                        )
                    }
                }
            }
        }

        var showOptionalExtras by remember(existing?.id, reviewPrefill?.id) {
            mutableStateOf(initialNote.isNotBlank() || (existing?.receiptUri?.isNotBlank() == true))
        }
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showOptionalExtras = !showOptionalExtras },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel("Note & receipt (optional)")
                    Text(
                        if (showOptionalExtras) "Hide" else "Add",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                AnimatedVisibility(visible = showOptionalExtras) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PixelTonalTextField(
                            value = note,
                            onValueChange = { note = it },
                            placeholder = "Add a short note…",
                            singleLine = false,
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (receiptBitmap != null) {
                            androidx.compose.foundation.Image(
                                bitmap = receiptBitmap!!,
                                contentDescription = "Attached receipt",
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(168.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ExpressiveTonalPillButton(
                                onClick = { receiptPicker.launch(arrayOf("image/*")) },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                TraceVectorIcon(kind = TraceIconKind.RECEIPT, size = 16.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(if (receiptUri.isBlank()) "Attach receipt" else "Change photo")
                            }
                            if (receiptUri.isNotBlank()) {
                                ExpressiveDangerTonalButton(
                                    onClick = { receiptUri = "" },
                                    modifier = Modifier.height(48.dp)
                                ) { Text("Remove") }
                            }
                        }
                    }
                }
            }
        }

        if (existing != null && existing.mergedCount > 0) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExpressiveTonalPillButton(
                        onClick = {
                            scope.launch {
                                repository.unmerge(existing.id)
                                onDone()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        TraceVectorIcon(kind = TraceIconKind.SPLIT, size = 16.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Unmerge duplicates (${existing.mergedCount})")
                    }
                    Text(
                        "Trace merged ${existing.mergedCount} duplicate " +
                            "alert${if (existing.mergedCount == 1) "" else "s"} into this one. " +
                            "Unmerging shows them again as separate transactions.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        if (existing != null) {
            if (onSplitTransaction != null) {
                ExpressiveTonalPillButton(
                    onClick = { onSplitTransaction(existing) },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    TraceVectorIcon(kind = TraceIconKind.SPLIT, size = 16.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Split this bill with friends")
                }
            }
            ExpressiveDangerTonalButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                TraceVectorIcon(kind = TraceIconKind.DELETE, size = 16.dp)
                Spacer(Modifier.width(8.dp))
                Text("Delete this transaction")
            }
        }
        Spacer(Modifier.height(8.dp))
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                ExpressivePillButton(
                    onClick = ::submitExpense,
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) { Text(if (existing == null) "Save expense" else "Save changes") }
            }
        }
    }

    if (showOriginalMessageSheet) {
        val originalBody = existing?.sourceBody?.takeIf { it.isNotBlank() }
            ?: reviewPrefill?.body.orEmpty()
        val originalSender = existing?.sourceSender?.takeIf { it.isNotBlank() }
            ?: reviewPrefill?.sender.orEmpty()
        val originalSource = existing?.source ?: if (reviewPrefill != null) {
            if ('.' in originalSender) "NOTIFICATION" else "SMS"
        } else ""
        val clipboard = LocalClipboardManager.current
        val isEmailSource = originalSource == "EMAIL" ||
            originalSender in NotificationParser.EMAIL_APPS
        val emailAppName = NotificationParser.EMAIL_APPS[originalSender] ?: "Gmail"
        val paymentAppName = NotificationParser.PAYMENT_APPS[originalSender]
        val openActionLabel = when {
            originalSource == "SMS" -> "Open in Messages"
            isEmailSource -> "Open in $emailAppName"
            paymentAppName != null -> "Open $paymentAppName"
            else -> null
        }

        PixelBottomSheet(
            onDismissRequest = { showOriginalMessageSheet = false },
            title = "Original message",
            subtitle = if (originalSender.isNotBlank()) originalSender else null
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    originalBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(16.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExpressiveTonalPillButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(originalBody))
                        Toast.makeText(context, "Message copied", Toast.LENGTH_SHORT).show()
                    },
                    modifier = if (openActionLabel == null) {
                        Modifier.fillMaxWidth().height(48.dp)
                    } else {
                        Modifier.height(48.dp)
                    }
                ) {
                    Text("Copy")
                }
                if (openActionLabel != null) {
                    ExpressivePillButton(
                        onClick = {
                            val opened = runCatching {
                                when {
                                    originalSource == "SMS" -> {
                                        val uri = if (originalSender.isNotBlank()) {
                                            Uri.parse("sms:$originalSender")
                                        } else {
                                            Uri.parse("sms:")
                                        }
                                        val intent = Intent(Intent.ACTION_VIEW, uri)
                                        if (intent.resolveActivity(context.packageManager) != null) {
                                            context.startActivity(intent)
                                            true
                                        } else {
                                            val fallback = Intent(Intent.ACTION_MAIN).apply {
                                                addCategory(Intent.CATEGORY_APP_MESSAGING)
                                            }
                                            context.startActivity(fallback)
                                            true
                                        }
                                    }
                                    isEmailSource -> {
                                        val pkg = if (originalSender in NotificationParser.EMAIL_APPS) {
                                            originalSender
                                        } else {
                                            "com.google.android.gm"
                                        }
                                        val pkgIntent = context.packageManager.getLaunchIntentForPackage(pkg)
                                        if (pkgIntent != null) {
                                            context.startActivity(pkgIntent)
                                        } else {
                                            val fallback = Intent(Intent.ACTION_MAIN).apply {
                                                addCategory(Intent.CATEGORY_APP_EMAIL)
                                            }
                                            context.startActivity(fallback)
                                        }
                                        true
                                    }
                                    else -> {
                                        val pkgIntent = context.packageManager.getLaunchIntentForPackage(originalSender)
                                        if (pkgIntent != null) {
                                            context.startActivity(pkgIntent)
                                            true
                                        } else false
                                    }
                                }
                            }.getOrDefault(false)
                            if (!opened) {
                                Toast.makeText(context, "Could not open source app", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(openActionLabel)
                        Spacer(Modifier.width(8.dp))
                        TraceVectorIcon(kind = TraceIconKind.OPEN_IN_NEW, size = 16.dp)
                    }
                }
            }
        }
    }

    if (showDateTimeSheet) {
        PixelBottomSheet(
            onDismissRequest = { showDateTimeSheet = false },
            title = "Date & time",
            subtitle = SimpleDateFormat("EEE, d MMM yyyy · h:mm a", Locale.ENGLISH).format(Date(timestampMillis))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExpressiveTonalPillButton(
                    onClick = {
                        val c = Calendar.getInstance().apply { timeInMillis = timestampMillis }
                        android.app.DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                val picked = Calendar.getInstance().apply {
                                    timeInMillis = timestampMillis
                                    set(Calendar.YEAR, y)
                                    set(Calendar.MONTH, m)
                                    set(Calendar.DAY_OF_MONTH, d)
                                }
                                timestampMillis = picked.timeInMillis
                            },
                            c.get(Calendar.YEAR),
                            c.get(Calendar.MONTH),
                            c.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Pick date") }
                ExpressiveTonalPillButton(
                    onClick = {
                        val c = Calendar.getInstance().apply { timeInMillis = timestampMillis }
                        android.app.TimePickerDialog(
                            context,
                            { _, hourOfDay, minute ->
                                val picked = Calendar.getInstance().apply {
                                    timeInMillis = timestampMillis
                                    set(Calendar.HOUR_OF_DAY, hourOfDay)
                                    set(Calendar.MINUTE, minute)
                                }
                                timestampMillis = picked.timeInMillis
                            },
                            c.get(Calendar.HOUR_OF_DAY),
                            c.get(Calendar.MINUTE),
                            false
                        ).show()
                    },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Pick time") }
            }
        }
    }

    if (showAllCategoriesSheet) {
        PixelBottomSheet(
            onDismissRequest = { showAllCategoriesSheet = false },
            title = "All categories",
            subtitle = "Choose any category or create a custom one."
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allCategories.forEach { option ->
                        CategoryChip(
                            label = option,
                            color = CategoryColors.forCategory(option),
                            selected = category == option
                        ) {
                            category = option
                            categoryTouched = true
                            showAllCategoriesSheet = false
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PixelTonalTextField(
                        value = newCustomCategory,
                        onValueChange = { newCustomCategory = it },
                        placeholder = "New custom category",
                        modifier = Modifier.weight(1f)
                    )
                    ExpressiveTonalPillButton(
                        onClick = {
                            val name = newCustomCategory.trim()
                            if (name.isNotEmpty() && name !in allCategories) {
                                scope.launch { repository.addCustomCategory(name) }
                                category = name
                                categoryTouched = true
                                newCustomCategory = ""
                            }
                        }
                    ) { Text("Add") }
                }
                if (customCategories.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionLabel("Custom categories")
                        TextButton(onClick = { managingCategories = !managingCategories }) {
                            Text(if (managingCategories) "Done" else "Manage")
                        }
                    }
                    if (managingCategories) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            customCategories.forEach { custom ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(custom.name, fontWeight = FontWeight.SemiBold)
                                    Row {
                                        TextButton(onClick = {
                                            renamingCategory = custom.name
                                            renameText = custom.name
                                        }) { Text("Rename") }
                                        TextButton(onClick = {
                                            scope.launch {
                                                repository.deleteCustomCategory(custom.name)
                                                if (category == custom.name) category = Categories.UNCATEGORISED
                                            }
                                        }) {
                                            Text("Delete", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (renamingCategory != null) {
        val oldName = renamingCategory!!
        PixelBottomSheet(
            onDismissRequest = { renamingCategory = null },
            title = "Rename category",
            subtitle = "Updates all existing transactions tagged \"$oldName\"."
        ) {
            PixelTonalTextField(
                value = renameText,
                onValueChange = { renameText = it },
                placeholder = "Category name",
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { renamingCategory = null }) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                ExpressivePillButton(
                    onClick = {
                        val next = renameText.trim()
                        renamingCategory = null
                        if (next.isNotEmpty() && next != oldName) {
                            scope.launch {
                                repository.renameCustomCategory(oldName, next)
                                if (category == oldName) category = next
                            }
                        }
                    }
                ) { Text("Save") }
            }
        }
    }

    if (confirmDelete && existing != null) {
        PixelBottomSheet(
            onDismissRequest = { confirmDelete = false },
            title = "Delete transaction?",
            subtitle = "You can undo this right after deleting."
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                ExpressiveDangerTonalButton(
                    onClick = {
                        confirmDelete = false
                        scope.launch {
                            repository.deleteTransaction(existing)
                            onDeleted?.invoke(existing)
                            onDone()
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                ) { Text("Delete") }
            }
        }
    }
}
