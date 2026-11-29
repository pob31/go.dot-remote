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

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/*  A MULTICHANNEL CUE (Go.dot's namespace draft §156): a sound cue whose file plays one of
    two ways - mixed down to one channel or two by a grid of levels, or sent as it is to the
    show's matrix from a start output. Go.dot's cue/Mixdown.h and client/model/Channels.h,
    ported line for line, so the tablet fills a grid, reads an aim and says what is heard as
    the desktop does:

    - THE GRID IS WHAT IS HEARD (`media/mixdown`): the file's channels by one or two, row by
      row, plain multipliers of any sign. THE LAYOUT IS WHAT THE CHANNELS ARE (`media/layout`):
      the word a preset was picked by, which places each channel for the graph and names the
      grid's rows. Picking one is Go.dot's `media.mixdown`, which fills the grid there.
    - AN AMBISONIC FIELD is two cardioids back to back, L = W/2 + (Y cos a - X sin a)/2; its
      aim is read back from the grid, never stored beside it.
    - A LEVEL IS SAID AND TYPED IN DECIBELS, "off" for nought; one below nought keeps its
      decibels and is marked turned over.

    No Android here: a test reads it with the JVM. */

/** Where one channel of a file sits, seen from above: degrees anticlockwise from ahead. */
data class ChannelPlace(
    val label: String,
    val azimuth: Double,
    val main: Boolean = false,
    val height: Boolean = false,
    val lfe: Boolean = false,
)

data class Layout(
    val word: String,
    val title: String,
    val order: String,
    val field: Boolean,
    val needs: Int,
    val places: List<ChannelPlace>,
)

object Mixdown {
    const val WAY_OFF = "off"
    const val WAY_MIXDOWN = "mixdown"
    const val WAY_MATRIX = "matrix"
    const val NO_LAYOUT = "none"

    /** A way a cue plays that makes it a multichannel cue on screen. */
    fun isMultichannel(way: String?): Boolean = way == WAY_MIXDOWN || way == WAY_MATRIX

    private const val ROOT_HALF = 0.7071   // ITU-R BS.775's own four figures
    private val ROOT_TWO = sqrt(2.0)

    private fun front(label: String, azimuth: Double) = ChannelPlace(label, azimuth, main = true)
    private fun around(label: String, azimuth: Double) = ChannelPlace(label, azimuth)
    private fun above(label: String, azimuth: Double) = ChannelPlace(label, azimuth, height = true)
    private val LFE = ChannelPlace("LFE", 0.0, lfe = true)

    /** Every layout a preset exists for, in the order a menu offers them (cue/Mixdown.cpp). */
    val LAYOUTS: List<Layout> = listOf(
        Layout("ambix", "Ambisonic, AmbiX", "W Y Z X", true, 4, emptyList()),
        Layout("fuma", "Ambisonic, FuMa", "W X Y Z", true, 4, emptyList()),
        Layout("lcr", "LCR", "L R C", false, 3, listOf(front("L", 30.0), front("R", -30.0), around("C", 0.0))),
        Layout("quad", "4.0, quad", "L R Ls Rs", false, 4,
            listOf(front("L", 45.0), front("R", -45.0), around("Ls", 135.0), around("Rs", -135.0))),
        Layout("lcrs", "4.0, LCRS", "L R C S", false, 4,
            listOf(front("L", 30.0), front("R", -30.0), around("C", 0.0), around("S", 180.0))),
        Layout("5.1", "5.1", "L R C LFE Ls Rs", false, 6,
            listOf(front("L", 30.0), front("R", -30.0), around("C", 0.0), LFE, around("Ls", 110.0), around("Rs", -110.0))),
        Layout("5.1film", "5.1, film order", "L C R Ls Rs LFE", false, 6,
            listOf(front("L", 30.0), around("C", 0.0), front("R", -30.0), around("Ls", 110.0), around("Rs", -110.0), LFE)),
        Layout("7.1", "7.1", "L R C LFE Lb Rb Ls Rs", false, 8,
            listOf(front("L", 30.0), front("R", -30.0), around("C", 0.0), LFE,
                around("Lb", 150.0), around("Rb", -150.0), around("Ls", 90.0), around("Rs", -90.0))),
        Layout("5.1.2", "5.1.2", "L R C LFE Ls Rs Lt Rt", false, 8,
            listOf(front("L", 30.0), front("R", -30.0), around("C", 0.0), LFE, around("Ls", 110.0), around("Rs", -110.0),
                above("Lt", 90.0), above("Rt", -90.0))),
        Layout("5.1.4", "5.1.4", "L R C LFE Ls Rs Ltf Rtf Ltb Rtb", false, 10,
            listOf(front("L", 30.0), front("R", -30.0), around("C", 0.0), LFE, around("Ls", 110.0), around("Rs", -110.0),
                above("Ltf", 45.0), above("Rtf", -45.0), above("Ltb", 135.0), above("Rtb", -135.0))),
        Layout("7.1.2", "7.1.2, an Atmos bed", "L R C LFE Ls Rs Lb Rb Lt Rt", false, 10,
            listOf(front("L", 30.0), front("R", -30.0), around("C", 0.0), LFE,
                around("Ls", 90.0), around("Rs", -90.0), around("Lb", 150.0), around("Rb", -150.0),
                above("Lt", 90.0), above("Rt", -90.0))),
        Layout("7.1.4", "7.1.4", "L R C LFE Ls Rs Lb Rb Ltf Rtf Ltb Rtb", false, 12,
            listOf(front("L", 30.0), front("R", -30.0), around("C", 0.0), LFE,
                around("Ls", 90.0), around("Rs", -90.0), around("Lb", 150.0), around("Rb", -150.0),
                above("Ltf", 45.0), above("Rtf", -45.0), above("Ltb", 135.0), above("Rtb", -135.0))),
    )

