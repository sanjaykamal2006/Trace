package com.jason.trace.ui

import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.jason.trace.core.ImapAccount
import com.jason.trace.core.Money
import com.jason.trace.data.TraceRepository
import com.jason.trace.email.EmailSyncWorker
import com.jason.trace.email.ImapSyncClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Rich, Pixel-expressive 3-step Welcome Tour & Quick Setup:
 * 1. Full overview of everything Trace handles on-device.
 * 2. Live capture setup (SMS + Sideloaded Restricted Settings helper,
 *    Payment/Mail notifications, Direct IMAP Email sync).
 * 3. Month-wise explanation + optional starting monthly budget.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnboardingScreen(
    repository: TraceRepository,
    smsBlockedHint: Boolean = false,
    onDismissSmsBlockedHint: () -> Unit = {},
    onRequestSmsPermission: () -> Unit,
    onOpenRestrictedGuide: (String) -> Unit,
    onFinish: (monthlyBudgetPaise: Long?, smsGranted: Boolean) -> Unit,
    isReplay: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf(0) }
    var smsGranted by remember { mutableStateOf(hasSmsPermissions(context)) }
    var listenerOn by remember { mutableStateOf(hasNotificationAccess(context)) }
    var emailNotifOn by remember { mutableStateOf(false) }
    var imapAccounts by remember { mutableStateOf<List<ImapAccount>>(emptyList()) }
    var showEmailSheet by remember { mutableStateOf(false) }
    var emailSyncBusy by remember { mutableStateOf(false) }
    var emailSyncStatus by remember { mutableStateOf<String?>(null) }

    var selectedBudgetPreset by remember { mutableStateOf<Long?>(null) }
    var customBudgetText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        emailNotifOn = repository.isEmailNotificationsEnabled()
        imapAccounts = repository.getImapAccounts()
        val existingBudget = repository.getMonthlyBudgetPaiseOnce()
        if (existingBudget != null && existingBudget > 0L) {
            if (existingBudget in listOf(500000L, 1000000L, 2000000L)) {
                selectedBudgetPreset = existingBudget
            } else {
                customBudgetText = Money.paiseToEditableText(existingBudget)
            }
        }
    }

    val lifecycleOwner = context as? ComponentActivity
    DisposableEffect(lifecycleOwner) {
        val owner = lifecycleOwner ?: return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowSms = hasSmsPermissions(context)
                if (nowSms && !smsGranted) onDismissSmsBlockedHint()
                smsGranted = nowSms
                listenerOn = hasNotificationAccess(context)
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val pageMeta = listOf(
        Triple("Step 1 of 3 · Overview", TraceIconKind.SHIELD, 8),
        Triple("Step 2 of 3 · Capture", TraceIconKind.SMS, 6),
        Triple("Step 3 of 3 · Budgets & Launch", TraceIconKind.CHECK, 10)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Trace", style = MaterialTheme.typography.headlineLarge)
                Text(".", style = MaterialTheme.typography.headlineLarge, color = TraceLime)
            }
            TextButton(
                onClick = { onFinish(null, smsGranted) }
            ) {
                Text(if (isReplay) "Close" else "Skip setup")
            }
        }

        val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
        val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        AnimatedContent(
            targetState = page,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp),
            transitionSpec = {
                (slideInHorizontally(spatial) { it / 4 } + fadeIn(effects))
                    .togetherWith(slideOutHorizontally(spatial) { -it / 4 } + fadeOut(effects))
            },
            label = "onboardingPage"
        ) { currentPage ->
            val (tag, icon, lobes) = pageMeta[currentPage]
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExpressivePolygonBadge(
                        size = 56.dp,
                        vertices = lobes,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        TraceVectorIcon(kind = icon, size = 24.dp)
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            tag,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                when (currentPage) {
                    0 -> {
                        Text(
                            "Every ₹ expense in one private vault",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            "No account, no cloud, and zero ads. Trace stays on your phone and handles everything from daily UPI pings to bank PDFs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 20.sp
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val highlights = listOf(
                                Triple(TraceIconKind.SMS, "SMS & 90-day history", "Auto-parses HDFC, SBI, ICICI, Axis, Slice & UPI SMS; ignores OTPs and promos."),
                                Triple(TraceIconKind.MAIL, "App & email alerts", "Catches GPay, PhonePe, Paytm, and sub-₹500 email alerts via Notifications or direct IMAP."),
                                Triple(TraceIconKind.UPLOAD_FILE, "Bank statements & splits", "Imports password-protected PDF, Excel (.xlsx/.xls), and CSV, plus splits bills with friends."),
                                Triple(TraceIconKind.LOCK, "Month-wise budgets & lock", "Tracks 1st-to-month-end budgets, biometric lock, Recents privacy, and encrypted .tracebackup.")
                            )
                            highlights.forEachIndexed { idx, (ic, title, desc) ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = segmentedShape(idx, highlights.size),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(Modifier.padding(12.dp)) {
                                        PixelPrefRow(icon = ic, title = title, subtitle = desc)
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        Text(
                            "Connect auto-capture",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            "Pick any sources you want below. You can change these anytime in Profile.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Card 1: SMS + Restricted Settings recovery helper
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PixelPrefRow(
                                    icon = TraceIconKind.SMS,
                                    title = "Bank & UPI SMS (last 90 days)",
                                    subtitle = if (smsGranted) {
                                        "Allowed — ready to import the last 90 days month by month"
                                    } else {
                                        "Reads bank/UPI alerts on-device; OTPs & promos ignored"
                                    },
                                    trailing = if (smsGranted) {
                                        {
                                            StatusPill("Active", positive = true)
                                        }
                                    } else null
                                )
                                if (!smsGranted) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ExpressivePillButton(
                                            onClick = onRequestSmsPermission,
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(vertical = 10.dp)
                                        ) { Text("Enable SMS") }
                                        ExpressiveOutlinedPillButton(
                                            onClick = { onOpenRestrictedGuide("SMS tracking") },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                        ) { Text("Fix 'Not allowed'") }
                                    }
                                    if (smsBlockedHint) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(11.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    "Sideloaded APK? Android locks SMS behind Restricted Settings.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                                Text(
                                                    "Tap Open App Info → top-right ⋮ menu → Allow restricted settings → come back & tap Enable SMS.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                                ExpressiveTonalPillButton(
                                                    onClick = { openAppInfoSettings(context) },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    contentPadding = PaddingValues(vertical = 8.dp)
                                                ) { Text("Open Trace App Info") }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Card 2: App & Mail Notifications
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PixelPrefRow(
                                    icon = TraceIconKind.NOTIFICATIONS,
                                    title = "Payment & mail app notifications",
                                    subtitle = if (listenerOn) {
                                        "Active — catches GPay, PhonePe, Paytm${if (emailNotifOn) " & Mail" else ""}"
                                    } else {
                                        "Fallback when SMS is missed or delayed"
                                    },
                                    trailing = {
                                        if (listenerOn) {
                                            StatusPill("Active", positive = true)
                                        } else {
                                            TextButton(onClick = { openNotificationListenerSettings(context) }) {
                                                Text("Allow", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Also read Gmail / Outlook notifications",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                if (!listenerOn) {
                                    TextButton(
                                        onClick = { onOpenRestrictedGuide("Notification access") },
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Text(
                                            "Greyed out in Settings? Tap here for 1-step unlock",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }

                        // Card 3: Direct Email Sync (IMAP)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(Modifier.padding(14.dp)) {
                                PixelPrefRow(
                                    icon = TraceIconKind.MAIL,
                                    title = "Direct email sync (IMAP)",
                                    subtitle = if (imapAccounts.isEmpty()) {
                                        "Optional — catches sub-₹500 email alerts directly from Gmail/Outlook/Yahoo"
                                    } else {
                                        "${imapAccounts.size} inbox(es) connected · syncs automatically"
                                    },
                                    trailing = {
                                        ExpressiveTonalPillButton(
                                            onClick = { showEmailSheet = true },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text(if (imapAccounts.isEmpty()) "Add" else "Manage")
                                        }
                                    }
                                )
                            }
                        }
                    }

                    else -> {
                        Text(
                            "Month-wise budget & ready to go",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            "Every month runs from the 1st to month-end (e.g. Jan 1–31, Dec 1–31, Nov 1–30). When you import 90 days of SMS, you can switch between all imported months cleanly on Home.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 20.sp
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SectionLabel("Optional monthly budget (warn at 80% & 100%)")
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    val presets = listOf(
                                        null to "No limit",
                                        500000L to "₹5,000",
                                        1000000L to "₹10,000",
                                        2000000L to "₹20,000"
                                    )
                                    items(presets) { (paise, label) ->
                                        val selected = selectedBudgetPreset == paise && customBudgetText.isBlank()
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                selectedBudgetPreset = paise
                                                customBudgetText = ""
                                            },
                                            shape = RoundedCornerShape(50),
                                            border = null,
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            ),
                                            label = {
                                                Text(
                                                    label,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                                                )
                                            }
                                        )
                                    }
                                }
                                PixelTonalTextField(
                                    value = customBudgetText,
                                    onValueChange = {
                                        customBudgetText = it
                                        if (it.isNotBlank()) selectedBudgetPreset = null
                                    },
                                    placeholder = "Or type custom ₹ (e.g. 15000)",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(Modifier.padding(14.dp)) {
                                PixelPrefRow(
                                    icon = TraceIconKind.SHIELD,
                                    title = "Local SQLCipher encryption",
                                    subtitle = "Internet is used only if you added an IMAP inbox. You can replay this guide anytime from Profile."
                                )
                            }
                        }
                    }
                }
            }
        }

        Column {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                pageMeta.indices.forEach { index ->
                    val width by animateDpAsState(
                        targetValue = if (index == page) 34.dp else 10.dp,
                        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                        label = "stepPillWidth"
                    )
                    Box(
                        Modifier
                            .width(width)
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (index == page) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (page > 0) {
                    ExpressiveOutlinedPillButton(
                        onClick = { page-- },
                        modifier = Modifier.weight(1f).height(52.dp)
                    ) { Text("Back") }
                }
                if (page < pageMeta.lastIndex) {
                    ExpressivePillButton(
                        onClick = { page++ },
                        modifier = Modifier.weight(2f).height(52.dp)
                    ) {
                        Text(
                            "Next",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    val chosenBudget = Money.parseRupeesToPaise(customBudgetText) ?: selectedBudgetPreset
                    ExpressivePillButton(
                        onClick = { onFinish(chosenBudget, smsGranted) },
                        modifier = Modifier.weight(2f).height(52.dp)
                    ) {
                        Text(
                            if (isReplay) "Done" else "Start using Trace",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showEmailSheet) {
        EmailInboxesSheet(
            accounts = imapAccounts,
            busy = emailSyncBusy,
            status = emailSyncStatus,
            onDismiss = {
                showEmailSheet = false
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
                        emailSyncStatus = "Connected (${test.getOrNull()} msgs in INBOX). Ready!"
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
}

@Composable
internal fun StatusPill(label: String, positive: Boolean) {
    val dark = LocalTraceDarkTheme.current
    Surface(
        color = if (positive) {
            if (dark) TracePositiveBgDark else TracePositiveBg
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        shape = RoundedCornerShape(50)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (positive) {
                if (dark) TracePositiveDark else TracePositive
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
