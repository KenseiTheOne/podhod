package dev.podhod.app.ui.system

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import dev.podhod.app.R

private val ControlShape = RoundedCornerShape(PanelRadius)
private val SmallShape = RoundedCornerShape(3.dp)

/** Minimum touch target of every control. */
val TouchTarget = 44.dp

// ---------------------------------------------------------------------------------------------------------------------
// Headers and dividers

/** The "!" square that opens a window title or a toast. */
@Composable
fun AlertSquare(modifier: Modifier = Modifier) {
    val c = SystemTheme.colors
    Box(
        modifier = modifier
            .size(22.dp)
            .systemGlow(c.iconGlow, 3.dp)
            .border(1.5.dp, c.accentText, SmallShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "!",
            style = SystemTheme.type.windowTitle.copy(fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, letterSpacing = 0.sp),
            color = c.accentText,
        )
    }
}

/** Horizontal 1 dp line that fades out at both ends. */
@Composable
fun GradientDivider(modifier: Modifier = Modifier) {
    val c = SystemTheme.colors
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Brush.horizontalGradient(listOf(c.divider.copy(alpha = 0f), c.divider, c.divider.copy(alpha = 0f)))),
    )
}

/** Window header: "!" square and a glowing caps title, centered, with a gradient divider below. */
@Composable
fun SystemAlertHeader(text: String, modifier: Modifier = Modifier) {
    val c = SystemTheme.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlertSquare()
            Text(caps(text), style = SystemTheme.type.windowTitle.glowing(), color = c.accentText)
        }
        GradientDivider()
    }
}

/** Caps section label in muted color ("ЦЕЛИ", "ДРУГОЕ ЗАДАНИЕ"). */
@Composable
fun SystemLabel(text: String, modifier: Modifier = Modifier, color: Color = SystemTheme.colors.muted) {
    Text(caps(text), modifier = modifier, style = SystemTheme.type.label, color = color)
}

// ---------------------------------------------------------------------------------------------------------------------
// Buttons

/** Primary action: accent fill, caps Exo 2, outer glow. */
@Composable
fun GlowButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val c = SystemTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = TouchTarget)
            .systemGlow(if (enabled) c.buttonGlow else null)
            .clip(ControlShape)
            .background(if (enabled) c.accent else c.accent.copy(alpha = 0.4f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = c.onAccent)
        Text(caps(text), style = SystemTheme.type.button, color = c.onAccent, textAlign = TextAlign.Center)
    }
}

/** Borderless caps text action ("+ ПОДХОД"). */
@Composable
fun SystemTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = SystemTheme.colors.accentText,
    capsStyle: Boolean = true,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = TouchTarget)
            .clip(ControlShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (capsStyle) {
            Text(caps(text), style = SystemTheme.type.textButton, color = color, textAlign = TextAlign.Center)
        } else {
            Text(text, style = SystemTheme.type.bodyStrong.copy(fontWeight = FontWeight.SemiBold), color = color, textAlign = TextAlign.Center)
        }
    }
}

/** Workout tile (A/B/C) of the "other quest" picker. */
@Composable
fun SystemTile(
    letter: String,
    label: String,
    tag: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 72.dp)
            .systemGlow(if (selected) c.buttonGlow else null)
            .clip(ControlShape)
            .background(if (selected) c.soft else c.field)
            .border(1.dp, if (selected) c.accent else c.fieldBorder, ControlShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(letter, style = t.tileLetter.glowing(selected), color = c.text)
        Text(label, style = t.small, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            text = tag.orEmpty(),
            modifier = Modifier.defaultMinSize(minHeight = 13.dp),
            style = t.small.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
            color = c.accentText,
            maxLines = 1,
        )
    }
}

/** Segmented choice inside a field (theme, weight step). */
@Composable
fun SystemSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SystemTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(ControlShape)
            .background(c.field)
            .border(1.dp, c.fieldBorder, ControlShape)
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = TouchTarget)
                    .systemGlow(if (on) c.checkGlow else null, 3.dp)
                    .clip(SmallShape)
                    .background(if (on) c.accent else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(i) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = SystemTheme.type.bodyStrong, color = if (on) c.onAccent else c.text)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Set rows

