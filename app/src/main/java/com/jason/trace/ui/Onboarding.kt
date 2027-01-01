package com.jason.trace.ui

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Slice 2 onboarding rebuilt with Material 3 Expressive:
 * polygon hero badges, spring step indicator, AnimatedContent page
 * transitions, and spring-morphing pill buttons.
 */
private data class OnboardingPage(
    val title: String,
    val body: String,
    val icon: TraceIconKind,
    val vertices: Int
)

private val pages = listOf(
    OnboardingPage(
        title = "Trace reads your bank SMS",
        body = "When your bank or a payment app — GPay, PhonePe, Paytm, " +
            "your card — texts you about a payment, Trace reads that " +
            "message and turns it into an expense, automatically.\n\n" +
            "It reads only those transaction messages. Nothing else.",
        icon = TraceIconKind.REVIEW,
        vertices = 8
    ),
    OnboardingPage(
        title = "What Trace ignores",
        body = "One-time passwords (OTPs), offers, balance alerts and " +
            "messages from anyone else are ignored — OTPs are never " +
            "stored, and non-payment messages are thrown away " +
            "immediately.\n\n" +
            "And nothing leaves your phone: no account, no cloud, " +
            "no internet. Trace doesn't even have the internet " +
            "permission.",
        icon = TraceIconKind.SHIELD,
        vertices = 6
    ),
    OnboardingPage(
        title = "Your choice",
        body = "Turn on auto-tracking and Trace will ask for SMS " +
            "permission next. It will also look back at the last 90 " +
            "days of bank SMS, once, to fill in your recent spending.\n\n" +
            "Or skip it and add expenses by hand — the app works fully " +
            "without SMS. You can turn auto-tracking on later in " +
            "Profile → Auto-tracking.",
        icon = TraceIconKind.CHECK,
        vertices = 10
    )
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnboardingScreen(
    onEnableAutoTracking: () -> Unit,
    onSkip: () -> Unit
) {
    var page by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Trace", style = MaterialTheme.typography.headlineMedium)
                Text(
                    ".",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TraceLime
                )
            }
            Spacer(Modifier.height(28.dp))

            val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
            val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    (slideInHorizontally(spatial) { it / 4 } + fadeIn(effects))
                        .togetherWith(slideOutHorizontally(spatial) { -it / 4 } + fadeOut(effects))
                },
                label = "onboardingPage"
            ) { currentPage ->
                val current = pages[currentPage]
                Column {
                    ExpressivePolygonBadge(
                        size = 76.dp,
                        vertices = current.vertices,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        TraceVectorIcon(kind = current.icon, size = 30.dp)
                    }
                    Spacer(Modifier.height(22.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            "STEP ${currentPage + 1} OF ${pages.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(current.title, style = MaterialTheme.typography.displayMedium)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        current.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 24.sp
                    )
                }
            }
        }

        Column {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                pages.forEachIndexed { index, _ ->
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
            Spacer(Modifier.height(18.dp))
            if (page < pages.size - 1) {
                ExpressivePillButton(
                    onClick = { page++ },
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) { Text("Next", style = MaterialTheme.typography.titleMedium) }
                Spacer(Modifier.height(10.dp))
                ExpressiveOutlinedPillButton(
                    onClick = onSkip,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Skip — I'll add expenses by hand") }
            } else {
                ExpressivePillButton(
                    onClick = onEnableAutoTracking,
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) { Text("Enable auto-tracking", style = MaterialTheme.typography.titleMedium) }
                Spacer(Modifier.height(10.dp))
                ExpressiveOutlinedPillButton(
                    onClick = onSkip,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Skip — I'll add expenses by hand") }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Trace collects nothing and shares nothing. Everything " +
                    "stays on this phone.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}
