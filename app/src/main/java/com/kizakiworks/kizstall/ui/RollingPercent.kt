package com.kizakiworks.kizstall.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizakiworks.kizstall.R
import kotlin.math.roundToInt

private const val ROLL_MS = 220

/**
 * The install percentage in the brand face, shading from white into the accent.
 * [progress] is 0..1.
 *
 * Digits roll into place only while [roll] is set, for the slow stretch of an install.
 * In a fast count a roll is still running when the next one starts, and the overlap reads
 * as a wrong number, so the digits simply change. Screen readers and UI tests get the
 * plain figure.
 */
@Composable
fun RollingPercent(progress: Float, fontSize: TextUnit, modifier: Modifier = Modifier, roll: Boolean = false) {
    val digits = (progress.coerceIn(0f, 1f) * 100f).toInt().toString()
    val family = remember { FontFamily(Font(R.font.bricolage_extrabold, FontWeight.ExtraBold)) }
    val scheme = MaterialTheme.colorScheme
    val style = TextStyle(
        brush = Brush.verticalGradient(
            0.3f to scheme.onBackground,
            0.85f to lerp(scheme.onBackground, scheme.primary, 0.85f),
        ),
        fontFamily = family,
        fontWeight = FontWeight.ExtraBold,
        fontSize = fontSize,
        lineHeight = fontSize * 1.12f,
        letterSpacing = (-0.02f * fontSize.value).sp,
        // Equal-width figures, so the number does not wobble as it counts.
        fontFeatureSettings = "tnum",
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
    // Taken from a still digit, so the % sign does not ride along with a rolling one.
    val measurer = rememberTextMeasurer()
    val baseline = remember(measurer, style) { measurer.measure("0", style).firstBaseline.roundToInt() }

    Row(modifier.clearAndSetSemantics { contentDescription = "$digits%" }) {
        Row(Modifier.alignBy { baseline }) {
            digits.forEachIndexed { index, digit ->
                val place = digits.lastIndex - index
                // Keyed by place, so a new leading digit does not shuffle the others along.
                key(place) {
                    if (!roll) {
                        Text(digit.toString(), style = style)
                    } else {
                        AnimatedContent(
                            targetState = digit,
                            modifier = Modifier.clipToBounds(),
                            transitionSpec = {
                                (slideInVertically(tween(ROLL_MS)) { it / 2 } + fadeIn(tween(ROLL_MS))) togetherWith
                                    (slideOutVertically(tween(ROLL_MS)) { -it / 2 } + fadeOut(tween(ROLL_MS / 2))) using
                                    SizeTransform(clip = false)
                            },
                            label = "digit",
                        ) { shown -> Text(shown.toString(), style = style) }
                    }
                }
            }
        }
        Text(
            "%",
            Modifier.padding(start = 4.dp).alignByBaseline(),
            style = style.copy(brush = SolidColor(scheme.primary), fontSize = fontSize * 0.45f, letterSpacing = 0.sp),
        )
    }
}
