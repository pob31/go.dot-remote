/*
    This file is part of Go.dot remote — https://github.com/pob31/go.dot-remote
    Copyright (C) 2026 Pierre-Olivier Boulant
    Go.dot remote is free software: you can redistribute it and/or modify it under the
    terms of the GNU General Public License as published by the Free Software
    Foundation, either version 3 of the License, or (at your option) any later
    version. Go.dot remote is distributed in the hope that it will be useful, but
    WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
    or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License
    (LICENSE, at the repository root) for more details.
    SPDX-License-Identifier: GPL-3.0-or-later
*/

package com.pob31.godot.remote.ui.cues

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pob31.godot.remote.link.WireText
import com.pob31.godot.remote.localization.loc
import com.pob31.godot.remote.model.EqControl
import com.pob31.godot.remote.model.EqKnob
import com.pob31.godot.remote.model.EqLaw
import com.pob31.godot.remote.model.EqPress
import com.pob31.godot.remote.model.EqReading
import com.pob31.godot.remote.model.FADE_CURVE
import com.pob31.godot.remote.model.FadeAim
import com.pob31.godot.remote.model.FadeMove
import com.pob31.godot.remote.model.FadeNumber
import com.pob31.godot.remote.model.FadePlugin
import com.pob31.godot.remote.model.FadeReading
import com.pob31.godot.remote.model.FadeSection
import com.pob31.godot.remote.model.FadeSectionMemory
import com.pob31.godot.remote.model.FadeSend
import com.pob31.godot.remote.model.FadeValue
import com.pob31.godot.remote.model.FieldLine
import com.pob31.godot.remote.model.FieldText
import com.pob31.godot.remote.model.SurfaceTables
import com.pob31.godot.remote.model.TabWrites
import com.pob31.godot.remote.model.TickingWrites
import com.pob31.godot.remote.model.fadeSectionKey
import com.pob31.godot.remote.model.pictureRowKey
import com.pob31.godot.remote.model.sendTicks
import com.pob31.godot.remote.ui.theme.GodotColors
import com.pob31.godot.remote.ui.theme.GodotMetrics
import com.pob31.godot.remote.ui.widgets.DbFader
import com.pob31.godot.remote.ui.widgets.DynEditor
import com.pob31.godot.remote.ui.widgets.EqEditor
import com.pob31.godot.remote.ui.widgets.EqKnobView
import com.pob31.godot.remote.ui.widgets.FadeShapeDrawing
import com.pob31.godot.remote.ui.widgets.Mark
import com.pob31.godot.remote.ui.widgets.MarkIcon
import com.pob31.godot.remote.ui.widgets.NumberBar
import com.pob31.godot.remote.ui.widgets.NumberBox
import com.pob31.godot.remote.ui.widgets.rememberHeldNumbers

/**
 * A FADE'S SECTIONS ON THE TABLET (Go.dot's namespace draft §155, the author's "Full
 * sections", 2026-11-29): its Curve - how long, what shape, what it does when it arrives -
 * then a bar of the sections its aim offers, each saying how many things the fade moves in
 * it, and the one picked: its target's panel with the fade's changes over it, every value
 * ticked "moves" or "stays". [only] draws one section alone, enlarged.
 */
@Composable
fun FadeSectionsView(fade: FadeReading, writes: TabWrites, tables: SurfaceTables, only: String? = null) {
    if (only == FADE_CURVE) {
        Section { CurveSection(fade, writes) }
        return
    }
    if (only != null) {
        val section = fade.sections.firstOrNull { fadeSectionKey(it.section) == only }?.section ?: return
        Section { ShownSection(fade, section, writes, tables) }
        return
    }
    Section { CurveSection(fade, writes) }
    val memory = FadeSectionMemory.SESSION
    var version by remember { mutableIntStateOf(0) }
    val offered = fade.sections.map { it.section }
    val shown = version.let { memory.shown(fade.aim, offered) } ?: return
    SectionBar(fade, shown) {
        memory.pick(fade.aim, it)
        version++
    }
    Section { ShownSection(fade, shown, writes, tables) }
}

