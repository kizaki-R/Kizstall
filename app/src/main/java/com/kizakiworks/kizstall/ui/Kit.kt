package com.kizakiworks.kizstall.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kizakiworks.kizstall.core.AppLanguage
import kotlinx.coroutines.delay
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import kotlin.math.floor
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.composed
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizakiworks.kizstall.R

/*
 * The small set of pieces the design is built from. Screens compose these
 * instead of reaching for stock Material buttons and cards, so the look stays
 * in one place.
 */

private val HairlineColor = Color.White.copy(alpha = 0.07f)

/** Springy squash while a finger is down, so every button visibly answers a touch. */
internal fun Modifier.pressScale(source: MutableInteractionSource, pressedScale: Float = 0.93f): Modifier =
    composed {
        val pressed by source.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (pressed) pressedScale else 1f,
            animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
            label = "press",
        )
        graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    }

/** The large rounded surface everything sits on. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    radius: Dp = 28.dp,
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    borderColor: Color = HairlineColor,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(radius),
        color = color,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(content = content)
    }
}

/** Full-height pill. [filled] is the accent action; otherwise a quiet secondary. */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = true,
    enabled: Boolean = true,
    height: Dp = 56.dp,
    horizontalPadding: Dp = 26.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        modifier = modifier.height(height).alpha(if (enabled) 1f else 0.4f).pressScale(source),
        shape = CircleShape,
        color = if (filled) scheme.primary else scheme.surfaceContainerHighest,
        contentColor = if (filled) scheme.onPrimary else scheme.onSurface,
    ) {
        Row(
            Modifier.padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
fun RoundIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = source,
        modifier = Modifier.size(44.dp).pressScale(source),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, modifier = Modifier.size(20.dp))
        }
    }
}

/** Back circle, centred title, optional trailing action: the header every secondary screen shares. */
@Composable
fun ScreenHeader(
    title: String,
    onBack: (() -> Unit)?,
    backIcon: ImageVector = Icons.AutoMirrored.Outlined.ArrowBack,
    centerTitle: Boolean = true,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 8.dp)
            .height(44.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Top-level tabs have nowhere to go back to; keep the slot so the title stays centred.
        if (onBack != null) RoundIconButton(backIcon, stringResource(R.string.back), onBack)
        else Spacer(Modifier.size(44.dp))
        // With several actions on the right there is no centre left; the title sits by the back button.
        Text(
            title,
            if (centerTitle) Modifier else Modifier.weight(1f).padding(start = 12.dp),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(Modifier.widthIn(min = 44.dp), contentAlignment = Alignment.CenterEnd) { trailing() }
    }
}

enum class MainTab { INSTALL, APPS, SETTINGS }

/**
 * The one navigation bar for the three top-level tabs. It lives outside the
 * screens so it stays put while they change; only the selected item shows its
 * label, and the highlight and label animate between tabs.
 */
/**
 * [position] is the pager's page plus its drag fraction, so the highlight follows the
 * finger while pages are swiped and glides when a tab is tapped.
 */
