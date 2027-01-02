package com.jason.trace.ui

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.jason.trace.backup.AutoBackupWorker
import com.jason.trace.core.BackupCodec
import com.jason.trace.core.BackupCrypto
import com.jason.trace.core.BackupData
import com.jason.trace.core.BackupException
import com.jason.trace.core.BillSplit
import com.jason.trace.core.CardShapeStyle
import com.jason.trace.core.Categories
import com.jason.trace.core.CsvExport
import com.jason.trace.core.CsvImport
import com.jason.trace.core.MerchantRule
import com.jason.trace.core.MerchantRuleCodec
import com.jason.trace.core.Direction
import com.jason.trace.core.EmailPresets
import com.jason.trace.core.HomeHeaderStyle
import com.jason.trace.core.ImapAccount
import com.jason.trace.core.ListDensity
import com.jason.trace.core.Money
import com.jason.trace.core.PdfStatementImport
import com.jason.trace.core.SeedColorEngine
import com.jason.trace.core.SurfaceStyle
import com.jason.trace.core.TxSnapshot
import com.jason.trace.core.WidgetThemeStyle
import com.jason.trace.core.XlsImport
import com.jason.trace.core.XlsxImport
import com.jason.trace.email.EmailSyncWorker
import com.jason.trace.email.ImapSyncClient
import com.jason.trace.data.TraceDatabase
import com.jason.trace.data.TraceRepository
import com.jason.trace.data.TransactionEntity
import com.jason.trace.data.UnparsedSmsEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun TransactionEntity.toExportSnapshot() = TxSnapshot(
    amountPaise = amountPaise,
    merchant = merchant,
    category = category,
    direction = Direction.fromName(direction),
    timestampMillis = timestampMillis,
    note = note,
    source = source,
    mode = mode
)

// ---------------------------------------------------------------- Review queue

@Composable
internal fun ReviewScreen(
    repository: TraceRepository,
    onAddManually: (UnparsedSmsEntity) -> Unit,
    onBack: () -> Unit
) {
    val pending by repository.pendingReview.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            "Trace couldn't read these messages, so it kept them instead " +
                "of dropping them. Tap \"Add manually\" to enter one by hand, " +
                "or \"Ignore\" if it's not a payment.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(16.dp))
        if (pending.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExpressivePolygonBadge(size = 72.dp, vertices = 8) {
                        TraceVectorIcon(kind = TraceIconKind.CHECK, size = 32.dp)
                    }
                    Text("All caught up", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "No unparsed payment SMS waiting for review.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(pending, key = { it.id }) { item ->
                val date = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH)
                    .format(Date(item.timestampMillis))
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    item.sender,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                date,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                item.body,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressivePillButton(
                                onClick = { onAddManually(item) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                            ) { Text("Add manually") }
                            ExpressiveOutlinedPillButton(
                                onClick = {
                                    scope.launch { repository.markUnparsedIgnored(item.id) }
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                            ) { Text("Ignore") }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
        ExpressiveOutlinedPillButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) { Text("Back to Home") }
        Spacer(Modifier.height(16.dp))
    }
}

// ---------------------------------------------------------------- Profile / Settings + Helpers

internal fun hasSmsPermissions(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) ==
        PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED

internal fun hasNotificationAccess(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

internal fun openAppInfoSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        )
    }
}

internal fun openNotificationListenerSettings(context: Context) {
    runCatching {
        context.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
    }
}

@Composable
internal fun RestrictedSettingsSheet(
    featureName: String,
    onOpenAppInfo: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    PixelBottomSheet(
        onDismissRequest = onDismiss,
        title = "Allow restricted settings",
        subtitle = "Android locks $featureName for apps installed outside Google Play until allowed once."
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("1. Tap Open App Info below.", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("2. Tap the top-right ⋮ menu → Allow restricted settings.", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("3. Confirm your screen lock/fingerprint, come back here, and tap Retry.", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(16.dp))
        ExpressivePillButton(
            onClick = onOpenAppInfo,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) { Text("Open Trace App Info") }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) { Text("Close") }
            Spacer(Modifier.width(8.dp))
            ExpressiveTonalPillButton(onClick = onRetry) { Text("Retry") }
        }
    }
}

