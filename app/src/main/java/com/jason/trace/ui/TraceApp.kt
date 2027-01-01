package com.jason.trace.ui

import android.Manifest
import android.app.Activity
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt as PlatformBiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.jason.trace.core.AppLock
import com.jason.trace.core.BudgetAlert
import com.jason.trace.core.BudgetAlerts
import com.jason.trace.core.BudgetStatus
import com.jason.trace.core.Categories
import com.jason.trace.core.CsvExport
import com.jason.trace.core.Direction
import com.jason.trace.core.Insights
import com.jason.trace.core.Money
import com.jason.trace.core.MonthSummary
import com.jason.trace.core.MonthlySummary
import com.jason.trace.core.TransactionFilter
import com.jason.trace.core.TxSnapshot
import com.jason.trace.data.TraceDatabase
import com.jason.trace.data.TraceRepository
import com.jason.trace.data.TransactionEntity
import com.jason.trace.data.UnparsedSmsEntity
import com.jason.trace.sms.ImportResult
import com.jason.trace.sms.SmsHistoryImporter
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TraceApp(repository: TraceRepository) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val scope = rememberCoroutineScope()
    var screen by remember { mutableStateOf(Screen.HOME) }
    var editing by remember { mutableStateOf<TransactionEntity?>(null) }
    var reviewPrefill by remember { mutableStateOf<UnparsedSmsEntity?>(null) }
    var onboardingDone by remember { mutableStateOf<Boolean?>(null) }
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

    BackHandler(enabled = screen != Screen.HOME) {
        editing = null
        reviewPrefill = null
        screen = Screen.HOME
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
            repository.setOnboardingDone()
            repository.setAutoTrackingEnabled(granted)
            onboardingDone = true
            if (granted) runImport()
        }
    }

    fun requestSmsPermission() {
        smsPermissionLauncher.launch(
            arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)
        )
    }

    fun skipOnboarding() {
        scope.launch {
            repository.setOnboardingDone()
            repository.setAutoTrackingEnabled(false)
            onboardingDone = true
        }
    }

    fun openAdd() {
        editing = null
        reviewPrefill = null
        screen = Screen.ADD
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val homeListState = rememberLazyListState()
    val fabExpanded by remember {
        derivedStateOf {
            homeListState.firstVisibleItemIndex == 0 &&
                homeListState.firstVisibleItemScrollOffset < 80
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
            !done -> {
                OnboardingScreen(
                    onEnableAutoTracking = ::requestSmsPermission,
                    onSkip = ::skipOnboarding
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
                                if (screen == Screen.ADD || screen == Screen.REVIEW) {
                                    IconButton(onClick = {
                                        editing = null
                                        reviewPrefill = null
                                        screen = Screen.HOME
                                    }) {
                                        TraceVectorIcon(kind = TraceIconKind.BACK)
                                    }
                                }
                            },
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        when (screen) {
                                            Screen.ADD -> if (editing == null) "Add expense" else "Edit expense"
                                            Screen.REVIEW -> "Review queue"
                                            else -> "Trace"
                                        },
                                        style = MaterialTheme.typography.headlineMedium
                                    )
                                    if (screen != Screen.ADD && screen != Screen.REVIEW) {
                                        Text(
                                            ".",
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = TraceLime
                                        )
                                    }
                                }
                            },
                            actions = {
                                if (screen != Screen.ADD && pendingReview.isNotEmpty() && screen != Screen.REVIEW) {
                                    IconButton(onClick = { screen = Screen.REVIEW }) {
                                        BadgedBox(
                                            badge = {
                                                Badge {
                                                    Text(pendingReview.size.toString())
                                                }
                                            }
                                        ) {
                                            TraceVectorIcon(kind = TraceIconKind.REVIEW)
                                        }
                                    }
                                }
                                if (screen == Screen.SUMMARY || screen == Screen.SPLITS || screen == Screen.ABOUT) {
                                    ExpressivePillButton(
                                        onClick = ::openAdd,
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                        modifier = Modifier.padding(end = 12.dp)
                                    ) {
                                        TraceVectorIcon(kind = TraceIconKind.ADD, size = 16.dp)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Add")
                                    }
                                }
                            }
                        )
                    },
                    floatingActionButton = {
                        if (screen == Screen.HOME) {
                            ExtendedFloatingActionButton(
                                onClick = ::openAdd,
                                expanded = fabExpanded,
                                shape = RoundedCornerShape(20.dp),
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                icon = {
                                    TraceVectorIcon(kind = TraceIconKind.ADD, size = 20.dp)
                                },
                                text = {
                                    Text("Add expense", fontWeight = FontWeight.SemiBold)
                                }
                            )
                        }
                    },
                    bottomBar = {
                        if (screen != Screen.ADD) {
                            ShortNavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                ShortNavigationBarItem(
                                    selected = screen == Screen.HOME,
                                    onClick = { screen = Screen.HOME },
                                    icon = {
                                        TraceVectorIcon(
                                            kind = TraceIconKind.HOME,
                                            filled = screen == Screen.HOME
                                        )
                                    },
                                    label = { Text("Home") }
                                )
                                ShortNavigationBarItem(
                                    selected = screen == Screen.SUMMARY,
                                    onClick = { screen = Screen.SUMMARY },
                                    icon = {
                                        TraceVectorIcon(
                                            kind = TraceIconKind.SUMMARY,
                                            filled = screen == Screen.SUMMARY
                                        )
                                    },
                                    label = { Text("Summary") }
                                )
                                if (pendingReview.isNotEmpty()) {
                                    ShortNavigationBarItem(
                                        selected = screen == Screen.REVIEW,
                                        onClick = { screen = Screen.REVIEW },
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    Badge { Text(pendingReview.size.toString()) }
                                                }
                                            ) {
                                                TraceVectorIcon(
                                                    kind = TraceIconKind.REVIEW,
                                                    filled = screen == Screen.REVIEW
                                                )
                                            }
                                        },
                                        label = { Text("Review") }
                                    )
                                }
                                ShortNavigationBarItem(
                                    selected = screen == Screen.SPLITS,
                                    onClick = { screen = Screen.SPLITS },
                                    icon = {
                                        TraceVectorIcon(
                                            kind = TraceIconKind.SPLITS,
                                            filled = screen == Screen.SPLITS
                                        )
                                    },
                                    label = { Text("Splits") }
                                )
                                ShortNavigationBarItem(
                                    selected = screen == Screen.ABOUT,
                                    onClick = { screen = Screen.ABOUT },
                                    icon = {
                                        TraceVectorIcon(
                                            kind = TraceIconKind.PROFILE,
                                            filled = screen == Screen.ABOUT
                                        )
                                    },
                                    label = { Text("Profile") }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    val screenSpatial = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
                    val screenEffects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
                    AnimatedContent(
                        targetState = screen,
                        modifier = Modifier.fillMaxSize().padding(innerPadding),
                        transitionSpec = {
                            (fadeIn(screenEffects) + slideInHorizontally(screenSpatial) { it / 16 })
                                .togetherWith(fadeOut(screenEffects) + slideOutHorizontally(screenSpatial) { -it / 16 })
                        },
                        label = "screenTransition"
                    ) { current ->
                        when (current) {
                            Screen.HOME -> HomeScreen(
                                repository = repository,
                                listState = homeListState,
                                pendingReviewCount = pendingReview.size,
                                onOpenReview = { screen = Screen.REVIEW },
                                onOpenSummary = { screen = Screen.SUMMARY },
                                onAdd = ::openAdd,
                                onEdit = { editing = it; reviewPrefill = null; screen = Screen.ADD }
                            )
                            Screen.SUMMARY -> SummaryScreen(repository = repository)
                            Screen.SPLITS -> SplitsScreen(repository = repository)
                            Screen.ADD -> AddEditScreen(
                                repository = repository,
                                existing = editing,
                                prefillNote = reviewPrefill?.let {
                                    "From SMS (${it.sender}): ${it.body.take(150)}"
                                } ?: "",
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
                                        }
                                    }
                                },
                                onDone = {
                                    editing = null
                                    reviewPrefill = null
                                    screen = Screen.HOME
                                }
                            )
                            Screen.ABOUT -> AboutScreen(
                                repository = repository,
                                autoTrackingEnabled = autoTrackingText?.toBooleanStrictOrNull(),
                                pendingReviewCount = pendingReview.size,
                                importState = importState,
                                onEnableAutoTracking = ::requestSmsPermission,
                                onImportSms = runImport,
                                onOpenReview = { screen = Screen.REVIEW },
                                appLockEnabled = appLockEnabled,
                                onToggleAppLock = ::toggleAppLock
                            )
                            Screen.REVIEW -> ReviewScreen(
                                repository = repository,
                                onAddManually = { item ->
                                    editing = null
                                    reviewPrefill = item
                                    screen = Screen.ADD
                                },
                                onBack = { screen = Screen.HOME }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SectionLabel(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text.uppercase(),
        color = color,
        style = MaterialTheme.typography.labelMedium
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
            TraceVectorIcon(kind = TraceIconKind.EXPORT, size = 20.dp)
        }
    } else {
        ExpressiveOutlinedPillButton(
            onClick = launchExport,
            modifier = modifier
        ) {
            TraceVectorIcon(kind = TraceIconKind.EXPORT, size = 18.dp)
            Spacer(Modifier.width(8.dp))
            Text("Export CSV (${transactions.size})")
        }
    }
}

