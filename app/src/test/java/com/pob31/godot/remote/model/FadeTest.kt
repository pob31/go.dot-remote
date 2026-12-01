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

import com.pob31.godot.remote.model.ShowFixture.RAIN_DOWN
import com.pob31.godot.remote.model.ShowFixture.THUNDER_AND_RAIN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A fade's sections (Go.dot's namespace draft §155) read off the fixture's fade "Rain down",
 * aimed at "Thunder and rain" (two sends, an EQ), and off hand-built fades on a picture and
 * a DCA: which sections, how many each moves, what moves and what stays, and the door's
 * addresses every write goes to.
 */
class FadeTest {

    private val tables = ShowFixture.tables()
    private val mirror = ShowFixture.mirror()
    private val fade = "/godot/cue/$RAIN_DOWN/"

    private fun read() = readFade(mirror, RAIN_DOWN, tables)!!

    @Test
    fun aFadeOnASound_sendsEqDynPlugins_countedByWhatItMoves() {
        var reading = read()
        assertEquals(FadeAim.SOUND, reading.aim)
        assertEquals("media", reading.targetKind)
        assertEquals(listOf(FadeSection.SENDS, FadeSection.EQ, FadeSection.DYN, FadeSection.FX), reading.sections.map { it.section })
        assertEquals("the level moves by default", listOf(1, 0, 0, 0), reading.sections.map { it.count })

        mirror.put(fade + "sends", "B2000001:-6")
        mirror.put(fade + "places", "B2000001/balance:0.5")
        mirror.put(fade + "eq", "eqB1Gain:-3 eqHpfFreq:120")
        mirror.put(fade + "fx", "PG000001/2:0.25")
        mirror.put(fade + "rateOn", true)
        reading = read()
        assertEquals("level, speed, a send, a place; two EQ numbers; one plugin value", listOf(4, 2, 0, 1), reading.sections.map { it.count })
        assertEquals(mapOf("fade" to 4, "eq" to 2, "fx" to 1), fadeSectionCounts(mirror, RAIN_DOWN))
        assertNull("no fade, no counts", fadeAimKind(mirror, THUNDER_AND_RAIN))
    }

    @Test
    fun itsShapes_theFallingSide_andTheLaw_readAsGoDotPublishesThem() {
        var reading = read()
        assertEquals(listOf("linear", "sCurve", "parametric", "custom"), reading.curve!!.choices)
        assertEquals("same", reading.fallCurve!!.text)
        assertEquals(listOf("dB", "slider", "gain"), reading.law!!.choices)
        assertEquals(1.0, reading.curveIntensity!!.number!!, 0.0)
        assertTrue(reading.curveShape!!.editable)

        mirror.put(fade + "curve", "custom")
        mirror.put(fade + "curveShape", "0.5 0.8")
        reading = read()
        assertEquals("custom", reading.curve!!.text)
        assertEquals(listOf(0.5 to 0.8), FadeShapePoints.read(reading.curveShape!!.text))
    }

    @Test
    fun aCustomShapesPoints_writtenAsGoDotTakesThem_andRefusedWhereGoDotWould() {
        assertEquals(listOf(0.25 to 0.5, 0.5 to 0.9), FadeShapePoints.read("0 0 0.25 0.5 0.5 0.9 1 1"))
        assertEquals("0.25 0.5 0.5 0.9", FadeShapePoints.text(listOf(0.25 to 0.5, 0.5 to 0.9)))
        assertEquals(emptyList<Pair<Double, Double>>(), FadeShapePoints.read(""))
        assertNull(FadeShapePoints.read("0.5"))
        assertNull(FadeShapePoints.read("0.5 1.5"))
        assertNull(FadeShapePoints.read("0.6 0.1 0.5 0.2"))
        assertEquals("1 0", FadeShapePoints.text(listOf(1.0 to 0.0)))
    }

