package com.jason.trace.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private enum class BankBrandId {
    HDFC, ICICI, SBI, AXIS, KOTAK, SLICE, IDFC, BOB, PNB, CANARA, FEDERAL, INDUSIND, YES, JUPITER, FI, ONECARD, AMEX, GENERIC
}

private data class BankBrandVisual(
    val id: BankBrandId,
    val displayName: String,
    val bgLight: Color,
    val bgDark: Color,
    val fgLight: Color,
    val fgDark: Color,
    val accent: Color
)

private fun resolveBankVisual(bankName: String?): BankBrandVisual {
    val norm = bankName?.trim()?.lowercase().orEmpty()
    return when {
        "hdfc" in norm -> BankBrandVisual(
            BankBrandId.HDFC, "HDFC Bank",
            Color(0xFFE8EEF9), Color(0xFF192844), Color(0xFF004C8F), Color(0xFF93B8F5), Color(0xFFED232A)
        )
        "icici" in norm -> BankBrandVisual(
            BankBrandId.ICICI, "ICICI Bank",
            Color(0xFFFCEEE6), Color(0xFF3E2114), Color(0xFFB02A30), Color(0xFFFFB499), Color(0xFFF58220)
        )
        norm == "sbi" || "state bank" in norm -> BankBrandVisual(
            BankBrandId.SBI, "SBI",
            Color(0xFFE3F2FD), Color(0xFF102A42), Color(0xFF0B5AA2), Color(0xFF81C4FF), Color(0xFF00B5EF)
        )
        "axis" in norm -> BankBrandVisual(
            BankBrandId.AXIS, "Axis Bank",
            Color(0xFFFBE9F0), Color(0xFF3D1426), Color(0xFF97144D), Color(0xFFF89EC2), Color(0xFF97144D)
        )
        "kotak" in norm -> BankBrandVisual(
            BankBrandId.KOTAK, "Kotak Bank",
            Color(0xFFFCEAEA), Color(0xFF3E1619), Color(0xFFC8102E), Color(0xFFFF9EA6), Color(0xFF003874)
        )
        "slice" in norm -> BankBrandVisual(
            BankBrandId.SLICE, "Slice",
            Color(0xFFF2E8FF), Color(0xFF2D1946), Color(0xFF6A29CC), Color(0xFFD5B6FF), Color(0xFF8E49FF)
        )
        "idfc" in norm -> BankBrandVisual(
            BankBrandId.IDFC, "IDFC First",
            Color(0xFFF8EAEA), Color(0xFF39181A), Color(0xFF9E1B32), Color(0xFFF6A3AE), Color(0xFF9E1B32)
        )
        "baroda" in norm || norm == "bob" -> BankBrandVisual(
            BankBrandId.BOB, "Bank of Baroda",
            Color(0xFFFFEFE6), Color(0xFF422211), Color(0xFFD9531E), Color(0xFFFFB28A), Color(0xFFF26522)
        )
        "punjab" in norm || norm == "pnb" -> BankBrandVisual(
            BankBrandId.PNB, "PNB",
            Color(0xFFFBEAEF), Color(0xFF3B1722), Color(0xFFA21A3C), Color(0xFFF7A2B6), Color(0xFFFDB913)
        )
        "canara" in norm -> BankBrandVisual(
            BankBrandId.CANARA, "Canara Bank",
            Color(0xFFE5F6FB), Color(0xFF10323F), Color(0xFF007EA7), Color(0xFF7FD9F5), Color(0xFFFDB913)
        )
        "federal" in norm -> BankBrandVisual(
            BankBrandId.FEDERAL, "Federal Bank",
            Color(0xFFE7F0FB), Color(0xFF162B45), Color(0xFF004F9F), Color(0xFF8CC2FF), Color(0xFFFDB913)
        )
        "indusind" in norm -> BankBrandVisual(
            BankBrandId.INDUSIND, "IndusInd Bank",
            Color(0xFFF9ECEC), Color(0xFF3B191B), Color(0xFF98272A), Color(0xFFF5A3A6), Color(0xFF98272A)
        )
        "yes" in norm -> BankBrandVisual(
            BankBrandId.YES, "Yes Bank",
            Color(0xFFE7EEFA), Color(0xFF182842), Color(0xFF0051A2), Color(0xFF8FBFFF), Color(0xFFD71920)
        )
        "jupiter" in norm -> BankBrandVisual(
            BankBrandId.JUPITER, "Jupiter",
            Color(0xFFFFEAE9), Color(0xFF411B19), Color(0xFFE44D47), Color(0xFFFFA5A1), Color(0xFFE44D47)
        )
        norm == "fi" || "fi money" in norm -> BankBrandVisual(
            BankBrandId.FI, "Fi Money",
            Color(0xFFE4F8F1), Color(0xFF11352B), Color(0xFF00A87E), Color(0xFF6BE4C2), Color(0xFF00A87E)
        )
        "onecard" in norm -> BankBrandVisual(
            BankBrandId.ONECARD, "OneCard",
            Color(0xFFECEFF4), Color(0xFF20252D), Color(0xFF1D2430), Color(0xFFD0D8E8), Color(0xFF4A90E2)
        )
        "amex" in norm -> BankBrandVisual(
            BankBrandId.AMEX, "Amex",
            Color(0xFFE3F2FC), Color(0xFF102B3F), Color(0xFF006FCF), Color(0xFF7BC4FF), Color(0xFF006FCF)
        )
        else -> BankBrandVisual(
            BankBrandId.GENERIC, bankName?.ifBlank { "Bank" } ?: "Bank",
            Color(0xFFE7ECE3), Color(0xFF252A22), Color(0xFF3E4A39), Color(0xFFC2CEBA), Color(0xFF5D7254)
        )
    }
}

