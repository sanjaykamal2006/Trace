package com.jason.trace.ui

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.jason.trace.core.BillSplit
import com.jason.trace.core.BackupCodec
import com.jason.trace.core.BackupCrypto
import com.jason.trace.core.BackupData
import com.jason.trace.core.BackupException
import com.jason.trace.core.CsvImport
import com.jason.trace.core.Direction
import com.jason.trace.core.Money
import com.jason.trace.core.XlsxImport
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

// ---------------------------------------------------------------- Review queue

@Composable
internal fun ReviewScreen(
    repository: TraceRepository,
    onAddManually: (UnparsedSmsEntity) -> Unit,
    onBack: () -> Unit
) {
    val pending by repository.pendingReview.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(
            "Trace couldn't read these messages, so it kept them instead " +
                "of dropping them. Tap \"Add manually\" to enter one by hand, " +
                "or \"Ignore\" if it's not a payment.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        if (pending.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExpressivePolygonBadge(size = 54.dp, vertices = 8) {
                        TraceVectorIcon(kind = TraceIconKind.CHECK, size = 22.dp)
                    }
                    Text("All caught up", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "When a bank SMS doesn't fit any format Trace knows, " +
                            "it will show up here.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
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
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    shape = MaterialTheme.shapes.extraLarge,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    item.sender,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                date,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                item.body,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressivePillButton(
                                onClick = { onAddManually(item) },
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                            ) { Text("Add manually") }
                            ExpressiveOutlinedPillButton(
                                onClick = {
                                    scope.launch { repository.markUnparsedIgnored(item.id) }
                                },
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                            ) { Text("Ignore") }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
        ExpressiveOutlinedPillButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Back to Home") }
        Spacer(Modifier.height(12.dp))
    }
}

// ---------------------------------------------------------------- About / Settings

@Composable
internal fun AboutScreen(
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
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ProfileCard(repository)
        SectionLabel("Settings")

        AboutCard(title = "Appearance") {
            val themeMode by repository
                .observeSetting(TraceDatabase.KEY_THEME_MODE)
                .collectAsState(initial = null)
            val modes = listOf("system" to "System", "light" to "Light", "dark" to "Dark")
            val currentMode = modes.firstOrNull { it.first == themeMode } ?: modes[0]
            ExpressiveSegmentedRow(
                options = modes,
                selected = currentMode,
                label = { it.second },
                onSelect = { chosen -> scope.launch { repository.setThemeMode(chosen.first) } }
            )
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
                ExpressivePillButton(onClick = onEnableAutoTracking) {
                    Text("Enable auto-tracking")
                }
            }
            if (autoTrackingEnabled == true) {
                ExpressiveOutlinedPillButton(
                    onClick = onImportSms,
                    enabled = importState !is ImportState.Running
                ) {
                    Text(
                        if (importState is ImportState.Running) "Importing…"
                        else "Import last 90 days of SMS"
                    )
                }
            }
            when (val state = importState) {
                is ImportState.Running -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ExpressiveMorphingLoader(size = 38.dp)
                        Text(
                            "Importing… ${state.checked} messages checked so far.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                is ImportState.Done -> Text(
                    "Done. Checked ${state.result.checked} messages: " +
                        "${state.result.imported} new expenses added, " +
                        "${state.result.merged} already in Trace (skipped), " +
                        "${state.result.needsReview} need your review, " +
                        "${state.result.ignored} ignored." +
                        (if (state.result.topReviewSenders.isNotEmpty()) {
                            "\nReview senders: " + state.result.topReviewSenders
                                .joinToString(", ") { "${it.first} (${it.second})" }
                        } else "") +
                        if (state.result.topIgnoredSenders.isNotEmpty()) {
                            "\nTop ignored senders: " +
                                state.result.topIgnoredSenders
                                    .joinToString(", ") { "${it.first} (${it.second})" }
                        } else ""
                )
                null -> {}
            }
            if (pendingReviewCount > 0) {
                ExpressiveOutlinedPillButton(onClick = onOpenReview) {
                    Text("Review queue ($pendingReviewCount)")
                }
            }
        }

        AboutCard(title = "Payment notifications") {
            val context = LocalContext.current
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
            ExpressiveOutlinedPillButton(
                onClick = {
                    context.startActivity(
                        Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
                    )
                }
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
            ExportCsvButton(transactions, modifier = Modifier.fillMaxWidth())
            ImportCsvButton(repository)
            BackupButtons(repository)
            BackupReminder(repository, transactions.size)
            if (cleared) Text("All transactions deleted.")
            ExpressiveOutlinedPillButton(
                onClick = { confirmClear = true },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
            ) { Text("Delete all transactions") }
        }

        AboutCard(title = "Budget alerts") {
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
                        if (enabled && Build.VERSION.SDK_INT >= 33) {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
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
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                Toast.makeText(context, "Could not read that file", Toast.LENGTH_LONG).show()
                return@launch
            }
            val parsed = if (XlsxImport.isXlsx(bytes)) {
                XlsxImport.parse(bytes)
            } else {
                CsvImport.parse(bytes.toString(Charsets.UTF_8))
            }
            val (imported, merged) = repository.importCsvRows(parsed.rows)
            Toast.makeText(
                context,
                "Statement import: $imported added, $merged merged as " +
                    "duplicates, ${parsed.skipped} rows skipped" +
                    if (parsed.skipReason.isNotBlank()) " (${parsed.skipReason})" else "",
                Toast.LENGTH_LONG
            ).show()
        }
    }
    ExpressiveOutlinedPillButton(
        onClick = {
            launcher.launch(arrayOf("text/csv", "text/comma-separated-values", "*/*"))
        },
        modifier = Modifier.fillMaxWidth()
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
    var busy by remember { mutableStateOf(false) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val password = exportPassword
        exportPassword = null
        if (uri == null || password == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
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
            busy = false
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

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ExpressiveOutlinedPillButton(
            onClick = { showExportPassword = true },
            enabled = !busy,
            modifier = Modifier.weight(1f)
        ) { Text("Export backup") }
        ExpressiveOutlinedPillButton(
            onClick = { restoreLauncher.launch(arrayOf("*/*")) },
            enabled = !busy,
            modifier = Modifier.weight(1f)
        ) { Text("Restore") }
    }
    if (busy) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExpressiveMorphingLoader(size = 32.dp)
            Text("Encrypting / decrypting backup…", style = MaterialTheme.typography.bodySmall)
        }
    }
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
                    busy = true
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
                    busy = false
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

