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

import com.pob31.godot.remote.model.ShowFixture.THUNDER
import com.pob31.godot.remote.model.ShowFixture.THUNDER_AND_RAIN
import com.pob31.godot.remote.osc.OscValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * A multichannel cue on the tablet (Go.dot's namespace draft §156): the presets and the aim
 * the same numbers as Go.dot's cue/Mixdown (its MixdownTests' own lines), the reading of a cue
 * off the mirror, what a level typed or an aim turned sends, and the mark and word on its rows.
 */
class ChannelsTest {

    private fun row(grid: List<Double>, channel: Int) = grid[channel * 2] to grid[channel * 2 + 1]

    @Test
    fun fivePointOne_isItuBs775sOwnLines() {
        val stereo = Mixdown.preset("5.1", 2, 6)
        assertEquals(1.0 to 0.0, row(stereo, 0))
        assertEquals(0.0 to 1.0, row(stereo, 1))
        assertEquals(0.7071 to 0.7071, row(stereo, 2))
        assertEquals(0.0 to 0.0, row(stereo, 3))       // the LFE
        assertEquals(0.7071 to 0.0, row(stereo, 4))
        assertEquals(0.0 to 0.7071, row(stereo, 5))
        assertEquals(listOf(0.7071, 0.7071, 1.0, 0.0, 0.5, 0.5), Mixdown.preset("5.1", 1, 6))
        assertTrue("a file too narrow for it has no grid", Mixdown.preset("7.1", 2, 6).isEmpty())
        assertTrue(Mixdown.preset("none", 2, 6).isEmpty())
    }

    @Test
    fun anAmbisonicPair_sumsToW_andItsAimIsReadBack() {
        val ahead = Mixdown.preset("ambix", 2, 4)
        assertEquals(listOf(0.5, 0.5, 0.5, -0.5, 0.0, 0.0, 0.0, 0.0), ahead)
        assertEquals("0.5 0.5 0.5 -0.5 0 0 0 0", Mixdown.gridText(ahead))

        for (degrees in listOf(0.0, 30.0, 90.0, -45.0, 179.0, -120.5)) {
            for (width in listOf(1, 2)) {
                val aim = Mixdown.aimOf("ambix", width, Mixdown.aimed("ambix", width, 9, degrees))
                assertTrue("$degrees at $width", aim is Mixdown.Aim.Aimed)
                assertEquals(degrees, (aim as Mixdown.Aim.Aimed).degrees, 1.0e-3)
            }
        }
        assertEquals("0.5 0.5 0 0 0 0 -0.5 0.5", Mixdown.gridText(Mixdown.aimed("ambix", 2, 4, 90.0)))
        assertEquals(Mixdown.Aim.AllRound, Mixdown.aimOf("ambix", 1, Mixdown.preset("ambix", 1, 4)))

        // FuMa: W from the first channel at root two, its third Y.
        assertEquals(sqrt(2.0), Mixdown.preset("fuma", 1, 4)[0], 1.0e-9)
        val fuma = Mixdown.aimed("fuma", 2, 4, 15.0)
        assertEquals(0.5 * cos(15.0 * Math.PI / 180.0), fuma[2 * 2], 1.0e-9)

        // A level changed by hand: no aim; a 5.1 has none.
        val byHand = ahead.toMutableList().also { it[2] = 0.3 }
        assertEquals(Mixdown.Aim.None, Mixdown.aimOf("ambix", 2, byHand))
        assertEquals(Mixdown.Aim.None, Mixdown.aimOf("5.1", 2, Mixdown.preset("5.1", 2, 6)))
        assertTrue(Mixdown.aimed("5.1", 2, 6, 30.0).isEmpty())

        assertEquals(90.0, Mixdown.aimToward(-1.0, 0.0), 1.0e-9)
        assertEquals(15.0, Mixdown.aimToward(-0.4, 1.0, 15.0), 1.0e-9)
        assertEquals(180.0, Mixdown.aimToward(0.0, -1.0), 1.0e-9)
    }

    @Test
    fun aLevelIsSaidAndTypedInDecibels_keepingItsSign() {
        assertEquals("0 dB", Mixdown.gainWord(1.0))
        assertEquals("-3 dB", Mixdown.gainWord(0.7071))
        assertEquals("-6 dB", Mixdown.gainWord(-0.5))
        assertEquals("off", Mixdown.gainWord(0.0))
        assertEquals("+3 dB", Mixdown.gainWord(1.4142))
        assertEquals(0.5012, Mixdown.gainTyped("-6", 1.0)!!, 1.0e-3)
        assertEquals(-0.5012, Mixdown.gainTyped("-6 dB", -0.5)!!, 1.0e-3)
        assertEquals(0.6683, Mixdown.gainTyped("-3,5", 1.0)!!, 1.0e-3)
        assertEquals(0.0, Mixdown.gainTyped("off", 1.0)!!, 0.0)
        assertEquals(0.0, Mixdown.gainTyped("-140", 1.0)!!, 0.0)
        assertNull(Mixdown.gainTyped("loud", 1.0))
        assertNull(Mixdown.gainTyped("+30", 1.0))
        assertEquals("L", Mixdown.rowLabel("5.1", 0))
        assertEquals("LFE", Mixdown.rowLabel("5.1", 3))
        assertEquals("Y", Mixdown.rowLabel("ambix", 1))
        assertEquals("7", Mixdown.rowLabel("5.1", 6))
        assertEquals("1", Mixdown.rowLabel("none", 0))
    }