@Composable
fun BankBrandBadge(
    bankName: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val dark = LocalTraceDarkTheme.current
    val vis = remember(bankName) { resolveBankVisual(bankName) }
    val bg = if (dark) vis.bgDark else vis.bgLight
    val fg = if (dark) vis.fgDark else vis.fgLight
    val corner = if (size >= 40.dp) 16.dp else 8.dp

    Surface(
        color = bg,
        shape = RoundedCornerShape(corner),
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (vis.id == BankBrandId.GENERIC) {
                TraceVectorIcon(
                    kind = TraceIconKind.ACCOUNT_BALANCE,
                    size = if (size >= 40.dp) 24.dp else 16.dp,
                    tint = fg
                )
            } else {
                Canvas(modifier = Modifier.size(if (size >= 40.dp) 24.dp else 16.dp)) {
                    val w = this.size.width
                    val h = this.size.height
                    when (vis.id) {
                        BankBrandId.HDFC -> {
                            // Classic HDFC frame with red center square and blue perimeter notch
                            val stroke = w * 0.22f
                            drawRect(
                                color = vis.accent,
                                topLeft = Offset(0f, 0f),
                                size = Size(w, h),
                                style = Stroke(width = stroke)
                            )
                            drawLine(
                                color = bg,
                                start = Offset(w * 0.5f, 0f),
                                end = Offset(w * 0.5f, h),
                                strokeWidth = w * 0.16f
                            )
                            drawLine(
                                color = bg,
                                start = Offset(0f, h * 0.5f),
                                end = Offset(w, h * 0.5f),
                                strokeWidth = h * 0.16f
                            )
                            drawRect(
                                color = fg,
                                topLeft = Offset(w * 0.34f, h * 0.34f),
                                size = Size(w * 0.32f, h * 0.32f)
                            )
                        }
                        BankBrandId.SBI -> {
                            // Iconic SBI circle with bottom keyhole notch
                            drawCircle(color = fg, radius = w * 0.44f, center = Offset(w / 2f, h / 2f))
                            drawCircle(color = bg, radius = w * 0.14f, center = Offset(w / 2f, h * 0.46f))
                            drawLine(
                                color = bg,
                                start = Offset(w / 2f, h * 0.46f),
                                end = Offset(w / 2f, h * 0.96f),
                                strokeWidth = w * 0.14f
                            )
                        }
                        BankBrandId.AXIS -> {
                            // Bold Axis Burgundy 'A' triangle delta mark
                            val outer = Path().apply {
                                moveTo(w * 0.5f, h * 0.08f)
                                lineTo(w * 0.92f, h * 0.88f)
                                lineTo(w * 0.68f, h * 0.88f)
                                lineTo(w * 0.5f, h * 0.48f)
                                lineTo(w * 0.32f, h * 0.88f)
                                lineTo(w * 0.08f, h * 0.88f)
                                close()
                            }
                            drawPath(outer, color = fg)
                        }
                        BankBrandId.ICICI -> {
                            // Layered orbital arcs
                            drawCircle(
                                color = vis.accent,
                                radius = w * 0.42f,
                                style = Stroke(width = w * 0.15f)
                            )
                            drawCircle(color = fg, radius = w * 0.16f)
                        }
                        BankBrandId.KOTAK -> {
                            // Infinity crimson loop
                            drawCircle(
                                color = fg,
                                radius = w * 0.24f,
                                center = Offset(w * 0.32f, h * 0.5f),
                                style = Stroke(width = w * 0.14f)
                            )
                            drawCircle(
                                color = fg,
                                radius = w * 0.24f,
                                center = Offset(w * 0.68f, h * 0.5f),
                                style = Stroke(width = w * 0.14f)
                            )
                        }
                        BankBrandId.SLICE -> {
                            // Clean Slice diagonal ribbon
                            drawRoundRect(
                                color = fg,
                                topLeft = Offset(w * 0.12f, h * 0.12f),
                                size = Size(w * 0.76f, h * 0.76f),
                                cornerRadius = CornerRadius(w * 0.28f, w * 0.28f)
                            )
                            drawLine(
                                color = bg,
                                start = Offset(w * 0.30f, h * 0.70f),
                                end = Offset(w * 0.70f, h * 0.30f),
                                strokeWidth = w * 0.16f,
                                cap = StrokeCap.Round
                            )
                        }
                        BankBrandId.IDFC -> {
                            drawRoundRect(
                                color = fg,
                                topLeft = Offset(w * 0.14f, h * 0.18f),
                                size = Size(w * 0.72f, h * 0.18f),
                                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
                            )
                            drawRoundRect(
                                color = fg,
                                topLeft = Offset(w * 0.14f, h * 0.45f),
                                size = Size(w * 0.52f, h * 0.18f),
                                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
                            )
                            drawCircle(color = fg, radius = w * 0.10f, center = Offset(w * 0.24f, h * 0.78f))
                        }
                        BankBrandId.BOB -> {
                            // Stylized twin sunset 'B' rays
                            drawArc(
                                color = vis.accent,
                                startAngle = 210f,
                                sweepAngle = 270f,
                                useCenter = false,
                                style = Stroke(width = w * 0.16f, cap = StrokeCap.Round)
                            )
                            drawCircle(color = fg, radius = w * 0.16f)
                        }
                        BankBrandId.ONECARD -> {
                            drawRoundRect(
                                color = fg,
                                topLeft = Offset(w * 0.18f, h * 0.10f),
                                size = Size(w * 0.64f, h * 0.80f),
                                cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
                                style = Stroke(width = w * 0.13f)
                            )
                            drawLine(
                                color = vis.accent,
                                start = Offset(w * 0.34f, h * 0.38f),
                                end = Offset(w * 0.66f, h * 0.38f),
                                strokeWidth = w * 0.13f,
                                cap = StrokeCap.Round
                            )
                        }
                        else -> {
                            // Twin chevron prism emblem for other Indian banks
                            val tri = Path().apply {
                                moveTo(w * 0.5f, h * 0.12f)
                                lineTo(w * 0.88f, h * 0.50f)
                                lineTo(w * 0.5f, h * 0.88f)
                                lineTo(w * 0.12f, h * 0.50f)
                                close()
                            }
                            drawPath(tri, color = fg, style = Stroke(width = w * 0.15f))
                            drawCircle(color = vis.accent, radius = w * 0.15f)
                        }
                    }
                }
            }
        }
    }
}

