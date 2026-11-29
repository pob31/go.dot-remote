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

package com.pob31.godot.remote.model

/*  A MULTICHANNEL CUE AS ITS SECTION DRAWS IT (Go.dot's client/model/Channels.h): which way
    it plays, where it lands on the matrix, or its grid by the file's channels with where each
    sits and a field's aim. What a gesture writes is here too, so a test can type a level or
    turn an aim and read the text sent, with no screen. */

data class ChannelRow(val label: String, val left: Double, val right: Double)

data class LayoutChoice(val word: String, val label: String, val fits: Boolean)

data class ChannelsReading(
    val cueId: String,
    val way: String,
    val fileChannels: Int,
    val matrixStart: Int,
    val matrixOutputs: Int,
    val layout: String,
    val width: Int,
    val laidOut: Boolean,
    val rows: List<ChannelRow>,
    val field: Boolean,
    val aim: Mixdown.Aim,
    val places: List<ChannelPlace>,
    val layouts: List<LayoutChoice>,
    /** The section's word under its controls: the panel's own, Go.dot's `says`. */
    val says: Says,
) {
    val base: String get() = "/godot/cue/$cueId/"
    val mixedDown: Boolean get() = way == Mixdown.WAY_MIXDOWN
    val toMatrix: Boolean get() = way == Mixdown.WAY_MATRIX

    /** How many of the file's channels land on the matrix from its start. */
    val landing: Int get() = (matrixOutputs - (matrixStart - 1)).coerceIn(0, maxOf(0, fileChannels))

    /** What the section says, as a key of the language file and its values. */
    data class Says(val key: String, val values: List<Pair<String, String>> = emptyList())

    /** The grid's whole text with one level changed; null where the row or the side is not in it. */
    fun gridWith(row: Int, side: Int, gain: Double): String? {
        if (row !in rows.indices || side < 0 || side >= width) return null
        val grid = gridOf().toMutableList()
        grid[row * width + side] = gain
        return Mixdown.gridText(grid)
    }

    /** The grid turned to an aim, for a field; null for anything else. */
    fun gridAimed(degrees: Double): String? =
        Mixdown.aimed(layout, width, fileChannels, degrees).takeIf { it.isNotEmpty() }?.let { Mixdown.gridText(it) }

    private fun gridOf(): List<Double> = rows.flatMap { if (width == 2) listOf(it.left, it.right) else listOf(it.left) }
}

/** The show's matrix, by its bus's kind: how many outputs it has, nought for none. */
fun matrixOutputsOf(mirror: Mirror): Int {
    for (bus in mirror.ids("bus"))
        if (mirror.text("/godot/bus/$bus/kind") == "matrix")
            return mirror.value("/godot/bus/$bus/width")?.asDouble()?.toInt() ?: 0
    return 0
}

/** Whether a sound cue has a Channels section: one that plays one of the two ways, or whose file is wider than two. */
fun hasChannels(mirror: Mirror, cueId: String): Boolean {
    val base = "/godot/cue/$cueId/"
    if (mirror.text(base + "kind") != "media") return false
    return Mixdown.isMultichannel(mirror.text(base + "multichannel")) ||
        (mirror.value(base + "channels")?.asDouble() ?: 0.0) > 2.0
}

