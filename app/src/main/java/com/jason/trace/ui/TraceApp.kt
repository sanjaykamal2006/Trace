package com.jason.trace.ui

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt as PlatformBiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jason.trace.core.AppLock
import com.jason.trace.core.BillSplit
import com.jason.trace.core.Insights
import com.jason.trace.core.BackupCodec
import com.jason.trace.core.BackupCrypto
import com.jason.trace.core.BackupData
import com.jason.trace.core.BackupException
import com.jason.trace.core.BudgetAlert
import com.jason.trace.core.BudgetAlerts
import com.jason.trace.core.BudgetStatus
import com.jason.trace.core.Categories
import com.jason.trace.core.CsvExport
import com.jason.trace.core.Direction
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** State of a 90-day SMS history import, shown in About. */
sealed interface ImportState {
    data class Running(val checked: Int) : ImportState
    data class Done(val result: ImportResult) : ImportState
}

private enum class Screen { HOME, SUMMARY, SPLITS, ADD, ABOUT, REVIEW }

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

@Composable
fun TraceApp(repository: TraceRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Onboarding gate: null while loading, so the first frame never
    // flashes the onboarding screens for a user who already did them.
    var onboardingDone by remember { mutableStateOf<Boolean?>(null) }
    val autoTrackingText by repository
        .observeSetting(TraceDatabase.KEY_AUTO_TRACKING)
        .collectAsState(initial = null)
    val pendingReview by repository.pendingReview.collectAsState(initial = emptyList())
    var importState by remember { mutableStateOf<ImportState?>(null) }

    var screen by remember { mutableStateOf(Screen.HOME) }

    // Android back / edge-swipe: go Home from any screen instead of
    // leaving the app. Back from Home exits (system default).
    BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }
    var editing by remember { mutableStateOf<TransactionEntity?>(null) }
    var reviewPrefill by remember { mutableStateOf<UnparsedSmsEntity?>(null) }

    // App lock (slice 5): null while the setting loads.
    var locked by remember { mutableStateOf<Boolean?>(null) }
    var lockError by remember { mutableStateOf<String?>(null) }
    var backgroundedAt by remember { mutableStateOf<Long?>(null) }
    val appLockText by repository
        .observeSetting(TraceDatabase.KEY_APP_LOCK)
        .collectAsState(initial = null)
    val appLockEnabled = appLockText == "true"

    LaunchedEffect(Unit) {
        val done = repository.isOnboardingDone()
        onboardingDone = done
        locked = AppLock.lockOnColdStart(repository.isAppLockEnabled(), done)
    }

    val activity = context as? ComponentActivity

    // Android 8/9 have no platform BiometricPrompt with credential
    // fallback, so they use the keyguard confirm-credential screen
    // (which itself offers fingerprint where enrolled).
    var pendingAuth by remember {
        mutableStateOf<Pair<() -> Unit, (String) -> Unit>?>(null)
    }
    val credentialLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pending = pendingAuth
        pendingAuth = null
        if (result.resultCode == Activity.RESULT_OK) pending?.first?.invoke()
        else pending?.second?.invoke("Authentication cancelled")
    }

    fun authenticate(title: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val builder = PlatformBiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle("Trace keeps your money data on this phone only")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            }
            builder.build().authenticate(
                CancellationSignal(),
                ContextCompat.getMainExecutor(context),
                object : PlatformBiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: PlatformBiometricPrompt.AuthenticationResult
                    ) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(
                        errorCode: Int,
                        errString: CharSequence
                    ) {
                        onError(errString.toString())
                    }
                }
            )
        } else {
            val keyguard = context.getSystemService(
                android.content.Context.KEYGUARD_SERVICE
            ) as KeyguardManager
            val intent = keyguard.createConfirmDeviceCredentialIntent(
                title, "Trace keeps your money data on this phone only"
            )
            if (intent == null) {
                onError("No screen lock is set up on this phone")
            } else {
                pendingAuth = onSuccess to onError
                credentialLauncher.launch(intent)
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

    // Re-lock after 30s in the background (AppLock policy).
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
        if (importState is ImportState.Running) {
            // Already running — ignore extra taps.
        } else scope.launch {
            importState = ImportState.Running(0)
            val result = SmsHistoryImporter.importFromInbox(context, repository) { checked ->
                importState = ImportState.Running(checked)
            }
            importState = ImportState.Done(result)
        }
    }

    // Registered at the top level so it works from both onboarding
    // and Settings. Granting runs the 90-day import once; denying
    // leaves the app fully usable in manual-only mode.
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

    val snackbarHostState = remember {
        androidx.compose.material3.SnackbarHostState()
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      Box(modifier = Modifier.fillMaxSize()) {
        // Local copy: a delegated property can't be smart-cast in a when.
        val done = onboardingDone
        when {
            done == null || locked == null -> {
                // Still loading settings — show nothing yet.
            }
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
                Column(modifier = Modifier.fillMaxSize()) {
                    // Wordmark + Add. The accent dot is the whole logo.
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .statusBarsPadding()
                            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Trace",
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                ".",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Button(
                            onClick = ::openAdd,
                            shape = RoundedCornerShape(50)
                        ) { Text("+ Add") }
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = screen,
                        transitionSpec = {
                            (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 12 })
                                .togetherWith(fadeOut(tween(160)))
                        },
                        label = "screen"
                    ) { current ->
                    Box(modifier = Modifier.fillMaxSize().padding(bottom = 92.dp)) {
                    when (current) {
                        Screen.HOME -> HomeScreen(
                            repository = repository,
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
                                        duration = androidx.compose.material3
                                            .SnackbarDuration.Short
                                    )
                                    if (result == androidx.compose.material3
                                            .SnackbarResult.ActionPerformed
                                    ) {
                                        repository.addTransaction(deleted)
                                    }
                                }
                            },
                            onDone = { editing = null; reviewPrefill = null; screen = Screen.HOME }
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
                    // Bottom navigation anchored to the screen edge,
                    // icon + label, hairline top divider. Jason
                    // rejected the floating text-only pill.
                    if (screen != Screen.ADD) {
                        Column(
                            modifier = Modifier.align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .navigationBarsPadding()
                        ) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.weight(1f)) { NavItem(NavIcon.HOME, "Home", screen == Screen.HOME) { screen = Screen.HOME } }
                                Box(Modifier.weight(1f)) { NavItem(NavIcon.SUMMARY, "Summary", screen == Screen.SUMMARY) { screen = Screen.SUMMARY } }
                                if (pendingReview.isNotEmpty()) {
                                    Box(Modifier.weight(1f)) { NavItem(NavIcon.REVIEW, "Review", screen == Screen.REVIEW) { screen = Screen.REVIEW } }
                                }
                                Box(Modifier.weight(1f)) { NavItem(NavIcon.SPLITS, "Splits", screen == Screen.SPLITS) { screen = Screen.SPLITS } }
                                Box(Modifier.weight(1f)) { NavItem(NavIcon.ABOUT, "Profile", screen == Screen.ABOUT) { screen = Screen.ABOUT } }
                            }
                        }
                    }
                    }
                }
            }
        }
        androidx.compose.material3.SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
                .padding(16.dp)
        )
      }
    }
}