/** The bar: one button a section, the one shown lit AND ticked, each with the count it moves (§4.8). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SectionBar(fade: FadeReading, shown: FadeSection, onPick: (FadeSection) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (line in fade.sections) {
            val chosen = line.section == shown
            val words = loc(line.section.labelKey) + if (line.count > 0) " · ${line.count}" else ""
            Row(
                Modifier
                    .heightIn(min = GodotMetrics.touch)
                    .background(if (chosen) GodotColors.picked else GodotColors.panelHigh, RoundedCornerShape(6.dp))
                    .semantics { selected = chosen }
                    .clickable(enabled = !chosen, role = Role.Tab) { onPick(line.section) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (chosen) {
                    MarkIcon(Mark.DONE, Color.Black, size = 16.dp)
                    Spacer(Modifier.width(6.dp))
                }
                Text(words, color = if (chosen) Color.Black else GodotColors.ink, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun ShownSection(fade: FadeReading, section: FadeSection, writes: TabWrites, tables: SurfaceTables) {
    Heading(loc(section.labelKey), fade.lockedOut, enlargeKey = fadeSectionKey(section))
    if (!fade.aimed) {
        Text(loc("cues.fade.aimedAtNothing"), color = GodotColors.inkFaint)
        return
    }
    val enabled = !fade.lockedOut
    Box(Modifier.alpha(if (enabled) 1f else 0.55f)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (section) {
                FadeSection.SENDS, FadeSection.LEVEL -> MixSection(fade, writes, tables, enabled)
                FadeSection.EQ -> {
                    val eq = fade.eq
                    if (eq == null) Text(loc("cues.fade.noEq"), color = GodotColors.inkFaint)
                    else EqEditor(eq, writes, graphHeight = eqGraphHeight(), enabled = enabled, key = fade.fadeId + "/eq", switchesEnabled = false)
                    MovesList(fade.eqMoves, writes, enabled)
                }
                FadeSection.DYN -> {
                    val dyn = fade.dyn
                    if (dyn == null) Text(loc("cues.fade.noDyn"), color = GodotColors.inkFaint)
                    else DynEditor(dyn, writes, graphHeight = dynGraphHeight(), enabled = enabled, key = fade.fadeId + "/dyn", switchesEnabled = false)
                    MovesList(fade.dynMoves, writes, enabled)
                }
                FadeSection.FX -> PluginsSection(fade, writes, enabled)
                FadeSection.GEOMETRY -> NumbersSection(fade.fadeId, fade.geometry, writes, enabled)
                FadeSection.GRADING -> {
                    NumbersSection(fade.fadeId, fade.grading, writes, enabled)
                    fade.paint?.let { PaintSection(fade.fadeId, it, writes, enabled) }
                }
            }
        }
    }
}

/** How long, what shape, and whether the target stops when the fade arrives: the fade's own rows. */
@Composable
private fun CurveSection(fade: FadeReading, writes: TabWrites) {
    Heading(loc("cues.fade.curve"), fade.lockedOut, enlargeKey = FADE_CURVE)
    Text(
        if (fade.aimed) loc("cues.fade.target", "target" to fade.targetName) else loc("cues.fade.aimedAtNothing"),
        color = GodotColors.inkFaint, maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
    Box(Modifier.alpha(if (fade.lockedOut) 0.55f else 1f)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            fade.duration?.let { field ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(loc("cues.fade.duration"), color = GodotColors.inkDim, modifier = Modifier.width(110.dp))
                    NumberBox(
                        shown = FieldText.shown(field.number, 3, time = true),
                        onSend = { writes.setNow(field.address, it) },
                        decimals = 3,
                        unit = unitWord(field.unit),
                        enabled = field.editable,
                        width = 120.dp,
                        time = true,
                    )
                }
            }
            fade.curve?.let { field ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(loc("cues.fade.shape"), color = GodotColors.inkDim, modifier = Modifier.width(110.dp))
                    ChoiceView(field, writes) { loc("cues.fade.shapes.$it") }
                }
                if (fade.drawnCurve) Text(loc("cues.fade.drawn"), color = GodotColors.inkFaint, fontSize = 13.sp)
                ShapeExtras(field.text, fade.curveIntensity, fade.curveShape, falling = false, writes)
            }
            // What falls, the same unless said (§158), then the law a level is straight in.
            fade.fallCurve?.let { field ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(loc("cues.fade.falling"), color = GodotColors.inkDim, modifier = Modifier.width(110.dp))
                    ChoiceView(field, writes) { loc("cues.fade.shapes.$it") }
                }
                ShapeExtras(field.text, fade.fallIntensity, fade.fallShape, falling = true, writes)
            }
            fade.law?.takeIf { fade.aim != FadeAim.PICTURE }?.let { field ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(loc("cues.fade.law"), color = GodotColors.inkDim, modifier = Modifier.width(110.dp))
                    ChoiceView(field, writes) { loc("cues.fade.laws.$it") }
                }
            }
            fade.stopWhenDone?.let { field ->
                SwitchLine(field.flag, field.editable, loc("cues.fade.stopWhenDone")) { writes.setNow(field.address, WireText.bool(it)) }
            }
        }
    }
}

