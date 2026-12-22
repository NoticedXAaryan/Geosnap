package com.geosnap.app.core.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geosnap.app.R

/* ---------- Material ---------- */

/**
 * The surface every floating control is made of: solid, so whatever scrolls beneath never muddles the icon on
 * it, lit softly from above with a fine bright edge that fades towards the bottom.
 */
@Composable
fun Modifier.raised(shape: RoundedCornerShape, tint: Color? = null): Modifier {
    val c = Geo.c
    val base = tint ?: c.surface
    val brushes = remember(base, c.dark) {
        val lit = if (c.dark) Color.White.copy(alpha = 0.055f).compositeOver(base) else Color.White
        Brush.verticalGradient(listOf(lit, base)) to
            Brush.verticalGradient(if (c.dark) listOf(Color(0x33FFFFFF), Color(0x0DFFFFFF)) else listOf(Color(0x0F000000), Color(0x24000000)))
    }
    return this.clip(shape).background(brushes.first).border(0.75.dp, brushes.second, shape)
}

/* ---------- Brand ---------- */

/** Logo: the brand-field mark (pin + viewfinder corners) in ink on a signal-yellow tile, matching the app icon. */
@Composable
fun LogoMark(size: Dp = 28.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(Color(0xFFFFE33B)),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.logo_mark), contentDescription = "GeoSnap logo", modifier = Modifier.size(size * 0.78f))
    }
}

/* ---------- Screen ---------- */

/** Standard pushed screen: back button, title, scrollable body. */
@Composable
fun DetailScreen(title: String, onBack: () -> Unit, testTag: String? = null, right: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Geo.c.background).statusBarsPadding().then(if (testTag != null) Modifier.testTag(testTag) else Modifier)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.sm, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            GeoIconButton(Icons.back, "Back", onClick = onBack, testTag = "back")
            Text(title, style = Geo.t.title, modifier = Modifier.weight(1f).padding(start = Space.xs).semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically, content = right)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.lg).navigationBarsPadding().padding(bottom = Space.xl), content = content)
    }
}

@Composable
fun Loading(label: String = "Loading…") {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = Geo.c.text)
        Spacer(Modifier.height(Space.sm))
        Text(label, style = Geo.t.caption)
    }
}

/* ---------- Buttons ---------- */

enum class ButtonVariant { Filled, Tonal, Outlined, Text, Danger, Highlight }

/** Pill button. [arrow] adds the round arrow chip on the right. */
@Composable
fun GeoButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Filled,
    icon: GeoIcon? = null,
    arrow: Boolean = false,
    loading: Boolean = false,
    enabled: Boolean = true,
    compact: Boolean = false,
    testTag: String? = null,
) {
    val c = Geo.c
    val (bg, fg, border) = when (variant) {
        ButtonVariant.Filled -> Triple(c.primary, c.onPrimary, null)
        ButtonVariant.Tonal -> Triple(c.primaryContainer, c.onPrimaryContainer, null)
        ButtonVariant.Outlined -> Triple(Color.Transparent, c.text, c.borderStrong)
        ButtonVariant.Text -> Triple(Color.Transparent, c.text, null)
        ButtonVariant.Danger -> Triple(c.dangerContainer, c.danger, null)
        ButtonVariant.Highlight -> Triple(c.highlight, c.onHighlight, null)
    }
    val shape = RoundedCornerShape(50)
    val on = enabled && !loading
    Row(
        modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .springPress(onClick = onClick, enabled = on, haptic = variant == ButtonVariant.Filled || variant == ButtonVariant.Highlight, label = label)
            .clip(shape)
            .background(bg)
            .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
            .defaultMinSize(minHeight = if (compact) 40.dp else 52.dp, minWidth = if (arrow) 150.dp else 0.dp)
            .padding(start = if (compact) Space.lg else Space.xl, end = if (arrow) 6.dp else if (compact) Space.lg else Space.xl)
            .then(if (!on) Modifier.alphaDisabled() else Modifier)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
    ) {
        if (loading) {
            CircularProgressIndicator(color = fg, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        } else {
            if (icon != null) GeoIconView(icon, 18.dp, fg)
            Text(label, style = Geo.t.label.copy(fontSize = if (compact) 14.sp else 16.sp, color = fg), maxLines = 1, modifier = if (arrow) Modifier.weight(1f, fill = false) else Modifier)
            if (arrow) {
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(40.dp).clip(CircleShape).background(fg), contentAlignment = Alignment.Center) {
                    GeoIconView(Icons.arrow, 18.dp, if (bg == Color.Transparent) c.background else bg)
                }
            }
        }
    }
}