private enum class NavIcon { HOME, SUMMARY, REVIEW, SPLITS, ABOUT }

@Composable
private fun NavItem(icon: NavIcon, label: String, selected: Boolean, onClick: () -> Unit) {
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "navFg"
    )
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.clip(RoundedCornerShape(50))
                .background(
                    if (selected) MaterialTheme.colorScheme.surfaceVariant
                    else Color.Transparent
                )
                .padding(horizontal = 16.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
        Canvas(Modifier.size(24.dp)) {
            val stroke = Stroke(width = 2.dp.toPx())
            val w = size.width; val h = size.height
            when (icon) {
                NavIcon.HOME -> {
                    val path = Path().apply {
                        moveTo(w * 0.15f, h * 0.55f); lineTo(w * 0.5f, h * 0.18f)
                        lineTo(w * 0.85f, h * 0.55f)
                        moveTo(w * 0.28f, h * 0.45f); lineTo(w * 0.28f, h * 0.85f)
                        lineTo(w * 0.72f, h * 0.85f); lineTo(w * 0.72f, h * 0.45f)
                    }
                    drawPath(path, fg, style = stroke)
                }
                NavIcon.SUMMARY -> {
                    listOf(0.35f, 0.6f, 0.85f).forEachIndexed { i, top ->
                        val x = w * (0.22f + i * 0.28f)
                        drawLine(fg, androidx.compose.ui.geometry.Offset(x, h * 0.85f),
                            androidx.compose.ui.geometry.Offset(x, h * (1f - top)), stroke.width)
                    }
                }
                NavIcon.REVIEW -> {
                    drawRect(fg, topLeft = androidx.compose.ui.geometry.Offset(w * 0.18f, h * 0.25f),
                        size = androidx.compose.ui.geometry.Size(w * 0.64f, h * 0.55f), style = stroke)
                    drawLine(fg, androidx.compose.ui.geometry.Offset(w * 0.18f, h * 0.62f),
                        androidx.compose.ui.geometry.Offset(w * 0.82f, h * 0.62f), stroke.width)
                }
                NavIcon.SPLITS -> {
                    drawCircle(fg, radius = w * 0.16f,
                        center = androidx.compose.ui.geometry.Offset(w * 0.35f, h * 0.38f), style = stroke)
                    drawCircle(fg, radius = w * 0.16f,
                        center = androidx.compose.ui.geometry.Offset(w * 0.68f, h * 0.38f), style = stroke)
                    drawLine(fg, androidx.compose.ui.geometry.Offset(w * 0.2f, h * 0.82f),
                        androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.62f), stroke.width)
                    drawLine(fg, androidx.compose.ui.geometry.Offset(w * 0.83f, h * 0.82f),
                        androidx.compose.ui.geometry.Offset(w * 0.53f, h * 0.62f), stroke.width)
                }
                NavIcon.ABOUT -> {
                    drawCircle(fg, radius = w * 0.36f,
                        center = androidx.compose.ui.geometry.Offset(w / 2, h / 2), style = stroke)
                    drawCircle(fg, radius = 1.6.dp.toPx(),
                        center = androidx.compose.ui.geometry.Offset(w / 2, h * 0.34f))
                    drawLine(fg, androidx.compose.ui.geometry.Offset(w / 2, h * 0.46f),
                        androidx.compose.ui.geometry.Offset(w / 2, h * 0.68f), stroke.width)
                }
            }
        }
        }
        Spacer(Modifier.height(2.dp))
        Text(label, color = fg,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1, fontSize = 11.sp)
    }
}

/** Small uppercase section label, e.g. "DECEMBER 2026" / "TRANSACTIONS". */
@Composable
private fun SectionLabel(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text.uppercase(Locale.ENGLISH),
        style = MaterialTheme.typography.labelMedium,
        color = color
    )
}

// ---------------------------------------------------------------- CSV export

/**
 * Export all transactions as CSV via the Storage Access Framework
 * (CreateDocument): the user picks where the file goes, so Trace needs
 * no storage permission at all. Cancelling the picker does nothing.
 */
