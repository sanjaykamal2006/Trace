package com.jason.trace.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Slice 2 onboarding (spec §1, §6): 3 short screens in plain
 * language, shown BEFORE the SMS permission prompt.
 *
 * 1. What Trace reads — only transaction SMS from your bank /
 *    payment apps.
 * 2. What it ignores — OTPs, offers, balance alerts, anyone else;
 *    nothing leaves the phone.
 * 3. Your choice — enable auto-tracking (permission prompt next)
 *    or skip and add expenses by hand. Changeable later in
 *    About → Auto-tracking.
 */
private data class OnboardingPage(val title: String, val body: String)

private val pages = listOf(
    OnboardingPage(
        title = "Trace reads your bank SMS",
        body = "When your bank or a payment app — GPay, PhonePe, Paytm, " +
            "your card — texts you about a payment, Trace reads that " +
            "message and turns it into an expense, automatically.\n\n" +
            "It reads only those transaction messages. Nothing else."
    ),
    OnboardingPage(
        title = "What Trace ignores",
        body = "One-time passwords (OTPs), offers, balance alerts and " +
            "messages from anyone else are ignored — OTPs are never " +
            "stored, and non-payment messages are thrown away " +
            "immediately.\n\n" +
            "And nothing leaves your phone: no account, no cloud, " +
            "no internet. Trace doesn't even have the internet " +
            "permission."
    ),
    OnboardingPage(
        title = "Your choice",
        body = "Turn on auto-tracking and Trace will ask for SMS " +
            "permission next. It will also look back at the last 90 " +
            "days of bank SMS, once, to fill in your recent spending.\n\n" +
            "Or skip it and add expenses by hand — the app works fully " +
            "without SMS. You can turn auto-tracking on later in " +
            "About → Auto-tracking."
    )
)

@Composable
fun OnboardingScreen(
    onEnableAutoTracking: () -> Unit,
    onSkip: () -> Unit
) {
    var page by remember { mutableStateOf(0) }
    val current = pages[page]

    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Trace", style = MaterialTheme.typography.headlineMedium)
                Text(
                    ".",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(40.dp))
            Text(
                "STEP ${page + 1} OF ${pages.size}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(10.dp))
            Text(current.title, style = MaterialTheme.typography.displayMedium)
            Spacer(Modifier.height(16.dp))
            Text(current.body, fontSize = 16.sp, lineHeight = 24.sp)
        }

        Column {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                pages.forEachIndexed { index, _ ->
                    Box(
                        Modifier
                            .width(if (index == page) 28.dp else 10.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (index == page) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            if (page < pages.size - 1) {
                Button(
                    onClick = { page++ },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(50)
                ) { Text("Next") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onSkip,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(50)
                ) { Text("Skip — I'll add expenses by hand") }
            } else {
                Button(
                    onClick = onEnableAutoTracking,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(50)
                ) { Text("Enable auto-tracking") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onSkip,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(50)
                ) { Text("Skip — I'll add expenses by hand") }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Trace collects nothing and shares nothing. Everything " +
                    "stays on this phone.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}
