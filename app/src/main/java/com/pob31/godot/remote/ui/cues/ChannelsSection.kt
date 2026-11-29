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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pob31.godot.remote.localization.loc
import com.pob31.godot.remote.model.ChannelsActions
import com.pob31.godot.remote.model.ChannelsReading
import com.pob31.godot.remote.model.Mixdown
import com.pob31.godot.remote.model.SECTION_CHANNELS
import com.pob31.godot.remote.model.TabWrites
import com.pob31.godot.remote.ui.theme.GodotColors
import com.pob31.godot.remote.ui.theme.GodotMetrics
import com.pob31.godot.remote.ui.widgets.Mark
import com.pob31.godot.remote.ui.widgets.MarkIcon
import com.pob31.godot.remote.ui.widgets.NumberBox
import kotlin.math.min

/**
 * HOW A MULTICHANNEL CUE PLAYS (Go.dot's namespace draft §156), as the desktop's Channels
 * panel has it: the two ways, the lit one marked; to the matrix, the output it starts at and
 * where its channels land; mixed down, the layout - which fills the grid from its preset in
 * Go.dot - stereo or mono, the grid in decibels with "inv" on a level turned over, and the
 * graph seen from above: each channel where it sits, or a field's pair, dragged round to turn
 * it. Every gesture is one write; a drag of the aim is one step of undo, touched and released.
 */
@Composable
internal fun ChannelsView(reading: ChannelsReading, label: String, lockedOut: Boolean, writes: TabWrites) {
    val editable = !lockedOut
    Heading(label, lockedOut, enlargeKey = SECTION_CHANNELS)
    Column(Modifier.alpha(if (lockedOut) 0.5f else 1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LitButton(loc("cues.channels.mixedDown"), reading.mixedDown, editable) {
                writes.setNow(reading.base + "multichannel", Mixdown.WAY_MIXDOWN)
            }
            LitButton(loc("cues.channels.toMatrix"), reading.toMatrix, editable) {
                writes.setNow(reading.base + "multichannel", Mixdown.WAY_MATRIX)
            }
        }

        if (reading.toMatrix) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(loc("cues.channels.fromOutput"), color = GodotColors.inkDim)
                NumberBox(
                    shown = reading.matrixStart.toString(),
                    onSend = { typed -> typed.toDoubleOrNull()?.toInt()?.takeIf { it >= 1 }?.let { writes.setNow(reading.base + "matrixStart", it.toString()) } },
                    decimals = 0,
                    enabled = editable,
                    width = 96.dp,
                )
            }
        }

        if (reading.mixedDown) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(loc("cues.channels.layout"), color = GodotColors.inkDim)
                LayoutMenu(reading, editable, writes)
                Text(loc("cues.channels.to"), color = GodotColors.inkDim)
                LitButton(loc("cues.channels.stereo"), reading.width == 2, editable) { chooseWidth(reading, 2, writes) }
                LitButton(loc("cues.channels.mono"), reading.width == 1, editable) { chooseWidth(reading, 1, writes) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Grid(reading, editable, writes, Modifier.weight(1f))
                // Half the width, but never larger than 360 dp: weight alone would override the cap.
                Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                    Graph(reading, editable, writes, Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f))
                }
            }
        }

        Text(says(reading), color = GodotColors.ink)
    }
}

/** What the section says under its controls, from the reading's key. */
@Composable
private fun says(reading: ChannelsReading): String =
    loc(reading.says.key, *reading.says.values.toTypedArray())

