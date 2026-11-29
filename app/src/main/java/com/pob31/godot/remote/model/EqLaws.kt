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

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToLong

/*  HOW AN EQ CONTROL MOVES AND READS, the engine's surface/SurfacePages.cpp ported: a
    frequency and a width are logarithmic - a turn is a ratio - and a gain is linear, in
    decibels; a shape is a choice of two. A rotary on the tablet is turned by a finger
    rather than by detents, so the travel here is a place from 0 to 1 along the control's
    ring, mapped by the law, and the value kept to the grain a turn keeps it to (a tenth
    of a hertz under a kilohertz and a hertz above, a tenth of a decibel, a hundredth of a
    width). Everything is written digit by digit: no locale moves a point.

    THE DYNAMICS PAGE'S (namespace draft §141, BIG): DECIBELS as a gain but drawn from the
    left and said with no plus sign; RATIO in ratios, a tenth under ten and whole above;
    TIME in ratios from its range's start - from a millisecond where the range starts at
    nought (a gate's hold), nought itself at the very start and under a millisecond. */
object EqLaws {

    /** The least a time is above nought on a ring whose range starts at nought (SurfacePages.cpp `timeFloorMs`). */
    const val TIME_FLOOR_MS = 1.0

    private fun timeLow(min: Double) = if (min > 0.0) min else TIME_FLOOR_MS

    /** Where [value] sits on the ring, 0 at the start of the travel to 1 at its end. */
    fun place(law: EqLaw, value: Double, min: Double, max: Double, fader: FaderCurve? = null): Double = when (law) {
        EqLaw.FREQUENCY, EqLaw.WIDTH, EqLaw.RATIO, EqLaw.LOG ->
            if (min > 0.0 && max > min) (ln(value.coerceIn(min, max) / min) / ln(max / min)).coerceIn(0.0, 1.0) else 0.0
        EqLaw.TIME -> {
            val low = timeLow(min)
            if (max > low && value > 0.0) (ln(value.coerceIn(low, max) / low) / ln(max / low)).coerceIn(0.0, 1.0) else 0.0
        }
        EqLaw.GAIN, EqLaw.DECIBELS, EqLaw.PAN, EqLaw.STEREO_WIDTH, EqLaw.LINEAR -> if (max > min) ((value - min) / (max - min)).coerceIn(0.0, 1.0) else 0.0
        EqLaw.LEVEL -> fader?.fractionForDb(value) ?: 0.0
        EqLaw.SHAPE -> 0.0
    }

    /** And back: the value at [place] on the ring, unrounded. */
    fun valueAt(law: EqLaw, place: Double, min: Double, max: Double, fader: FaderCurve? = null): Double {
        val at = place.coerceIn(0.0, 1.0)
        return when (law) {
            EqLaw.FREQUENCY, EqLaw.WIDTH, EqLaw.RATIO, EqLaw.LOG -> if (min > 0.0 && max > min) min * (max / min).pow(at) else min
            // Nought at the very start where the range allows it; from the floor after.
            EqLaw.TIME -> {
                val low = timeLow(min)
                if (min <= 0.0 && at <= 0.0) min else if (max > low) low * (max / low).pow(at) else low
            }
            EqLaw.GAIN, EqLaw.DECIBELS, EqLaw.PAN, EqLaw.STEREO_WIDTH, EqLaw.LINEAR -> min + (max - min) * at
            EqLaw.LEVEL -> fader?.dbForFraction(at) ?: min
            EqLaw.SHAPE -> min
        }
    }

    /** [value] kept to the grain a hand can tell apart, inside the range (SurfacePages.cpp `turned`). */
    fun grained(law: EqLaw, value: Double, min: Double, max: Double, silenceDb: Double = -120.0): Double = when (law) {
        EqLaw.FREQUENCY -> roundedTo(value.coerceIn(min, max), if (value < 1000.0) 0.1 else 1.0).coerceIn(min, max)
        EqLaw.GAIN, EqLaw.DECIBELS -> roundedTo(value, 0.1).coerceIn(min, max)
        EqLaw.RATIO -> {
            val at = value.coerceIn(min, max)
            roundedTo(at, if (at < 10.0) 0.1 else 1.0).coerceIn(min, max)
        }
        // A hundredth of a millisecond under one, a tenth under a hundred, then whole ones; under the floor, nought where allowed.
        EqLaw.TIME ->
            if (min <= 0.0 && value < TIME_FLOOR_MS) min
            else roundedTo(value, if (value < 1.0) 0.01 else if (value < 100.0) 0.1 else 1.0).coerceIn(min, max)
        EqLaw.WIDTH -> roundedTo(value.coerceIn(min, max), 0.01).coerceIn(min, max)
        EqLaw.LEVEL -> if (value <= silenceDb) silenceDb.coerceIn(min, max) else roundedTo(value, 0.1).coerceIn(min, max)
        // A hundredth: a per cent, the grain both places are read in.
        EqLaw.PAN, EqLaw.STEREO_WIDTH -> roundedTo(value.coerceIn(min, max), 0.01).coerceIn(min, max)
        // A fade's picture numbers and plugin values: a hundredth unless the control says its own grain (grainedFor).
        EqLaw.LINEAR, EqLaw.LOG -> roundedTo(value.coerceIn(min, max), 0.01).coerceIn(min, max)
        EqLaw.SHAPE -> value
    }