    fun layoutNamed(word: String?): Layout? = LAYOUTS.firstOrNull { it.word == word }

    /** Which channels of a field's file carry W, X and Y, and W's multiplier into AmbiX. */
    private data class Field(val w: Int, val x: Int, val y: Int, val wGain: Double)

    private fun fieldOf(word: String?): Field? = when (word) {
        "ambix" -> Field(0, 3, 1, 1.0)
        "fuma" -> Field(0, 1, 2, ROOT_TWO)
        else -> null
    }

    private fun about(a: Double, b: Double) = abs(a - b) <= 1.0e-3
    private fun tidy(level: Double) = if (abs(level) < 1.0e-9) 0.0 else level

    private fun wrapped(degrees: Double): Double {
        var out = degrees % 360.0
        if (out > 180.0) out -= 360.0
        if (out <= -180.0) out += 360.0
        return out
    }

    /** A field's grid turned to an aim; empty for a layout that is no field. */
    fun aimed(word: String?, width: Int, fileChannels: Int, degrees: Double): List<Double> {
        val field = fieldOf(word) ?: return emptyList()
        if ((width != 1 && width != 2) || fileChannels < 4) return emptyList()

        val grid = MutableList(fileChannels * width) { 0.0 }
        fun at(channel: Int, side: Int) = channel * width + side
        val a = degrees * PI / 180.0

        if (width == 1) {
            grid[at(field.w, 0)] = 0.5 * field.wGain
            grid[at(field.x, 0)] = tidy(0.5 * cos(a))
            grid[at(field.y, 0)] = tidy(0.5 * sin(a))
            return grid
        }

        val y = tidy(0.5 * cos(a))
        val x = tidy(-0.5 * sin(a))
        grid[at(field.w, 0)] = 0.5 * field.wGain
        grid[at(field.w, 1)] = 0.5 * field.wGain
        grid[at(field.y, 0)] = y
        grid[at(field.y, 1)] = tidy(-y)
        grid[at(field.x, 0)] = x
        grid[at(field.x, 1)] = tidy(-x)
        return grid
    }

    /** The grid a layout's preset fills: ITU-R BS.775's levels, or a field ahead (W alone to mono). */
    fun preset(word: String?, width: Int, fileChannels: Int): List<Double> {
        val layout = layoutNamed(word) ?: return emptyList()
        if ((width != 1 && width != 2) || fileChannels < layout.needs) return emptyList()

        if (layout.field) {
            if (width == 2) return aimed(word, width, fileChannels, 0.0)
            val field = fieldOf(word)!!
            return List(fileChannels) { if (it == field.w) field.wGain else 0.0 }
        }

        val grid = MutableList(fileChannels * width) { 0.0 }
        for ((channel, place) in layout.places.withIndex()) {
            if (place.lfe) continue
            val middle = about(place.azimuth, 0.0) || about(abs(place.azimuth), 180.0)
            val left = middle || place.azimuth > 0.0
            val right = middle || place.azimuth < 0.0
            if (width == 2) {
                val gain = if (place.main) 1.0 else ROOT_HALF
                grid[channel * 2] = if (left) gain else 0.0
                grid[channel * 2 + 1] = if (right) gain else 0.0
            } else {
                grid[channel] = if (place.main) ROOT_HALF else if (middle) 1.0 else 0.5
            }
        }
        return grid
    }

    sealed class Aim {
        /** No field, or a grid changed by hand out of shape. */
        data object None : Aim()

        /** W alone, to mono: every direction alike. */
        data object AllRound : Aim()

        data class Aimed(val degrees: Double) : Aim()
    }