@Composable
fun MainNav(
    position: Float,
    onSelect: (MainTab) -> Unit,
    onDragStart: () -> Unit,
    onDragBy: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val dragStart by rememberUpdatedState(onDragStart)
    val dragBy by rememberUpdatedState(onDragBy)
    val dragEnd by rememberUpdatedState(onDragEnd)
    val tabs = MainTab.values()
    // Where each item currently sits inside the row, in px.
    val bounds = remember { mutableStateMapOf<MainTab, Pair<Float, Float>>() }
    val selected = tabs[position.roundToInt().coerceIn(0, tabs.lastIndex)]
    val lo = floor(position).toInt().coerceIn(0, tabs.lastIndex)
    val hi = (lo + 1).coerceAtMost(tabs.lastIndex)
    val fraction = (position - lo).coerceIn(0f, 1f)
    val from = bounds[tabs[lo]]
    val to = bounds[tabs[hi]]

    // One page of travel is one item's stride on the bar, so the highlight stays under the finger.
    val first = bounds[tabs.first()]
    val last = bounds[tabs.last()]
    val stride = if (first != null && last != null) (last.first - first.first) / tabs.lastIndex else 180f
    // Read through state: keying the gesture on it would restart (and so cut) a drag in progress,
    // since the items change width as the label opens.
    val strideNow by rememberUpdatedState(stride)

    FloatingBar(
        modifier
            .height(68.dp)
            // Dragging along the bar scrubs through the tabs, the way the pages themselves swipe.
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragStart() },
                    onDragEnd = { dragEnd() },
                    onDragCancel = { dragEnd() },
                ) { change, amount ->
                    change.consume()
                    dragBy(amount / strideNow)
                }
            },
    ) {
        Box(Modifier.padding(6.dp)) {
            if (from != null && to != null) {
                val x = from.first + (to.first - from.first) * fraction
                val w = from.second + (to.second - from.second) * fraction
                Box(
                    Modifier
                        .offset { IntOffset(x.roundToInt(), 0) }
                        .width(with(density) { w.toDp() })
                        .height(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val items = listOf(
                    Triple(MainTab.INSTALL, Icons.Outlined.Download, R.string.nav_install),
                    Triple(MainTab.APPS, Icons.Outlined.Apps, R.string.home_apps),
                    Triple(MainTab.SETTINGS, Icons.Outlined.Tune, R.string.settings),
                )
                items.forEach { (tab, icon, label) ->
                    NavItem(
                        selected = selected == tab,
                        icon = icon,
                        label = stringResource(label),
                        onClick = { onSelect(tab) },
                        modifier = Modifier.onGloballyPositioned {
                            bounds[tab] = it.positionInParent().x to it.size.width.toFloat()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun NavItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val content by animateColorAsState(
        if (selected) scheme.onPrimary else scheme.onSurfaceVariant, tween(220), label = "navContent",
    )
    val source = remember { MutableInteractionSource() }
    Row(
        modifier
            .height(56.dp)
            .pressScale(source, pressedScale = 0.9f)
            .clip(CircleShape)
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = if (selected) null else label, modifier = Modifier.size(22.dp), tint = content)
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn(tween(240)) + expandHorizontally(spring(dampingRatio = 0.75f, stiffness = 260f)),
            exit = fadeOut(tween(100)) + shrinkHorizontally(spring(dampingRatio = 0.75f, stiffness = 260f)),
        ) {
            Text(
                label,
                Modifier.padding(start = 8.dp),
                color = content,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

/**
 * Two-segment language pill. One highlight slides between the segments, the same motion
 * as the bottom navigation bar.
 */
@Composable
fun LanguageSwitch(
    selected: AppLanguage?,
    onSelect: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val options = AppLanguage.values()
    val segment = if (compact) 46.dp else 104.dp
    val height = if (compact) 34.dp else 40.dp
    val index = options.indexOf(selected)
    val offset by animateDpAsState(
        segment * index.coerceAtLeast(0),
        spring(dampingRatio = 0.68f, stiffness = 260f),
        label = "languageOffset",
    )
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = scheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
    ) {
        Box(Modifier.padding(4.dp)) {
            // No highlight for a language the switch does not offer (Simplified Chinese).
            if (index >= 0) {
                Box(Modifier.offset(x = offset).size(segment, height).clip(CircleShape).background(scheme.primary))
            }
            Row {
                options.forEach { option ->
                    val active = option == selected
                    val content by animateColorAsState(
                        if (active) scheme.onPrimary else scheme.onSurfaceVariant,
                        tween(220),
                        label = "languageContent",
                    )
                    val source = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .size(segment, height)
                            .pressScale(source, pressedScale = 0.9f)
                            .clip(CircleShape)
                            .selectable(
                                selected = active,
                                interactionSource = source,
                                indication = null,
                                role = Role.RadioButton,
                            ) { onSelect(option) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (compact) option.shortLabel else option.label,
                            color = content,
                            fontSize = if (compact) 13.sp else 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * What a screen needs to change language smoothly: the switch shows [selected] at once,
 * the text fades out, the language is applied, and the new text fades back in.
 */
class LanguageTransition(
    val selected: AppLanguage?,
    val contentAlpha: Float,
    val select: (AppLanguage) -> Unit,
)

@Composable
fun rememberLanguageTransition(current: AppLanguage?, apply: (AppLanguage) -> Unit): LanguageTransition {
    // The last language the user tapped, until the screen actually shows it.
    var requested by remember { mutableStateOf<AppLanguage?>(null) }
    val alpha = remember { Animatable(1f) }
    val shown by rememberUpdatedState(current)
    val applyNow by rememberUpdatedState(apply)

    // Restarted by every new tap, so only the latest choice is ever carried through.
    // It is applied even when it equals what is on screen: an earlier request may still
    // be on its way, and skipping this one would let that older choice win.
    LaunchedEffect(requested) {
        val choice = requested ?: run {
            alpha.animateTo(1f, tween(280))
            return@LaunchedEffect
        }
        alpha.animateTo(0f, tween(170))
        applyNow(choice)
        // Give an older in-flight change time to land before judging what is shown.
        delay(SETTLE_MS)
        // The timeout only matters if a system ignores the request.
        withTimeoutOrNull(1500) { snapshotFlow { shown }.first { it == choice } }
        requested = null
    }

    return LanguageTransition(requested ?: current, alpha.value) { choice ->
        if (choice != (requested ?: current)) requested = choice
    }
}

private const val SETTLE_MS = 250L

/**
 * Keeps a list page to a readable width and centres it. On a wide screen (an unfolded phone)
 * rows that span the whole width put the name and its switch a screen apart.
 */
@Composable
fun ReadingWidth(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) { content() }
    }
}

/** Floating bar that carries the screen's primary action. */
@Composable
fun FloatingBar(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(40.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        shadowElevation = 14.dp,
        content = content,
    )
}

/** Mono caption chip, e.g. the archive format. */
@Composable
fun MonoChip(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Text(
            text,
            Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The brand wordmark: "Kiz" heavy, "stall" light, tightly tracked, in Bricolage Grotesque
 * (SIL OFL; see third_party/fonts). Two static instances, cut from the variable font at
 * wght 800 and 400, because a single variable file did not take the second weight here.
 */
@Composable
fun Wordmark(fontSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onBackground) {
    val heavy = remember {
        androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(R.font.bricolage_extrabold, FontWeight.ExtraBold))
    }
    val light = remember {
        androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(R.font.bricolage_regular, FontWeight.Normal))
    }
    Text(
        androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(fontFamily = heavy, fontWeight = FontWeight.ExtraBold))
            append("Kiz")
            pop()
            pushStyle(androidx.compose.ui.text.SpanStyle(fontFamily = light, fontWeight = FontWeight.Normal))
            append("stall")
            pop()
        },
        modifier = modifier,
        fontSize = fontSize,
        letterSpacing = (-0.045f * fontSize.value).sp,
        lineHeight = fontSize,
        color = color,
        maxLines = 1,
        softWrap = false,
    )
}

/** Rounded square carrying a single initial, standing in for an app icon. */
@Composable
fun InitialTile(text: String, size: Dp, radius: Dp, highlighted: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.size(size),
        shape = RoundedCornerShape(radius),
        color = if (highlighted) scheme.surfaceBright else scheme.surfaceContainerHighest,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text.trim().take(1).uppercase().ifEmpty { "?" },
                fontSize = (size.value * 0.4f).sp,
                fontWeight = FontWeight.Bold,
                color = if (highlighted) scheme.onSurface else scheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The app mark, drawn in code so it follows the chosen theme colour: an
 * exploded cube with the accent glowing in the seams and an install progress
 * bar on its right face. Geometry matches the launcher icon.
 */
@Composable
fun LogoMark(modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    val glow = MaterialTheme.colorScheme.primary
    val left = accent.faceLeft
    val right = accent.faceRight
    val top = accent.faceTop
    Canvas(modifier) {
        val k = size.minDimension / 100f
        fun pt(x: Float, y: Float) = Offset(x * k, (y - 7f) * k)
        fun filled(points: List<Pair<Float, Float>>, dx: Float, dy: Float, color: Color) {
            val path = Path().apply {
                points.forEachIndexed { i, (x, y) ->
                    val o = pt(x + dx, y + dy)
                    if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                }
                close()
            }
            drawPath(path, color)
            drawPath(path, color, style = Stroke(width = 3f * k, join = StrokeJoin.Round))
        }

        filled(HEX, 0f, 0f, glow)
        filled(LEFT, -4.3f, 2.5f, left)
        filled(RIGHT, 4.3f, 2.5f, right)

        // Progress bar on the right face, in that face's skewed plane.
        fun bt(x: Float, y: Float) = pt(x + 50f + 4.3f, -0.5769f * x + y + 58f + 2.5f)
        val c = 1.933f
        val track = Path().apply {
            bt(6.5f, 11.5f).let { moveTo(it.x, it.y) }
            bt(19.5f, 11.5f).let { lineTo(it.x, it.y) }
            cubic(bt(19.5f + c, 11.5f), bt(23f, 15f - c), bt(23f, 15f))
            cubic(bt(23f, 15f + c), bt(19.5f + c, 18.5f), bt(19.5f, 18.5f))
            bt(6.5f, 18.5f).let { lineTo(it.x, it.y) }
            cubic(bt(6.5f - c, 18.5f), bt(3f, 15f + c), bt(3f, 15f))
            cubic(bt(3f, 15f - c), bt(6.5f - c, 11.5f), bt(6.5f, 11.5f))
            close()
        }
        val fill = Path().apply {
            bt(3f, 15f).let { moveTo(it.x, it.y) }
            cubic(bt(3f, 15f - c), bt(6.5f - c, 11.5f), bt(6.5f, 11.5f))
            bt(16f, 11.5f).let { lineTo(it.x, it.y) }
            bt(16f, 18.5f).let { lineTo(it.x, it.y) }
            bt(6.5f, 18.5f).let { lineTo(it.x, it.y) }
            cubic(bt(6.5f - c, 18.5f), bt(3f, 15f + c), bt(3f, 15f))
            close()
        }
        drawPath(track, Color.Black.copy(alpha = 0.38f))
        drawPath(fill, glow)
        clipPath(fill) {
            STRIPES.forEach { (a, b) ->
                val s = Path().apply {
                    val dx = b.first - a.first
                    val dy = b.second - a.second
                    val n = kotlin.math.sqrt(dx * dx + dy * dy)
                    val nx = dy / n
                    val ny = -dx / n
                    bt(a.first + nx, a.second + ny).let { moveTo(it.x, it.y) }
                    bt(b.first + nx, b.second + ny).let { lineTo(it.x, it.y) }
                    bt(b.first - nx, b.second - ny).let { lineTo(it.x, it.y) }
                    bt(a.first - nx, a.second - ny).let { lineTo(it.x, it.y) }
                    close()
                }
                drawPath(s, Color.Black.copy(alpha = 0.28f))
            }
        }

        filled(TOP, 0f, -5f, top)
    }
}

private fun Path.cubic(c1: Offset, c2: Offset, end: Offset) =
    cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)

private val HEX = listOf(50f to 28f, 76f to 43f, 76f to 73f, 50f to 88f, 24f to 73f, 24f to 43f)
private val LEFT = listOf(24f to 43f, 50f to 58f, 50f to 88f, 24f to 73f)
private val RIGHT = listOf(50f to 58f, 76f to 43f, 76f to 73f, 50f to 88f)
private val TOP = listOf(50f to 28f, 76f to 43f, 50f to 58f, 24f to 43f)
private val STRIPES = listOf(
    (1f to 19.5f) to (8f to 10.5f),
    (6f to 19.5f) to (13f to 10.5f),
    (11f to 19.5f) to (18f to 10.5f),
    (16f to 19.5f) to (23f to 10.5f),
)

/** Dotted ring that frames the hero logo. */
@Composable
fun DashedRing(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    Canvas(modifier) {
        val stroke = 1.5.dp.toPx()
        drawCircle(
            color = color,
            radius = size.minDimension / 2f - stroke,
            style = Stroke(
                width = stroke,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 7.dp.toPx())),
            ),
        )
    }
}

/**
 * Install progress in the logo's own style: accent fill cut with diagonal
 * stripes. A null [progress] slides a short segment along the track instead.
 */
@Composable
fun StripedProgress(progress: Float?, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val fill = MaterialTheme.colorScheme.primary
    val sweep by rememberInfiniteTransition(label = "sweep").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep",
    )
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = CornerRadius(size.height / 2f)
        drawRoundRect(track, size = size, cornerRadius = r)

        val width = if (progress != null) size.width * progress.coerceIn(0f, 1f) else size.width * 0.35f
        val x = if (progress != null) 0f else (size.width + width) * sweep - width
        if (width <= 0f) return@Canvas
        val clipLeft = x.coerceAtLeast(0f)
        val clipRight = (x + width).coerceAtMost(size.width)
        if (clipRight <= clipLeft) return@Canvas
        val bar = Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    left = clipLeft, top = 0f, right = clipRight, bottom = size.height,
                    cornerRadius = r,
                )
            )
        }
        clipPath(bar) {
            drawRect(fill, topLeft = Offset(clipLeft, 0f), size = Size(clipRight - clipLeft, size.height))
            stripes(clipLeft, clipRight)
        }
    }
}

private fun DrawScope.stripes(from: Float, to: Float) {
    val gap = 12.dp.toPx()
    val w = 3.dp.toPx()
    var x = from - size.height
    while (x < to) {
        drawLine(
            color = Color.Black.copy(alpha = 0.22f),
            start = Offset(x, size.height),
            end = Offset(x + size.height, 0f),
            strokeWidth = w,
        )
        x += gap
    }
}
