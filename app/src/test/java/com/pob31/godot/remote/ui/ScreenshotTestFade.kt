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

package com.pob31.godot.remote.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.pob31.godot.remote.link.LinkState
import com.pob31.godot.remote.localization.LocalLanguage
import com.pob31.godot.remote.localization.LocalizationManager
import com.pob31.godot.remote.model.CueTreeCache
import com.pob31.godot.remote.model.FadeAim
import com.pob31.godot.remote.model.FadeSection
import com.pob31.godot.remote.model.FadeSectionMemory
import com.pob31.godot.remote.model.Folds
import com.pob31.godot.remote.model.Mirror
import com.pob31.godot.remote.model.RecordingWrites
import com.pob31.godot.remote.model.ShowFixture
import com.pob31.godot.remote.model.ShowFixture.ACT_ONE
import com.pob31.godot.remote.model.ShowFixture.RAIN_DOWN
import com.pob31.godot.remote.model.ShowFixture.THUNDER_AND_RAIN
import com.pob31.godot.remote.model.givenDynamics
import com.pob31.godot.remote.model.put
import com.pob31.godot.remote.model.readCues
import com.pob31.godot.remote.model.readHeader
import com.pob31.godot.remote.ui.cues.CuesView
import com.pob31.godot.remote.ui.cues.InspectorView
import com.pob31.godot.remote.ui.theme.GodotColors
import com.pob31.godot.remote.ui.theme.GodotTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A FADE'S SECTIONS IN THE INSPECTOR (Go.dot's namespace draft §155) and A SECTION ENLARGED
 * (the author, 2026-11-29), drawn on the JVM into app/build/screenshots/: the fixture's fade
 * "Rain down" on "Thunder and rain", with sends, a place, EQ and dynamics moved; a fade on a
 * fill's colour; and the Lenovo's portrait inspector with its EQ enlarged under the header.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenshotTestFade {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val tables = ShowFixture.tables()

    private fun setUp(language: String = "en", content: @Composable () -> Unit) {
        LocalizationManager.loadLanguage(RuntimeEnvironment.getApplication(), language, remember = false)
        compose.setContent {
            CompositionLocalProvider(LocalLanguage provides language) {
                GodotTheme { Box(Modifier.fillMaxSize().background(GodotColors.ground)) { content() } }
            }
        }
        compose.waitForIdle()
    }

    private fun shoot(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/screenshots/$name.png").apply { parentFile?.mkdirs() }.outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun show(): Mirror = ShowFixture.mirror().givenDynamics(tables).apply {
        put("/godot/audio/status", "running")
        put("/godot/list/focus", ACT_ONE)
        val fade = "/godot/cue/$RAIN_DOWN/"
        put(fade + "sends", "B2000001:-6")
        put(fade + "places", "B2000001/balance:0.5")
        put("/godot/send/S1000001/placement", "stereo")
        put(fade + "eq", "eqB2Gain:6 eqB2Freq:800")
        put(fade + "dyn", "dynThreshold:-12")
    }

    private fun reading(mirror: Mirror, picked: String?) = readCues(mirror, null, picked, Folds(), CueTreeCache(), tables)

    @Test
    @Config(qualifiers = "w411dp-h2400dp-port-xhdpi")
    fun aFadeOnASound_itsSends() {
        FadeSectionMemory.SESSION.pick(FadeAim.SOUND, FadeSection.SENDS)
        setUp {
            InspectorView(reading(show(), RAIN_DOWN).inspection, RecordingWrites(), tables, Modifier.background(GodotColors.panelInspect), scroll = false)
        }
        shoot("fade-inspector-sends-phone")
    }

    @Test
    @Config(qualifiers = "w411dp-h2400dp-port-xhdpi")
    fun aFadeOnASound_itsEq_pickedOnTheBar_andATickWritesTheDoor() {
        FadeSectionMemory.SESSION.pick(FadeAim.SOUND, FadeSection.SENDS)
        val writes = RecordingWrites()
        setUp("fr") {
            InspectorView(reading(show(), RAIN_DOWN).inspection, writes, tables, Modifier.background(GodotColors.panelInspect), scroll = false)
        }
        compose.onNodeWithText("EQ · 2").performClick()
        shoot("fade-inspector-eq-phone-fr")
        compose.onNodeWithContentDescription("Retirer B2 gain").performClick()
        assertTrue(writes.log.toString(), "setNow /godot/cue/$RAIN_DOWN/moves/eq/eqB2Gain " in writes.log)
        FadeSectionMemory.SESSION.pick(FadeAim.SOUND, FadeSection.SENDS)
    }

    @Test
    @Config(qualifiers = "w411dp-h1600dp-port-xhdpi")
    fun aFadeOnAFill_itsColour() {
        FadeSectionMemory.SESSION.pick(FadeAim.PICTURE, FadeSection.GRADING)
        val mirror = show().apply {
            put("/godot/cue/$THUNDER_AND_RAIN/kind", "video")
            put("/godot/cue/$THUNDER_AND_RAIN/source", "fill")
            put("/godot/cue/$THUNDER_AND_RAIN/paint", "#2050A0")
            put("/godot/cue/$RAIN_DOWN/video", "paintRed:230 opacity:40")
        }
        setUp { InspectorView(reading(mirror, RAIN_DOWN).inspection, RecordingWrites(), tables, Modifier.background(GodotColors.panelInspect), scroll = false) }
        shoot("fade-inspector-colour-phone")
        FadeSectionMemory.SESSION.pick(FadeAim.PICTURE, FadeSection.GEOMETRY)
    }

    /** Its shapes and its law (Go.dot's namespace draft §158): a custom shape drawn, a parametric falling side, QLab's slider. */
    @Test
    @Config(qualifiers = "w411dp-h2400dp-port-xhdpi")
    fun aFadesShapes_drawn_theFallingSide_andTheLaw() {
        FadeSectionMemory.SESSION.pick(FadeAim.SOUND, FadeSection.SENDS)
        val mirror = show().apply {
            val fade = "/godot/cue/$RAIN_DOWN/"
            put(fade + "curve", "custom")
            put(fade + "curveShape", "0.5 0.8")
            put(fade + "fallCurve", "parametric")
            put(fade + "fallIntensity", 2.0)
            put(fade + "law", "slider")
        }
        val writes = RecordingWrites()
        setUp { InspectorView(reading(mirror, RAIN_DOWN).inspection, writes, tables, Modifier.background(GodotColors.panelInspect), scroll = false) }
        shoot("fade-inspector-shapes-phone")
        compose.onNodeWithText("Gain (QLab's Linear)").performClick()
        assertTrue(writes.log.toString(), "setNow /godot/cue/$RAIN_DOWN/law gain" in writes.log)
    }

    /** The Lenovo in portrait (1840 x 2944): the list beside the inspector, then the EQ enlarged over both, the header kept. */
    @Test
    @Config(qualifiers = "w920dp-h1472dp-port-xhdpi")
    fun aSectionEnlarged_fillsTheTab_underTheHeader_andCloses() {
        val mirror = show()
        setUp {
            Shell(
                null,
                header = { TransportHeaderView("Main FOH", LinkState.LIVE, readHeader(mirror), null, send = { true }, nowMs = { 0L }) },
                machinesTab = {},
                initialTab = RemoteTab.CUES,
                cuesTab = { CuesView(reading(mirror, THUNDER_AND_RAIN), LinkState.LIVE, RecordingWrites(), tables, THUNDER_AND_RAIN) },
            )
        }
        shoot("cues-tablet-portrait")
        compose.onAllNodesWithContentDescription("Enlarge")[1].performScrollTo().performClick()
        shoot("cues-tablet-portrait-eq-enlarged")
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitForIdle()
        assertTrue("back to the inspector", compose.onAllNodesWithContentDescription("Enlarge").fetchSemanticsNodes().size >= 3)
    }

    @Test
    @Config(qualifiers = "w920dp-h1472dp-port-xhdpi")
    fun aFadesSendsEnlarged() {
        FadeSectionMemory.SESSION.pick(FadeAim.SOUND, FadeSection.SENDS)
        val mirror = show()
        setUp { CuesView(reading(mirror, RAIN_DOWN), LinkState.LIVE, RecordingWrites(), tables, RAIN_DOWN) }
        compose.onAllNodesWithContentDescription("Enlarge")[1].performClick()
        shoot("fade-tablet-sends-enlarged")
    }
}