/**
 * WHAT A SHAPE NEEDS (§158): a parametric curve its intensity, in QLab's numbers; a custom
 * one its drawing. Nothing for the others.
 */
@Composable
private fun ShapeExtras(word: String, intensity: FieldLine?, drawing: FieldLine?, falling: Boolean, writes: TabWrites) {
    when (word) {
        "parametric" -> intensity?.let { field ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(loc(if (falling) "cues.fade.fallingIntensity" else "cues.fade.intensity"), color = GodotColors.inkDim,
                    modifier = Modifier.width(110.dp))
                NumberBox(
                    shown = FieldText.shown(field.number, 2),
                    onSend = { writes.setNow(field.address, it) },
                    decimals = 2,
                    enabled = field.editable,
                    width = 120.dp,
                )
            }
        }
        "custom" -> drawing?.let { field ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(loc(if (falling) "cues.fade.fallingDrawn" else "cues.fade.drawnShape"), color = GodotColors.inkDim)
                FadeShapeDrawing(
                    text = field.text,
                    falling = falling,
                    enabled = field.editable,
                    description = loc("cues.fade.drawHint"),
                    onSend = { writes.setNow(field.address, it) },
                )
                Text(loc("cues.fade.drawHint"), color = GodotColors.inkFaint, fontSize = 13.sp)
            }
        }
    }
}

/**
 * MOVES OR STAYS, as a button that says which: ticked, the fade takes the value where it is
 * drawn; unticked, the value is left where the target has it, drawn dimmed.
 */
@Composable
private fun MoveTick(moved: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val words = loc(if (moved) "cues.fade.moves" else "cues.fade.stays")
    Row(
        Modifier
            .heightIn(min = GodotMetrics.touch)
            .background(if (moved) GodotColors.fade.copy(alpha = 0.25f) else GodotColors.panelIn, RoundedCornerShape(6.dp))
            .border(2.dp, if (moved) GodotColors.fade else GodotColors.rule, RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, role = Role.Checkbox) { onChange(!moved) }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(18.dp).border(2.dp, if (moved) GodotColors.ink else GodotColors.inkOff, RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) {
            if (moved) MarkIcon(Mark.DONE, GodotColors.ink, size = 14.dp)
        }
        Spacer(Modifier.width(6.dp))
        Text(words, color = if (moved) GodotColors.ink else GodotColors.inkFaint)
    }
}

@Composable
private fun tick(writes: TabWrites, value: FadeValue): (Boolean) -> Unit = { on ->
    val (address, text) = value.tick(on)
    writes.setNow(address, text)
}

/** Writes that switch [value] on (its `levelOn`, its `rateOn`) before its first move. */
@Composable
private fun tickingFor(writes: TabWrites, value: FadeValue): TabWrites =
    remember(writes, value.address, value.moved) {
        if (value.moved || value.switchAddress == null) writes else TickingWrites(writes, setOf(value.address), listOf(value.tick(true)))
    }

/** Sends (or a DCA's or a group's Level): the fade's level and speed, then a strip a mix. */
@Composable
private fun MixSection(fade: FadeReading, writes: TabWrites, tables: SurfaceTables, enabled: Boolean) {
    val big = LocalBig.current
    val thickness = if (big) 80.dp else 52.dp
    fade.level?.let { level ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(loc("cues.fade.level"), color = GodotColors.ink, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            MoveTick(level.moved, enabled, tick(writes, level))
        }
        DbFader(
            level.value, level.address, tickingFor(writes, level), tables.fader,
            colour = if (level.moved) GodotColors.fade else GodotColors.inkOff,
            enabled = enabled, label = loc("cues.fade.level"), thickness = thickness,
        )
    }
    fade.speed?.let { speed ->
        val ticking = tickingFor(writes, speed)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(loc("cues.fade.speed"), color = GodotColors.ink, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            NumberBox(
                shown = WireText.number(speed.value, 4),
                onSend = { ticking.setNow(speed.address, it) },
                decimals = 4,
                signed = true,
                unit = "×",
                enabled = enabled,
                width = 120.dp,
                modifier = Modifier.alpha(if (speed.moved) 1f else 0.6f),
            )
            MoveTick(speed.moved, enabled, tick(writes, speed))
        }
    }
    if (fade.aim != FadeAim.SOUND) return
    for (send in fade.sends) SendStrip(send, writes, tables, enabled, thickness)
}