    /** [value] kept to [control]'s grain: its own step for a plain number (LINEAR, LOG), else its law's. */
    fun grainedFor(control: EqControl, value: Double, silenceDb: Double = -120.0): Double = when (control.law) {
        EqLaw.LINEAR, EqLaw.LOG -> roundedTo(value.coerceIn(control.min, control.max), control.step).coerceIn(control.min, control.max)
        else -> grained(control.law, value, control.min, control.max, silenceDb)
    }

    /** A step that is a whole fraction of one rounded by its count, so 0.1 stays exact in binary arithmetic. */
    fun roundedTo(value: Double, step: Double): Double {
        if (step > 0.0 && step < 1.0) {
            val per = Math.round(1.0 / step).toDouble()
            if (per > 0.0 && abs(per * step - 1.0) < 1.0e-9) return halfAway(value * per) / per
        }
        return halfAway(value / step) * step
    }

    /** std::round's rounding: a half goes away from nought, so -3.45 dB keeps to -3.5 as the engine's does. */
    fun halfAway(value: Double): Double = if (value < 0.0) -floor(-value + 0.5) else floor(value + 0.5)

    /** A shape pressed: the peak becomes the shelf and anything else the peak (`pressedShape`). */
    fun pressedShape(current: String, shelf: String): String = if (current == "peak" || current.isEmpty()) shelf else "peak"

    /** A shape turned: clockwise the shelf, anticlockwise the peak (`turnedShape`). */
    fun turnedShape(current: String, steps: Int, shelf: String): String = when {
        steps > 0 -> shelf
        steps < 0 -> "peak"
        else -> current
    }

    /** A shape as a screen says it: "Peak", "Lo shelf", "Hi shelf" (`shapeText`); the dynamics' detector "RMS". */
    fun shapeText(shape: String): String = when (shape) {
        "lowShelf" -> "Lo shelf"
        "highShelf" -> "Hi shelf"
        "rms" -> "RMS"
        else -> "Peak"
    }

    /**
     * What a control's screen says its value is (`valueText`): "80 Hz", "82.5 Hz",
     * "2.00 kHz", "12.5 kHz"; "+3.5 dB"; "Q 0.70"; "-inf dB" at silence; a lean "L 30",
     * "C", "R 100" and a width "100 %" (namespace draft §113).
     */
    fun valueText(law: EqLaw, value: Double, silenceDb: Double = -120.0): String = when (law) {
        EqLaw.FREQUENCY ->
            if (value >= 999.95) {
                val kilohertz = value / 1000.0
                fixed(kilohertz, if (kilohertz >= 9.995) 1 else 2) + " kHz"
            } else {
                val tenths = (value * 10.0).roundToLong()
                fixed(value, if (value < 99.95 && tenths % 10 != 0L) 1 else 0) + " Hz"
            }
        EqLaw.GAIN -> (if ((value * 10.0).roundToLong() > 0) "+" else "") + fixed(value, 1) + " dB"
        EqLaw.WIDTH -> "Q " + fixed(value, if (value >= 9.995) 1 else 2)
        EqLaw.LEVEL -> if (value <= silenceDb) "-inf dB" else fixed(value, 1) + " dB"
        EqLaw.PAN -> {
            val percent = halfAway(abs(value) * 100.0).toLong()
            if (percent == 0L) "C" else (if (value < 0.0) "L " else "R ") + percent
        }
        EqLaw.STEREO_WIDTH -> halfAway(value.coerceIn(0.0, 1.0) * 100.0).toLong().toString() + " %"
        EqLaw.DECIBELS -> fixed(value, 1) + " dB"
        // "10.0 ms", "150 ms", "1.20 s".
        EqLaw.TIME -> if (value >= 999.5) fixed(value / 1000.0, 2) + " s"
                      else fixed(value, if (value < 1.0) 2 else if (value < 100.0) 1 else 0) + " ms"
        // "4.0:1", "20:1".
        EqLaw.RATIO -> fixed(value, if (value < 9.95) 1 else 0) + ":1"
        // A plain number has its unit and places on its control (valueTextFor); two places here.
        EqLaw.LINEAR, EqLaw.LOG -> fixed(value, 2)
        EqLaw.SHAPE -> ""
    }

    /** What [control]'s value says: a plain number by its own scale, places and unit, else by its law. */
    fun valueTextFor(control: EqControl, value: Double, silenceDb: Double = -120.0): String = when (control.law) {
        EqLaw.LINEAR, EqLaw.LOG -> fixed(value * control.scale, control.decimals) + (if (control.unit.isEmpty()) "" else " " + control.unit)
        else -> valueText(control.law, value, silenceDb)
    }

    /** [value] with [decimals] places, rounded half away from nought, digit by digit (`fixed`). */
    fun fixed(value: Double, decimals: Int): String {
        var scale = 1L
        repeat(decimals) { scale *= 10 }
        val scaled = (abs(value) * scale).roundToLong()
        val out = StringBuilder()
        if (value < 0.0 && scaled != 0L) out.append('-')
        out.append(scaled / scale)
        if (decimals > 0) {
            out.append('.')
            val fraction = (scaled % scale).toString()
            repeat(decimals - fraction.length) { out.append('0') }
            out.append(fraction)
        }
        return out.toString()
    }
}