fun readChannels(mirror: Mirror, cueId: String): ChannelsReading {
    val base = "/godot/cue/$cueId/"
    val way = mirror.text(base + "multichannel")?.takeIf { it.isNotEmpty() } ?: Mixdown.WAY_OFF
    val fileChannels = mirror.value(base + "channels")?.asDouble()?.toInt() ?: 0
    val matrixStart = maxOf(1, mirror.value(base + "matrixStart")?.asDouble()?.toInt() ?: 1)
    val layout = mirror.text(base + "layout")?.takeIf { it.isNotEmpty() } ?: Mixdown.NO_LAYOUT
    val width = (mirror.value(base + "mixdownWidth")?.asDouble()?.toInt() ?: 2).coerceIn(1, 2)
    val grid = mirror[base + "mixdown"]?.values?.mapNotNull { it.asDouble() } ?: emptyList()
    val laidOut = grid.isNotEmpty() && grid.size % width == 0

    val count = maxOf(fileChannels, if (laidOut) grid.size / width else 0)
    val rows = List(count) { row ->
        val left = if (laidOut && row * width < grid.size) grid[row * width] else 0.0
        val right = if (laidOut && width == 2 && row * width + 1 < grid.size) grid[row * width + 1] else 0.0
        ChannelRow(Mixdown.rowLabel(layout, row), left, right)
    }

    val known = Mixdown.layoutNamed(layout)
    val field = known?.field == true
    val aim = if (field && laidOut) Mixdown.aimOf(layout, width, grid) else Mixdown.Aim.None
    val outputs = matrixOutputsOf(mirror)

    val says = when (way) {
        Mixdown.WAY_MATRIX -> {
            val landing = (outputs - (matrixStart - 1)).coerceIn(0, maxOf(0, fileChannels))
            when {
                outputs <= 0 -> ChannelsReading.Says("cues.channels.says.noMatrix")
                landing <= 0 -> ChannelsReading.Says("cues.channels.says.nothingLands", listOf("outputs" to outputs.toString()))
                landing < fileChannels -> ChannelsReading.Says(
                    "cues.channels.says.landsSome",
                    listOf("first" to "1", "last" to landing.toString(), "from" to matrixStart.toString(),
                        "to" to (matrixStart + landing - 1).toString(), "lost" to (fileChannels - landing).toString())
                )
                else -> ChannelsReading.Says(
                    "cues.channels.says.lands",
                    listOf("first" to "1", "last" to landing.toString(), "from" to matrixStart.toString(),
                        "to" to (matrixStart + landing - 1).toString())
                )
            }
        }
        Mixdown.WAY_MIXDOWN -> when {
            !laidOut -> ChannelsReading.Says("cues.channels.says.noLayout", listOf("channels" to fileChannels.toString()))
            field && aim is Mixdown.Aim.None -> ChannelsReading.Says("cues.channels.says.byHand")
            field && aim is Mixdown.Aim.AllRound -> ChannelsReading.Says("cues.channels.says.allRound")
            field && aim is Mixdown.Aim.Aimed -> {
                val whole = kotlin.math.abs(aim.degrees).let { kotlin.math.round(it).toInt() }
                when (whole) {
                    0 -> ChannelsReading.Says(if (width == 1) "cues.channels.says.pointsAhead" else "cues.channels.says.facesAhead")
                    180 -> ChannelsReading.Says(if (width == 1) "cues.channels.says.pointsBehind" else "cues.channels.says.facesBehind")
                    else -> ChannelsReading.Says(
                        if (aim.degrees > 0.0) {
                            if (width == 1) "cues.channels.says.pointsLeft" else "cues.channels.says.facesLeft"
                        } else {
                            if (width == 1) "cues.channels.says.pointsRight" else "cues.channels.says.facesRight"
                        },
                        listOf("degrees" to whole.toString())
                    )
                }
            }
            else -> ChannelsReading.Says(
                if (width == 1) "cues.channels.says.toOne" else "cues.channels.says.toTwo",
                listOf("channels" to fileChannels.toString())
            )
        }
        else -> ChannelsReading.Says("cues.channels.says.off")
    }

    return ChannelsReading(
        cueId = cueId,
        way = way,
        fileChannels = fileChannels,
        matrixStart = matrixStart,
        matrixOutputs = outputs,
        layout = layout,
        width = width,
        laidOut = laidOut,
        rows = rows,
        field = field,
        aim = aim,
        places = known?.places ?: emptyList(),
        layouts = Mixdown.LAYOUTS.map { LayoutChoice(it.word, "${it.title} - ${it.order}", fileChannels >= it.needs) },
        says = says,
    )
}

/** What the section sends: `media.mixdown`, a layout's preset at a width, one step of undo. */
object ChannelsActions {
    const val PRESET = "media.mixdown"

    fun preset(cueId: String, layout: String, width: Int) = Sent(PRESET, cueId, layout, width.toString())
}