@Composable
private fun SendStrip(send: FadeSend, writes: TabWrites, tables: SurfaceTables, enabled: Boolean, thickness: androidx.compose.ui.unit.Dp) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(send.name, color = GodotColors.ink, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!send.sends) Text(loc("cues.fade.noSend"), color = GodotColors.inkFaint, fontSize = 13.sp)
                else if (!send.on) Text(loc("cues.fade.sendOff"), color = GodotColors.inkFaint, fontSize = 13.sp)
            }
            MoveTick(send.level.moved, enabled, tick(writes, send.level))
        }
        DbFader(
            send.level.value, send.level.address, writes, tables.fader,
            colour = if (send.level.moved) GodotColors.fade else GodotColors.inkOff,
            enabled = enabled, label = send.name, thickness = thickness,
        )
        val knob = if (LocalBig.current) 120.dp else 84.dp
        if (send.lean != null || send.width != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                send.lean?.let { lean ->
                    val row = send.leanRow ?: "pan"
                    PlaceKnob(lean, row, if (row == "pan") loc("cues.place.pan") else loc("cues.place.balance"), EqLaw.PAN, -1.0, 1.0, EqPress.CENTRE, writes, tables, enabled, knob)
                }
                send.width?.let { width ->
                    PlaceKnob(width, "width", loc("cues.place.width"), EqLaw.STEREO_WIDTH, 0.0, 1.0, EqPress.NONE, writes, tables, enabled, knob)
                }
            }
        }
    }
}

/** A send's lean or width on a rotary, written through the door, with its own tick beneath. */
@Composable
private fun PlaceKnob(
    value: FadeValue, row: String, label: String, law: EqLaw, min: Double, max: Double, press: EqPress,
    writes: TabWrites, tables: SurfaceTables, enabled: Boolean, size: androidx.compose.ui.unit.Dp,
) {
    val knob = EqKnob(
        EqControl(row, label, label, law, min, max, -1, "", press, ""),
        value.address, value.value, "", value.moved, false,
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        EqKnobView(knob, EqReading(null, emptyList(), listOf(knob)), writes, tables, size = size, colour = GodotColors.fade, enabled = enabled, sayOut = false)
        MoveTick(value.moved, enabled, tick(writes, value))
    }
}

/** The rows a fade moves on its target's EQ or dynamics, each with a × that takes it out. */
@Composable
private fun MovesList(moves: List<FadeMove>, writes: TabWrites, enabled: Boolean) {
    if (moves.isEmpty()) {
        Text(loc("cues.fade.nothingMoved"), color = GodotColors.inkFaint)
        return
    }
    Text(loc("cues.fade.movedHere"), color = GodotColors.inkDim, fontWeight = FontWeight.Medium)
    for (move in moves) {
        Row(Modifier.widthIn(max = 720.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(move.label, color = GodotColors.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(move.valueText, color = GodotColors.inkDim)
            RemoveButton(move.label, enabled) { writes.setNow(move.address, "") }
        }
    }
}

/** A × that takes one move out, said in words to a screen reader. */
@Composable
private fun RemoveButton(what: String, enabled: Boolean, onRemove: () -> Unit) {
    val words = loc("cues.fade.remove", "what" to what)
    Box(
        Modifier
            .size(GodotMetrics.touch)
            .semantics { contentDescription = words }
            .clickable(enabled = enabled, role = Role.Button) { onRemove() },
        contentAlignment = Alignment.Center,
    ) { MarkIcon(Mark.CROSS, if (enabled) GodotColors.ink else GodotColors.inkOff, size = 18.dp) }
}

/** Each plugin of the target's chain: the values the fade moves on bars, a ×, and a value to add. */
@Composable
private fun PluginsSection(fade: FadeReading, writes: TabWrites, enabled: Boolean) {
    if (fade.plugins.isEmpty()) {
        Text(loc("cues.fade.noPlugins"), color = GodotColors.inkFaint)
        return
    }
    val held = rememberHeldNumbers(writes, fade.fadeId + "/fx")
    for (plugin in fade.plugins) {
        Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(plugin.name, color = GodotColors.ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!plugin.inChain) Text(loc("cues.fade.notInChain"), color = GodotColors.inkFaint, fontSize = 13.sp)
            }
            for (param in plugin.moves) {
                val name = param.name.ifEmpty { loc("cues.fade.parameter", "n" to (param.index + 1).toString()) }
                Row(Modifier.widthIn(max = 820.dp), verticalAlignment = Alignment.CenterVertically) {
                    NumberBar(param.knob, name, held, GodotColors.eq[2], modifier = Modifier.weight(1f), enabled = enabled, labelWidth = 150.dp)
                    RemoveButton(name, enabled) { writes.setNow(param.value.address, "") }
                }
            }
            AddValue(plugin, writes, enabled)
        }
    }
}