    @Test
    fun theLevelAndSpeed_moveByTheirSwitches_andStayAtTheTargets() {
        var level = read().level!!
        assertTrue(level.moved)
        assertEquals(-20.0, level.value, 0.0)
        assertEquals(fade + "level", level.address)
        assertEquals(fade + "levelOn" to "false", level.tick(false))

        mirror.put(fade + "levelOn", false)
        level = read().level!!
        assertFalse(level.moved)
        assertEquals("stays at the cue's own level", -6.0, level.value, 0.0)
        assertEquals(fade + "levelOn" to "true", level.tick(true))

        val speed = read().speed!!
        assertFalse(speed.moved)
        assertEquals(1.0, speed.value, 0.0)
        assertEquals(fade + "rateOn", speed.switchAddress)
    }

    @Test
    fun aStripEveryMix_movedThroughTheDoor_orStayingAtTheTargetsSend() {
        mirror.put(fade + "sends", "B2000001:-6")
        mirror.put("/godot/send/S1000001/placement", "stereo")
        mirror.put("/godot/send/S1000001/balance", -0.25)
        mirror.put(fade + "places", "B2000001/width:0.5")
        val sends = read().sends
        assertEquals(listOf("Reverb", "Foldback"), sends.map { it.name })

        val reverb = sends[0]
        assertTrue(reverb.level.moved)
        assertEquals(-6.0, reverb.level.value, 0.0)
        assertEquals("/godot/cue/$RAIN_DOWN/moves/send/B2000001", reverb.level.address)
        assertEquals(reverb.level.address to "", reverb.level.tick(false))
        assertEquals("balance", reverb.leanRow)
        assertFalse(reverb.lean!!.moved)
        assertEquals(-0.25, reverb.lean!!.value, 0.0)
        assertEquals("/godot/cue/$RAIN_DOWN/moves/place/B2000001/balance", reverb.lean!!.address)
        assertTrue(reverb.width!!.moved)
        assertEquals(0.5, reverb.width!!.value, 0.0)

        val foldback = sends[1]
        assertFalse(foldback.level.moved)
        assertEquals("stays at the target's send", -20.0, foldback.level.value, 0.0)
        assertFalse("the target's send is off", foldback.on)
        assertNull("no placement, no place", foldback.lean)
        assertEquals(foldback.level.address to "-20", foldback.level.tick(true))
    }

    @Test
    fun aMixTheTargetDoesNotSendInto_staysAtSilence_andAnAuxHasAStrip() {
        mirror.givenDynamics(tables)
        val sends = read().sends
        val aux = sends.single { it.bus == "AX000001" }
        assertEquals("Duck bus", aux.name)
        assertFalse(aux.sends)
        assertEquals(-120.0, aux.level.value, 0.0)
        assertFalse("a direct output is no mix", sends.any { it.bus == "B1000001" })
    }

    @Test
    fun theTargetsEq_theFadesNumbersOver_writtenThroughTheDoor() {
        mirror.put(fade + "eq", "eqB1Gain:-3 eqHpfFreq:150")
        val reading = read()
        val eq = reading.eq!!
        val gain = eq.knobs.single { it.control.row == "eqB1Gain" }
        assertEquals(-3.0, gain.value, 0.0)
        assertEquals("/godot/cue/$RAIN_DOWN/moves/eq/eqB1Gain", gain.address)
        val b3 = eq.knobs.single { it.control.row == "eqB3Gain" }
        assertEquals("stays at the target's", 4.0, b3.value, 0.0)
        val shape = eq.knobs.single { it.control.row == "eqB1Shape" }
        assertEquals("a shape is no fade's: the target's own row", "/godot/cue/$THUNDER_AND_RAIN/eqB1Shape", shape.address)
        assertEquals("/godot/cue/$THUNDER_AND_RAIN/eqHpf", eq.switches.first().address)
        assertFalse("the low-pass is out on the target", eq.knobs.single { it.control.row == "eqLpfFreq" }.bandOn)

        assertEquals(listOf("eq/eqHpfFreq", "eq/eqB1Gain"), reading.eqMoves.map { it.entry })
        assertEquals("/godot/cue/$RAIN_DOWN/moves/eq/eqHpfFreq", reading.eqMoves[0].address)
        assertEquals("150 Hz", reading.eqMoves[0].valueText)
        assertEquals("-3.0 dB", reading.eqMoves[1].valueText)
        assertNull("no dynamics on the target", reading.dyn)
    }