private fun dayLabel(millis: Long): String {
    val cal = Calendar.getInstance()
    val today = cal.get(Calendar.DAY_OF_YEAR)
    val year = cal.get(Calendar.YEAR)
    val txCal = Calendar.getInstance().apply { timeInMillis = millis }
    return when {
        txCal.get(Calendar.YEAR) == year && txCal.get(Calendar.DAY_OF_YEAR) == today -> "Today"
        txCal.get(Calendar.YEAR) == year && txCal.get(Calendar.DAY_OF_YEAR) == today - 1 -> "Yesterday"
        else -> SimpleDateFormat("d MMMM", Locale.ENGLISH).format(Date(millis))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeScreen(
    repository: TraceRepository,
    listState: LazyListState,
    pendingReviewCount: Int,
    onOpenReview: () -> Unit,
    onOpenSummary: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (TransactionEntity) -> Unit
) {
    val transactions by repository.transactions.collectAsState(initial = emptyList())
    val budgetText by repository.monthlyBudgetPaise.collectAsState(initial = null)
    val budgetPaise = budgetText?.toLongOrNull()
    var showBudgetDialog by remember { mutableStateOf(false) }

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var datePreset by remember { mutableStateOf(TransactionFilter.DatePreset.ALL) }
    var selectedMode by remember { mutableStateOf<String?>(null) }
    var minText by remember { mutableStateOf("") }
    var maxText by remember { mutableStateOf("") }
    var showFilters by remember { mutableStateOf(false) }

    val now = Calendar.getInstance()
    val snapshots = remember(transactions) { transactions.map { it.toSnapshot() } }
    val summary = remember(snapshots) {
        MonthlySummary.summarise(
            snapshots,
            year = now.get(Calendar.YEAR),
            month = now.get(Calendar.MONTH) + 1,
            daysElapsed = now.get(Calendar.DAY_OF_MONTH)
        )
    }
    val budgetStatus = BudgetAlerts.evaluate(summary.totalSpentPaise, budgetPaise)
    val monthName = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(Date())

    val presentCategories = remember(snapshots) {
        TransactionFilter.categoriesPresent(snapshots)
    }
    val effectiveCategory = selectedCategory?.takeIf { it in presentCategories }
    val presentModes = remember(snapshots) {
        TransactionFilter.modesPresent(snapshots)
    }
    val effectiveMode = selectedMode?.takeIf { it in presentModes }
    val filteredSnapshots = remember(
        snapshots, query, effectiveCategory, datePreset,
        effectiveMode, minText, maxText
    ) {
        val (from, to) = TransactionFilter.dateRange(
            datePreset, System.currentTimeMillis()
        )
        TransactionFilter.filter(
            snapshots, query, effectiveCategory,
            fromMillis = from, toMillis = to,
            minPaise = Money.parseRupeesToPaise(minText),
            maxPaise = Money.parseRupeesToPaise(maxText),
            mode = effectiveMode
        )
    }
    val filtered = remember(transactions, filteredSnapshots) {
        val queues = transactions.groupBy { it.toSnapshot() }
            .mapValues { ArrayDeque(it.value) }
        filteredSnapshots.mapNotNull { queues[it]?.removeFirstOrNull() }
    }
    val isFiltering = query.isNotBlank() || effectiveCategory != null ||
        datePreset != TransactionFilter.DatePreset.ALL ||
        effectiveMode != null || minText.isNotBlank() || maxText.isNotBlank()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    monthName.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            val animatedTotal by animateFloatAsState(
                targetValue = summary.totalSpentPaise.toFloat(),
                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                label = "monthTotal"
            )
            Text(
                Money.formatPaise(animatedTotal.toLong()),
                style = MaterialTheme.typography.displayLarge
            )
            Spacer(Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        "${summary.transactionCount} txn${if (summary.transactionCount == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        "${Money.formatPaise(summary.averagePerDayPaise)}/day avg",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            BudgetCard(
                budgetPaise = budgetPaise,
                spentPaise = summary.totalSpentPaise,
                status = budgetStatus,
                onChangeBudget = { showBudgetDialog = true }
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveQuickActionTile(
                    label = "Add",
                    onClick = onAdd,
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    TraceVectorIcon(kind = TraceIconKind.ADD, size = 20.dp)
                }
                ExpressiveQuickActionTile(
                    label = "Summary",
                    onClick = onOpenSummary,
                    modifier = Modifier.weight(1f)
                ) {
                    TraceVectorIcon(kind = TraceIconKind.SUMMARY, size = 20.dp)
                }
                Box(modifier = Modifier.weight(1f)) {
                    ExportCsvButton(transactions)
                }
            }
            if (pendingReviewCount > 0) {
                Spacer(Modifier.height(12.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth().clickable { onOpenReview() }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TraceVectorIcon(kind = TraceIconKind.REVIEW, size = 20.dp)
                        Text(
                            "$pendingReviewCount SMS need${if (pendingReviewCount == 1) "s" else ""} " +
                                "review — tap to add manually",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel("Transactions")
                if (isFiltering) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            "${filtered.size} of ${transactions.size}",
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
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
                            size = 18.dp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                Surface(
                    onClick = { showFilters = !showFilters },
                    shape = RoundedCornerShape(50),
                    color = if (showFilters) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (showFilters) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        TraceVectorIcon(kind = TraceIconKind.FILTER, size = 20.dp)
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
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionLabel("Date range")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(TransactionFilter.DatePreset.entries) { preset ->
                                FilterChip(
                                    selected = datePreset == preset,
                                    onClick = { datePreset = preset },
                                    label = { Text(preset.label) },
                                    shape = RoundedCornerShape(50)
                                )
                            }
                        }
                        if (presentModes.isNotEmpty()) {
                            SectionLabel("Payment mode")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    FilterChip(
                                        selected = effectiveMode == null,
                                        onClick = { selectedMode = null },
                                        label = { Text("All apps") },
                                        shape = RoundedCornerShape(50)
                                    )
                                }
                                items(presentModes) { mode ->
                                    FilterChip(
                                        selected = effectiveMode == mode,
                                        onClick = {
                                            selectedMode =
                                                if (effectiveMode == mode) null else mode
                                        },
                                        label = { Text(mode) },
                                        shape = RoundedCornerShape(50)
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = minText,
                                onValueChange = { minText = it },
                                label = { Text("Min ₹") },
                                singleLine = true,
                                shape = MaterialTheme.shapes.medium,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = maxText,
                                onValueChange = { maxText = it },
                                label = { Text("Max ₹") },
                                singleLine = true,
                                shape = MaterialTheme.shapes.medium,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        if (presentCategories.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    shape = MaterialTheme.shapes.extraLarge,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ExpressivePolygonBadge(size = 54.dp, vertices = 8) {
                            TraceVectorIcon(kind = TraceIconKind.ADD, size = 22.dp)
                        }
                        Text(
                            "Nothing here yet",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            "Tap \"Add expense\" and log your first spend — " +
                                "try ₹250 at Swiggy. Or turn on auto-tracking " +
                                "in Profile and let your bank SMS do it.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ExpressivePillButton(onClick = onAdd) {
                            Text("Add transaction")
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
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text(
                            "No transactions match" +
                                (if (query.isNotBlank()) " \"$query\"" else "") +
                                (effectiveCategory?.let { " in $it" } ?: "") + ".",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        ExpressiveOutlinedPillButton(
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
                Spacer(Modifier.height(6.dp))
                SectionLabel(label)
            }
            itemsIndexed(dayTxs, key = { _, tx -> tx.id }) { index, tx ->
                val shape = when {
                    dayTxs.size == 1 -> RoundedCornerShape(22.dp)
                    index == 0 -> RoundedCornerShape(
                        topStart = 22.dp, topEnd = 22.dp,
                        bottomStart = 6.dp, bottomEnd = 6.dp
                    )
                    index == dayTxs.lastIndex -> RoundedCornerShape(
                        topStart = 6.dp, topEnd = 6.dp,
                        bottomStart = 22.dp, bottomEnd = 22.dp
                    )
                    else -> RoundedCornerShape(6.dp)
                }
                TransactionRow(
                    tx = tx,
                    shape = shape,
                    modifier = Modifier.animateItem(
                        fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                        placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
                    ),
                    onClick = { onEdit(tx) }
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
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (color != null) {
                    Box(
                        Modifier.size(8.dp).clip(CircleShape).background(color)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(label, maxLines = 1, softWrap = false)
            }
        },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.onSurface,
            selectedLabelColor = MaterialTheme.colorScheme.surface,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        border = null
    )
}

@Composable
private fun BudgetCard(
    budgetPaise: Long?,
    spentPaise: Long,
    status: BudgetStatus,
    onChangeBudget: () -> Unit
) {
    val dark = isSystemInDarkTheme()
    val cardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val cardText = MaterialTheme.colorScheme.onSurface
    val accent = TraceLime
    val warningColor = if (dark) BudgetWarningDark else BudgetWarning
    val overColor = if (dark) BudgetOverDark else BudgetOver
    val safeGreen = if (dark) TracePositiveDark else TracePositive
    val barColor = when (status.alert) {
        BudgetAlert.NONE -> accent
        BudgetAlert.WARNING -> warningColor
        BudgetAlert.OVER -> overColor
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = cardBg, contentColor = cardText
        ),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel("Monthly budget", color = cardText.copy(alpha = 0.65f))
                if (budgetPaise != null) {
                    TextButton(onClick = onChangeBudget) { Text("Change") }
                }
            }
            Spacer(Modifier.height(4.dp))
            if (budgetPaise == null || status.leftPaise == null) {
                Text(
                    "No budget set yet",
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Set one and Trace will warn you here at 80% and 100%.",
                    color = cardText.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(14.dp))
                ExpressivePillButton(onClick = onChangeBudget) {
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
                    color = cardText.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                if (left > 0) {
                    val nowCal = Calendar.getInstance()
                    val daysInMonth = nowCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                    val daysLeft = (daysInMonth - nowCal.get(Calendar.DAY_OF_MONTH) + 1)
                        .coerceAtLeast(1)
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = safeGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            "${Money.formatPaise(left / daysLeft)}/day safe to spend " +
                                "· $daysLeft ${if (daysLeft == 1) "day" else "days"} left",
                            color = safeGreen,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                ExpressiveWavyProgressBar(
                    progress = (percent.coerceIn(0.0, 100.0) / 100.0).toFloat(),
                    color = barColor,
                    height = 14.dp,
                    animateWave = status.alert != BudgetAlert.NONE
                )
                if (status.alert != BudgetAlert.NONE) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = barColor.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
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
                            color = barColor,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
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
    onSave: (Long) -> Unit
) {
    var text by remember {
        mutableStateOf(currentPaise?.let { Money.paiseToEditableText(it) } ?: "")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Monthly budget") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Budget in ₹ (e.g. 10000)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = MaterialTheme.shapes.medium
            )
        },
        confirmButton = {
            TextButton(onClick = {
                Money.parseRupeesToPaise(text)?.let(onSave)
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun TransactionRow(
    tx: TransactionEntity,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val dark = isSystemInDarkTheme()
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
    val date = SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH)
        .format(Date(tx.timestampMillis))
    val categoryColor = CategoryColors.forCategory(tx.category)
    val initial = tx.merchant.trim().firstOrNull()?.uppercase() ?: "?"

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .clip(shape)
            .clickable { onClick() },
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(categoryColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    initial,
                    color = categoryColor,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 19.sp
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    tx.merchant.ifBlank { "(no name)" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${tx.category} · ${direction.label} · $date" +
                        (if (tx.mergedCount > 0) " · merged ×${tx.mergedCount}" else "") +
                        (if (tx.manuallyEdited) " · edited" else ""),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (tx.note.isNotBlank()) {
                    Text(
                        tx.note,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                "$sign${Money.formatPaise(tx.amountPaise)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = amountColor
            )
        }
    }
}

// ---------------------------------------------------------------- Monthly summary

@Composable
private fun SummaryScreen(repository: TraceRepository) {
    val transactions by repository.transactions.collectAsState(initial = emptyList())
    val now = Calendar.getInstance()
    val snapshots = remember(transactions) { transactions.map { it.toSnapshot() } }
    val summary: MonthSummary = remember(snapshots) {
        MonthlySummary.summarise(
            snapshots,
            year = now.get(Calendar.YEAR),
            month = now.get(Calendar.MONTH) + 1,
            daysElapsed = now.get(Calendar.DAY_OF_MONTH)
        )
    }
    val monthName = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(Date())
    val maxNet = summary.byCategory.maxOfOrNull { it.netPaise } ?: 0L

    Column(
        modifier = Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(50)
        ) {
            Text(
                monthName.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
        Text(
            Money.formatPaise(summary.totalSpentPaise),
            style = MaterialTheme.typography.displayLarge
        )
        Text(
            "net spent so far this month",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
        DailySpendBarsCard(dailySpendThisMonth(transactions))

        Spacer(Modifier.height(4.dp))
        SectionLabel("Where it went")
        if (summary.byCategory.isEmpty()) {
            Text(
                "No spending recorded this month yet. Add a transaction " +
                    "or turn on auto-tracking in Profile, and the breakdown " +
                    "will appear here.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    summary.byCategory.forEach { spend ->
                        val color = CategoryColors.forCategory(spend.category)
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier.size(10.dp).clip(CircleShape)
                                            .background(color)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        spend.category,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    "${Money.formatPaise(spend.netPaise)} · " +
                                        "${(spend.shareOfTotal * 100).toInt()}%",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            val fraction = if (maxNet > 0) {
                                (spend.netPaise.coerceAtLeast(0).toFloat() / maxNet)
                            } else 0f
                            ExpressiveWavyProgressBar(
                                progress = fraction,
                                color = color,
                                height = 12.dp,
                                animateWave = false
                            )
                            CategoryBudgetRow(
                                repository = repository,
                                category = spend.category,
                                spentPaise = spend.netPaise
                            )
                        }
                    }
                }
            }
        }

        val topMerchants = remember(snapshots) {
            Insights.topMerchants(
                snapshots,
                now.get(Calendar.YEAR),
                now.get(Calendar.MONTH) + 1
            )
        }
        val momPercent = remember(snapshots) {
            Insights.monthOverMonthPercent(
                snapshots,
                now.get(Calendar.YEAR),
                now.get(Calendar.MONTH) + 1
            )
        }
        val recurring = remember(snapshots) { Insights.recurring(snapshots) }
        if (topMerchants.isNotEmpty() || momPercent != null || recurring.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            SectionLabel("Insights")
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    momPercent?.let { percent ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text(
                                if (percent >= 0) {
                                    "Spending is ${formatPercent(percent)}% higher " +
                                        "than last month so far."
                                } else {
                                    "Spending is ${formatPercent(-percent)}% lower " +
                                        "than last month so far. Nice."
                                },
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    if (topMerchants.isNotEmpty()) {
                        Text(
                            "Top merchants",
                            style = MaterialTheme.typography.titleSmall
                        )
                        topMerchants.forEach { merchant ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${merchant.merchant} ×${merchant.count}")
                                Text(
                                    Money.formatPaise(merchant.netPaise),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    if (recurring.isNotEmpty()) {
                        Text(
                            "Looks recurring",
                            style = MaterialTheme.typography.titleSmall
                        )
                        recurring.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${item.merchant} · ${item.monthsSeen} months")
                                Text(
                                    "~${Money.formatPaise(item.typicalPaise)}/mo",
                                    fontWeight = FontWeight.SemiBold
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
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(Modifier.height(4.dp))
        ExportCsvButton(transactions, modifier = Modifier.fillMaxWidth())
        Text(
            "Exports every transaction (all months) as a CSV file you " +
                "can open in a spreadsheet. You choose where it goes — " +
                "Trace needs no storage permission.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(24.dp))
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
            Text(if (budgetPaise == null) "Set budget" else "Change")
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
            }
        )
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = MaterialTheme.shapes.large,
        modifier = modifier
    ) {
        Column(Modifier.padding(16.dp)) {
            SectionLabel(label)
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}

// ---------------------------------------------------------------- Add / Edit

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddEditScreen(
    repository: TraceRepository,
    existing: TransactionEntity?,
    prefillNote: String = "",
    onSaved: (() -> Unit)? = null,
    onDeleted: ((TransactionEntity) -> Unit)? = null,
    onDone: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val customCategories by repository.customCategories.collectAsState(initial = emptyList())

    var amountText by remember(existing?.id) {
        mutableStateOf(existing?.let { Money.paiseToEditableText(it.amountPaise) } ?: "")
    }
    var merchant by remember(existing?.id) { mutableStateOf(existing?.merchant ?: "") }
    var category by remember(existing?.id) {
        mutableStateOf(existing?.category ?: Categories.UNCATEGORISED)
    }
    var categoryTouched by remember(existing?.id) { mutableStateOf(existing != null) }
    var direction by remember(existing?.id) {
        mutableStateOf(existing?.let { Direction.fromName(it.direction) } ?: Direction.DEBIT)
    }
    var note by remember(existing?.id, prefillNote) {
        mutableStateOf(existing?.note ?: prefillNote)
    }
    var error by remember { mutableStateOf<String?>(null) }
    var newCustomCategory by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }

    val allCategories = Categories.builtIn + customCategories.map { it.name }

    Column(
        modifier = Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (existing != null && existing.sourceBody.isNotBlank()) {
            val context = LocalContext.current
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionLabel(
                        "Original ${if (existing.source == "SMS") "SMS" else "alert"}" +
                            if (existing.sourceSender.isNotBlank())
                                " · ${existing.sourceSender}" else ""
                    )
                    Text(
                        existing.sourceBody,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (existing.source == "SMS" && existing.sourceSender.isNotBlank()) {
                        TextButton(onClick = {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse("sms:" + existing.sourceSender)
                                    )
                                )
                            }
                        }) { Text("Open in Messages") }
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount") },
                    prefix = { Text("₹ ", style = MaterialTheme.typography.headlineMedium) },
                    textStyle = MaterialTheme.typography.headlineMedium,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = merchant,
                    onValueChange = {
                        merchant = it
                        if (!categoryTouched) category = Categories.categorise(it)
                    },
                    label = { Text("Merchant / who (e.g. Swiggy)") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        SectionLabel("Type")
        ExpressiveSegmentedRow(
            options = Direction.entries,
            selected = direction,
            label = { it.label },
            onSelect = { direction = it }
        )

        SectionLabel("Category")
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
                }
            }
        }

        if (customCategories.size < Categories.MAX_FREE_CUSTOM) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newCustomCategory,
                    onValueChange = { newCustomCategory = it },
                    label = { Text("New custom category") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f)
                )
                ExpressiveOutlinedPillButton(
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
            Text(
                "Free plan: up to ${Categories.MAX_FREE_CUSTOM} custom categories " +
                    "(${customCategories.size} used).",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }

        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Note (optional)") },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        )

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        ExpressivePillButton(
            onClick = {
                val paise = Money.parseRupeesToPaise(amountText)
                if (paise == null) {
                    error = "Enter a valid amount greater than ₹0."
                    return@ExpressivePillButton
                }
                val normalisedMerchant = Categories.normaliseMerchant(merchant)
                scope.launch {
                    if (existing == null) {
                        repository.addTransaction(
                            TransactionEntity(
                                amountPaise = paise,
                                merchant = normalisedMerchant,
                                category = category,
                                direction = direction.name,
                                timestampMillis = System.currentTimeMillis(),
                                note = note.trim(),
                                source = "MANUAL"
                            )
                        )
                    } else {
                        repository.updateTransaction(
                            existing.copy(
                                amountPaise = paise,
                                merchant = normalisedMerchant,
                                category = category,
                                direction = direction.name,
                                note = note.trim(),
                                manuallyEdited = existing.manuallyEdited ||
                                    paise != existing.amountPaise
                            )
                        )
                    }
                    repository.rememberMerchantCategory(normalisedMerchant, category)
                    onSaved?.invoke()
                    onDone()
                }
            },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) { Text(if (existing == null) "Save expense" else "Save changes") }

        ExpressiveOutlinedPillButton(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Cancel") }

        if (existing != null && existing.mergedCount > 0) {
            Spacer(Modifier.height(4.dp))
            ExpressiveOutlinedPillButton(
                onClick = {
                    scope.launch {
                        repository.unmerge(existing.id)
                        onDone()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Unmerge duplicates (${existing.mergedCount})") }
            Text(
                "Trace merged ${existing.mergedCount} duplicate " +
                    "alert${if (existing.mergedCount == 1) "" else "s"} into this one. " +
                    "Unmerging shows them again as separate transactions.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (existing != null) {
            Spacer(Modifier.height(4.dp))
            ExpressiveOutlinedPillButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
            ) { Text("Delete this transaction") }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete transaction?") },
            text = { Text("You can undo this right after deleting.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        repository.deleteTransaction(existing)
                        onDeleted?.invoke(existing)
                        onDone()
                    }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}