/** A word that is lit and marked when it is the one in force - lit is never the colour alone. */
@Composable
private fun LitButton(words: String, lit: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .heightIn(min = GodotMetrics.touch)
            .background(if (lit) GodotColors.picked else GodotColors.panelHigh, RoundedCornerShape(6.dp))
            .clickable(enabled = enabled && !lit, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (lit) {
            MarkIcon(Mark.DONE, Color.Black, size = 16.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(words, color = if (lit) Color.Black else GodotColors.ink)
    }
}

/** Stereo or mono: the layout's preset again at the new width, or the width alone where none is said. */
private fun chooseWidth(reading: ChannelsReading, width: Int, writes: TabWrites) {
    if (reading.layout != Mixdown.NO_LAYOUT) {
        writes.send(ChannelsActions.preset(reading.cueId, reading.layout, width))
        return
    }
    if (reading.laidOut) writes.setNow(reading.base + "mixdown", "")
    writes.setNow(reading.base + "mixdownWidth", width.toString())
}

@Composable
private fun LayoutMenu(reading: ChannelsReading, editable: Boolean, writes: TabWrites) {
    var open by remember { mutableStateOf(false) }
    val chosen = reading.layouts.firstOrNull { it.word == reading.layout }
    Box {
        Row(
            Modifier
                .heightIn(min = GodotMetrics.touch)
                .background(GodotColors.panelHigh, RoundedCornerShape(6.dp))
                .clickable(enabled = editable) { open = true }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(chosen?.label ?: loc("cues.channels.pickLayout"), color = if (chosen == null) GodotColors.inkDim else GodotColors.ink, maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (one in reading.layouts) {
                DropdownMenuItem(
                    text = { Text(one.label, color = if (one.fits) GodotColors.ink else GodotColors.inkOff) },
                    enabled = one.fits,
                    onClick = {
                        open = false
                        writes.send(ChannelsActions.preset(reading.cueId, one.word, reading.width))
                    }
                )
            }
        }
    }
}

/** A side's column: its level box with its unit, and room for the "inv" mark beside it. */
private val SIDE = 186.dp

/** The grid: a row a channel of the file, a level a side, typed in decibels; "inv" turns one back over. */
@Composable
private fun Grid(reading: ChannelsReading, editable: Boolean, writes: TabWrites, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(52.dp))
            Text(loc(if (reading.width == 2) "cues.channels.left" else "cues.channels.monoSide"), color = GodotColors.inkDim, modifier = Modifier.width(SIDE))
            if (reading.width == 2) Text(loc("cues.channels.right"), color = GodotColors.inkDim, modifier = Modifier.width(SIDE))
        }
        for ((at, row) in reading.rows.withIndex()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.label, color = GodotColors.ink, modifier = Modifier.width(52.dp))
                for (side in 0 until reading.width) {
                    val level = if (side == 0) row.left else row.right
                    Row(Modifier.width(SIDE), verticalAlignment = Alignment.CenterVertically) {
                        NumberBox(
                            shown = Mixdown.gainWord(level).removeSuffix(" dB"),
                            onSend = { typed ->
                                val gain = Mixdown.gainTyped(typed, level) ?: return@NumberBox
                                reading.gridWith(at, side, gain)?.let { writes.setNow(reading.base + "mixdown", it) }
                            },
                            decimals = 1,
                            signed = true,
                            unit = "dB",
                            enabled = editable,
                            width = 104.dp,
                        )
                        if (Mixdown.isInverted(level)) {
                            Text(
                                loc("cues.channels.inverted"),
                                color = GodotColors.inkDim,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .padding(start = 2.dp)
                                    .clickable(enabled = editable) {
                                        reading.gridWith(at, side, -level)?.let { writes.setNow(reading.base + "mixdown", it) }
                                    }
                                    .padding(6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The graph, seen from above with the front at the top: each channel by its name where it
 * sits, the heights on an inner ring, the LFE said beside; or a field's pair, an arrow a side,
 * which a finger drags round - one step of undo a drag.
 */
@Composable
private fun Graph(reading: ChannelsReading, editable: Boolean, writes: TabWrites, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val ink = GodotColors.ink
    val faint = GodotColors.inkDim
    val rule = GodotColors.rule
    val turns = reading.field && reading.laidOut && editable
    val address = reading.base + "mixdown"
    val words = says(reading)
    val front = loc("cues.channels.front")
    val noLfe = loc("cues.channels.lfeOut")
    val description = loc("cues.channels.graph")

    Canvas(
        modifier
            .semantics { contentDescription = "$description. $words" }
            .pointerInput(turns, reading.layout, reading.width, reading.fileChannels) {
                if (!turns) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    writes.touch(address)
                    fun aimAt(position: Offset) {
                        val middle = Offset(size.width / 2f, size.height / 2f)
                        val from = position - middle
                        reading.gridAimed(Mixdown.aimToward(from.x.toDouble(), (-from.y).toDouble()))?.let { writes.set(address, it) }
                    }
                    aimAt(down.position)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        aimAt(change.position)
                    }
                    writes.release(address)
                }
            }
    ) {
        val middle = Offset(size.width / 2f, size.height / 2f)
        val radius = min(size.width, size.height) / 2f - 28.dp.toPx()
        fun onPage(x: Double, y: Double, scale: Float = 1f) = Offset(middle.x + x.toFloat() * radius * scale, middle.y - y.toFloat() * radius * scale)

        drawCircle(rule, radius, middle, style = Stroke(1.dp.toPx()))
        drawCircle(faint, 3.dp.toPx(), middle)
        label(measurer, front, Offset(middle.x, middle.y - radius * 0.74f), faint)

        if (reading.field) {
            when (val aim = reading.aim) {
                is Mixdown.Aim.Aimed -> {
                    val sides = if (reading.width == 1) listOf(aim.degrees to "M") else listOf(aim.degrees + 90.0 to "L", aim.degrees - 90.0 to "R")
                    for ((azimuth, name) in sides) {
                        val (x, y) = Mixdown.placeAt(azimuth, 0.86)
                        drawLine(ink, middle, onPage(x, y), strokeWidth = 2.dp.toPx())
                        val (lx, ly) = Mixdown.placeAt(azimuth, 1.0)
                        label(measurer, name, onPage(lx, ly, 1.12f), ink)
                    }
                    if (reading.width == 2) {
                        val (fx, fy) = Mixdown.placeAt(aim.degrees, 1.0)
                        drawCircle(ink, 5.dp.toPx(), onPage(fx, fy))
                    }
                }
                is Mixdown.Aim.AllRound -> drawCircle(ink, radius * 0.6f, middle, style = Stroke(2.dp.toPx()))
                Mixdown.Aim.None -> Unit
            }
            return@Canvas
        }

        var lfe = false
        for (place in reading.places) {
            if (place.lfe) {
                lfe = true
                continue
            }
            val (x, y) = Mixdown.placeAt(place.azimuth, if (place.height) 0.55 else 1.0)
            val at = onPage(x, y)
            drawCircle(if (place.height) faint else ink, 3.dp.toPx(), at)
            val away = at - middle
            val length = away.getDistance().coerceAtLeast(1f)
            label(measurer, place.label, at + away * (14.dp.toPx() / length), if (place.height) faint else ink)
        }
        if (lfe) label(measurer, noLfe, Offset(middle.x, size.height - 8.dp.toPx()), faint)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.label(measurer: TextMeasurer, text: String, centre: Offset, colour: Color) {
    val laid = measurer.measure(text, TextStyle(color = colour, fontSize = 12.sp))
    drawText(laid, topLeft = Offset(centre.x - laid.size.width / 2f, centre.y - laid.size.height / 2f))
}