    /** A field's aim, read back from its grid. */
    fun aimOf(word: String?, width: Int, grid: List<Double>): Aim {
        val field = fieldOf(word) ?: return Aim.None
        if (width != 1 && width != 2) return Aim.None
        if (grid.size % width != 0) return Aim.None
        val rows = grid.size / width
        if (rows < 4) return Aim.None
        fun at(channel: Int, side: Int) = grid[channel * width + side]

        for (channel in 0 until rows) {
            if (channel == field.w || channel == field.x || channel == field.y) continue
            for (side in 0 until width) if (!about(at(channel, side), 0.0)) return Aim.None
        }

        if (width == 1) {
            if (about(at(field.w, 0), field.wGain) && about(at(field.x, 0), 0.0) && about(at(field.y, 0), 0.0)) return Aim.AllRound
            if (!about(at(field.w, 0), 0.5 * field.wGain) || !about(hypot(at(field.x, 0), at(field.y, 0)), 0.5)) return Aim.None
            return Aim.Aimed(wrapped(atan2(at(field.y, 0), at(field.x, 0)) * 180.0 / PI))
        }

        if (!about(at(field.w, 0), 0.5 * field.wGain) || !about(at(field.w, 1), 0.5 * field.wGain) ||
            !about(at(field.y, 1), -at(field.y, 0)) || !about(at(field.x, 1), -at(field.x, 0)) ||
            !about(hypot(at(field.x, 0), at(field.y, 0)), 0.5)
        ) return Aim.None

        return Aim.Aimed(wrapped(atan2(-at(field.x, 0), at(field.y, 0)) * 180.0 / PI))
    }

    /** What a row of the grid is called: the layout's name for that channel, or its number from one. */
    fun rowLabel(word: String?, channel: Int): String {
        val layout = layoutNamed(word)
        if (layout != null && channel >= 0) {
            if (layout.field) {
                if (channel < 4) return layout.order.split(' ')[channel]
            } else if (channel < layout.places.size) {
                return layout.places[channel].label
            }
        }
        return (channel + 1).toString()
    }

    // ------------------------------------------------------------------ levels as words

    fun isInverted(gain: Double): Boolean = gain < -1.0e-9

    /** "0 dB", "-3 dB", "+1.5 dB", "off" for nought: the magnitude, to the tenth. */
    fun gainWord(gain: Double): String {
        val size = abs(gain)
        if (size < 1.0e-6) return "off"
        val tenths = (20.0 * log10(size) * 10.0).roundToLong()
        val whole = abs(tenths) / 10
        val part = abs(tenths) % 10
        val sign = if (tenths < 0) "-" else if (tenths > 0) "+" else ""
        return sign + whole + (if (part != 0L) ".$part" else "") + " dB"
    }

    /** A level typed in decibels - "dB" or not, a comma or a point - keeping the sign it had; null for no level. */
    fun gainTyped(typed: String, was: Double): Double? {
        var kept = typed.filterNot { it == ' ' || it == '\t' }.replace(',', '.').lowercase()
        if (kept.isEmpty() || kept == "off" || kept == "-" || kept == "—") return 0.0
        if (kept.length > 2 && kept.endsWith("db")) kept = kept.dropLast(2)
        if (kept.startsWith("+")) kept = kept.drop(1)
        val decibels = kept.toDoubleOrNull() ?: return null
        if (!decibels.isFinite() || decibels > 24.0) return null
        if (decibels <= -120.0) return 0.0
        return (if (isInverted(was)) -1.0 else 1.0) * 10.0.pow(decibels / 20.0)
    }

    /** A grid as Go.dot's document holds it: numbers with a space between, no sign on a nought. */
    fun gridText(grid: List<Double>): String = grid.joinToString(" ") { level ->
        val value = if (abs(level) < 1.0e-9) 0.0 else level
        val rounded = (value * 1.0e6).roundToLong() / 1.0e6
        if (rounded == rounded.roundToLong().toDouble()) rounded.roundToLong().toString() else rounded.toString()
    }

    /** Where a direction is drawn: x to the right and y ahead, on a circle of radius [radius]. */
    fun placeAt(azimuth: Double, radius: Double = 1.0): Pair<Double, Double> {
        val a = azimuth * PI / 180.0
        return -sin(a) * radius to cos(a) * radius
    }

    /** The aim a point names from the middle, x to the right and y ahead; [step] rounds it, nought does not. */
    fun aimToward(x: Double, y: Double, step: Double = 0.0): Double {
        if (abs(x) < 1.0e-9 && abs(y) < 1.0e-9) return 0.0
        var degrees = atan2(-x, y) * 180.0 / PI
        if (step > 0.0) degrees = (degrees / step).roundToInt() * step
        degrees = wrapped(degrees)
        return if (abs(degrees) < 1.0e-9) 0.0 else degrees
    }
}