private enum class PaymentAppId {
    GPAY, PHONEPE, PAYTM, BHIM, CRED, AMAZON_PAY, WHATSAPP, SLICE, CARD, CASH, UPI, MANUAL
}

private data class PaymentAppVisual(
    val id: PaymentAppId,
    val label: String,
    val badgeBgLight: Color,
    val badgeBgDark: Color,
    val primaryTint: Color,
    val secondaryTint: Color
)

private fun resolvePaymentAppVisual(appName: String?): PaymentAppVisual {
    val norm = appName?.trim()?.lowercase().orEmpty()
    return when {
        "google pay" in norm || "gpay" in norm -> PaymentAppVisual(
            PaymentAppId.GPAY, "Google Pay",
            Color(0xFFE8F0FE), Color(0xFF1A2942), Color(0xFF4285F4), Color(0xFF34A853)
        )
        "phonepe" in norm -> PaymentAppVisual(
            PaymentAppId.PHONEPE, "PhonePe",
            Color(0xFFF0E6FA), Color(0xFF2B1842), Color(0xFF5F259F), Color(0xFFB589F5)
        )
        "paytm" in norm -> PaymentAppVisual(
            PaymentAppId.PAYTM, "Paytm",
            Color(0xFFE2F5FC), Color(0xFF0E2C3E), Color(0xFF00BAF2), Color(0xFF002970)
        )
        "bhim" in norm -> PaymentAppVisual(
            PaymentAppId.BHIM, "BHIM",
            Color(0xFFFFEFE3), Color(0xFF3C2312), Color(0xFFF47920), Color(0xFF0D8E47)
        )
        "cred" in norm -> PaymentAppVisual(
            PaymentAppId.CRED, "CRED",
            Color(0xFFEBECEE), Color(0xFF22252A), Color(0xFF1A1C1E), Color(0xFFD4AF37)
        )
        "amazon" in norm -> PaymentAppVisual(
            PaymentAppId.AMAZON_PAY, "Amazon Pay",
            Color(0xFFFFF2DF), Color(0xFF3C2A10), Color(0xFFFF9900), Color(0xFF232F3E)
        )
        "whatsapp" in norm -> PaymentAppVisual(
            PaymentAppId.WHATSAPP, "WhatsApp Pay",
            Color(0xFFE3F7EA), Color(0xFF12331E), Color(0xFF25D366), Color(0xFF075E54)
        )
        "slice" in norm -> PaymentAppVisual(
            PaymentAppId.SLICE, "Slice",
            Color(0xFFF2E8FF), Color(0xFF2D1946), Color(0xFF7B3AED), Color(0xFFD5B6FF)
        )
        "card" in norm -> PaymentAppVisual(
            PaymentAppId.CARD, "Card",
            Color(0xFFE7EEFA), Color(0xFF1A2840), Color(0xFF3B6FD8), Color(0xFF91B8FA)
        )
        "cash" in norm -> PaymentAppVisual(
            PaymentAppId.CASH, "Cash",
            Color(0xFFE5F5EA), Color(0xFF16331F), Color(0xFF1D8348), Color(0xFF74DC9B)
        )
        "upi" in norm -> PaymentAppVisual(
            PaymentAppId.UPI, "UPI",
            Color(0xFFEDF2E8), Color(0xFF242B20), Color(0xFF4C6A3D), Color(0xFFF47920)
        )
        else -> PaymentAppVisual(
            PaymentAppId.MANUAL, appName?.ifBlank { "Manual" } ?: "Manual",
            Color(0xFFECEFE9), Color(0xFF252922), Color(0xFF5D6659), Color(0xFF8E998A)
        )
    }
}