@Composable
private fun ExportCsvButton(
    transactions: List<TransactionEntity>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(transactions)

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val csv = CsvExport.toCsv(latest.map { it.toSnapshot() })
        val count = latest.size
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open the file")
                }.isSuccess
            }
            Toast.makeText(
                context,
                if (ok) "Exported $count transaction${if (count == 1) "" else "s"} to CSV"
                else "Export failed — try a different location",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.size(56.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable {
                    val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    launcher.launch("trace-transactions-$stamp.csv")
                },
            contentAlignment = Alignment.Center
        ) {
            Text("↓", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        Text("Export", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun QuickAction(glyph: String, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.size(56.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Text(glyph, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

// ---------------------------------------------------------------- Home

private fun dayLabel(millis: Long): String {
    val cal = Calendar.getInstance()
    val today = cal.get(Calendar.DAY_OF_YEAR) to cal.get(Calendar.YEAR)
    cal.add(Calendar.DAY_OF_YEAR, -1)
    val yesterday = cal.get(Calendar.DAY_OF_YEAR) to cal.get(Calendar.YEAR)
    val txCal = Calendar.getInstance().apply { timeInMillis = millis }
    val txDay = txCal.get(Calendar.DAY_OF_YEAR) to txCal.get(Calendar.YEAR)
    return when (txDay) {
        today -> "Today"
        yesterday -> "Yesterday"
        else -> SimpleDateFormat("d MMMM", Locale.ENGLISH).format(Date(millis))
    }
}

@Composable
private fun HomeScreen(
    repository: TraceRepository,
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
    var datePreset by remember {
        mutableStateOf(TransactionFilter.DatePreset.ALL)
    }
    var selectedMode by remember { mutableStateOf<String?>(null) }
    var minText by remember { mutableStateOf("") }
    var maxText by remember { mutableStateOf("") }
    var showFilters by remember { mutableStateOf(false) }

    val now = Calendar.getInstance()
    val snapshots = remember(transactions) { transactions.map { it.toSnapshot() } }
    // Same aggregation the Summary screen uses, so the two can never
    // disagree: net spend = debits minus refunds (see Slice3Logic).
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
    // If the selected category vanished (last one deleted/edited),
    // fall back to All instead of showing a mysteriously empty list.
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
    // Map back to entities for editing; snapshots keep input order and
    // entities are unique by id, so match on the full snapshot content
    // via a queue per snapshot to stay correct with duplicates.
    val filtered = remember(transactions, filteredSnapshots) {
        val queues = transactions.groupBy { it.toSnapshot() }
            .mapValues { ArrayDeque(it.value) }
        filteredSnapshots.mapNotNull { queues[it]?.removeFirstOrNull() }
    }
    val isFiltering = query.isNotBlank() || effectiveCategory != null ||
        datePreset != TransactionFilter.DatePreset.ALL ||
        effectiveMode != null || minText.isNotBlank() || maxText.isNotBlank()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            SectionLabel(monthName)
            Spacer(Modifier.height(2.dp))
            val animatedTotal by animateFloatAsState(
                targetValue = summary.totalSpentPaise.toFloat(),
                animationSpec = tween(700), label = "monthTotal"
            )
            Text(
                Money.formatPaise(animatedTotal.toLong()),
                style = MaterialTheme.typography.displayLarge
            )
            Text(
                "spent this month · ${summary.transactionCount} " +
                    "transaction${if (summary.transactionCount == 1) "" else "s"} · " +
                    "${Money.formatPaise(summary.averagePerDayPaise)}/day",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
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
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                QuickAction("+", "Add", onAdd)
                QuickAction("≡", "Summary", onOpenSummary)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
                    Text(
                        "$pendingReviewCount SMS need${if (pendingReviewCount == 1) "s" else ""} " +
                            "review — tap to add manually",
                        modifier = Modifier.padding(16.dp),
                        fontWeight = FontWeight.SemiBold
                    )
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
                    Text(
                        "${filtered.size} of ${transactions.size}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search merchant, note or category") },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent
                ),
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        TextButton(onClick = { query = "" }) { Text("Clear") }
                    }
                } else null,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { showFilters = !showFilters }) {
                Text(if (showFilters) "Hide filters" else "Filters: date, amount, payment app")
            }
            if (showFilters) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TransactionFilter.DatePreset.entries) { preset ->
                        FilterChip(
                            selected = datePreset == preset,
                            onClick = { datePreset = preset },
                            label = { Text(preset.label) }
                        )
                    }
                }
                if (presentModes.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = effectiveMode == null,
                                onClick = { selectedMode = null },
                                label = { Text("All payment apps") }
                            )
                        }
                        items(presentModes) { mode ->
                            FilterChip(
                                selected = effectiveMode == mode,
                                onClick = {
                                    selectedMode =
                                        if (effectiveMode == mode) null else mode
                                },
                                label = { Text(mode) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minText,
                        onValueChange = { minText = it },
                        label = { Text("Min ₹") },
                        singleLine = true,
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
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal
                        ),
                        modifier = Modifier.weight(1f)
                    )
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
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            "Nothing here yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Tap \"+ Add\" and add your first expense — " +
                                "try ₹250 at Swiggy. Or turn on auto-tracking " +
                                "in About and let your bank SMS do it.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onAdd, shape = RoundedCornerShape(50)) {
                            Text("Add transaction")
                        }
                    }
                }
            }
        } else if (filtered.isEmpty()) {
            item {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(
                        "No transactions match" +
                            (if (query.isNotBlank()) " \"$query\"" else "") +
                            (effectiveCategory?.let { " in $it" } ?: "") + ".",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            query = ""; selectedCategory = null
                            datePreset = TransactionFilter.DatePreset.ALL
                            selectedMode = null; minText = ""; maxText = ""
                        },
                        shape = RoundedCornerShape(50)
                    ) { Text("Clear search and filters") }
                }
            }
        }

        val grouped = filtered.groupBy { dayLabel(it.timestampMillis) }
        grouped.forEach { (label, dayTxs) ->
            item(key = "day-$label") {
                Spacer(Modifier.height(8.dp))
                SectionLabel(label)
            }
            items(dayTxs, key = { it.id }) { tx ->
                TransactionRow(tx) { onEdit(tx) }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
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

/** 2.5 stays "2.5"; 80.0 shows as "80", not "80.0". */
private fun formatPercent(percent: Double): String =
    if (percent % 1.0 == 0.0) percent.toInt().toString()
    else String.format(Locale.US, "%.1f", percent)

@Composable
private fun CategoryChip(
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
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        border = null
    )
}

/**
 * The budget hero card. Inverted colours (ink on paper, cream on
 * charcoal) so the money state stands out from everything else.
 * Amber at 80%+, red at 100%+ — in-app banner only, no notifications.
 */
@Composable
private fun BudgetCard(
    budgetPaise: Long?,
    spentPaise: Long,
    status: BudgetStatus,
    onChangeBudget: () -> Unit
) {
    val dark = isSystemInDarkTheme()
    val cardBg = MaterialTheme.colorScheme.surface
    val cardText = MaterialTheme.colorScheme.onSurface
    val accent = TraceLime
    val warningColor = if (dark) BudgetWarningDark else BudgetWarning
    val overColor = if (dark) BudgetOverDark else BudgetOver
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
            SectionLabel("Monthly budget", color = cardText.copy(alpha = 0.65f))
            Spacer(Modifier.height(8.dp))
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
                Button(
                    onClick = onChangeBudget,
                    shape = RoundedCornerShape(50)
                ) { Text("Set monthly budget") }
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
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${Money.formatPaise(left / daysLeft)}/day safe to spend " +
                            "· $daysLeft ${if (daysLeft == 1) "day" else "days"} left",
                        color = Color(0xFF2E9E4F),
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(Modifier.height(14.dp))
                // Progress bar: rounded track, fill clamped at 100%.
                Box(
                    Modifier.fillMaxWidth().height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    val targetFraction = (percent.coerceIn(0.0, 100.0) / 100).toFloat()
                    val fraction by animateFloatAsState(
                        targetValue = targetFraction,
                        animationSpec = spring(), label = "budgetBar"
                    )
                    if (fraction > 0f) {
                        Box(
                            Modifier.fillMaxWidth(fraction).height(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(barColor)
                        )
                    }
                }
                if (status.alert != BudgetAlert.NONE) {
                    Spacer(Modifier.height(12.dp))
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
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(Modifier.height(14.dp))
                TextButton(onClick = onChangeBudget) { Text("Change budget") }
            }
        }
    }
}