private fun Modifier.alphaDisabled() = this.alpha(0.4f)

enum class IconButtonVariant { Standard, Tonal, Camera, Raised }

@Composable
fun GeoIconButton(
    icon: GeoIcon,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: IconButtonVariant = IconButtonVariant.Standard,
    size: Dp = 44.dp,
    enabled: Boolean = true,
    color: Color? = null,
    active: Boolean = false,
    testTag: String? = null,
) {
    val c = Geo.c
    val fg = color ?: if (variant == IconButtonVariant.Camera) Color.White else c.text
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .size(size)
            .springPress(onClick = onClick, interactionSource = src, scaleTo = Motion.SCALE_ICON, enabled = enabled, label = label)
            .then(
                when (variant) {
                    IconButtonVariant.Raised -> Modifier.raised(shape)
                    IconButtonVariant.Tonal -> Modifier.clip(shape).background(c.surfaceVariant)
                    IconButtonVariant.Camera -> Modifier.clip(shape).background(Color(0x40000000)).border(1.dp, if (active) c.highlight else Color(0x47FFFFFF), shape)
                    IconButtonVariant.Standard -> Modifier
                },
            )
            .then(if (!enabled) Modifier.alpha(0.4f) else Modifier)
            .semantics { contentDescription = label; if (active) stateDescription = "Selected" },
        contentAlignment = Alignment.Center,
    ) {
        GeoIconView(icon, size * 0.46f, fg, filled = active)
    }
}

/* ---------- Chips & segmented ---------- */

@Composable
fun GeoChip(label: String, selected: Boolean = false, onClick: () -> Unit, icon: GeoIcon? = null, testTag: String? = null) {
    val c = Geo.c
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .springPress(onClick = onClick, role = Role.Tab)
            .clip(shape)
            .background(if (selected) c.primary else c.surface)
            .border(0.5.dp, if (selected) c.primary else c.border, shape)
            .heightIn(min = 40.dp)
            .padding(horizontal = Space.lg)
            .semantics { contentDescription = label; stateDescription = if (selected) "Selected" else "" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) GeoIconView(icon, 15.dp, if (selected) c.onPrimary else c.textMuted)
        Text(label, style = Geo.t.label.copy(fontSize = 14.sp, color = if (selected) c.onPrimary else c.textMuted))
    }
}

data class SegOption<T>(val value: T, val label: String)

@Composable
fun <T> Segmented(value: T, options: List<SegOption<T>>, onChange: (T) -> Unit, modifier: Modifier = Modifier, testTagPrefix: String? = null) {
    val c = Geo.c
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(c.surfaceVariant).padding(4.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { o ->
            val selected = o.value == value
            val bg by androidx.compose.animation.animateColorAsState(if (selected) c.primary else Color.Transparent, label = "seg")
            Box(
                Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(50)).background(bg)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onChange(o.value) })
                    .then(if (testTagPrefix != null) Modifier.testTag("$testTagPrefix-${o.label.lowercase()}") else Modifier)
                    .padding(horizontal = Space.sm),
                contentAlignment = Alignment.Center,
            ) {
                Text(o.label, style = Geo.t.label.copy(fontSize = 13.sp, color = if (selected) c.onPrimary else c.textMuted), maxLines = 1)
            }
        }
    }
}

/* ---------- Cards & lists ---------- */