@Composable
internal fun SplitsScreen(repository: TraceRepository) {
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
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Split a bill", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "You paid, friends owe their share. Trace remembers " +
                    "until they settle up.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (balances.isNotEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SectionLabel(
                            "Owed to you",
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                        )
                        balances.forEach { (name, amount) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(name, fontWeight = FontWeight.SemiBold)
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.75f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        Money.formatPaise(amount),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("What was it? (e.g. Dinner)") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = totalText,
                        onValueChange = { totalText = it },
                        label = { Text("Total you paid (₹)") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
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
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ExpressiveSegmentedRow(
                        options = listOf(false, true),
                        selected = customMode,
                        label = { if (it) "Custom amounts" else "Equal split" },
                        onSelect = { customMode = it }
                    )
                    if (customMode) {
                        OutlinedTextField(
                            value = customText,
                            onValueChange = { customText = it },
                            label = { Text("Their amounts ₹, comma separated") },
                            placeholder = { Text("400, 250") },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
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
                                                category = "Food",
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
                            }
                        },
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
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(split.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Total ${Money.formatPaise(split.totalPaise)} · " +
                                    "your share ${Money.formatPaise(split.yourSharePaise)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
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
                                        repository.setShareSettled(share.id, !share.settled)
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                label = {
                                    Text(if (share.settled) "Settled ✓" else "Settle")
                                }
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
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
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center
    ) {
        ExpressivePolygonBadge(size = 76.dp, vertices = 8) {
            TraceVectorIcon(kind = TraceIconKind.LOCK, size = 30.dp)
        }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Trace", style = MaterialTheme.typography.displayMedium)
            Text(
                ".",
                style = MaterialTheme.typography.displayMedium,
                color = TraceLime
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Locked. Unlock with your fingerprint or screen lock to " +
                "see your expenses.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge
        )
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(24.dp))
        ExpressivePillButton(
            onClick = onUnlock,
            modifier = Modifier.height(54.dp)
        ) {
            Text("Unlock")
        }
    }
}

@Composable
private fun AboutCard(title: String, content: @Composable () -> Unit) {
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
            SectionLabel(title)
            content()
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
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) { }
            scope.launch { repository.setProfilePhoto(uri.toString()) }
        }
    }
    val bitmap = remember(photoUri) {
        photoUri?.let {
            try {
                context.contentResolver.openInputStream(Uri.parse(it))
                    ?.use { stream -> BitmapFactory.decodeStream(stream) }
            } catch (_: Exception) { null }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (bitmap != null) {
                Box(
                    modifier = Modifier.size(92.dp)
                        .clip(CircleShape)
                        .clickable { photoPicker.launch(arrayOf("image/*")) },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Profile photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            } else {
                ExpressivePolygonBadge(
                    size = 92.dp,
                    vertices = 10,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.clickable { photoPicker.launch(arrayOf("image/*")) }
                ) {
                    Text(
                        (name?.firstOrNull()?.uppercase() ?: "T"),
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
                ExpressiveOutlinedPillButton(
                    onClick = { photoPicker.launch(arrayOf("image/*")) }
                ) { Text("Photo") }
                ExpressivePillButton(
                    onClick = { editing = true }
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
                        value = nameText,
                        onValueChange = { nameText = it },
                        label = { Text("Name") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bioText,
                        onValueChange = { bioText = it },
                        label = { Text("Bio") },
                        shape = MaterialTheme.shapes.medium,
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