@Composable
fun PaymentAppBadge(
    appName: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp
) {
    val dark = LocalTraceDarkTheme.current
    val vis = remember(appName) { resolvePaymentAppVisual(appName) }
    val bg = if (dark) vis.badgeBgDark else vis.badgeBgLight

    Surface(
        color = bg,
        shape = RoundedCornerShape(if (size >= 32.dp) 12.dp else 8.dp),
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(size * 0.68f)) {
                val w = this.size.width
                val h = this.size.height
                when (vis.id) {
                    PaymentAppId.GPAY -> {
                        // Google 4-color segmented ring
                        val sw = w * 0.22f
                        drawArc(Color(0xFFEA4335), startAngle = 215f, sweepAngle = 80f, useCenter = false, style = Stroke(sw, cap = StrokeCap.Round))
                        drawArc(Color(0xFF4285F4), startAngle = 315f, sweepAngle = 110f, useCenter = false, style = Stroke(sw, cap = StrokeCap.Round))
                        drawArc(Color(0xFF34A853), startAngle = 65f, sweepAngle = 85f, useCenter = false, style = Stroke(sw, cap = StrokeCap.Round))
                        drawArc(Color(0xFFFBBC05), startAngle = 150f, sweepAngle = 65f, useCenter = false, style = Stroke(sw, cap = StrokeCap.Round))
                    }
                    PaymentAppId.PHONEPE -> {
                        val fg = if (dark) vis.secondaryTint else vis.primaryTint
                        drawCircle(color = fg, radius = w * 0.45f)
                        drawLine(
                            color = bg,
                            start = Offset(w * 0.34f, h * 0.30f),
                            end = Offset(w * 0.66f, h * 0.30f),
                            strokeWidth = w * 0.14f,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = bg,
                            start = Offset(w * 0.48f, h * 0.30f),
                            end = Offset(w * 0.48f, h * 0.72f),
                            strokeWidth = w * 0.14f,
                            cap = StrokeCap.Round
                        )
                    }
                    PaymentAppId.PAYTM -> {
                        drawRoundRect(
                            color = if (dark) Color(0xFF52D1FF) else vis.secondaryTint,
                            topLeft = Offset(w * 0.10f, h * 0.28f),
                            size = Size(w * 0.38f, h * 0.44f),
                            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
                        )
                        drawRoundRect(
                            color = vis.primaryTint,
                            topLeft = Offset(w * 0.52f, h * 0.28f),
                            size = Size(w * 0.38f, h * 0.44f),
                            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
                        )
                    }
                    PaymentAppId.BHIM, PaymentAppId.UPI -> {
                        val c1 = vis.primaryTint
                        val c2 = vis.secondaryTint
                        val p1 = Path().apply {
                            moveTo(w * 0.22f, h * 0.15f)
                            lineTo(w * 0.58f, h * 0.50f)
                            lineTo(w * 0.22f, h * 0.85f)
                            close()
                        }
                        val p2 = Path().apply {
                            moveTo(w * 0.48f, h * 0.15f)
                            lineTo(w * 0.84f, h * 0.50f)
                            lineTo(w * 0.48f, h * 0.85f)
                            close()
                        }
                        drawPath(p1, color = c1)
                        drawPath(p2, color = c2)
                    }
                    PaymentAppId.CRED -> {
                        val fg = if (dark) Color(0xFFE6EAE1) else vis.primaryTint
                        val shield = Path().apply {
                            moveTo(w * 0.18f, h * 0.14f)
                            lineTo(w * 0.82f, h * 0.14f)
                            lineTo(w * 0.82f, h * 0.62f)
                            lineTo(w * 0.50f, h * 0.90f)
                            lineTo(w * 0.18f, h * 0.62f)
                            close()
                        }
                        drawPath(shield, color = fg, style = Stroke(width = w * 0.14f))
                    }
                    PaymentAppId.AMAZON_PAY -> {
                        drawArc(
                            color = vis.primaryTint,
                            startAngle = 25f,
                            sweepAngle = 130f,
                            useCenter = false,
                            style = Stroke(width = w * 0.18f, cap = StrokeCap.Round)
                        )
                    }
                    PaymentAppId.WHATSAPP -> {
                        drawCircle(
                            color = vis.primaryTint,
                            radius = w * 0.40f,
                            style = Stroke(width = w * 0.16f)
                        )
                    }
                    PaymentAppId.CARD -> {
                        val fg = if (dark) vis.secondaryTint else vis.primaryTint
                        drawRoundRect(
                            color = fg,
                            topLeft = Offset(w * 0.08f, h * 0.22f),
                            size = Size(w * 0.84f, h * 0.56f),
                            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
                            style = Stroke(width = w * 0.14f)
                        )
                        drawLine(
                            color = fg,
                            start = Offset(w * 0.12f, h * 0.42f),
                            end = Offset(w * 0.88f, h * 0.42f),
                            strokeWidth = h * 0.14f
                        )
                    }
                    else -> {
                        val fg = if (dark) vis.secondaryTint else vis.primaryTint
                        drawCircle(color = fg, radius = w * 0.34f)
                    }
                }
            }
        }
    }
}