    @Test
    fun theTargetsDynamics_theFadesNumbersOver() {
        mirror.givenDynamics(tables)
        mirror.put(fade + "dyn", "dynThreshold:-12")
        val reading = read()
        val dyn = reading.dyn!!
        val threshold = dyn.eq.knobs.single { it.control.row == "dynThreshold" }
        assertEquals(-12.0, threshold.value, 0.0)
        assertEquals("/godot/cue/$RAIN_DOWN/moves/dyn/dynThreshold", threshold.address)
        assertEquals("/godot/cue/$THUNDER_AND_RAIN/dynKey", dyn.keyAddress)
        assertEquals(listOf("dyn/dynThreshold"), reading.dynMoves.map { it.entry })
        assertEquals(1, reading.sections.single { it.section == FadeSection.DYN }.count)
    }

    @Test
    fun theTargetsPlugins_theirMoves_whatCouldBeAdded_andOneTheChainHasNot() {
        mirror.put("/godot/fx/FX000001/cue", THUNDER_AND_RAIN)
        mirror.put("/godot/fx/FX000001/plugin", "PG000001")
        mirror.put("/godot/fx/FX000001/index", 0L)
        mirror.put("/godot/fx/FX000001/p0", 0.7)
        mirror.put("/godot/plugin/PG000001/name", "Verb")
        mirror.put("/godot/plugin/PG000001/paramCount", 3L)
        mirror.put("/godot/plugin/PG000001/param/0/name", "Mix")
        mirror.put("/godot/plugin/PG000001/param/1/name", "Size")
        mirror.put("/godot/plugin/PG000001/param/1/default", 0.4)
        mirror.put("/godot/plugin/PG000001/param/2/name", "Decay")
        mirror.put(fade + "fx", "PG000001/2:0.25 PM000001/0:1")
        val plugins = read().plugins
        assertEquals(listOf("PG000001", "PM000001"), plugins.map { it.pluginId })

        val verb = plugins[0]
        assertTrue(verb.inChain)
        assertEquals("Verb", verb.name)
        assertEquals(listOf("Decay"), verb.moves.map { it.name })
        assertEquals(0.25, verb.moves[0].value.value, 0.0)
        assertEquals("/godot/cue/$RAIN_DOWN/moves/fx/PG000001/2", verb.moves[0].value.address)
        assertEquals(listOf("Mix", "Size"), verb.choices.map { it.name })
        assertEquals("the insert's own value", 0.7, verb.choices[0].value.value, 0.0)
        assertEquals("the catalogue's rest", 0.4, verb.choices[1].value.value, 0.0)
        assertEquals("/godot/cue/$RAIN_DOWN/moves/fx/PG000001/1" to "0.4", verb.choices[1].value.tick(true))
        assertEquals("25 %", EqLaws.valueTextFor(verb.moves[0].knob.control, 0.25))

        val gone = plugins[1]
        assertFalse("kept so its move can be taken out", gone.inChain)
        assertEquals(listOf(0), gone.moves.map { it.index })
    }