/** Settings-style group. Collapsible sections show a summary while closed and rotate their chevron. */
@Composable
fun Section(
    title: String? = null,
    footer: String? = null,
    collapsible: Boolean = false,
    defaultOpen: Boolean = false,
    summary: String? = null,
    icon: GeoIcon? = null,
    testTag: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Geo.c
    val t = Geo.t
    val shape = RoundedCornerShape(Radius.xl)
    if (!collapsible) {
        Column(Modifier.fillMaxWidth().padding(bottom = Space.xl)) {
            if (title != null) Text(title, style = t.heading, modifier = Modifier.padding(start = Space.xs, bottom = Space.sm))
            Column(Modifier.fillMaxWidth().clip(shape).background(c.surface).border(0.5.dp, c.border, shape), content = content)
            if (footer != null) Text(footer, style = t.caption, modifier = Modifier.padding(top = Space.sm, start = Space.xs, end = Space.xs))
        }
        return
    }
    var open by rememberSaveable { mutableStateOf(defaultOpen) }
    val turn by animateFloatAsState(if (open) 90f else 0f, Motion.snappy(), label = "chev")
    val feedback = androidx.compose.ui.platform.LocalHapticFeedback.current
    Column(
        Modifier.fillMaxWidth().padding(bottom = Space.md).clip(shape).background(c.surface).border(0.5.dp, c.border, shape)
            .animateContentSize(spring(dampingRatio = 0.9f, stiffness = 500f))
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(onClickLabel = if (open) "Collapse" else "Expand") {
                    feedback.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick)
                    open = !open
                }
                .then(if (testTag != null) Modifier.testTag("$testTag-toggle") else Modifier)
                .heightIn(min = 64.dp).padding(horizontal = Space.lg, vertical = Space.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            if (icon != null) RowIcon(icon)
            Column(Modifier.weight(1f)) {
                Text(title.orEmpty(), style = t.label)
                if (summary != null && !open) Text(summary, style = t.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            GeoIconView(Icons.chevronRight, 18.dp, c.textMuted, modifier = Modifier.rotate(turn))
        }
        AnimatedVisibility(open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column(Modifier.fillMaxWidth().border(BorderStroke(0.5.dp, c.border), RoundedCornerShape(0.dp))) {
                content()
                if (footer != null) Text(footer, style = t.caption, modifier = Modifier.padding(start = Space.lg, end = Space.lg, top = Space.sm, bottom = Space.lg))
            }
        }
    }
}

@Composable
fun RowIcon(icon: GeoIcon, tint: Color = Geo.c.text) {
    Box(Modifier.size(38.dp).clip(CircleShape).background(Geo.c.surfaceVariant), contentAlignment = Alignment.Center) { GeoIconView(icon, 19.dp, tint) }
}

@Composable
private fun RowDivider(last: Boolean) {
    if (!last) Box(Modifier.fillMaxWidth().height(0.5.dp).background(Geo.c.border))
}

@Composable
fun ListRow(
    label: String,
    value: String? = null,
    icon: GeoIcon? = null,
    onClick: (() -> Unit)? = null,
    danger: Boolean = false,
    last: Boolean = false,
    testTag: String? = null,
    right: (@Composable () -> Unit)? = null,
) {
    val c = Geo.c
    val t = Geo.t
    Column {
        Row(
            Modifier.fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .heightIn(min = 60.dp).padding(horizontal = Space.lg, vertical = Space.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            if (icon != null) RowIcon(icon, if (danger) c.danger else c.text)
            Column(Modifier.weight(1f)) {
                Text(label, style = t.label.copy(color = if (danger) c.danger else c.text))
                if (value != null) Text(value, style = t.caption, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            when {
                right != null -> right()
                onClick != null -> GeoIconView(Icons.chevronRight, 18.dp, c.textFaint)
            }
        }
        RowDivider(last)
    }
}

@Composable
fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit, description: String? = null, icon: GeoIcon? = null, last: Boolean = false, testTag: String? = null) {
    val c = Geo.c
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Switch, onClickLabel = label) { onChange(!value) }
                .heightIn(min = 60.dp).padding(horizontal = Space.lg, vertical = Space.md)
                .semantics { contentDescription = label; stateDescription = if (value) "On" else "Off" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            if (icon != null) RowIcon(icon)
            Column(Modifier.weight(1f)) {
                Text(label, style = Geo.t.label)
                if (description != null) Text(description, style = Geo.t.caption)
            }
            Switch(
                checked = value,
                onCheckedChange = onChange,
                modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = c.highlight, checkedThumbColor = Color.White, checkedBorderColor = c.highlight,
                    uncheckedTrackColor = c.borderStrong, uncheckedThumbColor = Color.White, uncheckedBorderColor = c.borderStrong,
                ),
            )
        }
        RowDivider(last)
    }
}