/** A plugin's parameters not moved yet, by name: one picked is written where it stands, and moves from there. */
@Composable
private fun AddValue(plugin: FadePlugin, writes: TabWrites, enabled: Boolean) {
    if (plugin.choices.isEmpty()) return
    var open by remember(plugin.pluginId) { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.heightIn(min = GodotMetrics.touch)) {
            Text(loc("cues.fade.addValue"), color = if (enabled) GodotColors.ink else GodotColors.inkOff)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (choice in plugin.choices) {
                val name = choice.name.ifEmpty { loc("cues.fade.parameter", "n" to (choice.index + 1).toString()) }
                DropdownMenuItem(text = { Text(name) }, onClick = {
                    open = false
                    val (address, text) = choice.value.tick(true)
                    writes.setNow(address, text)
                })
            }
        }
    }
}

/** A picture's numbers, each on a bar in its own unit, ticked moves or stays. */
@Composable
private fun NumbersSection(fadeId: String, numbers: List<FadeNumber>, writes: TabWrites, enabled: Boolean) {
    val held = rememberHeldNumbers(writes, "$fadeId/video")
    for (number in numbers) {
        Row(Modifier.widthIn(max = 900.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberBar(
                number.knob, loc(pictureRowKey(number.row)), held,
                GodotColors.eq[number.control.colour.coerceIn(0, GodotColors.eq.lastIndex)],
                modifier = Modifier.weight(1f), dimmed = !number.value.moved, enabled = enabled, labelWidth = 120.dp,
            )
            MoveTick(number.value.moved, enabled, tick(writes, number.value))
        }
    }
}

/** A fill's or a mask's colour: a swatch, one tick for the three channels, a bar each. */
@Composable
private fun PaintSection(fadeId: String, paint: com.pob31.godot.remote.model.FadePaint, writes: TabWrites, enabled: Boolean) {
    val moved = paint.moved
    val ticking = remember(writes, moved, paint) {
        if (moved) writes else TickingWrites(writes, paint.channels.map { it.value.address }.toSet(), paint.ticks(true))
    }
    val held = rememberHeldNumbers(ticking, "$fadeId/paint/$moved")
    val swatch = Color(paint.red.value.value.toInt().coerceIn(0, 255), paint.green.value.value.toInt().coerceIn(0, 255), paint.blue.value.value.toInt().coerceIn(0, 255))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(loc("cues.fade.colour"), color = GodotColors.ink, fontWeight = FontWeight.Medium)
        Canvas(Modifier.size(width = 64.dp, height = 32.dp).border(1.dp, GodotColors.rule)) { drawRect(swatch) }
        Spacer(Modifier.weight(1f))
        MoveTick(moved, enabled) { sendTicks(writes, paint.ticks(it)) }
    }
    for (channel in paint.channels) {
        NumberBar(
            channel.knob, loc(pictureRowKey(channel.row)), held,
            GodotColors.eq[channel.control.colour.coerceIn(0, GodotColors.eq.lastIndex)],
            modifier = Modifier.widthIn(max = 820.dp), dimmed = !moved, enabled = enabled, labelWidth = 120.dp,
        )
    }
}
