package digital.kete.cadro.design

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Composable
fun Toggle(on: Boolean, label: String, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val x by animateDpAsState(if (on) 19.dp else 3.dp, label = "toggle")
    Box(modifier.toggleable(on, role = Role.Switch, onValueChange = onChange).semantics { contentDescription = label }.size(48.dp), Alignment.Center) {
        Box(Modifier.size(40.dp, 24.dp).clip(RoundedCornerShape(12.dp)).background(if (on) palette.accent else palette.dash)) {
            Box(Modifier.offset(x, 3.dp).size(18.dp).clip(CircleShape).background(palette.panel))
        }
    }
}

/** A few choices side by side, one is taken. */
@Composable
fun <T> Choice(options: List<Pair<T, String>>, selected: T, onChange: (T) -> Unit, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth().clip(Small).background(palette.soft).padding(3.dp), Arrangement.spacedBy(2.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(4.dp))
                    .then(if (on) Modifier.background(if (palette.dark) palette.softer else palette.panel).border(1.dp, palette.line2, RoundedCornerShape(4.dp)) else Modifier)
                    .selectable(on, role = Role.RadioButton) { onChange(value) }.padding(horizontal = 6.dp),
                Alignment.Center,
            ) {
                // One word is never cut in two: it gets smaller when the letters are large.
                BasicText(
                    label, style = Type.label.copy(color = if (on) palette.text else palette.text2, textAlign = TextAlign.Center),
                    maxLines = if (' ' in label) 2 else 1, autoSize = TextAutoSize.StepBased(10.sp, Type.label.fontSize),
                )
            }
        }
    }

/** Separate choices, filled when taken. */
@Composable
fun <T> Chips(options: List<Pair<T, String>>, selected: T, onChange: (T) -> Unit, modifier: Modifier = Modifier, mono: Boolean = false) =
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(Small).background(if (on) palette.accent else Color.Transparent).border(1.dp, if (on) palette.accent else palette.line2, Small)
                    .selectable(on, role = Role.RadioButton) { onChange(value) },
                Alignment.Center,
            ) { Text(label, color = if (on) palette.onAccent else palette.text, style = if (mono) Type.mono else Type.strong) }
        }
    }

/** Choices whose number is not known: they follow each other and slide. */
@Composable
fun <T> Slides(options: List<Pair<T, String>>, selected: T, onChange: (T) -> Unit, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.heightIn(min = 44.dp).clip(Small).background(if (on) palette.accent else Color.Transparent).border(1.dp, if (on) palette.accent else palette.line2, Small)
                    .selectable(on, role = Role.RadioButton) { onChange(value) }.padding(horizontal = 14.dp),
                Alignment.Center,
            ) { Text(label, color = if (on) palette.onAccent else palette.text, style = Type.label, maxLines = 1) }
        }
    }

/** One choice per line, with what it means. */
@Composable
fun Pick(on: Boolean, title: String, detail: String? = null, lead: (@Composable () -> Unit)? = null, onPick: () -> Unit) = Row(
    Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton, onClick = onPick).heightIn(min = 60.dp).padding(vertical = 8.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically,
) {
    lead?.invoke()
    Column(Modifier.weight(1f)) { Text(title, style = Type.strong); if (!detail.isNullOrEmpty()) Quiet(detail) }
    if (on) Glyph(Icon.Check, 22.dp)
}

@Composable
fun Tabs(labels: List<String>, selected: Int, onChange: (Int) -> Unit) = Column {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(22.dp)) {
        labels.forEachIndexed { i, label ->
            val mark = if (i == selected) palette.accent else Color.Transparent
            Box(
                Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).selectable(i == selected, role = Role.Tab) { onChange(i) }
                    .drawBehind { val thick = 2.dp.toPx(); drawRect(mark, Offset(0f, size.height - thick), Size(size.width, thick)) },
                Alignment.Center,
            ) { Text(label, color = if (i == selected) palette.text else palette.text2, style = Type.strong, maxLines = 1) }
        }
    }
    Line()
}