/** − value + in a field. Each button is a 44 dp target. */
@Composable
fun Stepper(
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusDescription: String,
    plusDescription: String,
    modifier: Modifier = Modifier,
    valueDescription: String? = null,
) {
    val c = SystemTheme.colors
    Row(
        modifier = modifier
            .clip(ControlShape)
            .background(c.field)
            .border(1.dp, c.fieldBorder, ControlShape)
            .padding(1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepButton("−", minusDescription, onMinus)
        Text(
            text = value,
            modifier = Modifier
                .weight(1f)
                .then(if (valueDescription != null) Modifier.semantics { contentDescription = "$valueDescription: $value" } else Modifier),
            style = SystemTheme.type.number,
            color = c.text,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        StepButton("+", plusDescription, onPlus)
    }
}

@Composable
private fun StepButton(sign: String, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(TouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(sign, style = SystemTheme.type.body.copy(fontSize = 22.sp), color = SystemTheme.colors.accentText)
    }
}

/** Set number in a 44 dp square; checked, it turns into an accent square with a check mark. */
@Composable
fun SetCheck(
    number: Int,
    done: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = stringResource(R.string.set_number, number),
) {
    val c = SystemTheme.colors
    Box(
        modifier = modifier
            .size(TouchTarget)
            .systemGlow(if (done) c.checkGlow else null)
            .clip(ControlShape)
            .background(if (done) c.accent else Color.Transparent)
            .border(1.5.dp, if (done) c.accent else c.ring, ControlShape)
            .toggleable(value = done, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Icon(SystemIcons.CheckBold, contentDescription = null, modifier = Modifier.size(20.dp), tint = c.onAccent)
        } else {
            Text("$number", style = SystemTheme.type.setNumber, color = c.text)
        }
    }
}

/** Column widths of a set row, as in the prototype's grid (44 / 148 / 128). */
val SetCheckColumn = TouchTarget
val SetKgColumn = 148.dp
val SetRepsColumn = 128.dp

/** Caps column titles above set rows. */
@Composable
fun SetTableHeader(
    modifier: Modifier = Modifier,
    setLabel: String = stringResource(R.string.set_column_set),
    kgLabel: String = stringResource(R.string.set_column_kg),
    repsLabel: String = stringResource(R.string.set_column_reps),
) {
    val style = SystemTheme.type.columnHeader
    val color = SystemTheme.colors.muted
    Row(modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(caps(setLabel), Modifier.width(SetCheckColumn), style = style, color = color, textAlign = TextAlign.Center, maxLines = 1)
        Text(caps(kgLabel), Modifier.width(SetKgColumn), style = style, color = color, textAlign = TextAlign.Center, maxLines = 1)
        Text(caps(repsLabel), Modifier.width(SetRepsColumn), style = style, color = color, textAlign = TextAlign.Center, maxLines = 1)
    }
}

/** One set: check, weight stepper, reps stepper. A done row gets the soft accent background. */
@Composable
fun SetRow(
    number: Int,
    kg: String,
    reps: String,
    done: Boolean,
    onToggle: () -> Unit,
    onKgMinus: () -> Unit,
    onKgPlus: () -> Unit,
    onRepsMinus: () -> Unit,
    onRepsPlus: () -> Unit,
    modifier: Modifier = Modifier,
    kgStepDescription: String = stringResource(R.string.set_kg_step_default),
) {
    val c = SystemTheme.colors
    Row(
        modifier = modifier
            .bleed(4.dp)
            .clip(ControlShape)
            .background(if (done) c.soft else Color.Transparent)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SetCheck(
            number = number,
            done = done,
            onToggle = onToggle,
            description = stringResource(if (done) R.string.set_done_description else R.string.set_todo_description, number),
        )
        Stepper(
            value = kg,
            onMinus = onKgMinus,
            onPlus = onKgPlus,
            minusDescription = stringResource(R.string.set_kg_minus, kgStepDescription),
            plusDescription = stringResource(R.string.set_kg_plus, kgStepDescription),
            valueDescription = stringResource(R.string.set_column_kg),
            modifier = Modifier.width(SetKgColumn),
        )
        Stepper(
            value = reps,
            onMinus = onRepsMinus,
            onPlus = onRepsPlus,
            minusDescription = stringResource(R.string.set_reps_minus),
            plusDescription = stringResource(R.string.set_reps_plus),
            valueDescription = stringResource(R.string.set_column_reps),
            modifier = Modifier.width(SetRepsColumn),
        )
    }
}

/** Widens the element by [amount] on each side (CSS negative horizontal margin). */
private fun Modifier.bleed(amount: Dp): Modifier = layout { measurable, constraints ->
    val extra = (amount * 2).roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = extra))
    layout((placeable.width - extra).coerceAtLeast(0), placeable.height) {
        placeable.place(-extra / 2, 0)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Badges, pills, toasts

/** "[ АКТИВНА ]" frame badge; inactive is a plain muted caps label ("В РЕЗЕРВЕ"). */
@Composable
fun SystemBadge(text: String, modifier: Modifier = Modifier, active: Boolean = true) {
    val c = SystemTheme.colors
    val t = SystemTheme.type
    if (active) {
        Text(
            text = text,
            modifier = modifier
                .border(1.dp, c.accentText, SmallShape)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            style = t.badge.glowing(),
            color = c.accentText,
            maxLines = 1,
        )
    } else {
        Text(text, modifier, style = t.badge.copy(fontWeight = FontWeight.Bold), color = c.muted, maxLines = 1)
    }
}

/** Sync state: "СИНХР." with a check, or "ЖДЁТ СЕТИ" with a clock while writes wait for the network. */
@Composable
fun SyncPill(pending: Boolean, modifier: Modifier = Modifier) {
    val c = SystemTheme.colors
    val color = if (pending) c.muted else c.accentText
    val description = stringResource(if (pending) R.string.sync_pending_description else R.string.sync_done_description)
    Row(
        modifier = modifier
            .clip(ControlShape)
            .background(c.field)
            .border(1.dp, c.fieldBorder, ControlShape)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clearAndSetSemantics {
                contentDescription = description
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (pending) SystemIcons.Clock else SystemIcons.Check,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = color,
        )
        Text(stringResource(if (pending) R.string.sync_pending else R.string.sync_done), style = SystemTheme.type.pill, color = color, maxLines = 1)
    }
}

/** System notice inside a glowing panel: "!" square, caps title, one line of text. */
@Composable
fun SystemToast(title: String, text: String, modifier: Modifier = Modifier) {
    val c = SystemTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            // Opaque base under the translucent panel: the toast floats over content and must not show it through.
            .background(c.background, RoundedCornerShape(4.dp))
            .systemPanel()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlertSquare()
        Column(Modifier.weight(1f)) {
            Text(caps(title), style = SystemTheme.type.labelSmall, color = c.accentText)
            Text(text, Modifier.padding(top = 2.dp), style = SystemTheme.type.bodySmall, color = c.text)
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Bottom bar

enum class SystemTab(@StringRes val label: Int, val icon: ImageVector) {
    Today(R.string.tab_today, SystemIcons.Dumbbell),
    Calendar(R.string.tab_calendar, SystemIcons.Calendar),
    Programs(R.string.tab_programs, SystemIcons.List),
    Settings(R.string.tab_settings, SystemIcons.Sliders),
}

/** Four-tab navigation bar with stroke icons; the selected tab glows in the accent color. */
@Composable
fun SystemBottomBar(selected: SystemTab, onSelect: (SystemTab) -> Unit, modifier: Modifier = Modifier) {
    val c = SystemTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(c.bar)
            .drawBehind { drawLine(c.barBorder, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 10.dp)
            .selectableGroup(),
    ) {
        SystemTab.entries.forEach { tab -> BarItem(tab, tab == selected) { onSelect(tab) } }
    }
}

@Composable
private fun RowScope.BarItem(tab: SystemTab, selected: Boolean, onClick: () -> Unit) {
    val c = SystemTheme.colors
    val color = if (selected) c.accentText else c.muted
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(ControlShape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(tab.icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = color)
        Text(
            text = stringResource(tab.label),
            style = SystemTheme.type.tab.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold).glowing(selected),
            color = color,
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Icons (24×24 stroke paths from the prototype)

object SystemIcons {
    val Dumbbell = strokeIcon("Dumbbell", 2f, "M6 7v10M18 7v10M3 10v4M21 10v4M6 12h12")
    val Calendar = strokeIcon(
        "Calendar", 2f,
        "M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2V7a2 2 0 0 1 2 -2z",
        "M3 10h18M8 3v4M16 3v4",
    )
    val List = strokeIcon("List", 2f, "M9 6h12M9 12h12M9 18h12M4 6h.01M4 12h.01M4 18h.01")
    val Sliders = strokeIcon(
        "Sliders", 2f,
        "M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12",
        "M14 6a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
        "M8 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
        "M16 18a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
    )
    val Check = strokeIcon("Check", 2.5f, "M5 12l5 5 9-10")
    val CheckBold = strokeIcon("CheckBold", 3f, "M5 12l5 5 9-10")
    val Clock = strokeIcon("Clock", 2.5f, "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M12 7v5l3 2")
    val Back = strokeIcon("Back", 2f, "M15 18l-6-6 6-6")
    /** The app mark: the dumbbell with a slightly heavier stroke, as on the sign-in screen. */
    val Logo = strokeIcon("Logo", 2.2f, "M6 7v10M18 7v10M3 10v4M21 10v4M6 12h12")
    val Person = strokeIcon("Person", 2f, "M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0", "M4 21c1.5-4 4.5-6 8-6s6.5 2 8 6")
}

private fun strokeIcon(name: String, width: Float, vararg paths: String): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .apply {
            paths.forEach {
                addPath(
                    pathData = addPathNodes(it),
                    fill = null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = width,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }
        .build()