/* ---------- Inputs ---------- */

@Composable
fun GeoTextField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    multiline: Boolean = false,
    leading: GeoIcon? = null,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    testTag: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = Geo.c
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        if (label != null) Text(label, style = Geo.t.overline)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = !multiline,
            keyboardOptions = keyboard,
            textStyle = Geo.t.body.copy(color = c.text),
            cursorBrush = SolidColor(c.highlight),
            modifier = Modifier.fillMaxWidth().then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .semantics { if (label != null) contentDescription = label },
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = if (multiline) 96.dp else 52.dp).clip(RoundedCornerShape(Radius.lg)).background(c.surfaceVariant)
                        .padding(horizontal = Space.lg, vertical = if (multiline) Space.md else 0.dp),
                    verticalAlignment = if (multiline) Alignment.Top else Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    if (leading != null) GeoIconView(leading, 18.dp, c.textMuted)
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty() && placeholder != null) Text(placeholder, style = Geo.t.body.copy(color = c.textFaint))
                        inner()
                    }
                    trailing?.invoke()
                }
            },
        )
    }
}

/* ---------- Bottom sheet ---------- */

/** Bottom sheet: drag down or tap outside to close; title row with a close button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeoSheet(title: String, onClose: () -> Unit, testTag: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = Geo.c
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = state,
        containerColor = if (c.dark) Color(0xFF17171A) else Color(0xFFFAFAF8),
        scrimColor = c.scrim,
        shape = RoundedCornerShape(topStart = Radius.xl, topEnd = Radius.xl),
        dragHandle = { Box(Modifier.padding(vertical = Space.sm).size(40.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(c.borderStrong)) },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.lg).then(if (testTag != null) Modifier.testTag(testTag) else Modifier)) {
            Row(Modifier.fillMaxWidth().padding(bottom = Space.md), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = Geo.t.title, modifier = Modifier.weight(1f).semantics { heading() })
                GeoIconButton(Icons.close, "Close", onClick = onClose, variant = IconButtonVariant.Tonal, size = 40.dp)
            }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = Space.lg),
                verticalArrangement = Arrangement.spacedBy(Space.md),
                content = content,
            )
        }
    }
}

/* ---------- Banners & empty ---------- */

enum class BannerTone { Warning, Danger, Info }

@Composable
fun Banner(text: String, tone: BannerTone = BannerTone.Warning, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val c = Geo.c
    val color = when (tone) { BannerTone.Danger -> c.danger; BannerTone.Info -> c.text; BannerTone.Warning -> c.warning }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(if (tone == BannerTone.Danger) c.dangerContainer else c.surfaceVariant).padding(Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        GeoIconView(Icons.info, 18.dp, color)
        Text(text, style = Geo.t.caption.copy(color = c.text), modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, image: (@Composable () -> Unit)? = null, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().padding(Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterVertically),
    ) {
        image?.invoke()
        Text(title, style = Geo.t.display, textAlign = TextAlign.Center)
        Text(body, style = Geo.t.body.copy(color = Geo.c.textMuted), textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 300.dp))
        if (action != null) Box(Modifier.padding(top = Space.sm)) { action() }
    }
}