// Small helper so the dialog callback stays simple; uses a fresh scope
// tied to nothing critical (a single Room write).
private fun saveBudget(repository: TraceRepository, paise: Long) {
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
        repository.setMonthlyBudgetPaise(paise)
    }
}

@Composable
private fun BudgetDialog(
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
                singleLine = true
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
private fun TransactionRow(tx: TransactionEntity, onClick: () -> Unit) {
    val direction = Direction.fromName(tx.direction)
    val sign = when (direction) {
        Direction.DEBIT -> "-"
        Direction.CREDIT, Direction.REFUND -> "+"
        Direction.SELF_TRANSFER -> ""
    }
    val amountColor = when (direction) {
        Direction.CREDIT, Direction.REFUND -> Color(0xFF2E9E4F)
        Direction.SELF_TRANSFER -> MaterialTheme.colorScheme.onSurfaceVariant
        Direction.DEBIT -> MaterialTheme.colorScheme.onSurface
    }
    val date = SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH)
        .format(Date(tx.timestampMillis))
    val categoryColor = CategoryColors.forCategory(tx.category)
    val initial = tx.merchant.trim().firstOrNull()?.uppercase() ?: "?"

    Column(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Merchant-initial avatar in the category colour.
            Box(
                modifier = Modifier.size(46.dp).clip(CircleShape)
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
                        if (tx.mergedCount > 0) " · merged ×${tx.mergedCount}" else "" +
                        if (tx.manuallyEdited) " · edited" else "",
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
                fontWeight = FontWeight.Bold,
                color = amountColor
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
        SectionLabel(monthName)
        Text(
            Money.formatPaise(summary.totalSpentPaise),
            style = MaterialTheme.typography.displayLarge
        )
        Text(
            "net spent so far this month",
            color = MaterialTheme.colorScheme.onSurfaceVariant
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
        DailySpendBarsCard(dailySpendThisMonth(transactions))

        Spacer(Modifier.height(4.dp))
        SectionLabel("Where it went")
        if (summary.byCategory.isEmpty()) {
            Text(
                "No spending recorded this month yet. Add a transaction " +
                    "or turn on auto-tracking in About, and the breakdown " +
                    "will appear here.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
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
                            Box(
                                Modifier.fillMaxWidth().height(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                val fraction = if (maxNet > 0) {
                                    (spend.netPaise.coerceAtLeast(0).toFloat() / maxNet)
                                } else 0f
                                if (fraction > 0f) {
                                    Box(
                                        Modifier.fillMaxWidth(fraction).height(8.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(color)
                                    )
                                }
                            }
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

        // Slice 10 insights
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
        if (topMerchants.isNotEmpty() || momPercent != null ||
            recurring.isNotEmpty()
        ) {
            Spacer(Modifier.height(4.dp))
            SectionLabel("Insights")
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    momPercent?.let { percent ->
                        Text(
                            if (percent >= 0) {
                                "Spending is ${formatPercent(percent)}% higher " +
                                    "than last month so far."
                            } else {
                                "Spending is ${formatPercent(-percent)}% lower " +
                                    "than last month so far. Nice."
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (topMerchants.isNotEmpty()) {
                        Text(
                            "Top merchants",
                            style = MaterialTheme.typography.titleSmall
                        )
                        topMerchants.forEach { merchant ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${merchant.merchant} ×${merchant.count}"
                                )
                                Text(Money.formatPaise(merchant.netPaise))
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
                                horizontalArrangement =
                                    Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${item.merchant} · ${item.monthsSeen} months"
                                )
                                Text(
                                    "~${Money.formatPaise(item.typicalPaise)}/mo"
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
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = MaterialTheme.shapes.large,
        modifier = modifier
    ) {
        Column(Modifier.padding(16.dp)) {
            SectionLabel(label)
            Spacer(Modifier.height(4.dp))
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
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            if (existing == null) "Add transaction" else "Edit transaction",
            style = MaterialTheme.typography.headlineMedium
        )

        if (existing != null && existing.sourceBody.isNotBlank()) {
            val context = LocalContext.current
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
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
                    if (existing.source == "SMS" &&
                        existing.sourceSender.isNotBlank()
                    ) {
                        TextButton(onClick = {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(
                                            "sms:" + existing.sourceSender
                                        )
                                    )
                                )
                            }
                        }) { Text("Open in Messages") }
                    }
                }
            }
        }

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("Amount") },
            prefix = { Text("₹ ") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = merchant,
            onValueChange = {
                merchant = it
                // Auto-suggest a category from the merchant dictionary
                // until the user picks one themselves.
                if (!categoryTouched) category = Categories.categorise(it)
            },
            label = { Text("Merchant / who (e.g. Swiggy)") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        )

        SectionLabel("Type")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Direction.entries.forEach { option ->
                FilterChip(
                    selected = direction == option,
                    onClick = { direction = option },
                    label = { Text(option.label, maxLines = 1, softWrap = false) },
                    shape = RoundedCornerShape(50)
                )
            }
        }

        SectionLabel("Category")
        // FlowRow, not fixed 3-per-row: long names like "Entertainment"
        // get the width they need and wrap to the next line whole,
        // instead of being squeezed and breaking mid-word.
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
                OutlinedButton(
                    onClick = {
                        val name = newCustomCategory.trim()
                        if (name.isNotEmpty() && name !in allCategories) {
                            scope.launch { repository.addCustomCategory(name) }
                            category = name
                            categoryTouched = true
                            newCustomCategory = ""
                        }
                    },
                    shape = RoundedCornerShape(50)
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

        Button(
            onClick = {
                val paise = Money.parseRupeesToPaise(amountText)
                if (paise == null) {
                    error = "Enter a valid amount greater than ₹0."
                    return@Button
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
                    repository.rememberMerchantCategory(
                        normalisedMerchant, category
                    )
                    onSaved?.invoke()
                    onDone()
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(50)
        ) { Text(if (existing == null) "Save" else "Save changes") }

        OutlinedButton(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(50)
        ) { Text("Cancel") }

        if (existing != null && existing.mergedCount > 0) {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = {
                    scope.launch {
                        repository.unmerge(existing.id)
                        onDone()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(50)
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
            OutlinedButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(50),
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

// ---------------------------------------------------------------- Review queue

@Composable
private fun ReviewScreen(
    repository: TraceRepository,
    onAddManually: (UnparsedSmsEntity) -> Unit,
    onBack: () -> Unit
) {
    val pending by repository.pendingReview.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text("Review queue", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Trace couldn't read these messages, so it kept them instead " +
                "of dropping them. Tap \"Add manually\" to enter one by hand, " +
                "or \"Ignore\" if it's not a payment.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        if (pending.isEmpty()) {
            Text(
                "Nothing to review. When a bank SMS doesn't fit any " +
                    "format Trace knows, it will show up here.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(pending, key = { it.id }) { item ->
                val date = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH)
                    .format(Date(item.timestampMillis))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text(item.sender, style = MaterialTheme.typography.titleMedium)
                        Text(
                            date,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(item.body)
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onAddManually(item) },
                                shape = RoundedCornerShape(50)
                            ) { Text("Add manually") }
                            OutlinedButton(
                                onClick = {
                                    scope.launch { repository.markUnparsedIgnored(item.id) }
                                },
                                shape = RoundedCornerShape(50)
                            ) { Text("Ignore") }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(50)
        ) { Text("Back to Home") }
        Spacer(Modifier.height(24.dp))
    }
}

// ---------------------------------------------------------------- About / Settings

@Composable
private fun AboutScreen(
    repository: TraceRepository,
    autoTrackingEnabled: Boolean?,
    pendingReviewCount: Int,
    importState: ImportState?,
    onEnableAutoTracking: () -> Unit,
    onImportSms: () -> Unit,
    onOpenReview: () -> Unit,
    appLockEnabled: Boolean,
    onToggleAppLock: (Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    val transactions by repository.transactions.collectAsState(initial = emptyList())
    var confirmClear by remember { mutableStateOf(false) }
    var cleared by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Profile", style = MaterialTheme.typography.headlineMedium)
        ProfileCard(repository)
        Text(
            "SETTINGS",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge
        )

        AboutCard(title = "Appearance") {
            val themeMode by repository
                .observeSetting(TraceDatabase.KEY_THEME_MODE)
                .collectAsState(initial = null)
            Text("Theme")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "System", "light" to "Light", "dark" to "Dark")
                    .forEach { (mode, label) ->
                        FilterChip(
                            selected = (themeMode ?: "system") == mode,
                            onClick = { scope.launch { repository.setThemeMode(mode) } },
                            label = { Text(label) },
                            shape = RoundedCornerShape(50)
                        )
                    }
            }
        }

        AboutCard(title = "Auto-tracking") {
            Text(
                when (autoTrackingEnabled) {
                    true -> "On — Trace reads new bank and payment SMS as they " +
                        "arrive and turns them into expenses."
                    false -> "Off — manual entry only. Turn it on any time; " +
                        "Trace will ask for SMS permission."
                    null -> "Not set yet."
                }
            )
            if (autoTrackingEnabled != true) {
                OutlinedButton(
                    onClick = onEnableAutoTracking,
                    shape = RoundedCornerShape(50)
                ) { Text("Enable auto-tracking") }
            }
            if (autoTrackingEnabled == true) {
                OutlinedButton(
                    onClick = onImportSms,
                    shape = RoundedCornerShape(50)
                , enabled = importState !is ImportState.Running
                ) {
                    Text(
                        if (importState is ImportState.Running) "Importing…"
                        else "Import last 90 days of SMS"
                    )
                }
            }
            when (val state = importState) {
                is ImportState.Running -> Text(
                    "Importing… ${state.checked} messages checked so far."
                )
                is ImportState.Done -> Text(
                    "Done. Checked ${state.result.checked} messages: " +
                        "${state.result.imported} new expenses added, " +
                        "${state.result.merged} already in Trace (skipped), " +
                        "${state.result.needsReview} need your review, " +
                        "${state.result.ignored} ignored." +
                        if (state.result.topReviewSenders.isNotEmpty()) {
                            "\nReview senders: " + state.result.topReviewSenders
                                .joinToString(", ") { "${it.first} (${it.second})" }
                        } else "" +
                        if (state.result.topIgnoredSenders.isNotEmpty()) {
                            "\nTop ignored senders: " +
                                state.result.topIgnoredSenders
                                    .joinToString(", ") { "${it.first} (${it.second})" }
                        } else ""
                )
                null -> {}
            }
            if (pendingReviewCount > 0) {
                OutlinedButton(
                    onClick = onOpenReview,
                    shape = RoundedCornerShape(50)
                ) { Text("Review queue ($pendingReviewCount)") }
            }
        }

        AboutCard(title = "Payment notifications") {
            val context = LocalContext.current
            var listenerOn by remember {
                mutableStateOf(
                    androidx.core.app.NotificationManagerCompat
                        .getEnabledListenerPackages(context)
                        .contains(context.packageName)
                )
            }
            // Refresh when returning from Android settings.
            val lifecycleOwner = context as? ComponentActivity
            DisposableEffect(lifecycleOwner) {
                val owner = lifecycleOwner ?: return@DisposableEffect onDispose {}
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        listenerOn = androidx.core.app.NotificationManagerCompat
                            .getEnabledListenerPackages(context)
                            .contains(context.packageName)
                    }
                }
                owner.lifecycle.addObserver(observer)
                onDispose { owner.lifecycle.removeObserver(observer) }
            }
            Text(
                if (listenerOn) {
                    "On — Trace also reads GPay, PhonePe, Paytm and bank " +
                        "app notifications, so a payment is caught even " +
                        "when its SMS is late. Duplicates merge with SMS."
                } else {
                    "Off — optional extra. Turn it on and Trace reads " +
                        "only payment and bank app notifications (never " +
                        "chats or mail), on this phone only."
                }
            )
            OutlinedButton(
                onClick = {
                    context.startActivity(
                        android.content.Intent(
                            "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"
                        )
                    )
                },
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    if (listenerOn) "Manage notification access"
                    else "Turn on notification access"
                )
            }
        }

        AboutCard(title = "Your data") {
            Text(
                "Everything is stored only on this phone, in a local " +
                    "database. No account, no cloud, no analytics, no ads."
            )
            ExportCsvButton(transactions)
            ImportCsvButton(repository)
            BackupButtons(repository)
            BackupReminder(repository, transactions.size)
            if (cleared) Text("All transactions deleted.")
            OutlinedButton(
                onClick = { confirmClear = true },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
            ) { Text("Delete all transactions") }
        }

        AboutCard(title = "Budget alerts") {
            val context = LocalContext.current
            var alertsOn by remember { mutableStateOf(true) }
            LaunchedEffect(Unit) {
                alertsOn = repository.isBudgetAlertsEnabled()
            }
            val notificationPermission = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Notify at 80% and 100% of budget",
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = alertsOn,
                    onCheckedChange = { enabled ->
                        alertsOn = enabled
                        scope.launch {
                            repository.setBudgetAlertsEnabled(enabled)
                        }
                        if (enabled &&
                            android.os.Build.VERSION.SDK_INT >= 33
                        ) {
                            notificationPermission.launch(
                                Manifest.permission.POST_NOTIFICATIONS
                            )
                        }
                    }
                )
            }
            Text(
                "A local notification from Trace itself — nothing " +
                    "leaves your phone.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AboutCard(title = "App lock") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Require fingerprint or screen lock",
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = appLockEnabled,
                    onCheckedChange = onToggleAppLock
                )
            }
            Text(
                "When on, Trace locks on opening and after 30 seconds " +
                    "in the background. Turning it on or off asks you " +
                    "to authenticate first.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(24.dp))
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Delete all transactions?") },
            text = {
                Text(
                    "Every transaction in Trace will be permanently deleted. " +
                        "There is no undo — export an encrypted backup " +
                        "first if you want a copy."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    scope.launch {
                        repository.clearAllTransactions()
                        cleared = true
                    }
                }) { Text("Delete all") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }
}

// ---------------------------------------------------------------- Backup

/**
 * Encrypted backup export/restore (slice 4). The file is AES-256-GCM
 * encrypted with a key derived from a password the user chooses here;
 * Trace stores neither the password nor any copy of the file. Both
 * directions go through the Storage Access Framework, so no storage
 * permission is needed. Restore decrypts and validates the whole
 * backup before touching existing data, then replaces everything in
 * one database transaction after an explicit confirmation.
 */
@Composable
private fun ImportCsvButton(repository: TraceRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                Toast.makeText(
                    context, "Could not read that file", Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            val parsed = if (com.jason.trace.core.XlsxImport.isXlsx(bytes)) {
                com.jason.trace.core.XlsxImport.parse(bytes)
            } else {
                com.jason.trace.core.CsvImport.parse(
                    bytes.toString(Charsets.UTF_8)
                )
            }
            val (imported, merged) = repository.importCsvRows(parsed.rows)
            Toast.makeText(
                context,
                "Statement import: $imported added, $merged merged as " +
                    "duplicates, ${parsed.skipped} rows skipped" +
                    if (parsed.skipReason.isNotBlank())
                        " (${parsed.skipReason})" else "",
                Toast.LENGTH_LONG
            ).show()
        }
    }
    OutlinedButton(
        onClick = {
            launcher.launch(arrayOf("text/csv", "text/comma-separated-values", "*/*"))
        },
        shape = RoundedCornerShape(50)
    ) { Text("Import statement (CSV / XLSX)") }
}

@Composable
private fun BackupReminder(repository: TraceRepository, transactionCount: Int) {
    var lastBackupAt by remember { mutableStateOf<Long?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        lastBackupAt = repository.lastBackupAt()
        loaded = true
    }
    if (!loaded || transactionCount == 0) return
    val thirtyDays = 30L * 24 * 60 * 60 * 1000
    val stale = lastBackupAt == null ||
        System.currentTimeMillis() - lastBackupAt!! > thirtyDays
    if (stale) {
        Text(
            if (lastBackupAt == null) {
                "Tip: export an encrypted backup so a lost phone " +
                    "doesn't mean lost history."
            } else {
                "Your last encrypted backup is over a month old — " +
                    "worth exporting a fresh one."
            },
            color = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun BackupButtons(repository: TraceRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showExportPassword by remember { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf<String?>(null) }
    var restoreBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingRestore by remember { mutableStateOf<BackupData?>(null) }
    var backupMessage by remember { mutableStateOf<String?>(null) }

    fun toast(text: String) =
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val password = exportPassword
        exportPassword = null
        if (uri == null || password == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                val data = repository.exportBackupData()
                val bytes = withContext(Dispatchers.IO) {
                    BackupCrypto.encrypt(
                        BackupCodec.toJson(data).toByteArray(Charsets.UTF_8),
                        password.toCharArray()
                    )
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("Could not open the file")
                }
                data.transactions.size
            }
            if (result.isSuccess) repository.markBackupDone()
            toast(
                result.fold(
                    onSuccess = { "Encrypted backup saved ($it transactions)" },
                    onFailure = { "Backup failed — try a different location" }
                )
            )
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) toast("Could not read that file")
            else restoreBytes = bytes
        }
    }

    OutlinedButton(
        onClick = { showExportPassword = true },
        shape = RoundedCornerShape(50)
    ) { Text("Export encrypted backup") }
    OutlinedButton(
        onClick = { restoreLauncher.launch(arrayOf("*/*")) },
        shape = RoundedCornerShape(50)
    ) { Text("Restore from backup") }
    backupMessage?.let {
        Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (showExportPassword) {
        PasswordDialog(
            title = "Set a backup password",
            body = "This password encrypts the backup file. Anyone with " +
                "the file still needs the password to read it. If you " +
                "forget the password, the backup cannot be recovered — " +
                "there is no reset.",
            confirmField = true,
            confirmLabel = "Choose file",
            onDismiss = { showExportPassword = false },
            onConfirm = { password ->
                showExportPassword = false
                exportPassword = password
                val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                exportLauncher.launch("trace-backup-$stamp.tracebackup")
            }
        )
    }

    if (restoreBytes != null) {
        PasswordDialog(
            title = "Enter backup password",
            body = "The password you set when this backup was exported.",
            confirmField = false,
            confirmLabel = "Unlock backup",
            onDismiss = { restoreBytes = null },
            onConfirm = { password ->
                val bytes = restoreBytes
                restoreBytes = null
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            BackupCodec.fromJson(
                                String(
                                    BackupCrypto.decrypt(bytes!!, password.toCharArray()),
                                    Charsets.UTF_8
                                )
                            )
                        }
                    }
                    result.fold(
                        onSuccess = { pendingRestore = it },
                        onFailure = {
                            backupMessage =
                                (it as? BackupException)?.message
                                    ?: "Could not read this backup file"
                        }
                    )
                }
            }
        )
    }

    pendingRestore?.let { data ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Replace everything with this backup?") },
            text = {
                Text(
                    "The backup contains ${data.transactions.size} " +
                        "transactions, ${data.customCategories.size} custom " +
                        "categories and ${data.unparsedSms.size} review-queue " +
                        "messages. Restoring replaces ALL current Trace " +
                        "data on this phone. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    scope.launch {
                        runCatching { repository.restoreBackupData(data) }
                            .fold(
                                onSuccess = {
                                    backupMessage =
                                        "Restored ${data.transactions.size} transactions from backup."
                                },
                                onFailure = {
                                    backupMessage = "Restore failed — your data was not changed."
                                }
                            )
                    }
                }) { Text("Replace all data") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PasswordDialog(
    title: String,
    body: String,
    confirmField: Boolean,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val error = when {
        password.isEmpty() -> null
        password.length < 8 -> "Use at least 8 characters."
        confirmField && confirmation.isNotEmpty() && confirmation != password ->
            "Passwords do not match."
        else -> null
    }
    val valid = password.length >= 8 && (!confirmField || confirmation == password)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(body)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
                if (confirmField) {
                    OutlinedTextField(
                        value = confirmation,
                        onValueChange = { confirmation = it },
                        label = { Text("Confirm password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(password) },
                enabled = valid
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// ---------------------------------------------------------------- Splits

/**
 * Slice 7: bill splitting. Equal split is the calculator; custom
 * mode takes each person's amount. Unsettled shares roll up into
 * who-owes-you balances; tapping "Settled" clears a share.
 */
@Composable
private fun SplitsScreen(repository: TraceRepository) {
    val scope = rememberCoroutineScope()
    val splits by repository.splits.collectAsState(initial = emptyList())
    val shares by repository.splitShares.collectAsState(initial = emptyList())

    var title by remember { mutableStateOf("") }
    var totalText by remember { mutableStateOf("") }
    var peopleText by remember { mutableStateOf("") }
    var customMode by remember { mutableStateOf(false) }
    var customText by remember { mutableStateOf("") }
    var addAsExpense by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    val balances = BillSplit.balances(
        shares.map { BillSplit.Share(it.personName, it.amountPaise) },
        shares.map { it.settled }
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Split a bill", style = MaterialTheme.typography.headlineSmall)
            Text(
                "You paid, friends owe their share. Trace remembers " +
                    "until they settle up.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (balances.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SectionLabel("Owed to you")
                        balances.forEach { (name, amount) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(name, fontWeight = FontWeight.SemiBold)
                                Text(Money.formatPaise(amount))
                            }
                        }
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("What was it? (e.g. Dinner)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = totalText,
                        onValueChange = { totalText = it },
                        label = { Text("Total you paid (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = peopleText,
                        onValueChange = { peopleText = it },
                        label = { Text("People, comma separated") },
                        placeholder = { Text("Rahul, Priya") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = !customMode,
                            onClick = { customMode = false },
                            label = { Text("Equal split") }
                        )
                        FilterChip(
                            selected = customMode,
                            onClick = { customMode = true },
                            label = { Text("Custom amounts") }
                        )
                    }
                    if (customMode) {
                        OutlinedTextField(
                            value = customText,
                            onValueChange = { customText = it },
                            label = { Text("Their amounts ₹, comma separated") },
                            placeholder = { Text("400, 250") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = addAsExpense,
                            onCheckedChange = { addAsExpense = it }
                        )
                        Text("Add my share as an expense")
                    }
                    error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = {
                            val total = Money.parseRupeesToPaise(totalText)
                            val people = peopleText.split(',')
                                .map { it.trim() }.filter { it.isNotEmpty() }
                            if (total == null) {
                                error = "Enter the total amount"
                                return@Button
                            }
                            if (people.isEmpty()) {
                                error = "Add at least one person"
                                return@Button
                            }
                            val result = runCatching {
                                if (customMode) {
                                    val amounts = customText.split(',')
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                        .map {
                                            Money.parseRupeesToPaise(it)
                                                ?: error("Check the custom amounts")
                                        }
                                    require(amounts.size == people.size) {
                                        "One amount per person, in the same order"
                                    }
                                    BillSplit.customSplit(
                                        total,
                                        people.zip(amounts).map { (name, amount) ->
                                            BillSplit.Share(name, amount)
                                        }
                                    )
                                } else {
                                    BillSplit.equalSplit(total, people)
                                }
                            }
                            result.onFailure {
                                error = it.message ?: "Could not split that"
                            }.onSuccess { (yourShare, splitShares) ->
                                error = null
                                val splitTitle = title.trim().ifEmpty { "Split bill" }
                                scope.launch {
                                    repository.addSplit(
                                        splitTitle, total, yourShare, splitShares
                                    )
                                    if (addAsExpense && yourShare > 0) {
                                        repository.addTransaction(
                                            TransactionEntity(
                                                amountPaise = yourShare,
                                                merchant = splitTitle,
                                                category = "Food",
                                                direction = Direction.DEBIT.name,
                                                timestampMillis =
                                                    System.currentTimeMillis(),
                                                note = "My share of a split bill"
                                            )
                                        )
                                    }
                                }
                                title = ""
                                totalText = ""
                                peopleText = ""
                                customText = ""
                            }
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Split it") }
                }
            }
        }
        if (splits.isEmpty()) {
            item {
                Text(
                    "No splits yet. Your first dinner with friends goes here.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(splits, key = { it.id }) { split ->
            val splitShares = shares.filter { it.splitId == split.id }
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                split.title,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "Total ${Money.formatPaise(split.totalPaise)} · " +
                                    "your share ${Money.formatPaise(split.yourSharePaise)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = {
                            scope.launch { repository.deleteSplit(split.id) }
                        }) { Text("Delete") }
                    }
                    splitShares.forEach { share ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${share.personName} · " +
                                    Money.formatPaise(share.amountPaise),
                                color = if (share.settled) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            FilterChip(
                                selected = share.settled,
                                onClick = {
                                    scope.launch {
                                        repository.setShareSettled(
                                            share.id, !share.settled
                                        )
                                    }
                                },
                                label = {
                                    Text(if (share.settled) "Settled ✓" else "Settle")
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- App lock

/**
 * Fingerprint / screen-lock prompt (slice 5). Device credential
 * (PIN/pattern/password) is allowed as fallback, per spec: "fingerprint
 * and any screen lock". Authentication is entirely on-device; Trace
 * never sees the fingerprint or PIN.
 */
private fun hasScreenLock(context: android.content.Context): Boolean {
    val keyguard = context.getSystemService(android.content.Context.KEYGUARD_SERVICE)
        as KeyguardManager
    return keyguard.isDeviceSecure
}

@Composable
private fun LockScreen(error: String?, onUnlock: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Trace", style = MaterialTheme.typography.headlineLarge)
            Text(
                ".",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Locked. Unlock with your fingerprint or screen lock to " +
                "see your expenses.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(22.dp))
        Button(onClick = onUnlock, shape = RoundedCornerShape(50)) {
            Text("Unlock")
        }
    }
}

@Composable
private fun AboutCard(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionLabel(title)
            content()
        }
    }
}


@Composable
private fun ProfileCard(repository: TraceRepository) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val name by repository.observeSetting(TraceDatabase.KEY_PROFILE_NAME)
        .collectAsState(initial = null)
    val bio by repository.observeSetting(TraceDatabase.KEY_PROFILE_BIO)
        .collectAsState(initial = null)
    val photoUri by repository.observeSetting(TraceDatabase.KEY_PROFILE_PHOTO)
        .collectAsState(initial = null)
    var editing by remember { mutableStateOf(false) }
    var nameText by remember(name) { mutableStateOf(name ?: "") }
    var bioText by remember(bio) { mutableStateOf(bio ?: "") }

    val photoPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) { }
            scope.launch { repository.setProfilePhoto(uri.toString()) }
        }
    }
    val bitmap = remember(photoUri) {
        photoUri?.let {
            try {
                context.contentResolver.openInputStream(android.net.Uri.parse(it))
                    ?.use { stream -> android.graphics.BitmapFactory.decodeStream(stream) }
            } catch (_: Exception) { null }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier.size(88.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable { photoPicker.launch(arrayOf("image/*")) },
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    androidx.compose.foundation.Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Profile photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                } else {
                    Text(
                        (name?.firstOrNull()?.uppercase() ?: "T"),
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.displayMedium
                    )
                }
            }
            Text(
                name?.ifBlank { null } ?: "Your name",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                bio?.ifBlank { null } ?: "Add a bio — tap Edit profile",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { photoPicker.launch(arrayOf("image/*")) },
                    shape = RoundedCornerShape(50)
                ) { Text("Photo") }
                Button(
                    onClick = { editing = true },
                    shape = RoundedCornerShape(50)
                ) { Text("Edit profile") }
            }
            Text(
                "Stored only on this phone. Trace has no account and no internet.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
    if (editing) {
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Edit profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameText, onValueChange = { nameText = it },
                        label = { Text("Name") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bioText, onValueChange = { bioText = it },
                        label = { Text("Bio") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        repository.setProfile(nameText.trim(), bioText.trim())
                    }
                    editing = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text("Cancel") }
            }
        )
    }
}