/** One second less, one second more. */
@Composable
fun Stepper(text: String, less: String, more: String, onLess: (() -> Unit)?, onMore: (() -> Unit)?) =
    Row(Modifier.clip(Small).border(1.dp, palette.line2, Small), verticalAlignment = Alignment.CenterVertically) {
        StepButton(Icon.Minus, less, onLess)
        Figure(text, Modifier.widthIn(min = 30.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.mono.copy(textAlign = TextAlign.Center))
        StepButton(Icon.Plus, more, onMore)
    }

@Composable
private fun StepButton(icon: Icon, label: String, onClick: (() -> Unit)?) = Box(
    Modifier.size(42.dp, 48.dp).clickable(onClick != null, role = Role.Button) { onClick?.invoke() }.semantics { contentDescription = label }, Alignment.Center,
) { Glyph(icon, 16.dp, palette.text.copy(alpha = if (onClick != null) 1f else .35f)) }

/** A text field that keeps its own cursor and reports each change. */
@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, hint: String = "", showLabel: Boolean = true, maxLength: Int = 160, lines: Int = 1) {
    var text by remember { mutableStateOf(value) }
    // What was typed comes back later through [value]: only a change made elsewhere (undo) replaces the text.
    val sent = remember { ArrayDeque(listOf(value)) }
    if (value in sent) while (sent.first() != value) sent.removeFirst() else { sent.clear(); sent.add(value); text = value }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val focus = LocalFocusManager.current
    Column(modifier) {
        if (showLabel) Text(label, Modifier.padding(bottom = 5.dp), style = Type.label)
        BasicTextField(
            text, { text = (if (lines == 1) it.replace('\n', ' ') else it).take(maxLength); sent.addLast(text); onChange(text) },
            Modifier.fillMaxWidth().semantics { contentDescription = label },
            textStyle = Type.body.copy(color = palette.text), singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else lines * 2, cursorBrush = SolidColor(palette.accent), interactionSource = source,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = if (lines == 1) ImeAction.Done else ImeAction.Default), keyboardActions = KeyboardActions { focus.clearFocus() },
            decorationBox = { inner ->
                Box(Modifier.heightIn(min = 48.dp).clip(Small).border(if (focused) 2.dp else 1.dp, if (focused) palette.accent else palette.line2, Small).padding(horizontal = 12.dp, vertical = if (lines == 1) 0.dp else 12.dp), if (lines == 1) Alignment.CenterStart else Alignment.TopStart) {
                    if (text.isEmpty()) Text(hint, color = palette.text3, maxLines = lines)
                    inner()
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Range(value: Float, onChange: (Float) -> Unit, label: String, modifier: Modifier = Modifier, range: ClosedFloatingPointRange<Float> = 0f..100f, spoken: String = "", onDone: () -> Unit = {}) = Slider(
    value, onChange, modifier.semantics { contentDescription = label; if (spoken.isNotEmpty()) stateDescription = spoken }, valueRange = range, onValueChangeFinished = onDone,
    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent, inactiveTrackColor = palette.softer),
    thumb = { Box(Modifier.size(22.dp).clip(CircleShape).background(palette.accent)) },
    track = { state ->
        val part = (state.value - range.start) / (range.endInclusive - range.start)
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(palette.softer)) { Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).fillMaxHeight().background(palette.accent)) }
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // Its own window: colours are provided again so that a camera screen keeps a dark sheet.
    ModalBottomSheet(
        onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        containerColor = if (palette.dark) Color(0xFF161617) else palette.panel, contentColor = palette.text, dragHandle = null, scrimColor = Color.Black.copy(alpha = .52f),
    ) { Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 20.dp, 20.dp, 16.dp).navigationBarsPadding(), content = content) }
}

@Composable
fun Ask(title: String, text: String, onClose: () -> Unit, actions: @Composable ColumnScope.() -> Unit) = Dialog(onClose) {
    Column(Modifier.clip(Large).background(if (palette.dark) Color(0xFF1E1E20) else palette.panel).padding(20.dp), Arrangement.spacedBy(10.dp)) {
        Text(title, Modifier.semantics { heading() }, color = palette.text, style = Type.title)
        Text(text, Modifier.padding(bottom = 8.dp), color = palette.text2)
        actions()
    }
}

@Composable
fun Toast(text: String, action: String, onAction: () -> Unit, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().clip(Medium).background(palette.accent).semantics { liveRegion = LiveRegionMode.Polite }.padding(16.dp, 4.dp, 6.dp, 4.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(text, Modifier.weight(1f), color = palette.onAccent)
    Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 10.dp), Alignment.Center) {
        Text(action, color = palette.onAccent, style = Type.strong.copy(textDecoration = TextDecoration.Underline))
    }
}

@Composable
fun BottomTabs(items: List<Triple<Icon, String, Boolean>>, onPick: (Int) -> Unit) = Column {
    Line()
    // Three words side by side: beyond 1.3 they would not fit, the icon and the reader still name them.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) { Row(Modifier.fillMaxWidth().height(62.dp)) {
        items.forEachIndexed { i, (icon, label, on) ->
            Column(Modifier.weight(1f).fillMaxHeight().selectable(on, role = Role.Tab) { onPick(i) }, Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Glyph(icon, 20.dp, if (on) palette.text else palette.text2)
                Text(label, color = if (on) palette.text else palette.text2, style = if (on) Type.tiny else Type.tiny.copy(fontWeight = Type.body.fontWeight), maxLines = 1)
            }
        }
    } }
}

/** Clickable without a ripple, for pictures. */
fun Modifier.clickableQuietly(onClick: () -> Unit) = clickable(interactionSource = null, indication = null, onClick = onClick)