    @Test
    fun aFadeOnAFill_geometryAndItsColour_oneThingInTheCount() {
        mirror.put("/godot/cue/CV000001/kind", "video")
        mirror.put("/godot/cue/CV000001/source", "fill")
        mirror.put("/godot/cue/CV000001/paint", "#102030")
        mirror.put("/godot/cue/CV000001/opacity", 80.0)
        mirror.put("/godot/cue/CF000001/kind", "fade")
        mirror.put("/godot/cue/CF000001/target", "CV000001")
        mirror.put("/godot/cue/CF000001/levelOn", true)
        mirror.put("/godot/cue/CF000001/video", "paintBlue:200 paintRed:255 scale:150")
        val reading = readFade(mirror, "CF000001", tables)!!
        assertEquals(FadeAim.PICTURE, reading.aim)
        assertNull("a picture has no level", reading.level)
        assertEquals(listOf(FadeSection.GEOMETRY to 1, FadeSection.GRADING to 1), reading.sections.map { it.section to it.count })
        assertEquals(listOf("opacity", "scale", "offsetX", "offsetY", "rotation"), reading.geometry.map { it.row })
        val opacity = reading.geometry[0]
        assertFalse(opacity.value.moved)
        assertEquals(80.0, opacity.value.value, 0.0)
        assertEquals("/godot/cue/CF000001/moves/video/opacity", opacity.value.address)
        assertEquals(150.0, reading.geometry[1].value.value, 0.0)
        assertTrue(reading.grading.isEmpty())

        val paint = reading.paint!!
        assertTrue(paint.moved)
        assertEquals(listOf(255.0, 32.0, 200.0), paint.channels.map { it.value.value })
        assertEquals(listOf(true, false, true), paint.channels.map { it.value.moved })
        assertEquals(
            listOf("/godot/cue/CF000001/moves/video/paintRed" to "", "/godot/cue/CF000001/moves/video/paintGreen" to "", "/godot/cue/CF000001/moves/video/paintBlue" to ""),
            paint.ticks(false),
        )
        assertEquals(listOf("/godot/cue/CF000001/moves/video/paintRed", "255", "/godot/cue/CF000001/moves/video/paintGreen", "32", "/godot/cue/CF000001/moves/video/paintBlue", "200"),
            ticksSent(paint.ticks(true)).args)
    }

    @Test
    fun aFadeOnAMovie_itsSpeedAndItsGrade_aBlurNoPlace() {
        assertEquals(listOf("opacity", "scale", "offsetX", "offsetY", "rotation", "rate", "contrast", "saturation", "gamma", "hue"), pictureFadeRows("movie"))
        assertEquals(listOf("opacity", "blur"), pictureFadeRows("blur"))
        assertEquals(listOf(FadeSection.GEOMETRY), fadeSectionsFor(FadeAim.PICTURE, "text"))
        assertEquals(listOf(FadeSection.GEOMETRY, FadeSection.GRADING), fadeSectionsFor(FadeAim.PICTURE, "capture"))
    }

    @Test
    fun aFadeOnADca_itsLevelAlone_stayingAtTheTrim() {
        mirror.put(fade + "dca", "D1000001")
        mirror.put(fade + "levelOn", false)
        val reading = read()
        assertEquals(FadeAim.LEVEL, reading.aim)
        assertEquals("Band", reading.targetName)
        assertEquals(listOf(FadeSection.LEVEL), reading.sections.map { it.section })
        assertEquals(-3.0, reading.level!!.value, 0.0)
        assertNull(reading.speed)
        assertTrue(reading.sends.isEmpty())
    }

    @Test
    fun aimedAtNothing_saysSo() {
        mirror.put(fade + "target", "")
        val reading = read()
        assertFalse(reading.aimed)
        assertEquals(listOf(FadeSection.LEVEL), reading.sections.map { it.section })
    }

    @Test
    fun underTheLock_aFadesRowsAreRefused() {
        mirror.put("/godot/document/locked", true)
        val reading = read()
        assertTrue(reading.lockedOut)
        assertTrue(reading.duration!!.lockedOut)
        assertFalse(reading.duration!!.editable)
    }