@Composable
internal fun AboutScreen(
    repository: TraceRepository,
    autoTrackingEnabled: Boolean?,
    pendingReviewCount: Int,
    importState: ImportState?,
    smsBlockedHint: Boolean = false,
    onEnableAutoTracking: () -> Unit,
    onImportSms: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenSplits: () -> Unit = {},
    onOpenRestrictedGuide: (String) -> Unit = {},
    onOpenGuide: () -> Unit = {},
    appLockEnabled: Boolean,
    onToggleAppLock: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val transactions by repository.transactions.collectAsState(initial = emptyList())
    val splitShares by repository.splitShares.collectAsState(initial = emptyList())
    val themeMode by repository
        .observeSetting(TraceDatabase.KEY_THEME_MODE)
        .collectAsState(initial = null)
    val dynamicPref by repository
        .observeSetting(TraceDatabase.KEY_DYNAMIC_COLOR)
        .collectAsState(initial = null)
    val palettePref by repository
        .observeSetting(TraceDatabase.KEY_COLOR_PALETTE)
        .collectAsState(initial = null)
    val customAccentPref by repository
        .observeSetting(TraceDatabase.KEY_CUSTOM_ACCENT_HEX)
        .collectAsState(initial = null)
    val surfaceStylePref by repository
        .observeSetting(TraceDatabase.KEY_SURFACE_STYLE)
        .collectAsState(initial = null)
    val headerStylePref by repository
        .observeSetting(TraceDatabase.KEY_HOME_HEADER_STYLE)
        .collectAsState(initial = null)
    val densityPref by repository
        .observeSetting(TraceDatabase.KEY_LIST_DENSITY)
        .collectAsState(initial = null)
    val shapeStylePref by repository
        .observeSetting(TraceDatabase.KEY_SHAPE_STYLE)
        .collectAsState(initial = null)
    val matchAppIconPref by repository
        .observeSetting(TraceDatabase.KEY_MATCH_APP_ICON)
        .collectAsState(initial = null)
    val manualAppIconPref by repository
        .observeSetting(TraceDatabase.KEY_MANUAL_APP_ICON)
        .collectAsState(initial = null)
    val widgetThemePref by repository
        .observeSetting(TraceDatabase.KEY_WIDGET_THEME)
        .collectAsState(initial = null)
    val widgetPrivacyPref by repository
        .observeSetting(TraceDatabase.KEY_WIDGET_PRIVACY_HIDE)
        .collectAsState(initial = null)
    var alertsOn by remember { mutableStateOf(true) }
    var lastBackupAt by remember { mutableStateOf<Long?>(null) }
    var lastAutoBackupAt by remember { mutableStateOf<Long?>(null) }
    var hasLocalAutoSnapshot by remember { mutableStateOf(false) }
    var confirmAutoRestore by remember { mutableStateOf(false) }
    var backupLoaded by remember { mutableStateOf(false) }

    var confirmClear by remember { mutableStateOf(false) }
    var showExportPassword by remember { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf<String?>(null) }
    var restoreBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingRestore by remember { mutableStateOf<BackupData?>(null) }
    var backupMessage by remember { mutableStateOf<String?>(null) }
    var backupBusy by remember { mutableStateOf(false) }
    var pendingPdfBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pdfWrongPassword by remember { mutableStateOf(false) }
    var emailNotifOn by remember { mutableStateOf(false) }
    var autoBackupOn by remember { mutableStateOf(false) }
    var imapAccounts by remember { mutableStateOf<List<ImapAccount>>(emptyList()) }
    var showEmailInboxesSheet by remember { mutableStateOf(false) }
    var showTrackingSheet by remember { mutableStateOf(false) }
    var showDataSheet by remember { mutableStateOf(false) }
    var showSecuritySheet by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var showCustomAccentSheet by remember { mutableStateOf(false) }
    var showLayoutStudioSheet by remember { mutableStateOf(false) }
    var showWidgetStudioSheet by remember { mutableStateOf(false) }
    var showMerchantRulesSheet by remember { mutableStateOf(false) }
    var emailSyncBusy by remember { mutableStateOf(false) }
    var emailSyncStatus by remember { mutableStateOf<String?>(null) }

    val customCategories by repository.customCategories.collectAsState(initial = emptyList())
    val merchantRulesRaw by repository.observeSetting(TraceDatabase.KEY_MERCHANT_RULES)
        .collectAsState(initial = null)
    var merchantRules by remember(merchantRulesRaw) {
        mutableStateOf(MerchantRuleCodec.decode(merchantRulesRaw))
    }
    val backupFolderUriPref by repository.observeSetting(TraceDatabase.KEY_BACKUP_FOLDER_URI)
        .collectAsState(initial = null)
    val backupCadencePref by repository.observeSetting(TraceDatabase.KEY_BACKUP_CADENCE)
        .collectAsState(initial = null)
    val backupCadence = backupCadencePref?.ifBlank { null } ?: "daily"
    var lastFolderBackupAt by remember { mutableStateOf<Long?>(null) }

    val backupFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri == null) return@rememberLauncherForActivityResult
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
        scope.launch {
            repository.setBackupFolderUri(treeUri.toString())
            repository.setAutoBackupEnabled(true)
            autoBackupOn = true
            AutoBackupWorker.scheduleOrCancel(context, true, cadence = backupCadence, replaceExisting = true)
            withContext(Dispatchers.IO) { AutoBackupWorker.runNow(context, repository) }
            lastAutoBackupAt = System.currentTimeMillis()
            lastFolderBackupAt = System.currentTimeMillis()
            hasLocalAutoSnapshot = AutoBackupWorker.latestSnapshotFile(context) != null
            Toast.makeText(context, "Backup folder connected & encrypted snapshot saved", Toast.LENGTH_LONG).show()
        }
    }

    suspend fun reloadSettings() {
        alertsOn = repository.isBudgetAlertsEnabled()
        emailNotifOn = repository.isEmailNotificationsEnabled()
        autoBackupOn = repository.isAutoBackupEnabled()
        imapAccounts = repository.getImapAccounts()
        lastBackupAt = repository.lastBackupAt()
        lastAutoBackupAt = repository.lastAutoBackupAt()
        lastFolderBackupAt = repository.lastFolderBackupAt()
        hasLocalAutoSnapshot = AutoBackupWorker.latestSnapshotFile(context) != null
    }

    LaunchedEffect(Unit) {
        reloadSettings()
        backupLoaded = true
    }

    fun isBatteryUnrestricted(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    var batteryUnrestricted by remember { mutableStateOf(isBatteryUnrestricted()) }
    var listenerOn by remember {
        mutableStateOf(
            NotificationManagerCompat
                .getEnabledListenerPackages(context)
                .contains(context.packageName)
        )
    }
    val lifecycleOwner = context as? ComponentActivity
    DisposableEffect(lifecycleOwner) {
        val owner = lifecycleOwner ?: return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                listenerOn = NotificationManagerCompat
                    .getEnabledListenerPackages(context)
                    .contains(context.packageName)
                batteryUnrestricted = isBatteryUnrestricted()
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val csvExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val rows = transactions.map { it.toExportSnapshot() }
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

    val csvImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                Toast.makeText(context, "Could not read that file", Toast.LENGTH_LONG).show()
                return@launch
            }
            if (PdfStatementImport.isPdf(bytes)) {
                when (val pdfOutcome = withContext(Dispatchers.IO) {
                    PdfStatementImport.parsePdf(context, bytes, null)
                }) {
                    is PdfStatementImport.Outcome.NeedsPassword,
                    is PdfStatementImport.Outcome.WrongPassword -> {
                        pendingPdfBytes = bytes
                        pdfWrongPassword = false
                    }
                    is PdfStatementImport.Outcome.Error -> {
                        Toast.makeText(context, pdfOutcome.message, Toast.LENGTH_LONG).show()
                    }
                    is PdfStatementImport.Outcome.Parsed -> {
                        val (imported, merged) = repository.importCsvRows(
                            pdfOutcome.result.rows,
                            sourceLabel = "PDF",
                            modeLabel = "PDF statement"
                        )
                        Toast.makeText(
                            context,
                            "PDF import: $imported added, $merged merged, " +
                                "${pdfOutcome.result.skipped} skipped",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                return@launch
            }
            val (sourceLabel, modeLabel, parsed) = withContext(Dispatchers.IO) {
                when {
                    XlsxImport.isXlsx(bytes) -> Triple("XLSX", "XLSX import", XlsxImport.parse(bytes))
                    XlsImport.isHtmlTable(bytes) || XlsImport.isBinaryXls(bytes) ->
                        Triple("XLS", "XLS import", XlsImport.parse(bytes))
                    else -> Triple("CSV", "CSV import", CsvImport.parse(CsvImport.decodeText(bytes)))
                }
            }
            val (imported, merged) = repository.importCsvRows(
                parsed.rows,
                sourceLabel = sourceLabel,
                modeLabel = modeLabel
            )
            Toast.makeText(
                context,
                "$sourceLabel import: $imported added, $merged merged as " +
                    "duplicates, ${parsed.skipped} rows skipped" +
                    if (parsed.skipReason.isNotBlank()) " (${parsed.skipReason})" else "",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val password = exportPassword
        exportPassword = null
        if (uri == null || password == null) return@rememberLauncherForActivityResult
        scope.launch {
            backupBusy = true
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
            backupBusy = false
            if (result.isSuccess) {
                repository.markBackupDone()
                lastBackupAt = System.currentTimeMillis()
            }
            Toast.makeText(
                context,
                result.fold(
                    onSuccess = { "Encrypted backup saved ($it transactions)" },
                    onFailure = { "Backup failed — try a different location" }
                ),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                Toast.makeText(context, "Could not read that file", Toast.LENGTH_LONG).show()
            } else {
                restoreBytes = bytes
            }
        }
    }

    val thirtyDays = 30L * 24 * 60 * 60 * 1000
    val backupOverdue = backupLoaded && transactions.isNotEmpty() &&
        (lastBackupAt == null || System.currentTimeMillis() - lastBackupAt!! > thirtyDays)

    Column(
        modifier = Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        ProfileCard(repository)

        Spacer(Modifier.height(24.dp))
        Box(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
            SectionLabel("Settings & tools")
        }
        val captureSummary = buildString {
            append(if (autoTrackingEnabled == true) "SMS On" else "SMS Off")
            append(" · ")
            append(if (listenerOn) "Notifications On" else "Notifications Off")
            if (imapAccounts.isNotEmpty()) append(" · ${imapAccounts.size} email")
        }
        val dataSummary = buildString {
            append("PDF, Excel & CSV · ${transactions.size} entries")
            if (autoBackupOn) append(" · Auto snapshot on")
        }
        val securitySummary =
            "Budget alerts ${if (alertsOn) "On" else "Off"} · App lock ${if (appLockEnabled) "On" else "Off"}"
        val splitBalances = remember(splitShares) {
            BillSplit.balances(
                splitShares.map { BillSplit.Share(it.personName, it.amountPaise) },
                splitShares.map { it.settled }
            )
        }
        val splitOwedTotal = remember(splitBalances) { splitBalances.values.sum() }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = segmentedShape(0, 6),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(segmentedShape(0, 6))
                    .clickable { showTrackingSheet = true }
            ) {
                Box(Modifier.padding(16.dp)) {
                    PixelPrefRow(
                        icon = TraceIconKind.SMS,
                        title = "Capture & auto-tracking",
                        subtitle = captureSummary,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (pendingReviewCount > 0) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            "$pendingReviewCount review",
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                TraceVectorIcon(
                                    kind = TraceIconKind.CHEVRON_RIGHT,
                                    size = 24.dp,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = segmentedShape(1, 6),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(segmentedShape(1, 6))
                    .clickable { showMerchantRulesSheet = true }
            ) {
                Box(Modifier.padding(16.dp)) {
                    PixelPrefRow(
                        icon = TraceIconKind.FILTER,
                        title = "Merchant aliases & rules",
                        subtitle = if (merchantRules.isEmpty()) {
                            "Auto-rename messy UPI handles, categorize & flag bills"
                        } else {
                            "${merchantRules.size} active rule${if (merchantRules.size == 1) "" else "s"}"
                        },
                        trailing = {
                            TraceVectorIcon(
                                kind = TraceIconKind.CHEVRON_RIGHT,
                                size = 24.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = segmentedShape(2, 6),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(segmentedShape(2, 6))
                    .clickable { onOpenSplits() }
            ) {
                Box(Modifier.padding(16.dp)) {
                    PixelPrefRow(
                        icon = TraceIconKind.SPLIT,
                        title = "Split bills",
                        subtitle = if (splitOwedTotal > 0L) {
                            "${Money.formatPaise(splitOwedTotal)} owed across ${splitBalances.size} friend${if (splitBalances.size == 1) "" else "s"}"
                        } else {
                            "Split shared expenses or settle balances"
                        },
                        trailing = {
                            TraceVectorIcon(
                                kind = TraceIconKind.CHEVRON_RIGHT,
                                size = 24.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = segmentedShape(3, 6),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(segmentedShape(3, 6))
                    .clickable { showDataSheet = true }
            ) {
                Box(Modifier.padding(16.dp)) {
                    PixelPrefRow(
                        icon = TraceIconKind.UPLOAD_FILE,
                        title = "Statements, backups & data",
                        subtitle = if (backupOverdue) {
                            "Backup recommended — tap to export .tracebackup"
                        } else {
                            dataSummary
                        },
                        danger = backupOverdue,
                        trailing = {
                            TraceVectorIcon(
                                kind = TraceIconKind.CHEVRON_RIGHT,
                                size = 24.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = segmentedShape(4, 6),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(segmentedShape(4, 6))
                    .clickable { showSecuritySheet = true }
            ) {
                Box(Modifier.padding(16.dp)) {
                    PixelPrefRow(
                        icon = TraceIconKind.LOCK,
                        title = "Alerts, battery & app lock",
                        subtitle = securitySummary,
                        trailing = {
                            TraceVectorIcon(
                                kind = TraceIconKind.CHEVRON_RIGHT,
                                size = 24.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = segmentedShape(5, 6),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(segmentedShape(5, 6))
                    .clickable { onOpenGuide() }
            ) {
                Box(Modifier.padding(16.dp)) {
                    PixelPrefRow(
                        icon = TraceIconKind.SHIELD,
                        title = "App tour & quick setup",
                        subtitle = "Replay the 3-step feature overview and permission guide",
                        trailing = {
                            TraceVectorIcon(
                                kind = TraceIconKind.CHEVRON_RIGHT,
                                size = 24.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Box(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
            SectionLabel("Appearance & studio")
        }
        val darkNow = LocalTraceDarkTheme.current
        val activePalette = TracePalette.fromId(palettePref)
        val useCustom = palettePref == "custom" && SeedColorEngine.parseHexColor(customAccentPref) != null
        val dynamicActive = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dynamicPref != "false" && !useCustom
        val surfaceStyle = SurfaceStyle.fromId(surfaceStylePref)
        val headerStyle = HomeHeaderStyle.fromId(headerStylePref)
        val listDensity = ListDensity.fromId(densityPref)
        val shapeStyle = CardShapeStyle.fromId(shapeStylePref)
        val matchAppIcon = matchAppIconPref == "true"
        val resolvedIconKey = AppIconManager.resolveKey(
            matchTheme = matchAppIcon,
            manualKey = manualAppIconPref,
            paletteId = palettePref,
            customHex = customAccentPref,
            dynamicColorEnabled = dynamicActive
        )
        val autoIconTargetKey = AppIconManager.resolveKey(
            matchTheme = true,
            manualKey = manualAppIconPref,
            paletteId = palettePref,
            customHex = customAccentPref,
            dynamicColorEnabled = dynamicActive
        )
        val widgetTheme = WidgetThemeStyle.fromId(widgetThemePref)
        val widgetPrivacyHide = widgetPrivacyPref == "true"
        var pendingIconSyncConfirm by remember { mutableStateOf<String?>(null) }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = segmentedShape(0, 3),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PixelPrefRow(
                        icon = TraceIconKind.PALETTE,
                        title = "Theme & accent colors",
                        subtitle = if (useCustom) "Custom ${customAccentPref.orEmpty()}"
                        else if (dynamicActive) "Pixel wallpaper (Material You)"
                        else "${activePalette.label} · ${surfaceStyle.label}"
                    )
                    val modes = listOf("system" to "System", "light" to "Light", "dark" to "Dark")
                    val currentMode = modes.firstOrNull { it.first == themeMode } ?: modes[0]
                    ExpressiveSegmentedRow(
                        options = modes,
                        selected = currentMode,
                        label = { it.second },
                        onSelect = { chosen -> scope.launch { repository.setThemeMode(chosen.first) } }
                    )
                    Spacer(Modifier.height(8.dp))
                    SectionLabel("8 accents + custom color")
                    val paletteRows = TracePalette.entries.chunked(4)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        paletteRows.forEach { rowPalettes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowPalettes.forEach { palette ->
                                    val selected = !dynamicActive && !useCustom && activePalette == palette
                                    val swatchColor = if (darkNow) palette.darkSwatch else palette.lightSwatch
                                    Surface(
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                scope.launch {
                                                    repository.setColorPalette(palette.id)
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                        repository.setDynamicColorEnabled(false)
                                                    }
                                                }
                                            }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(swatchColor),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (selected) {
                                                    TraceVectorIcon(
                                                        kind = TraceIconKind.CHECK,
                                                        size = 16.dp,
                                                        tint = if (darkNow) Color(0xFF11140F) else Color.White
                                                    )
                                                }
                                            }
                                            Text(
                                                palette.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        val customSwatch = SeedColorEngine.parseHexColor(customAccentPref)?.let { Color(it) }
                            ?: MaterialTheme.colorScheme.tertiary
                        Surface(
                            color = if (useCustom) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable { showCustomAccentSheet = true }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(customSwatch),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        TraceVectorIcon(
                                            kind = TraceIconKind.EDIT,
                                            size = 16.dp,
                                            tint = Color.White
                                        )
                                    }
                                    Text(
                                        "Custom accent color",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (useCustom) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    if (useCustom) customAccentPref.orEmpty() else "Pick hue",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (useCustom) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (!dynamicActive && autoIconTargetKey != resolvedIconKey) {
                        ExpressiveTonalPillButton(
                            onClick = { pendingIconSyncConfirm = autoIconTargetKey },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text("Match app icon to this color (reopens app)")
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Pixel wallpaper colors (Material You)",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            PixelSwitch(
                                checked = dynamicPref != "false",
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        repository.setDynamicColorEnabled(enabled)
                                        if (enabled && palettePref == "custom") {
                                            repository.setColorPalette(TracePalette.LIME.id)
                                        }
                                    }
                                }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Pure OLED black dark surfaces",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        PixelSwitch(
                            checked = surfaceStyle == SurfaceStyle.OLED,
                            onCheckedChange = { oled ->
                                scope.launch {
                                    repository.setSurfaceStyle(
                                        if (oled) SurfaceStyle.OLED.id else SurfaceStyle.TONAL.id
                                    )
                                }
                            }
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = segmentedShape(1, 3),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(segmentedShape(1, 3))
                    .clickable { showLayoutStudioSheet = true }
            ) {
                Box(Modifier.padding(16.dp)) {
                    PixelPrefRow(
                        icon = TraceIconKind.FILTER,
                        title = "UI layouts & matching app icon",
                        subtitle = "${headerStyle.label} · ${listDensity.label} rows · ${AppIconManager.variantForKey(resolvedIconKey).label} icon",
                        trailing = {
                            TraceVectorIcon(
                                kind = TraceIconKind.CHEVRON_RIGHT,
                                size = 24.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = segmentedShape(2, 3),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(segmentedShape(2, 3))
                    .clickable { showWidgetStudioSheet = true }
            ) {
                Box(Modifier.padding(16.dp)) {
                    PixelPrefRow(
                        icon = TraceIconKind.SUMMARY,
                        title = "Home screen widgets (6 styles)",
                        subtitle = "${widgetTheme.label}${if (widgetPrivacyHide) " · Hidden ₹" else ""} · Preview & pin resizable widgets",
                        trailing = {
                            TraceVectorIcon(
                                kind = TraceIconKind.CHEVRON_RIGHT,
                                size = 24.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }
        }

        if (showCustomAccentSheet) {
            CustomAccentSheet(
                initialHex = customAccentPref,
                surfaceStyle = surfaceStyle,
                onDismiss = { showCustomAccentSheet = false },
                onSave = { hex, surf ->
                    showCustomAccentSheet = false
                    scope.launch {
                        repository.setCustomAccentHex(hex)
                        repository.setColorPalette("custom")
                        repository.setSurfaceStyle(surf.id)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            repository.setDynamicColorEnabled(false)
                        }
                    }
                }
            )
        }

        pendingIconSyncConfirm?.let { key ->
            val variant = AppIconManager.variantForKey(key)
            AppIconChangeConfirmSheet(
                targetLabel = variant.label,
                onDismiss = { pendingIconSyncConfirm = null },
                onConfirm = {
                    pendingIconSyncConfirm = null
                    scope.launch {
                        repository.setMatchAppIcon(false)
                        repository.setManualAppIcon(variant.key)
                        AppIconManager.applyIconKey(context, variant.key)
                    }
                }
            )
        }

        if (showLayoutStudioSheet) {
            LayoutAndIconStudioSheet(
                repository = repository,
                headerStyle = headerStyle,
                listDensity = listDensity,
                shapeStyle = shapeStyle,
                matchAppIcon = matchAppIcon,
                activeIconKey = resolvedIconKey,
                autoMatchedIconKey = AppIconManager.resolveKey(
                    matchTheme = true,
                    manualKey = manualAppIconPref,
                    paletteId = palettePref,
                    customHex = customAccentPref,
                    dynamicColorEnabled = dynamicActive
                ),
                onDismiss = { showLayoutStudioSheet = false }
            )
        }

        if (showWidgetStudioSheet) {
            WidgetStudioSheet(
                repository = repository,
                widgetTheme = widgetTheme,
                privacyHide = widgetPrivacyHide,
                paletteKey = palettePref,
                customHex = customAccentPref,
                surfaceStyle = surfaceStyle,
                onDismiss = { showWidgetStudioSheet = false }
            )
        }

        if (importState is ImportState.Running) {
            Spacer(Modifier.height(16.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                ExpressiveMorphingLoader(size = 32.dp)
                Text(
                    "Importing SMS… ${importState.checked} checked so far.",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (backupBusy) {
            Spacer(Modifier.height(16.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                ExpressiveMorphingLoader(size = 32.dp)
                Text("Encrypting / decrypting backup…", style = MaterialTheme.typography.bodySmall)
            }
        }
        backupMessage?.let {
            Spacer(Modifier.height(8.dp))
            Text(
                it,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        Spacer(Modifier.height(24.dp))
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = segmentedShape(0, 1),
            modifier = Modifier
                .fillMaxWidth()
                .clip(segmentedShape(0, 1))
                .clickable { showPrivacySheet = true }
        ) {
            Box(Modifier.padding(16.dp)) {
                PixelPrefRow(
                    icon = TraceIconKind.SHIELD,
                    title = "Privacy policy & local vault",
                    subtitle = "Encrypted on-device · 0 analytics · Tap to view permissions & data rules",
                    trailing = {
                        TraceVectorIcon(
                            kind = TraceIconKind.CHEVRON_RIGHT,
                            size = 24.dp,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }
        }

        Spacer(Modifier.height(96.dp))
    }

    if (showPrivacySheet) {
        PixelBottomSheet(
            onDismissRequest = { showPrivacySheet = false },
            title = "Privacy policy",
            subtitle = "Trace v1.0.0 · 100% local encrypted vault"
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SectionLabel("What stays on your phone")
                        Text(
                            "Every transaction, budget, category rule, split, and receipt copy stays inside an encrypted database on your phone locked with Android Keystore. Cloud backup is disabled and Trace has zero ads, analytics, or developer servers.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SectionLabel("Optional capture permissions")
                        Text(
                            "• SMS (READ_SMS / RECEIVE_SMS): Parses bank & UPI alerts on-device; OTPs and promos are ignored.\n" +
                                "• Notifications: Catches GPay, PhonePe, Paytm, and optional mail alerts locally.\n" +
                                "• Internet & IMAP: Used solely over TLS if you explicitly configure an email inbox; zero network traffic otherwise.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SectionLabel("Backups & deletion")
                        Text(
                            "Manual .tracebackup files use AES-256-GCM + PBKDF2 with a password only you know. Delete all local records anytime under Statements, backups & data.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showTrackingSheet) {
        PixelBottomSheet(
            onDismissRequest = { showTrackingSheet = false },
            title = "Capture & auto-tracking",
            subtitle = "Manage on-device SMS, app notifications, and direct IMAP email alerts."
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PixelPrefRow(
                            icon = TraceIconKind.SMS,
                            title = "Bank & UPI SMS parser",
                            subtitle = when (autoTrackingEnabled) {
                                true -> "Status: On — reads payment alerts on-device"
                                false -> "Status: Off — manual entry only"
                                null -> "Not set yet — manual entry until enabled"
                            }
                        )
                        if (autoTrackingEnabled != true) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ExpressivePillButton(
                                    onClick = onEnableAutoTracking,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                ) { Text("Enable SMS") }
                                ExpressiveOutlinedPillButton(
                                    onClick = { onOpenRestrictedGuide("SMS tracking") },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                ) { Text("Restricted?") }
                            }
                            if (smsBlockedHint) {
                                ExpressiveTonalPillButton(
                                    onClick = { openAppInfoSettings(context) },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Open App Info → ⋮ → Allow restricted settings") }
                            }
                        } else {
                            if (importState is ImportState.Running) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ExpressiveMorphingLoader(size = 32.dp)
                                    Text(
                                        "Checking… ${importState.checked} messages",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                ExpressiveTonalPillButton(
                                    onClick = onImportSms,
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Import last 90 days of SMS") }
                            }
                            if (importState is ImportState.Done) {
                                val res = importState.result
                                Text(
                                    "Checked ${res.checked} · Imported ${res.imported} · Merged ${res.merged} · Review ${res.needsReview}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = { scope.launch { repository.setAutoTrackingEnabled(false) } },
                                modifier = Modifier.align(Alignment.End)
                            ) { Text("Pause SMS auto-tracking") }
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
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
                                .clickable { openNotificationListenerSettings(context) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PixelPrefRow(
                                icon = TraceIconKind.NOTIFICATIONS,
                                title = "Payment notifications",
                                subtitle = if (listenerOn) "On — GPay, PhonePe & Paytm" else "Off — tap to allow",
                                trailing = {
                                    TraceVectorIcon(
                                        kind = TraceIconKind.CHEVRON_RIGHT,
                                        size = 24.dp,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                        }
                        if (!listenerOn) {
                            TextButton(
                                onClick = { onOpenRestrictedGuide("Notification access") },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Text(
                                    "Greyed out? Unlock Restricted settings in App Info",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Mail app notifications (Gmail / Outlook)",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            PixelSwitch(
                                checked = emailNotifOn,
                                onCheckedChange = { enabled ->
                                    emailNotifOn = enabled
                                    scope.launch { repository.setEmailNotificationsEnabled(enabled) }
                                    if (enabled && !listenerOn) {
                                        openNotificationListenerSettings(context)
                                    }
                                }
                            )
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .clickable {
                            showTrackingSheet = false
                            showEmailInboxesSheet = true
                        }
                ) {
                    Box(Modifier.padding(16.dp)) {
                        PixelPrefRow(
                            icon = TraceIconKind.MAIL,
                            title = "Email bank sync (IMAP)",
                            subtitle = if (imapAccounts.isEmpty()) "0 inboxes · Catch under-₹500 email alerts"
                            else "${imapAccounts.size} inbox(es) configured",
                            trailing = {
                                TraceVectorIcon(
                                    kind = TraceIconKind.CHEVRON_RIGHT,
                                    size = 24.dp,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
                }

                if (pendingReviewCount > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .clickable {
                                showTrackingSheet = false
                                onOpenReview()
                            }
                    ) {
                        Box(Modifier.padding(16.dp)) {
                            PixelPrefRow(
                                icon = TraceIconKind.REVIEW,
                                title = "Review queue ($pendingReviewCount)",
                                subtitle = "Unparsed payment alerts waiting for quick confirmation"
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDataSheet) {
        PixelBottomSheet(
            onDismissRequest = { showDataSheet = false },
            title = "Statements, backups & data",
            subtitle = "Import bank statements or manage encrypted .tracebackup snapshots."
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = segmentedShape(0, 6),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(segmentedShape(0, 6))
                        .clickable {
                            showDataSheet = false
                            csvImportLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "*/*"))
                        }
                ) {
                    Box(Modifier.padding(16.dp)) {
                        PixelPrefRow(
                            icon = TraceIconKind.UPLOAD_FILE,
                            title = "Import statement (CSV / Excel / PDF)",
                            subtitle = "Supports CSV, XLSX, XLS & password-protected PDFs"
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = segmentedShape(1, 6),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(segmentedShape(1, 6))
                        .clickable {
                            showDataSheet = false
                            val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                            csvExportLauncher.launch("trace-expenses-$stamp.csv")
                        }
                ) {
                    Box(Modifier.padding(16.dp)) {
                        PixelPrefRow(
                            icon = TraceIconKind.DOWNLOAD,
                            title = "Export CSV (${transactions.size})",
                            subtitle = "Spreadsheet-safe export of all months"
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = segmentedShape(2, 6),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(segmentedShape(2, 6))
                        .clickable(enabled = !backupBusy) {
                            showDataSheet = false
                            showExportPassword = true
                        }
                ) {
                    Box(Modifier.padding(16.dp)) {
                        PixelPrefRow(
                            icon = TraceIconKind.BACKUP,
                            title = "Export encrypted backup",
                            subtitle = if (backupOverdue) "Recommended — save a .tracebackup off this phone"
                            else "Password-protected .tracebackup archive",
                            danger = backupOverdue
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = segmentedShape(3, 6),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(segmentedShape(3, 6))
                        .clickable(enabled = !backupBusy) {
                            showDataSheet = false
                            backupRestoreLauncher.launch(arrayOf("*/*"))
                        }
                ) {
                    Box(Modifier.padding(16.dp)) {
                        PixelPrefRow(
                            icon = TraceIconKind.RESTORE,
                            title = "Restore from .tracebackup file",
                            subtitle = "Decrypt and restore local encrypted database"
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = segmentedShape(4, 6),
                    modifier = Modifier
                        .fillMaxWidth()
                        .let { mod ->
                            if (hasLocalAutoSnapshot) {
                                mod.clip(segmentedShape(4, 6)).clickable {
                                    showDataSheet = false
                                    confirmAutoRestore = true
                                }
                            } else mod
                        }
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PixelPrefRow(
                            icon = TraceIconKind.BACKUP,
                            title = "Scheduled local backup",
                            subtitle = buildString {
                                append(if (autoBackupOn) "${backupCadence.replaceFirstChar { it.uppercase() }} snapshot on" else "Off")
                                if (hasLocalAutoSnapshot) {
                                    val whenText = lastAutoBackupAt?.let {
                                        SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH).format(Date(it))
                                    } ?: "available"
                                    append(" · Tap to restore ($whenText)")
                                }
                            },
                            trailing = {
                                PixelSwitch(
                                    checked = autoBackupOn,
                                    onCheckedChange = { enabled ->
                                        autoBackupOn = enabled
                                        scope.launch {
                                            repository.setAutoBackupEnabled(enabled)
                                            AutoBackupWorker.scheduleOrCancel(
                                                context,
                                                enabled,
                                                cadence = backupCadence,
                                                replaceExisting = true
                                            )
                                            if (enabled) {
                                                withContext(Dispatchers.IO) {
                                                    AutoBackupWorker.runNow(context, repository)
                                                }
                                                lastAutoBackupAt = System.currentTimeMillis()
                                                lastFolderBackupAt = repository.lastFolderBackupAt()
                                                hasLocalAutoSnapshot = AutoBackupWorker.latestSnapshotFile(context) != null
                                                Toast.makeText(
                                                    context,
                                                    "Scheduled backup enabled & snapshot saved",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                )
                            }
                        )
                        if (autoBackupOn) {
                            ExpressiveSegmentedRow(
                                options = listOf("daily", "weekly", "monthly"),
                                selected = backupCadence,
                                label = { it.replaceFirstChar { c -> c.uppercase() } },
                                onSelect = { chosen ->
                                    scope.launch {
                                        repository.setBackupCadence(chosen)
                                        AutoBackupWorker.scheduleOrCancel(
                                            context,
                                            enabled = true,
                                            cadence = chosen,
                                            replaceExisting = true
                                        )
                                    }
                                }
                            )
                        }
                        val folderText = backupFolderUriPref?.let { raw ->
                            val cleanPath = Uri.parse(raw).lastPathSegment?.substringAfter(':')
                                ?.ifBlank { "Selected folder" } ?: "Selected folder"
                            val syncedAt = lastFolderBackupAt?.let {
                                " · synced ${SimpleDateFormat("d MMM", Locale.ENGLISH).format(Date(it))}"
                            }.orEmpty()
                            "Folder: $cleanPath$syncedAt"
                        } ?: "No Downloads / Drive-synced folder selected yet"
                        Text(
                            folderText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExpressiveTonalPillButton(
                                onClick = { backupFolderLauncher.launch(null) },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text(if (backupFolderUriPref.isNullOrBlank()) "Pick folder" else "Change folder")
                            }
                            if (!backupFolderUriPref.isNullOrBlank()) {
                                ExpressiveOutlinedPillButton(
                                    onClick = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                AutoBackupWorker.runNow(context, repository)
                                            }
                                            lastAutoBackupAt = System.currentTimeMillis()
                                            lastFolderBackupAt = repository.lastFolderBackupAt()
                                            Toast.makeText(context, "Snapshot written to folder", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text("Sync now") }
                            }
                        }
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = segmentedShape(5, 6),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(segmentedShape(5, 6))
                        .clickable {
                            showDataSheet = false
                            confirmClear = true
                        }
                ) {
                    Box(Modifier.padding(16.dp)) {
                        PixelPrefRow(
                            icon = TraceIconKind.DELETE,
                            title = "Delete all transactions",
                            subtitle = "Clears encrypted ledger & receipt files",
                            danger = true
                        )
                    }
                }
            }
        }
    }

    if (showSecuritySheet) {
        PixelBottomSheet(
            onDismissRequest = { showSecuritySheet = false },
            title = "Alerts, battery & app lock"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = segmentedShape(0, 3),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(Modifier.padding(16.dp)) {
                        PixelPrefRow(
                            icon = TraceIconKind.NOTIFICATIONS,
                            title = "Budget alerts",
                            subtitle = "Notify at 80% and 100% of monthly budget",
                            trailing = {
                                PixelSwitch(
                                    checked = alertsOn,
                                    onCheckedChange = { enabled ->
                                        alertsOn = enabled
                                        scope.launch { repository.setBudgetAlertsEnabled(enabled) }
                                        if (enabled && Build.VERSION.SDK_INT >= 33) {
                                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                )
                            }
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = segmentedShape(1, 3),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(Modifier.padding(16.dp)) {
                        PixelPrefRow(
                            icon = TraceIconKind.FINGERPRINT,
                            title = "App lock & Recents privacy",
                            subtitle = "Fingerprint/PIN lock (30s grace) + hides Recent apps preview",
                            trailing = {
                                PixelSwitch(checked = appLockEnabled, onCheckedChange = onToggleAppLock)
                            }
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = segmentedShape(2, 3),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(segmentedShape(2, 3))
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            }.onFailure {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    )
                                }
                            }
                        }
                ) {
                    Box(Modifier.padding(16.dp)) {
                        PixelPrefRow(
                            icon = TraceIconKind.SHIELD,
                            title = "Background reliability",
                            subtitle = if (batteryUnrestricted) "Unrestricted — listeners stay awake"
                            else "Tap to allow unrestricted battery usage",
                            trailing = {
                                TraceVectorIcon(
                                    kind = TraceIconKind.CHEVRON_RIGHT,
                                    size = 24.dp,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    if (pendingPdfBytes != null) {
        PasswordDialog(
            title = "Unlock bank statement PDF",
            body = if (pdfWrongPassword) {
                "Incorrect password — try again (banks often use DOB DDMMYYYY or Customer ID)."
            } else {
                "This PDF is password-protected. Your password stays on this phone."
            },
            confirmField = false,
            confirmLabel = "Import PDF",
            onDismiss = {
                pendingPdfBytes = null
                pdfWrongPassword = false
            },
            onConfirm = { pw ->
                val bytes = pendingPdfBytes ?: return@PasswordDialog
                scope.launch {
                    when (val pdfOutcome = withContext(Dispatchers.IO) {
                        PdfStatementImport.parsePdf(context, bytes, pw)
                    }) {
                        is PdfStatementImport.Outcome.WrongPassword,
                        is PdfStatementImport.Outcome.NeedsPassword -> {
                            pdfWrongPassword = true
                        }
                        is PdfStatementImport.Outcome.Error -> {
                            pendingPdfBytes = null
                            pdfWrongPassword = false
                            Toast.makeText(context, pdfOutcome.message, Toast.LENGTH_LONG).show()
                        }
                        is PdfStatementImport.Outcome.Parsed -> {
                            pendingPdfBytes = null
                            pdfWrongPassword = false
                            val (imported, merged) = repository.importCsvRows(
                                pdfOutcome.result.rows,
                                sourceLabel = "PDF",
                                modeLabel = "PDF statement"
                            )
                            Toast.makeText(
                                context,
                                "PDF import: $imported added, $merged merged, " +
                                    "${pdfOutcome.result.skipped} skipped",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }
        )
    }

    if (showEmailInboxesSheet) {
        EmailInboxesSheet(
            accounts = imapAccounts,
            busy = emailSyncBusy,
            status = emailSyncStatus,
            onDismiss = {
                showEmailInboxesSheet = false
                emailSyncStatus = null
            },
            onAddAccount = { candidate ->
                scope.launch {
                    val alreadyExists = imapAccounts.any {
                        it.email.equals(candidate.email, ignoreCase = true) &&
                            it.host.equals(candidate.host, ignoreCase = true)
                    }
                    if (alreadyExists) {
                        emailSyncStatus = "${candidate.email} is already connected."
                        return@launch
                    }
                    emailSyncBusy = true
                    emailSyncStatus = "Testing TLS connection to ${candidate.host}…"
                    val test = withContext(Dispatchers.IO) { ImapSyncClient.testConnection(candidate) }
                    if (test.isSuccess) {
                        val updated = imapAccounts + candidate
                        repository.saveImapAccounts(updated)
                        imapAccounts = updated
                        EmailSyncWorker.scheduleOrCancel(context, true)
                        emailSyncStatus = "Connected (${test.getOrNull()} msgs in INBOX). Syncing…"
                        val (count, err) = withContext(Dispatchers.IO) { repository.syncAllImapAccounts() }
                        imapAccounts = repository.getImapAccounts()
                        emailSyncStatus = err ?: "Synced! $count new transaction(s) added."
                    } else {
                        emailSyncStatus = test.exceptionOrNull()?.message ?: "Could not connect"
                    }
                    emailSyncBusy = false
                }
            },
            onRemoveAccount = { id ->
                scope.launch {
                    val updated = imapAccounts.filterNot { it.id == id }
                    repository.saveImapAccounts(updated)
                    imapAccounts = updated
                    EmailSyncWorker.scheduleOrCancel(context, updated.isNotEmpty())
                }
            },
            onSyncNow = {
                scope.launch {
                    emailSyncBusy = true
                    emailSyncStatus = "Checking configured inboxes…"
                    val (count, err) = withContext(Dispatchers.IO) { repository.syncAllImapAccounts() }
                    imapAccounts = repository.getImapAccounts()
                    emailSyncStatus = err ?: "Done — $count new transaction(s) added."
                    emailSyncBusy = false
                }
            }
        )
    }

    if (confirmAutoRestore) {
        PixelBottomSheet(
            onDismissRequest = { confirmAutoRestore = false },
            title = "Restore local daily snapshot?",
            subtitle = "Replaces your current database with the latest local snapshot saved on this phone."
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { confirmAutoRestore = false }) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                ExpressivePillButton(
                    onClick = {
                        confirmAutoRestore = false
                        scope.launch {
                            backupBusy = true
                            val res = withContext(Dispatchers.IO) {
                                runCatching { AutoBackupWorker.restoreLatestSnapshot(context, repository) }
                            }
                            backupBusy = false
                            res.fold(
                                onSuccess = { n ->
                                    reloadSettings()
                                    backupMessage = "Restored $n transactions from local snapshot."
                                },
                                onFailure = { e -> backupMessage = e.message ?: "Restore failed." }
                            )
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                ) { Text("Restore") }
            }
        }
    }

    if (showMerchantRulesSheet) {
        MerchantRulesSheet(
            repository = repository,
            rules = merchantRules,
            customCategories = customCategories.map { it.name },
            onRulesChanged = { merchantRules = it },
            onDismissRequest = { showMerchantRulesSheet = false }
        )
    }

    if (confirmClear) {
        PixelBottomSheet(
            onDismissRequest = { confirmClear = false },
            title = "Delete all transactions?",
            subtitle = "This clears your encrypted expense ledger on this phone. There is no undo."
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                ExpressiveDangerTonalButton(
                    onClick = {
                        confirmClear = false
                        scope.launch {
                            repository.clearAllTransactions()
                            Toast.makeText(context, "All transactions deleted", Toast.LENGTH_SHORT).show()
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                ) { Text("Delete all") }
            }
        }
    }

    if (showExportPassword) {
        PasswordDialog(
            title = "Encrypt backup",
            body = "Enter a password (min 8 characters) for your .tracebackup file. If forgotten, it cannot be recovered.",
            confirmField = true,
            confirmLabel = "Export",
            onDismiss = { showExportPassword = false },
            onConfirm = { password ->
                showExportPassword = false
                exportPassword = password
                val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                backupExportLauncher.launch("trace-backup-$stamp.tracebackup")
            }
        )
    }

    if (restoreBytes != null) {
        PasswordDialog(
            title = "Decrypt backup",
            body = "The password you set when this backup was exported.",
            confirmField = false,
            confirmLabel = "Decrypt",
            onDismiss = { restoreBytes = null },
            onConfirm = { password ->
                val bytes = restoreBytes
                restoreBytes = null
                scope.launch {
                    backupBusy = true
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
                    backupBusy = false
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
        PixelBottomSheet(
            onDismissRequest = { pendingRestore = null },
            title = "Replace everything with this backup?",
            subtitle = "Backup contains ${data.transactions.size} transactions, " +
                "${data.customCategories.size} custom categories, and " +
                "${data.unparsedSms.size} review items. This cannot be undone."
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { pendingRestore = null }) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                ExpressivePillButton(
                    onClick = {
                        pendingRestore = null
                        scope.launch {
                            runCatching { repository.restoreBackupData(data) }
                                .fold(
                                    onSuccess = {
                                        reloadSettings()
                                        backupMessage =
                                            "Restored ${data.transactions.size} transactions cleanly."
                                    },
                                    onFailure = {
                                        backupMessage = "Restore failed — your data was not changed."
                                    }
                                )
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                ) { Text("Replace") }
            }
        }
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
        password.length < 8 -> "Password must be at least 8 characters."
        confirmField && confirmation.isNotEmpty() && confirmation != password ->
            "Passwords do not match."
        else -> null
    }
    val valid = password.length >= 8 && (!confirmField || confirmation == password)
    PixelBottomSheet(
        onDismissRequest = onDismiss,
        title = title,
        subtitle = body
    ) {
        PixelTonalTextField(
            value = password,
            onValueChange = { password = it },
            placeholder = "Password (8+ chars)",
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        if (confirmField) {
            Spacer(Modifier.height(8.dp))
            PixelTonalTextField(
                value = confirmation,
                onValueChange = { confirmation = it },
                placeholder = "Confirm password",
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
        }
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDismiss) { Text("Cancel") }
            Spacer(Modifier.width(8.dp))
            ExpressivePillButton(
                onClick = { onConfirm(password) },
                enabled = valid,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
            ) { Text(confirmLabel) }
        }
    }
}

// ---------------------------------------------------------------- Splits

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SplitsScreen(
    repository: TraceRepository,
    listState: LazyListState,
    showCreateSheet: Boolean,
    prefill: SplitPrefill? = null,
    onConsumePrefill: () -> Unit = {},
    onDismissCreateSheet: () -> Unit,
    onOpenCreateSheet: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val splits by repository.splits.collectAsState(initial = emptyList())
    val shares by repository.splitShares.collectAsState(initial = emptyList())
    val savedUpiIdPref by repository.observeSetting(TraceDatabase.KEY_USER_UPI_ID)
        .collectAsState(initial = null)
    val savedProfileNamePref by repository.observeSetting(TraceDatabase.KEY_PROFILE_NAME)
        .collectAsState(initial = null)
    val savedUpiId = savedUpiIdPref.orEmpty()
    val payeeName = savedProfileNamePref?.ifBlank { null } ?: "Trace user"
    var qrRequestTarget by remember { mutableStateOf<Triple<String, String, Long>?>(null) }

    var title by remember { mutableStateOf("") }
    var totalText by remember { mutableStateOf("") }
    var peopleText by remember { mutableStateOf("") }
    var customMode by remember { mutableStateOf(false) }
    var customText by remember { mutableStateOf("") }
    var addAsExpense by remember { mutableStateOf(true) }
    var splitCategory by remember { mutableStateOf("Food") }
    var categoryManual by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(prefill) {
        if (prefill != null) {
            title = prefill.title
            totalText = Money.paiseToEditableText(prefill.amountPaise)
            splitCategory = prefill.category.takeUnless { it == Categories.UNCATEGORISED } ?: "Food"
            categoryManual = true
            addAsExpense = false
            onConsumePrefill()
        }
    }

    val balances = BillSplit.balances(
        shares.map { BillSplit.Share(it.personName, it.amountPaise) },
        shares.map { it.settled }
    )
    val totalOwedPaise = balances.values.sum()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Splits", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "You paid, friends owe their share. Trace remembers until they settle up.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        if (balances.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SectionLabel("Owed to you")
                        Text(
                            Money.formatPaise(totalOwedPaise),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.ExtraBold
                        )
                        balances.forEach { (name, amount) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(name, fontWeight = FontWeight.Bold)
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        Money.formatPaise(amount),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (splits.isEmpty()) {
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
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExpressivePolygonBadge(size = 64.dp, vertices = 8) {
                            TraceVectorIcon(kind = TraceIconKind.SPLITS, size = 24.dp)
                        }
                        Text(
                            "No active splits",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Your shared dinners, trips, and bills with friends appear here.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        ExpressiveTonalPillButton(onClick = onOpenCreateSheet) {
                            Text("Split a bill")
                        }
                    }
                }
            }
        }
        items(splits, key = { it.id }) { split ->
            val splitShares = shares.filter { it.splitId == split.id }
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                split.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                "Total ${Money.formatPaise(split.totalPaise)} · " +
                                    "your share ${Money.formatPaise(split.yourSharePaise)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                        TextButton(onClick = {
                            scope.launch { repository.deleteSplit(split.id) }
                        }) {
                            Text(
                                "Delete",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        splitShares.forEachIndexed { index, share ->
                            val rowShape = segmentedShape(index, splitShares.size)
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                shape = rowShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${share.personName} · " +
                                            Money.formatPaise(share.amountPaise),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        fontWeight = FontWeight.SemiBold,
                                        textDecoration = if (share.settled) TextDecoration.LineThrough else null,
                                        color = if (share.settled) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (!share.settled) {
                                            FilterChip(
                                                selected = false,
                                                onClick = {
                                                    qrRequestTarget = Triple(
                                                        share.personName,
                                                        split.title,
                                                        share.amountPaise
                                                    )
                                                },
                                                leadingIcon = {
                                                    TraceVectorIcon(kind = TraceIconKind.QR_CODE, size = 16.dp)
                                                },
                                                shape = RoundedCornerShape(50),
                                                colors = FilterChipDefaults.filterChipColors(
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    labelColor = MaterialTheme.colorScheme.onSurface
                                                ),
                                                border = null,
                                                label = { Text("QR", fontWeight = FontWeight.Bold) }
                                            )
                                        }
                                        FilterChip(
                                            selected = share.settled,
                                            onClick = {
                                                scope.launch {
                                                    repository.setShareSettled(share.id, !share.settled)
                                                }
                                            },
                                            leadingIcon = if (share.settled) {
                                                { TraceVectorIcon(kind = TraceIconKind.CHECK, size = 16.dp) }
                                            } else null,
                                            shape = RoundedCornerShape(50),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                                selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                labelColor = MaterialTheme.colorScheme.onSurface
                                            ),
                                            border = null,
                                            label = {
                                                Text(
                                                    if (share.settled) "Settled" else "Settle",
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        PixelBottomSheet(
            onDismissRequest = onDismissCreateSheet,
            title = "Split a bill",
            subtitle = "You paid, friends owe their share."
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PixelTonalTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (!categoryManual) {
                            splitCategory = Categories.categoriseFromText(it, it)
                                .takeUnless { cat -> cat == Categories.UNCATEGORISED } ?: "Food"
                        }
                    },
                    placeholder = "Description (e.g. Dinner, Trip)",
                    modifier = Modifier.fillMaxWidth()
                )
                PixelTonalTextField(
                    value = totalText,
                    onValueChange = { totalText = it },
                    placeholder = "Total you paid (₹)",
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                PixelTonalTextField(
                    value = peopleText,
                    onValueChange = { peopleText = it },
                    placeholder = "Friends' names, comma separated",
                    modifier = Modifier.fillMaxWidth()
                )
                ExpressiveSegmentedRow(
                    options = listOf(false, true),
                    selected = customMode,
                    label = { if (it) "Custom amounts" else "Equal split" },
                    onSelect = { customMode = it }
                )
                if (customMode) {
                    PixelTonalTextField(
                        value = customText,
                        onValueChange = { customText = it },
                        placeholder = "Their shares in ₹, comma separated",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Add my share as an expense",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    PixelSwitch(
                        checked = addAsExpense,
                        onCheckedChange = { addAsExpense = it }
                    )
                }
                if (addAsExpense) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Categories.builtIn.filter { it != Categories.UNCATEGORISED }.take(6).forEach { cat ->
                            CategoryChip(
                                label = cat,
                                color = CategoryColors.forCategory(cat),
                                selected = splitCategory == cat
                            ) {
                                splitCategory = cat
                                categoryManual = true
                            }
                        }
                    }
                }
                error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(8.dp))
                ExpressivePillButton(
                    onClick = {
                        val total = Money.parseRupeesToPaise(totalText)
                        val people = peopleText.split(',')
                            .map { it.trim() }.filter { it.isNotEmpty() }
                        if (total == null) {
                            error = "Enter the total amount"
                            return@ExpressivePillButton
                        }
                        if (people.isEmpty()) {
                            error = "Add at least one person"
                            return@ExpressivePillButton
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
                                            category = splitCategory,
                                            direction = Direction.DEBIT.name,
                                            timestampMillis = System.currentTimeMillis(),
                                            note = "My share of a split bill"
                                        )
                                    )
                                }
                            }
                            title = ""
                            totalText = ""
                            peopleText = ""
                            customText = ""
                            onDismissCreateSheet()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Split it") }
            }
        }
    }

    qrRequestTarget?.let { (person, splitTitle, amt) ->
        SplitUpiQrSheet(
            personName = person,
            splitTitle = splitTitle,
            amountPaise = amt,
            savedUpiId = savedUpiId,
            payeeName = payeeName,
            onSaveUpiId = { newUpi -> scope.launch { repository.setUserUpiId(newUpi) } },
            onDismissRequest = { qrRequestTarget = null }
        )
    }
}

// ---------------------------------------------------------------- App lock

internal fun hasScreenLock(context: Context): Boolean {
    val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    return keyguard.isDeviceSecure
}

@Composable
internal fun LockScreen(error: String?, onUnlock: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ExpressivePolygonBadge(size = 80.dp, vertices = 8) {
            TraceVectorIcon(kind = TraceIconKind.LOCK, size = 32.dp)
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Trace", style = MaterialTheme.typography.displayLarge)
            Text(
                ".",
                style = MaterialTheme.typography.displayLarge,
                color = LocalTraceBrandDotColor.current
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Locked. Unlock with your fingerprint or screen lock to " +
                "see your expenses.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 280.dp)
        )
        error?.let {
            Spacer(Modifier.height(16.dp))
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Spacer(Modifier.height(24.dp))
        ExpressivePillButton(
            onClick = onUnlock,
            modifier = Modifier.widthIn(max = 248.dp).fillMaxWidth().height(56.dp)
        ) {
            Text("Unlock")
        }
    }
}

@Composable
private fun ProfileCard(repository: TraceRepository) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val name by repository.observeSetting(TraceDatabase.KEY_PROFILE_NAME)
        .collectAsState(initial = null)
    val bio by repository.observeSetting(TraceDatabase.KEY_PROFILE_BIO)
        .collectAsState(initial = null)
    val photoUri by repository.observeSetting(TraceDatabase.KEY_PROFILE_PHOTO)
        .collectAsState(initial = null)
    var editing by remember { mutableStateOf(false) }
    var nameText by remember(name) { mutableStateOf(name ?: "") }
    var bioText by remember(bio) { mutableStateOf(bio ?: "") }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val copied = copyImageToAppStorage(context, uri, "profile", "avatar")
                if (copied != null) {
                    repository.setProfilePhoto(copied)
                } else {
                    try {
                        context.contentResolver.takePersistableUriPermission(
                            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (_: Exception) { }
                    repository.setProfilePhoto(uri.toString())
                }
            }
        }
    }
    val bitmap by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = null,
        key1 = photoUri
    ) {
        value = photoUri?.let {
            withContext(Dispatchers.IO) {
                try {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    context.contentResolver.openInputStream(Uri.parse(it))
                        ?.use { stream -> BitmapFactory.decodeStream(stream, null, opts)?.asImageBitmap() }
                } catch (_: Exception) { null }
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (bitmap != null) {
                Box(
                    modifier = Modifier.size(64.dp)
                        .clip(CircleShape)
                        .clickable { photoPicker.launch(arrayOf("image/*")) },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = bitmap!!,
                        contentDescription = "Profile photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            } else {
                ExpressivePolygonBadge(
                    size = 64.dp,
                    vertices = 10,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.clickable { photoPicker.launch(arrayOf("image/*")) }
                ) {
                    Text(
                        (name?.firstOrNull()?.uppercase() ?: "T"),
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    name?.ifBlank { null } ?: "Your name",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    bio?.ifBlank { null } ?: "Local encrypted vault",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ExpressiveTonalPillButton(
                onClick = { editing = true },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                TraceVectorIcon(kind = TraceIconKind.EDIT, size = 16.dp)
                Spacer(Modifier.width(4.dp))
                Text("Edit")
            }
        }
    }
    if (editing) {
        PixelBottomSheet(
            onDismissRequest = { editing = false },
            title = "Edit profile"
        ) {
            Text(
                "Name",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            PixelTonalTextField(
                value = nameText,
                onValueChange = { nameText = it },
                placeholder = "Your name",
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "Bio",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            PixelTonalTextField(
                value = bioText,
                onValueChange = { bioText = it },
                placeholder = "Personal expense tracker",
                singleLine = false,
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { editing = false }) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                ExpressivePillButton(
                    onClick = {
                        scope.launch {
                            repository.setProfile(nameText.trim(), bioText.trim())
                        }
                        editing = false
                    },
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                ) { Text("Save") }
            }
        }
    }
}

@Composable
internal fun EmailInboxesSheet(
    accounts: List<ImapAccount>,
    busy: Boolean,
    status: String?,
    onDismiss: () -> Unit,
    onAddAccount: (ImapAccount) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onSyncNow: () -> Unit
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var selectedPreset by remember { mutableStateOf(EmailPresets.all.first()) }
    var presetLockedByUser by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(accounts.isEmpty()) }
    var customHost by remember { mutableStateOf("") }
    var customPort by remember { mutableStateOf("993") }

    val cleanPassword = EmailPresets.normalizeAppPassword(selectedPreset.name, password)
    val expectedLen = selectedPreset.appPasswordLength

    PixelBottomSheet(
        onDismissRequest = onDismiss,
        title = "Email bank sync (IMAP)",
        subtitle = "Never miss under-₹500 payments when SMS stops or notifications are off."
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Why connect email? Banks in India stopped sending SMS alerts for payments under ₹500, and app notifications can be off or missed. Trace reads bank alert emails straight from your inbox to your phone — never uploaded anywhere.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(16.dp)
                )
            }

            if (accounts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    accounts.forEachIndexed { idx, acct ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = segmentedShape(idx, accounts.size),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        acct.email,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "${acct.provider} · ${acct.host}:${acct.port}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = { onRemoveAccount(acct.id) },
                                    enabled = !busy
                                ) {
                                    Text("Remove", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
                ExpressiveTonalPillButton(
                    onClick = onSyncNow,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Sync all inboxes now") }
            }

            Spacer(Modifier.height(8.dp))
            SectionLabel("Add inbox")
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(EmailPresets.all) { preset ->
                    FilterChip(
                        selected = selectedPreset.name == preset.name,
                        onClick = {
                            selectedPreset = preset
                            presetLockedByUser = preset.name == "Custom"
                        },
                        shape = RoundedCornerShape(50),
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        label = {
                            Text(
                                preset.name,
                                fontWeight = if (selectedPreset.name == preset.name)
                                    FontWeight.Bold else FontWeight.SemiBold
                            )
                        }
                    )
                }
            }

            PixelTonalTextField(
                value = email,
                onValueChange = { next ->
                    email = next
                    if (!presetLockedByUser) {
                        EmailPresets.presetForEmail(next)?.let { detected ->
                            selectedPreset = detected
                        }
                    }
                },
                placeholder = "Email address (auto-detects Gmail/Outlook/Yahoo)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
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
                            .clickable { showGuide = !showGuide },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "How to get your ${selectedPreset.name} App Password",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            if (showGuide) "Hide" else "Show steps",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (showGuide) {
                        val setupUrl = selectedPreset.setupUrl
                        val urlMatchRegex = remember {
                            Regex("""(?:myaccount\.google\.com/apppasswords|account\.live\.com/proofs/AppPassword|login\.yahoo\.com/account/security|account\.apple\.com)""")
                        }
                        val linkColor = MaterialTheme.colorScheme.primary
                        selectedPreset.steps.forEachIndexed { idx, step ->
                            val fullText = "${idx + 1}. $step"
                            val match = if (setupUrl != null) urlMatchRegex.find(fullText) else null
                            if (match != null && setupUrl != null) {
                                val annotated = buildAnnotatedString {
                                    append(fullText.substring(0, match.range.first))
                                    withLink(
                                        LinkAnnotation.Clickable(
                                            tag = "setup_url",
                                            styles = TextLinkStyles(
                                                style = SpanStyle(
                                                    color = linkColor,
                                                    fontWeight = FontWeight.Bold,
                                                    textDecoration = TextDecoration.Underline
                                                )
                                            ),
                                            linkInteractionListener = {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(setupUrl))
                                                    )
                                                }
                                            }
                                        )
                                    ) {
                                        append(match.value)
                                    }
                                    append(fullText.substring(match.range.last + 1))
                                }
                                Text(
                                    text = annotated,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    fullText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        setupUrl?.let { url ->
                            ExpressiveTonalPillButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text(selectedPreset.setupButtonLabel ?: "Open App Passwords page")
                                Spacer(Modifier.width(8.dp))
                                TraceVectorIcon(kind = TraceIconKind.OPEN_IN_NEW, size = 16.dp)
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PixelTonalTextField(
                    value = password,
                    onValueChange = { password = it },
                    placeholder = if (expectedLen == 16) {
                        "16-letter App Password"
                    } else {
                        "App Password (not normal password)"
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.weight(1f)
                )
                ExpressiveTonalPillButton(
                    onClick = {
                        val clip = clipboard.getText()?.text.orEmpty()
                        if (clip.isNotBlank()) {
                            password = EmailPresets.normalizeAppPassword(selectedPreset.name, clip)
                            showPassword = true
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)
                ) { Text("Paste") }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val countText = when {
                    expectedLen == 16 && cleanPassword.isEmpty() ->
                        "Spaces/dashes are stripped automatically when pasted"
                    expectedLen == 16 && cleanPassword.length == 16 ->
                        "16 / 16 characters ready"
                    expectedLen == 16 ->
                        "${cleanPassword.length} / 16 characters entered"
                    else -> selectedPreset.hint
                }
                Text(
                    countText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (expectedLen == 16 && cleanPassword.length == 16) FontWeight.Bold else FontWeight.Normal,
                    color = if (expectedLen == 16 && cleanPassword.length == 16) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { showPassword = !showPassword },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text(if (showPassword) "Hide" else "Show", fontWeight = FontWeight.Bold)
                }
            }

            if (selectedPreset.name == "Custom") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PixelTonalTextField(
                        value = customHost,
                        onValueChange = { customHost = it },
                        placeholder = "imap.example.com",
                        modifier = Modifier.weight(2f)
                    )
                    PixelTonalTextField(
                        value = customPort,
                        onValueChange = { customPort = it },
                        placeholder = "993",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (busy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExpressiveMorphingLoader(size = 32.dp)
                    Text(
                        status ?: "Connecting…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (!status.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text("Close") }
                Spacer(Modifier.width(8.dp))
                val resolvedHost = if (selectedPreset.name == "Custom") customHost.trim() else selectedPreset.host
                val resolvedPort = if (selectedPreset.name == "Custom") customPort.toIntOrNull() ?: 993 else selectedPreset.port
                ExpressivePillButton(
                    onClick = {
                        onAddAccount(
                            ImapAccount(
                                id = "${System.currentTimeMillis()}_${email.trim()}",
                                provider = selectedPreset.name,
                                host = resolvedHost,
                                port = resolvedPort,
                                email = email.trim(),
                                appPassword = cleanPassword
                            )
                        )
                    },
                    enabled = !busy && email.contains("@") && cleanPassword.isNotBlank() && resolvedHost.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                ) { Text("Test & add") }
            }
        }
    }
}