@Composable
fun PaymentSourceHeaderCard(
    bankName: String?,
    accountLast4: String?,
    paidWithApp: String?,
    onTapEditSource: () -> Unit
) {
    val hasBank = !bankName.isNullOrBlank()
    val hasLast4 = !accountLast4.isNullOrBlank()
    val displayBank = when {
        hasBank && hasLast4 -> "${bankName!!.trim()} ••${accountLast4!!.trim()}"
        hasBank -> bankName!!.trim()
        hasLast4 -> "Account ••${accountLast4!!.trim()}"
        else -> "Add bank / account"
    }
    val appLabel = paidWithApp?.trim()?.ifBlank { null } ?: "Set method"

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onTapEditSource)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BankBrandBadge(bankName = bankName, size = 40.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (hasBank || hasLast4) "Account" else "Bank",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = displayBank,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(999.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentAppBadge(appName = paidWithApp, size = 24.dp)
                    Column {
                        Text(
                            text = "Paid with",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = appLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private val COMMON_BANKS = listOf(
    "HDFC Bank", "ICICI Bank", "SBI", "Axis Bank", "Kotak Bank",
    "Slice", "IDFC First", "Bank of Baroda", "PNB", "Federal Bank",
    "Canara Bank", "IndusInd Bank", "Yes Bank", "Jupiter", "Fi Money", "OneCard"
)

private val COMMON_PAYMENT_APPS = listOf(
    "Google Pay", "PhonePe", "Paytm", "BHIM", "CRED",
    "Amazon Pay", "WhatsApp Pay", "Slice", "Card", "Cash", "UPI"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BankAndUpiPickerSheet(
    initialBank: String?,
    initialLast4: String?,
    initialApp: String?,
    onDismiss: () -> Unit,
    onApply: (bankTag: String?, last4: String?, paidWithApp: String) -> Unit
) {
    var selectedBank by remember { mutableStateOf(initialBank?.trim().orEmpty()) }
    var last4Input by remember { mutableStateOf(initialLast4?.trim().orEmpty()) }
    var selectedApp by remember { mutableStateOf(initialApp?.trim()?.ifBlank { "UPI" } ?: "UPI") }

    PixelBottomSheet(
        onDismissRequest = onDismiss,
        title = "Payment source",
        subtitle = "Tag which bank account and UPI app paid for this entry."
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Paid with")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    COMMON_PAYMENT_APPS.forEach { app ->
                        val active = selectedApp.equals(app, ignoreCase = true)
                        Surface(
                            color = if (active) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { selectedApp = app }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PaymentAppBadge(appName = app, size = 24.dp)
                                Text(
                                    text = app,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.onSecondaryContainer
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Bank or card")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    COMMON_BANKS.forEach { bank ->
                        val active = selectedBank.equals(bank, ignoreCase = true)
                        Surface(
                            color = if (active) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    selectedBank = if (active) "" else bank
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BankBrandBadge(bankName = bank, size = 24.dp)
                                Text(
                                    text = bank,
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

            PixelTonalTextField(
                value = last4Input,
                onValueChange = { raw -> last4Input = raw.filter { it.isDigit() }.take(4) },
                placeholder = "Last 4 digits (optional, e.g. 4821)",
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                ExpressivePillButton(
                    onClick = {
                        onApply(
                            selectedBank.ifBlank { null },
                            last4Input.ifBlank { null },
                            selectedApp
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                ) {
                    Text("Done")
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
