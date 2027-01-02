package com.jason.trace.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jason.trace.core.Categories
import com.jason.trace.core.Direction
import com.jason.trace.core.Insights
import com.jason.trace.core.MerchantRule
import com.jason.trace.core.Money
import com.jason.trace.core.QrEncoder
import com.jason.trace.core.UpiPayHelper
import com.jason.trace.data.TraceRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun SubscriptionsRadarSheet(
    subscriptions: List<Insights.SubscriptionRadarItem>,
    dismissedMerchants: Set<String>,
    onDismissItem: (String) -> Unit,
    onRestoreAll: () -> Unit,
    onDismissRequest: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("d MMM", Locale.ENGLISH) }
    val upcomingTotal = subscriptions.filter { it.dueThisMonthMillis != null }.sumOf { it.typicalPaise }
    PixelBottomSheet(
        onDismissRequest = onDismissRequest,
        title = "Subscriptions & recurring bills",
        subtitle = if (upcomingTotal > 0L) {
            "${Money.formatPaise(upcomingTotal)} still due this month — already factored into true safe-to-spend."
        } else {
            "Automatically spotted from repeating charges & custom recurring rules."
        }
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (subscriptions.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "No recurring bills spotted yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Once a merchant charges across 2+ months or weekly cycles — or you mark one recurring while logging — it will appear here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    subscriptions.forEachIndexed { idx, item ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = segmentedShape(idx, subscriptions.size),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        item.merchant,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val statusText = when {
                                        item.paidThisMonth -> "Paid this month · Next ${dateFmt.format(Date(item.nextDueMillis))}"
                                        item.dueThisMonthMillis != null -> "Due ${dateFmt.format(Date(item.dueThisMonthMillis))}"
                                        else -> "Next ${dateFmt.format(Date(item.nextDueMillis))}"
                                    }
                                    Text(
                                        "$statusText · ${item.occurrences}x",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    item.priceHikePercent?.let { hike ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                "Bill hike +${formatPercent(hike)}% (${Money.formatPaise(item.latestPaise)} vs ${Money.formatPaise(item.previousPaise)})",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        "${Money.formatPaise(item.typicalPaise)}${item.cadence.shortLabel}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    TextButton(
                                        onClick = { onDismissItem(item.merchant) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Text(
                                            "Hide",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (dismissedMerchants.isNotEmpty()) {
                ExpressiveOutlinedPillButton(
                    onClick = onRestoreAll,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Restore ${dismissedMerchants.size} hidden recurring bill${if (dismissedMerchants.size == 1) "" else "s"}")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MerchantRulesSheet(
    repository: TraceRepository,
    rules: List<MerchantRule>,
    customCategories: List<String>,
    onRulesChanged: (List<MerchantRule>) -> Unit,
    onDismissRequest: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editingPattern by remember { mutableStateOf<String?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var pattern by remember { mutableStateOf("") }
    var alias by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedDirection by remember { mutableStateOf<Direction?>(null) }
    var markRecurring by remember { mutableStateOf(false) }
    var applyToHistory by remember { mutableStateOf(true) }
    var formError by remember { mutableStateOf<String?>(null) }

    val allCats = Categories.builtIn + customCategories

    fun startAdd() {
        editingPattern = null
        pattern = ""
        alias = ""
        selectedCategory = null
        selectedDirection = null
        markRecurring = false
        applyToHistory = true
        formError = null
        showForm = true
    }

    fun startEdit(rule: MerchantRule) {
        editingPattern = rule.pattern
        pattern = rule.pattern
        alias = rule.alias.orEmpty()
        selectedCategory = rule.category
        selectedDirection = rule.direction
        markRecurring = rule.markRecurring
        applyToHistory = true
        formError = null
        showForm = true
    }

    PixelBottomSheet(
        onDismissRequest = onDismissRequest,
        title = "Merchant aliases & rules",
        subtitle = "Automatically rename raw UPI strings, assign categories, force transfers, or mark recurring bills."
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!showForm) {
                ExpressivePillButton(
                    onClick = ::startAdd,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    TraceVectorIcon(kind = TraceIconKind.ADD, size = 16.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Add merchant rule")
                }
                if (rules.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Example: Match \"Q482910\" → Rename to \"Corner Tea Shop\" · Category \"Food\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        rules.forEachIndexed { idx, rule ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = segmentedShape(idx, rules.size),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(segmentedShape(idx, rules.size))
                                    .clickable { startEdit(rule) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            buildString {
                                                append(rule.pattern)
                                                if (!rule.alias.isNullOrBlank()) append(" → ${rule.alias}")
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = listOfNotNull(
                                            rule.category,
                                            rule.direction?.label,
                                            if (rule.markRecurring) "Recurring" else null
                                        ).joinToString(" · ").ifBlank { "Alias only" }
                                        Text(
                                            meta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = {
                                        scope.launch {
                                            repository.deleteMerchantRule(rule.pattern)
                                            onRulesChanged(repository.getMerchantRulesOnce())
                                        }
                                    }) {
                                        Text("Delete", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Text("Match raw merchant or UPI ID", style = MaterialTheme.typography.labelMedium)
                PixelTonalTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    placeholder = "e.g. q482910@okaxis or airtel",
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Clean alias (optional)", style = MaterialTheme.typography.labelMedium)
                PixelTonalTextField(
                    value = alias,
                    onValueChange = { alias = it },
                    placeholder = "e.g. Corner Tea Shop",
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Auto-category (optional)", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryChip(
                        label = "Auto",
                        color = null,
                        selected = selectedCategory == null
                    ) { selectedCategory = null }
                    allCats.filter { it != Categories.UNCATEGORISED }.take(8).forEach { cat ->
                        CategoryChip(
                            label = cat,
                            color = CategoryColors.forCategory(cat),
                            selected = selectedCategory == cat
                        ) { selectedCategory = cat }
                    }
                }
                Text("Force type (optional)", style = MaterialTheme.typography.labelMedium)
                val dirOptions: List<Direction?> = listOf(null, Direction.DEBIT, Direction.SELF_TRANSFER, Direction.CREDIT)
                ExpressiveSegmentedRow(
                    options = dirOptions,
                    selected = selectedDirection,
                    label = { it?.label ?: "Keep" },
                    onSelect = { selectedDirection = it }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Track as recurring bill",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    PixelSwitch(checked = markRecurring, onCheckedChange = { markRecurring = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Apply to existing matching entries",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    PixelSwitch(checked = applyToHistory, onCheckedChange = { applyToHistory = it })
                }
                formError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExpressiveOutlinedPillButton(
                        onClick = { showForm = false },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Back") }
                    ExpressivePillButton(
                        onClick = {
                            val cleanPattern = pattern.trim()
                            if (cleanPattern.length < 2) {
                                formError = "Enter at least 2 characters to match"
                                return@ExpressivePillButton
                            }
                            if (alias.isBlank() && selectedCategory == null && selectedDirection == null && !markRecurring) {
                                formError = "Set an alias, category, type, or recurring flag"
                                return@ExpressivePillButton
                            }
                            val rule = MerchantRule(
                                pattern = cleanPattern,
                                alias = alias.trim().ifBlank { null },
                                category = selectedCategory,
                                direction = selectedDirection,
                                markRecurring = markRecurring
                            )
                            scope.launch {
                                if (editingPattern != null && editingPattern != cleanPattern) {
                                    repository.deleteMerchantRule(editingPattern!!)
                                }
                                repository.upsertMerchantRule(rule, applyToHistory = applyToHistory)
                                onRulesChanged(repository.getMerchantRulesOnce())
                                showForm = false
                                Toast.makeText(context, "Saved merchant rule", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Save rule") }
                }
            }
        }
    }
}

@Composable
internal fun SplitUpiQrSheet(
    personName: String,
    splitTitle: String,
    amountPaise: Long,
    savedUpiId: String,
    payeeName: String,
    onSaveUpiId: (String) -> Unit,
    onDismissRequest: () -> Unit
) {
    val context = LocalContext.current
    var upiInput by remember(savedUpiId) { mutableStateOf(savedUpiId) }
    var editingUpi by remember(savedUpiId) { mutableStateOf(!UpiPayHelper.isValidUpiId(savedUpiId)) }
    val validUpi = UpiPayHelper.isValidUpiId(upiInput)
    val upiUri = remember(upiInput, payeeName, amountPaise, splitTitle) {
        if (validUpi) UpiPayHelper.buildUpiUri(upiInput, payeeName, amountPaise, splitTitle) else null
    }
    val qrBitmap = remember(upiUri) {
        upiUri?.let { runCatching { QrEncoder.createBitmap(it, 640) }.getOrNull()?.asImageBitmap() }
    }

    PixelBottomSheet(
        onDismissRequest = onDismissRequest,
        title = "Settle ${Money.formatPaise(amountPaise)}",
        subtitle = "$personName · $splitTitle"
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (editingUpi || !validUpi) {
                PixelTonalTextField(
                    value = upiInput,
                    onValueChange = { upiInput = it },
                    placeholder = "Your UPI ID (e.g. name@okaxis)",
                    modifier = Modifier.fillMaxWidth()
                )
                ExpressiveTonalPillButton(
                    onClick = {
                        if (UpiPayHelper.isValidUpiId(upiInput)) {
                            onSaveUpiId(upiInput.trim())
                            editingUpi = false
                        } else {
                            Toast.makeText(context, "Enter a valid UPI ID (example@bank)", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Save UPI ID for QR & link") }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Payee: ${upiInput.trim()}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { editingUpi = true }) { Text("Edit UPI ID") }
                }
            }

            if (qrBitmap != null) {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Image(
                        bitmap = qrBitmap,
                        contentDescription = "UPI payment QR for $personName",
                        modifier = Modifier.size(224.dp).padding(16.dp)
                    )
                }
                Text(
                    "Scan with any UPI app to pay ${Money.formatPaise(amountPaise)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExpressivePillButton(
                    onClick = {
                        val msg = UpiPayHelper.formatShareMessage(
                            personName = personName,
                            splitTitle = splitTitle,
                            amountPaise = amountPaise,
                            upiId = upiInput.takeIf { validUpi },
                            payeeName = payeeName
                        )
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, msg)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Send split request"))
                    },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Share request") }

                if (upiUri != null) {
                    ExpressiveTonalPillButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(upiUri)))
                            }.onFailure {
                                Toast.makeText(context, "No UPI app available on this device", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Open UPI") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickNameSheet(
    transaction: com.jason.trace.data.TransactionEntity,
    recentMerchants: List<String>,
    categories: List<String>,
    onDismiss: () -> Unit,
    onIgnore: () -> Unit,
    onOpenFullEdit: () -> Unit,
    onSave: (merchant: String, category: String, saveRule: Boolean) -> Unit
) {
    var merchantInput by remember(transaction.id) { mutableStateOf("") }
    var selectedCategory by remember(transaction.id) {
        mutableStateOf(
            transaction.category
                .takeIf { it.isNotBlank() && !it.equals(Categories.UNCATEGORISED, ignoreCase = true) }
                ?: "Other"
        )
    }
    var saveRule by remember(transaction.id) { mutableStateOf(true) }

    val detectedBank = remember(transaction.id) {
        com.jason.trace.core.BankDetector.detectBankName(
            transaction.sourceSender,
            transaction.sourceBody,
            transaction.accountLast4,
            transaction.mode
        )
    }
    val paidWithApp = remember(transaction.id) {
        com.jason.trace.core.BankDetector.detectPaymentAppName(
            transaction.sourceSender,
            transaction.sourceBody,
            transaction.mode
        )
    }
    val timeText = remember(transaction.id) {
        SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH).format(Date(transaction.timestampMillis))
    }
    val quickSuggestions = remember(recentMerchants) {
        recentMerchants
            .filter { it.isNotBlank() && !com.jason.trace.core.MerchantMemory.isSentinel(it) }
            .distinctBy { it.lowercase() }
            .take(6)
    }

    PixelBottomSheet(
        onDismissRequest = onDismiss,
        title = "Where was ${Money.formatPaise(transaction.amountPaise)} spent?",
        subtitle = "Trace couldn't spot a payee name in this alert. Name it now so it's never lost."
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        BankBrandBadge(bankName = detectedBank, size = 32.dp)
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = listOfNotNull(
                                    com.jason.trace.core.BankDetector.formatAccountLabel(detectedBank, transaction.accountLast4),
                                    paidWithApp,
                                    timeText
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (transaction.sourceBody.isNotBlank()) {
                        Text(
                            text = transaction.sourceBody.trim(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            PixelTonalTextField(
                value = merchantInput,
                onValueChange = { merchantInput = it },
                placeholder = "Payee or store (e.g. Tea Stall, Zepto, Metro)",
                modifier = Modifier.fillMaxWidth()
            )

            if (quickSuggestions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel("Quick pick")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickSuggestions.forEach { name ->
                            val picked = merchantInput.equals(name, ignoreCase = true)
                            Surface(
                                color = if (picked) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        merchantInput = name
                                        val inferred = Categories.categorise(name)
                                        if (!inferred.equals(Categories.UNCATEGORISED, ignoreCase = true)) {
                                            selectedCategory = inferred
                                        }
                                    }
                            ) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                                    color = if (picked) MaterialTheme.colorScheme.onSecondaryContainer
                                    else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Category")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.take(10).forEach { cat ->
                        val active = selectedCategory.equals(cat, ignoreCase = true)
                        Surface(
                            color = if (active) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { selectedCategory = cat }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                TraceVectorIcon(
                                    kind = categoryIconKind(cat),
                                    size = 16.dp,
                                    tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                                    else CategoryColors.forCategory(cat)
                                )
                                Text(
                                    text = cat,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Remember for future alerts",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Auto-tag matching alerts next time",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    PixelSwitch(
                        checked = saveRule,
                        onCheckedChange = { saveRule = it }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onOpenFullEdit) { Text("Full edit") }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onIgnore) {
                        Text("Ignore", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ExpressivePillButton(
                        enabled = merchantInput.trim().isNotEmpty(),
                        onClick = { onSave(merchantInput.trim(), selectedCategory, saveRule) },
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                    ) {
                        Text("Save name")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
internal fun QuickRowActionsSheet(
    transaction: com.jason.trace.data.TransactionEntity,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onSplit: () -> Unit,
    onDelete: () -> Unit
) {
    val label = if (com.jason.trace.core.MerchantMemory.isSentinel(transaction.merchant)) {
        "Unnamed · ${Money.formatPaise(transaction.amountPaise)}"
    } else {
        "${transaction.merchant} · ${Money.formatPaise(transaction.amountPaise)}"
    }
    PixelBottomSheet(
        onDismissRequest = onDismiss,
        title = label,
        subtitle = "Quick actions"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = segmentedShape(0, 3),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(segmentedShape(0, 3))
                    .clickable(onClick = onEdit)
            ) {
                Box(Modifier.padding(16.dp)) {
                    PixelPrefRow(
                        icon = TraceIconKind.EDIT,
                        title = "Edit entry",
                        subtitle = null
                    )
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = segmentedShape(1, 3),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(segmentedShape(1, 3))
                    .clickable(onClick = onSplit)
            ) {
                Box(Modifier.padding(16.dp)) {
                    PixelPrefRow(
                        icon = TraceIconKind.SPLIT,
                        title = "Split this bill",
                        subtitle = null
                    )
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = segmentedShape(2, 3),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(segmentedShape(2, 3))
                    .clickable(onClick = onDelete)
            ) {
                Box(Modifier.padding(16.dp)) {
                    PixelPrefRow(
                        icon = TraceIconKind.DELETE,
                        title = "Delete entry",
                        subtitle = "Can be undone immediately",
                        danger = true
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