    @Test
    fun theSectionShown_rememberedByAim() {
        val memory = FadeSectionMemory()
        val sound = fadeSectionsFor(FadeAim.SOUND, "")
        assertEquals(FadeSection.SENDS, memory.shown(FadeAim.SOUND, sound))
        memory.pick(FadeAim.SOUND, FadeSection.EQ)
        assertEquals(FadeSection.EQ, memory.shown(FadeAim.SOUND, sound))
        assertEquals("a picture keeps its own", FadeSection.GEOMETRY, memory.shown(FadeAim.PICTURE, fadeSectionsFor(FadeAim.PICTURE, "text")))
        memory.pick(FadeAim.PICTURE, FadeSection.GRADING)
        assertEquals("not offered: the first", FadeSection.GEOMETRY, memory.shown(FadeAim.PICTURE, fadeSectionsFor(FadeAim.PICTURE, "text")))
    }

    @Test
    fun movingWhatStays_ticksItFirst_once() {
        val said = ArrayList<String>()
        val inner = object : TabWrites {
            override fun send(sent: Sent): Boolean { said += "send ${sent.command} ${sent.args.joinToString(" ")}"; return true }
            override fun set(address: String, text: String) { said += "set $address $text" }
            override fun setNow(address: String, text: String): Boolean { said += "now $address $text"; return true }
            override fun touch(address: String): Boolean { said += "touch $address"; return true }
            override fun release(address: String): Boolean { said += "release $address"; return true }
        }
        val writes = TickingWrites(inner, setOf(fade + "level"), listOf(fade + "levelOn" to "true"))
        writes.touch(fade + "level")
        writes.set(fade + "level", "-10")
        writes.release(fade + "level")
        writes.setNow(fade + "level", "-12")
        assertEquals(
            listOf("now ${fade}levelOn true", "touch ${fade}level", "set ${fade}level -10", "release ${fade}level", "now ${fade}level -12"),
            said,
        )
    }

    @Test
    fun theFadesListsParsed() {
        assertEquals(mapOf("B2000001/pan" to -0.5, "eqB1Gain" to 3.0), parseMoveList("B2000001/pan:-0.5  eqB1Gain:3 broken nothing:x"))
        assertTrue(parseMoveList(null).isEmpty())
        assertEquals("/godot/cue/F/moves/video/hue", fadeMoveAddress("F", "video/hue"))
    }

    @Test
    fun aFadesInspection_itsSections_andNoLevelOrDcaRow() {
        val inspection = readInspection(mirror, RAIN_DOWN, tables)!!
        assertNotNull(inspection.fade)
        assertEquals(listOf("preWait", "postWait", "enabled", "flagged", "notes"), inspection.lines.map { it.editable.row })
        assertNull(readInspection(mirror, THUNDER_AND_RAIN, tables)!!.fade)
    }

    @Test
    fun aSectionEnlarged_keptWhileTheCuePickedHasIt() {
        val media = readInspection(mirror, THUNDER_AND_RAIN, tables)
        val fadeInspection = readInspection(mirror, RAIN_DOWN, tables)
        val memo = readInspection(mirror, ShowFixture.INTERVAL, tables)
        assertEquals(listOf(SECTION_SENDS, SECTION_EQ, SECTION_DCA), enlargeableSections(media))
        assertEquals(listOf(FADE_CURVE, "fade.sends", "fade.eq", "fade.dyn", "fade.fx"), enlargeableSections(fadeInspection))
        assertEquals(SECTION_EQ, keptEnlarged(SECTION_EQ, media))
        assertNull("a memo has no EQ: closed", keptEnlarged(SECTION_EQ, memo))
        assertNull("a fade's EQ is not a cue's", keptEnlarged(SECTION_EQ, fadeInspection))
        assertEquals("fade.eq", keptEnlarged(fadeSectionKey(FadeSection.EQ), fadeInspection))
        assertNull(keptEnlarged(null, media))
    }

    @Test
    fun aFadesOwnRows_areWritableRowsOfGoDots() {
        val rows = Editables.writableRows(tables)
        for (row in Editables.FADE_ROWS) assertTrue(row, "fade" to row in rows)
    }
}
