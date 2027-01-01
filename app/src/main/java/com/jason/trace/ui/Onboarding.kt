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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Slice 2 onboarding matching trace-pixel-preview.html:
 * smooth Bezier-lobed MaterialShape badges, Title Case pill tag,
 * spring step indicator, and borderless Pixel pill buttons.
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
        body = "Automatic on-device parsing of bank, GPay, PhonePe, Paytm, " +
            "and card payment alerts. Nothing personal is read.",
        icon = TraceIconKind.SMS,
        vertices = 8
    ),
    OnboardingPage(
        title = "What Trace ignores",
        body = "OTPs, offers, balance alerts, and personal texts are " +
            "discarded immediately. Zero account, zero cloud, zero tracking " +
            "— internet is used only if you connect an IMAP inbox.",
        icon = TraceIconKind.SHIELD,
        vertices = 6
    ),
    OnboardingPage(
        title = "Your choice",
        body = "Enabling auto-tracking asks for SMS permission next and " +
            "scans the last 90 days once. Or skip for 100% manual mode " +
            "— you can enable it anytime in Profile.",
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
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Trace", style = MaterialTheme.typography.headlineLarge)
                Text(
                    ".",
                    style = MaterialTheme.typography.headlineLarge,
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
                        size = 78.dp,
                        vertices = current.vertices,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        TraceVectorIcon(kind = current.icon, size = 30.dp)
                    }
                    Spacer(Modifier.height(20.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            "Step ${currentPage + 1} of ${pages.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(current.title, style = MaterialTheme.typography.headlineLarge)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        current.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 23.sp
                    )
                }
            }
        }

        Column {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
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
            Spacer(Modifier.height(16.dp))
            if (page < pages.size - 1) {
                ExpressivePillButton(
                    onClick = { page++ },
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    Text(
                        "Next",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(10.dp))
                ExpressiveOutlinedPillButton(
                    onClick = onSkip,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Skip — I'll add expenses by hand") }
            } else {
                ExpressivePillButton(
                    onClick = onEnableAutoTracking,
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    Text(
                        "Enable auto-tracking",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(10.dp))
                ExpressiveOutlinedPillButton(
                    onClick = onSkip,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Skip — I'll add expenses by hand") }
            }
            Spacer(Modifier.height(12.dp))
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