    @Test
    fun aMultichannelCue_readOffTheMirror_andWhatItsGesturesSend() {
        val mirror = ShowFixture.mirror()
        val base = "/godot/cue/$THUNDER/"
        mirror.put(base + "channels", 6.0)
        assertTrue("a file wider than two has the section", hasChannels(mirror, THUNDER))

        // Mixed down with no layout yet: it says what is missing.
        mirror.put(base + "multichannel", "mixdown")
        var reading = readChannels(mirror, THUNDER)
        assertTrue(reading.mixedDown)
        assertFalse(reading.laidOut)
        assertEquals(6, reading.rows.size)
        assertEquals("cues.channels.says.noLayout", reading.says.key)
        assertTrue(reading.layouts.first { it.word == "5.1" }.fits)
        assertFalse(reading.layouts.first { it.word == "7.1" }.fits)
        assertEquals("5.1 - L R C LFE Ls Rs", reading.layouts.first { it.word == "5.1" }.label)

        // A 5.1 grid: its rows named, a level typed is the whole grid with that one changed.
        mirror.put(base + "layout", "5.1")
        mirror.putValues(base + "mixdown", "dddddddddddd", Mixdown.preset("5.1", 2, 6).map { OscValue.Float64(it) })
        reading = readChannels(mirror, THUNDER)
        assertTrue(reading.laidOut)
        assertEquals("C", reading.rows[2].label)
        assertEquals(0.7071, reading.rows[2].left, 0.0)
        assertEquals("cues.channels.says.toTwo", reading.says.key)
        assertEquals(6, reading.places.size)
        assertEquals("1 0 0 1 0.7071 0.7071 0.5 0 0.7071 0 0 0.7071", reading.gridWith(3, 0, 0.5))
        assertNull(reading.gridWith(6, 0, 0.5))
        assertNull(reading.gridWith(0, 2, 0.5))

        // Picking a layout is Go.dot's command, at the cue's width.
        assertEquals(Sent("media.mixdown", THUNDER, "ambix", "2"), ChannelsActions.preset(THUNDER, "ambix", 2))

        // To the matrix: where it lands, and what does not.
        mirror.put(base + "multichannel", "matrix")
        reading = readChannels(mirror, THUNDER)
        assertEquals("cues.channels.says.noMatrix", reading.says.key)
        mirror.put("/godot/bus/MX000001/kind", "matrix")
        mirror.put("/godot/bus/MX000001/width", 8.0)
        mirror.put(base + "matrixStart", 5.0)
        reading = readChannels(mirror, THUNDER)
        assertEquals(8, reading.matrixOutputs)
        assertEquals(4, reading.landing)
        assertEquals("cues.channels.says.landsSome", reading.says.key)
        assertEquals(listOf("first" to "1", "last" to "4", "from" to "5", "to" to "8", "lost" to "2"), reading.says.values)
    }

    @Test
    fun itsRowsWearTheMultichannelMarkAndWord_andTheInspectorHasItsSection() {
        val mirror = ShowFixture.mirror()
        val base = "/godot/cue/$THUNDER/"
        mirror.put(base + "channels", 6.0)
        mirror.put(base + "multichannel", "matrix")

        val line = cueLine(mirror, THUNDER)
        assertEquals("matrix", line.mode)
        assertEquals(GodotIcon.MULTICHANNEL, line.icon)
        assertEquals("remote.kind.multichannel", line.kindKey)

        // A group's mode is still its own; an ordinary sound is a media cue.
        assertEquals("remote.kind.media", kindKeyOf("media", ""))
        assertEquals(GodotIcon.MEDIA, iconFor("media", ""))

        val inspection = readInspection(mirror, THUNDER, ShowFixture.tables())
        assertNotNull(inspection)
        val channels = inspection!!.lines.filterIsInstance<InspectorLine.Channels>().single()
        assertTrue(channels.channels.toMatrix)
        assertEquals(SECTION_CHANNELS, sectionKeyOf(channels))

        // Two channels and no way said: no section - its shut drawer on the desktop is the way in.
        assertFalse(hasChannels(ShowFixture.mirror(), THUNDER_AND_RAIN))
    }
}
