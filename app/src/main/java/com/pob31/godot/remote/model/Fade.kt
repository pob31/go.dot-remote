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

import com.pob31.godot.remote.link.WireText

/*  WHAT A FADE MOVES, AS GO.DOT'S FOOT SHOWS IT (namespace draft §155, the author's
    sections; §26 the fade's mixer, §94 its picture, §113 a send's place, §141 the dynamics):
    one section at a time, each its target's panel with the fade's changes laid over it -
    on a sound (a media cue, a mic cue, an aux) Sends, EQ, Dyn and Plug-ins; on a video cue
    Geometry and, where the picture has one, Grading; on a DCA or a group its Level. Ported
    from the desktop's client/model FadeMix.cpp (`readFadeMix`, `fadeAimKind`,
    `fadeSectionCounts`), Eq.cpp `readFadeEq`, Dyn.cpp `readFadeDyn`, Fx.cpp `readFadeFx` and
    Picture.cpp `readFadePicture`.

    A FADE'S LISTS ARE PRESENCE: `sends`, `places`, `eq`, `dyn`, `fx` and `video` hold
    `key:value` pairs, and a key there is moved, one absent left where it stands (shown
    dimmed at the target's own value). Every one of them is written through THE DOOR: one
    entry at `/godot/cue/<fade>/moves/<entry>`, a number to move it there, empty text to
    take it out (engine cue/FadeMoveRows.cpp) - so the lists are rewritten by the document,
    with its lock, its undo and its coalescing. The fade's own level and speed are rows of
    their own with a switch each (`level` + `levelOn`, `rate` + `rateOn`). */

/** What a fade is aimed at, as its sections go: a sound, a picture, or a level alone (a DCA, a group, nothing yet). */
enum class FadeAim { SOUND, PICTURE, LEVEL }

/**
 * One section of a fade's foot. [subject] is the desktop's word for its panel, the key of
 * [fadeSectionCounts] - Sends and Level are both the fade's own mixer (`fade`).
 */
enum class FadeSection(val subject: String, val labelKey: String) {
    SENDS("fade", "cues.fade.section.sends"),
    EQ("eq", "cues.fade.section.eq"),
    DYN("dyn", "cues.fade.section.dyn"),
    FX("fx", "cues.fade.section.fx"),
    GEOMETRY("picture", "cues.fade.section.geometry"),
    GRADING("grade", "cues.fade.section.grading"),
    LEVEL("fade", "cues.fade.section.level"),
}

/** A section's button: how many things the fade moves in it, nought said as nothing. */
data class FadeSectionLine(val section: FadeSection, val count: Int)

/**
 * ONE THING A FADE MAY MOVE: where a value is written ([address]), the value drawn - the
 * fade's while [moved], else what it stays at, the target's own - and how its tick is
 * written: a door entry ([switchAddress] null) is ticked by writing the value drawn and
 * unticked by empty text; the level and the speed by their switch rows.
 */
data class FadeValue(
    val address: String,
    val value: Double,
    val moved: Boolean,
    val switchAddress: String? = null,
) {
    /** The write that ticks it ([on]) or unticks it. */
    fun tick(on: Boolean, decimals: Int = 4): Pair<String, String> =
        if (switchAddress != null) switchAddress to WireText.bool(on)
        else address to (if (on) WireText.number(value, decimals) else "")
}

/**
 * A MIX THE SHOW DECLARES, as the fade's mixer has a strip for it: a bus of kind mix or an
 * aux, its level and - where the target's send into it has a place (§113) - its lean (a pan
 * or a balance, [leanRow]) and a stereo send's width. A mix the target sends nothing into
 * stays at silence and has no place.
 */
data class FadeSend(
    val bus: String,
    val name: String,
    val level: FadeValue,
    val sends: Boolean,
    val on: Boolean,
    val leanRow: String?,
    val lean: FadeValue?,
    val width: FadeValue?,
)

/** A row the fade moves, said in a list with a × to take it out ([address] written empty). */
data class FadeMove(val entry: String, val address: String, val label: String, val valueText: String)

/** One of a plugin's parameters, by its catalogue name ([name] empty: say it by its number). */
data class FadeParam(val index: Int, val name: String, val value: FadeValue) {
    val knob: EqKnob get() = EqKnob(PLUGIN_VALUE.copy(row = "p$index", label = name, short = name), value.address, value.value, "", true, false)
}

/**
 * A plugin of the target's chain - or one the fade moves that the chain has not got
 * ([inChain] false), kept so its moves can be taken out: the values it moves, and the
 * parameters it could ([choices], those not moved yet).
 */
data class FadePlugin(
    val pluginId: String,
    val name: String,
    val inChain: Boolean,
    val moves: List<FadeParam>,
    val choices: List<FadeParam>,
)

/** One of a picture's numbers (§94, §155): its row, the bar's control (range, unit, places) and the value. */
data class FadeNumber(val row: String, val control: EqControl, val value: FadeValue) {
    val knob: EqKnob get() = EqKnob(control, value.address, value.value, "", true, false)
}

/** A fill's or a mask's colour, one thing however many of its channels the fade names (§155). */
data class FadePaint(val red: FadeNumber, val green: FadeNumber, val blue: FadeNumber) {
    val channels: List<FadeNumber> get() = listOf(red, green, blue)
    val moved: Boolean get() = channels.any { it.value.moved }

    /** Ticked, all three at the colour drawn; unticked, all three out. */
    fun ticks(on: Boolean): List<Pair<String, String>> = channels.map { it.value.tick(on, 0) }
}

data class FadeReading(
    val fadeId: String,
    val aim: FadeAim,
    /** The target's kind - media, mic, video, group... - `aux`, `dca`, or empty while it is aimed at nothing. */
    val targetKind: String,
    val targetName: String,
    /** The show is locked: a fade's rows are the show's, refused, greyed with the word. */
    val lockedOut: Boolean,
    val duration: FieldLine?,
    val curve: FieldLine?,
    val stopWhenDone: FieldLine?,
    /** Its shape's other rows (Go.dot's namespace draft §158): a parametric curve's intensity, a custom one's drawing. */
    val curveIntensity: FieldLine? = null,
    val curveShape: FieldLine? = null,
    /** What falls, `same` as what rises unless said, with its own intensity and drawing. */
    val fallCurve: FieldLine? = null,
    val fallIntensity: FieldLine? = null,
    val fallShape: FieldLine? = null,
    /** The law a level is straight in: `dB`, Go.dot's; `slider` or `gain`, QLab's. */
    val law: FieldLine? = null,
    /** A curve somebody drew (`points`): then [curve] is not read. */
    val drawnCurve: Boolean,
    val sections: List<FadeSectionLine>,
    val level: FadeValue?,
    val speed: FadeValue?,
    val sends: List<FadeSend>,
    val eq: EqReading?,
    val eqMoves: List<FadeMove>,
    val dyn: DynReading?,
    val dynMoves: List<FadeMove>,
    val plugins: List<FadePlugin>,
    val geometry: List<FadeNumber>,
    val grading: List<FadeNumber>,
    val paint: FadePaint?,
) {
    val aimed: Boolean get() = targetKind.isNotEmpty()
}

/**
 * A CUSTOM SHAPE'S POINTS (Go.dot's namespace draft §158) as the row writes them, "t v t v":
 * time and how far along, both 0..1, times not going back - or null for a list Go.dot would
 * refuse. The ends are the shape's own and are never written.
 */
object FadeShapePoints {
    fun read(text: String): List<Pair<Double, Double>>? {
        val numbers = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.map { it.toDoubleOrNull() ?: return null }
        if (numbers.size % 2 != 0) return null
        val out = ArrayList<Pair<Double, Double>>()
        for (k in numbers.indices step 2) {
            val t = numbers[k]
            val v = numbers[k + 1]
            if (t !in 0.0..1.0 || v !in 0.0..1.0 || (out.isNotEmpty() && t < out.last().first)) return null
            if (t > 0.0 && t < 1.0) out += t to v
        }
        return out
    }

    fun text(points: List<Pair<Double, Double>>): String =
        points.joinToString(" ") { (t, v) -> "${round4(t)} ${round4(v)}" }

    private fun round4(x: Double): String {
        val r = Math.round(x * 10000.0) / 10000.0
        return if (r == Math.floor(r)) r.toLong().toString() else r.toString()
    }
}

/** The door's address for one entry (`send/<bus>`, `place/<bus>/<row>`, `eq/<row>`, `dyn/<row>`, `fx/<plugin>/<n>`, `video/<row>`). */
fun fadeMoveAddress(fadeId: String, entry: String): String = "/godot/cue/$fadeId/moves/$entry"

/** A fade's list, `key:value` pairs space-separated, as a map; a pair that is not one is passed over. */
fun parseMoveList(text: String?): Map<String, Double> {
    val out = LinkedHashMap<String, Double>()
    for (pair in text?.split(' ') ?: emptyList()) {
        val colon = pair.lastIndexOf(':')
        if (colon <= 0) continue
        val value = pair.substring(colon + 1).toDoubleOrNull() ?: continue
        out[pair.substring(0, colon)] = value
    }
    return out
}

private fun words(text: String?): List<String> = text?.split(' ')?.filter { it.isNotEmpty() } ?: emptyList()

private fun isAux(mirror: Mirror, id: String) = id.isNotEmpty() && mirror.text("/godot/slot/$id/access") == "shared"

/** Where the target's own rows are: an aux's on its slot (§93), a cue's on the cue. */
private fun soundBase(mirror: Mirror, id: String) = if (isAux(mirror, id)) "/godot/slot/$id/" else "/godot/cue/$id/"

/**
 * What [fadeId] is aimed at (`fadeAimKind`): `dca`, `aux`, its target cue's kind, or empty
 * for none - or null when it is no fade.
 */
fun fadeAimKind(mirror: Mirror, fadeId: String): String? {
    val fade = "/godot/cue/$fadeId/"
    if (mirror.text(fade + "kind") != "fade") return null
    if (!mirror.text(fade + "dca").isNullOrEmpty()) return "dca"
    val aux = mirror.text(fade + "aux") ?: ""
    if (aux.isNotEmpty()) return if (isAux(mirror, aux)) "aux" else ""
    val target = mirror.text(fade + "target") ?: ""
    return if (target.isEmpty()) "" else mirror.text("/godot/cue/$target/kind") ?: ""
}

fun fadeAimOf(kind: String): FadeAim = when (kind) {
    "media", "mic", "aux" -> FadeAim.SOUND
    "video" -> FadeAim.PICTURE
    else -> FadeAim.LEVEL
}

/** A grade's number, or a colour's channel (Picture.cpp `isGradeRow`). */
fun isGradeRow(row: String): Boolean = row == "contrast" || row == "saturation" || row == "gamma" || row == "hue" || isPaintRow(row)

fun isPaintRow(row: String): Boolean = row == "paintRed" || row == "paintGreen" || row == "paintBlue"

/**
 * HOW MANY THINGS A FADE MOVES IN EACH SECTION, by the desktop's subjects (`fadeSectionCounts`):
 * on a picture its place (`picture`) and its grade (`grade`, a colour one thing); otherwise
 * the fade's own mixer (`fade`: the level and the speed by their switches, each send, each
 * place), its `eq`, `dyn` and `fx`. A section moving nothing is not in the map.
 */
fun fadeSectionCounts(mirror: Mirror, fadeId: String): Map<String, Int> {
    val fade = "/godot/cue/$fadeId/"
    val out = LinkedHashMap<String, Int>()
    val aim = fadeAimKind(mirror, fadeId) ?: return out
    fun add(word: String, count: Int) { if (count > 0) out[word] = (out[word] ?: 0) + count }
    fun listed(row: String) = parseMoveList(mirror.text(fade + row))
    if (aim == "video") {
        var place = 0
        var grade = 0
        var paint = false
        for (row in listed("video").keys) {
            when {
                isPaintRow(row) -> paint = true
                isGradeRow(row) -> grade++
                else -> place++
            }
        }
        add("picture", place)
        add("grade", grade + if (paint) 1 else 0)
        return out
    }
    add(
        "fade",
        (if (mirror.text(fade + "levelOn") != "false") 1 else 0) +
            (if (mirror.text(fade + "rateOn") == "true") 1 else 0) +
            listed("sends").size + listed("places").size,
    )
    add("eq", listed("eq").size)
    add("dyn", listed("dyn").size)
    add("fx", listed("fx").size)
    return out
}

/** The sections a fade of [aim] shows, in the desktop's order, the target's [source] deciding Grading. */
fun fadeSectionsFor(aim: FadeAim, source: String): List<FadeSection> = when (aim) {
    FadeAim.SOUND -> listOf(FadeSection.SENDS, FadeSection.EQ, FadeSection.DYN, FadeSection.FX)
    FadeAim.PICTURE ->
        if (source in GRADED || source in PAINTED) listOf(FadeSection.GEOMETRY, FadeSection.GRADING)
        else listOf(FadeSection.GEOMETRY)
    FadeAim.LEVEL -> listOf(FadeSection.LEVEL)
}

private val GRADED = setOf("picture", "movie", "capture")
private val PAINTED = setOf("fill", "mask")

/**
 * THE SECTION SHOWN, remembered by aim for the session as the desktop's foot does: the one
 * last picked for a fade aimed the same way when this fade offers it, else the first.
 */
class FadeSectionMemory {
    private val last = HashMap<FadeAim, FadeSection>()

    fun shown(aim: FadeAim, offered: List<FadeSection>): FadeSection? =
        last[aim]?.takeIf { it in offered } ?: offered.firstOrNull()

    fun pick(aim: FadeAim, section: FadeSection) {
        last[aim] = section
    }

    companion object {
        /** The tablet's, for as long as the app runs. */
        val SESSION = FadeSectionMemory()
    }
}

/** A plugin's value as the Plug-ins section bars it: 0..1, read in whole per cent. */
private val PLUGIN_VALUE = EqControl(
    row = "", label = "", short = "", law = EqLaw.LINEAR, min = 0.0, max = 1.0, colour = 2,
    switchRow = "", press = EqPress.NONE, shelf = "", unit = "%", decimals = 0, step = 0.01, scale = 100.0,
)

/**
 * A PICTURE'S NUMBERS A FADE MAY MOVE (`PictureReading::fadeRows`, the parameter table's
 * ranges and units): row, law, range, unit, places, grain, and where the row rests when the
 * cue does not say.
 */
private data class PictureRow(val row: String, val law: EqLaw, val min: Double, val max: Double, val unit: String, val decimals: Int, val step: Double, val rest: Double, val colour: Int)

private val PICTURE_ROWS = listOf(
    PictureRow("opacity", EqLaw.LINEAR, 0.0, 100.0, "%", 1, 0.1, 100.0, 0),
    PictureRow("scale", EqLaw.LINEAR, 0.0, 1000.0, "%", 1, 0.1, 100.0, 1),
    PictureRow("offsetX", EqLaw.LINEAR, -1000.0, 1000.0, "%", 1, 0.1, 0.0, 2),
    PictureRow("offsetY", EqLaw.LINEAR, -1000.0, 1000.0, "%", 1, 0.1, 0.0, 2),
    PictureRow("rotation", EqLaw.LINEAR, -3600.0, 3600.0, "°", 1, 0.1, 0.0, 3),
    PictureRow("rate", EqLaw.LINEAR, -20.0, 20.0, "×", 2, 0.01, 1.0, 4),
    PictureRow("blur", EqLaw.LINEAR, 0.0, 500.0, "px", 1, 0.1, 20.0, 4),
    PictureRow("contrast", EqLaw.LINEAR, 0.0, 400.0, "%", 1, 0.1, 100.0, 1),
    PictureRow("saturation", EqLaw.LINEAR, 0.0, 400.0, "%", 1, 0.1, 100.0, 2),
    PictureRow("gamma", EqLaw.LOG, 0.1, 10.0, "", 2, 0.01, 1.0, 3),
    PictureRow("hue", EqLaw.LINEAR, -180.0, 180.0, "°", 1, 0.1, 0.0, 4),
    PictureRow("paintRed", EqLaw.LINEAR, 0.0, 255.0, "", 0, 1.0, 0.0, 0),
    PictureRow("paintGreen", EqLaw.LINEAR, 0.0, 255.0, "", 0, 1.0, 0.0, 3),
    PictureRow("paintBlue", EqLaw.LINEAR, 0.0, 255.0, "", 0, 1.0, 0.0, 4),
).associateBy { it.row }

/** The rows a fade moves on a picture of [source], in the panel's order (`fadeRows`). */
fun pictureFadeRows(source: String): List<String> {
    val out = arrayListOf("opacity")
    val blurred = source == "blur"
    if (!blurred) out += listOf("scale", "offsetX", "offsetY", "rotation")
    if (source == "movie") out += "rate"
    if (blurred) out += "blur"
    if (source in GRADED) out += listOf("contrast", "saturation", "gamma", "hue")
    if (source in PAINTED) out += listOf("paintRed", "paintGreen", "paintBlue")
    return out
}

/** The words a picture's row is said in. */
fun pictureRowKey(row: String): String = "cues.fade.picture.$row"

/** A `#RRGGBB` colour's channel ([shift] 16 red, 8 green, 0 blue); black when it is no colour. */
private fun channelOf(paint: String?, shift: Int): Double {
    if (paint == null || paint.length != 7 || paint[0] != '#') return 0.0
    val rgb = paint.substring(1).toLongOrNull(16) ?: return 0.0
    return ((rgb shr shift) and 0xff).toDouble()
}

/**
 * THE MIXES THE SHOW DECLARES, as the fade's mixer has a strip for each (Sends.cpp
 * `readSendsMany`): each bus of kind mix in its channels' order, then each aux in the rack's.
 */
private fun showMixes(mirror: Mirror): List<Pair<String, String>> {
    val out = ArrayList<Pair<String, String>>()
    for (id in mirror.ids("bus").sortedBy { mirror.value("/godot/bus/$it/firstChannel")?.asLong() ?: 0L }) {
        if (mirror.text("/godot/bus/$id/kind") != "mix") continue
        out += id to (mirror.text("/godot/bus/$id/name")?.takeIf { it.isNotEmpty() } ?: id)
    }
    val slots = words(mirror.text("/godot/slot/order")).ifEmpty { mirror.ids("slot") }
    var channels = 0
    for (id in slots) {
        val slot = "/godot/slot/$id/"
        if (mirror.text(slot + "kind") != "rackChannel") continue
        channels++
        if (mirror.text(slot + "access") != "shared") continue
        out += id to (mirror.text(slot + "name")?.takeIf { it.isNotEmpty() } ?: "Aux $channels")
    }
    return out
}

/** The target's sends by the mix they go into. */
private fun sendsByBus(mirror: Mirror, targetId: String): Map<String, String> {
    val out = HashMap<String, String>()
    for (id in mirror.ids("send")) {
        if (mirror.text("/godot/send/$id/cue") != targetId) continue
        val bus = mirror.text("/godot/send/$id/bus") ?: continue
        out[bus] = id
    }
    return out
}

/**
 * THE TARGET'S CHAIN, by plugin (Fx.cpp `readChain`): a media cue's own inserts by their
 * place in its chain (`fx/index`), a mic cue's rack channel's plugins, an aux's own; and the
 * insert the target has for each, where it has one, whose `p<n>` is what a value stays at.
 */
private fun chainOf(mirror: Mirror, targetId: String, targetKind: String): Pair<List<String>, Map<String, String>> {
    val inserts = HashMap<String, Pair<String, Long>>()   // plugin -> (fx id, index)
    for (id in mirror.ids("fx")) {
        val base = "/godot/fx/$id/"
        if (mirror.text(base + "cue") != targetId) continue
        val plugin = mirror.text(base + "plugin")?.takeIf { it.isNotEmpty() } ?: continue
        inserts[plugin] = id to (mirror.value(base + "index")?.asLong() ?: 0L)
    }
    val order = when (targetKind) {
        "aux" -> words(mirror.text("/godot/slot/$targetId/plugins"))
        "mic" -> mirror.text("/godot/cue/$targetId/channel")?.takeIf { it.isNotEmpty() }
            ?.let { words(mirror.text("/godot/slot/$it/plugins")) } ?: emptyList()
        "media" -> inserts.entries.sortedWith(compareBy({ it.value.second }, { it.key })).map { it.key }
        else -> emptyList()
    }
    return order to inserts.mapValues { it.value.first }
}

private fun fieldOf(mirror: Mirror, address: String, locked: Boolean): FieldLine? {
    val node = mirror[address] ?: return null
    val range = node.range.firstOrNull()
    return FieldLine(
        address = address,
        value = node.value,
        unit = node.unit,
        min = range?.min,
        max = range?.max,
        choices = range?.vals ?: emptyList(),
        writable = node.access == ACCESS_UNKNOWN || node.writable,
        lockedOut = locked,
    )
}

/** A fade's whole reading for the inspector, or null when [fadeId] is no fade. */
fun readFade(mirror: Mirror, fadeId: String, tables: SurfaceTables): FadeReading? {
    val kind = fadeAimKind(mirror, fadeId) ?: return null
    val fade = "/godot/cue/$fadeId/"
    val locked = mirror.value("/godot/document/locked")?.asBoolean() == true
    val aim = fadeAimOf(kind)
    fun number(address: String, otherwise: Double) = mirror.value(address)?.asDouble() ?: otherwise

    val dcaId = mirror.text(fade + "dca") ?: ""
    val auxId = mirror.text(fade + "aux") ?: ""
    val targetId = when (kind) {
        "dca" -> dcaId
        "aux" -> auxId
        else -> mirror.text(fade + "target") ?: ""
    }
    val targetBase = when (kind) {
        "dca" -> "/godot/dca/$dcaId/"
        "" -> ""
        else -> soundBase(mirror, targetId)
    }
    val targetName = when (kind) {
        "" -> ""
        "dca", "aux" -> mirror.text(targetBase + "name")?.takeIf { it.isNotEmpty() } ?: targetId
        else -> cueLine(mirror, targetId).let { line -> listOf(line.number, line.name).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { targetId } }
    }
    val source = if (kind == "video") mirror.text(targetBase + "source") ?: "" else ""

    val counts = fadeSectionCounts(mirror, fadeId)
    val sections = fadeSectionsFor(aim, source).map { FadeSectionLine(it, counts[it.subject] ?: 0) }

    // The fade's own level - the target's, a group's trim, an aux's, a DCA's trim - never a picture's (§36.5).
    val levelOn = mirror.text(fade + "levelOn") != "false"
    val level = if (aim == FadeAim.PICTURE) null else FadeValue(
        address = fade + "level",
        value = if (levelOn) number(fade + "level", -120.0)
                else if (kind == "dca") number(targetBase + "trim", 0.0)
                else if (kind.isEmpty()) number(fade + "level", -120.0)
                else number(targetBase + "level", 0.0),
        moved = levelOn,
        switchAddress = fade + "levelOn",
    )
    // The speed, which only a file has (§22.6, EC).
    val rateOn = mirror.text(fade + "rateOn") == "true"
    val speed = if (kind != "media") null else FadeValue(
        address = fade + "rate",
        value = if (rateOn) number(fade + "rate", 1.0) else number(targetBase + "rate", 1.0),
        moved = rateOn,
        switchAddress = fade + "rateOn",
    )

    // A strip for every mix the show declares (PB), and its place where the target's send has one (§113, BCK).
    val sends = ArrayList<FadeSend>()
    if (aim == FadeAim.SOUND) {
        val moved = parseMoveList(mirror.text(fade + "sends"))
        val places = parseMoveList(mirror.text(fade + "places"))
        val byBus = sendsByBus(mirror, targetId)
        for ((bus, name) in showMixes(mirror)) {
            val send = byBus[bus]?.let { "/godot/send/$it/" }
            val placement = send?.let { mirror.text(it + "placement") }?.takeIf { it.isNotEmpty() } ?: SendLine.PLACE_NONE
            val leanRow = when (placement) {
                SendLine.PLACE_PAN -> "pan"
                SendLine.PLACE_STEREO, SendLine.PLACE_FOLD -> "balance"
                else -> null
            }
            fun place(row: String, otherwise: Double): FadeValue {
                val key = "$bus/$row"
                val at = places[key]
                return FadeValue(fadeMoveAddress(fadeId, "place/$key"), at ?: send?.let { number(it + row, otherwise) } ?: otherwise, at != null)
            }
            val levelMoved = moved[bus]
            sends += FadeSend(
                bus = bus,
                name = name,
                level = FadeValue(
                    fadeMoveAddress(fadeId, "send/$bus"),
                    levelMoved ?: send?.let { number(it + "level", -120.0) } ?: tables.fader.silenceDb,
                    levelMoved != null,
                ),
                sends = send != null,
                on = send == null || mirror.value(send + "on")?.asBoolean() != false,
                leanRow = leanRow,
                lean = leanRow?.let { place(it, 0.0) },
                width = if (placement == SendLine.PLACE_STEREO) place("width", 1.0) else null,
            )
        }
    }

    // The target's EQ and dynamics, the fade's numbers laid over them; the switches the target's, shown as they stand.
    fun switchesOf(rows: List<String>) = rows.mapNotNull { row ->
        mirror[targetBase + row]?.let { EqSwitch(row, targetBase + row, it.value?.asBoolean() == true, false) }
    }
    fun knobsOver(controls: List<EqControl>, listRow: String, entry: String, bandOn: Map<String, Boolean>): Pair<List<EqKnob>, List<FadeMove>> {
        val moves = parseMoveList(mirror.text(fade + listRow))
        val knobs = controls.mapNotNull { control ->
            val node = mirror[targetBase + control.row] ?: return@mapNotNull null
            val shape = control.law == EqLaw.SHAPE
            EqKnob(
                control = control,
                address = if (shape) targetBase + control.row else fadeMoveAddress(fadeId, "$entry/${control.row}"),
                value = (if (shape) null else moves[control.row]) ?: node.value?.asDouble() ?: control.min,
                shape = if (shape) node.text?.takeIf { it.isNotEmpty() } ?: "peak" else "",
                bandOn = bandOn[control.switchRow] ?: true,
                live = false,
            )
        }
        val listed = controls.mapNotNull { control ->
            val value = moves[control.row] ?: return@mapNotNull null
            FadeMove("$entry/${control.row}", fadeMoveAddress(fadeId, "$entry/${control.row}"), control.label, EqLaws.valueText(control.law, value))
        }
        return knobs to listed
    }

    var eq: EqReading? = null
    var eqMoves = emptyList<FadeMove>()
    var dyn: DynReading? = null
    var dynMoves = emptyList<FadeMove>()
    val plugins = ArrayList<FadePlugin>()
    if (aim == FadeAim.SOUND) {
        if (mirror[targetBase + "eqOn"] != null) {
            val on = switchesOf(listOf("eqOn")).firstOrNull()
            val switches = switchesOf(Editables.EQ_SWITCHES.drop(1))
            val (knobs, moves) = knobsOver(tables.eqControls, "eq", "eq", switches.associate { it.row to it.on })
            eq = EqReading(on, switches, knobs)
            eqMoves = moves
        }
        if (mirror[targetBase + "dynOn"] != null) {
            val switches = switchesOf(Editables.DYN_SWITCHES)
            val (knobs, moves) = knobsOver(tables.dynControls, "dyn", "dyn", switches.associate { it.row to it.on })
            dyn = DynReading(
                eq = EqReading(switches.firstOrNull { it.row == "dynOn" }, switches, knobs),
                keyAddress = targetBase + Editables.DYN_KEY,
                key = mirror.text(targetBase + Editables.DYN_KEY) ?: "",
                keyLive = false,
                keyChoices = keyChoices(mirror, targetId),
            )
            dynMoves = moves
        }

        // Each plugin of the target's chain, then any the fade moves that the chain has not got.
        val moved = parseMoveList(mirror.text(fade + "fx"))
        val movedByPlugin = LinkedHashMap<String, MutableMap<Int, Double>>()
        for ((key, value) in moved) {
            val slash = key.lastIndexOf('/')
            if (slash <= 0) continue
            val index = key.substring(slash + 1).toIntOrNull() ?: continue
            movedByPlugin.getOrPut(key.substring(0, slash)) { java.util.TreeMap() }[index] = value
        }
        val (chain, inserts) = chainOf(mirror, targetId, kind)
        for (pluginId in chain + movedByPlugin.keys.filter { it !in chain }) {
            val base = "/godot/plugin/$pluginId/"
            val count = mirror.value(base + "paramCount")?.asLong()?.toInt() ?: 0
            val mine = movedByPlugin[pluginId] ?: emptyMap()
            fun stays(index: Int): Double =
                inserts[pluginId]?.let { mirror.value("/godot/fx/$it/p$index")?.asDouble() }
                    ?: mirror.value(base + "param/$index/default")?.asDouble() ?: 0.0
            fun param(index: Int, value: Double, moved: Boolean) = FadeParam(
                index,
                mirror.text(base + "param/$index/name") ?: "",
                FadeValue(fadeMoveAddress(fadeId, "fx/$pluginId/$index"), value, moved),
            )
            plugins += FadePlugin(
                pluginId = pluginId,
                name = mirror.text(base + "name")?.takeIf { it.isNotEmpty() } ?: pluginId,
                inChain = pluginId in chain,
                moves = mine.map { (index, value) -> param(index, value, true) },
                choices = (0 until count).filter { it !in mine }.map { param(it, stays(it), false) },
            )
        }
    }

    // A picture's numbers, the fade's pairs over the target's (`readFadePicture`).
    val geometry = ArrayList<FadeNumber>()
    val grading = ArrayList<FadeNumber>()
    var paint: FadePaint? = null
    if (aim == FadeAim.PICTURE) {
        val pairs = parseMoveList(mirror.text(fade + "video"))
        val colour = mirror.text(targetBase + "paint")
        val paints = HashMap<String, FadeNumber>()
        for (row in pictureFadeRows(source)) {
            val spec = PICTURE_ROWS.getValue(row)
            val control = EqControl(
                row = row, label = row, short = row, law = spec.law, min = spec.min, max = spec.max, colour = spec.colour,
                switchRow = "", press = EqPress.NONE, shelf = "", unit = spec.unit, decimals = spec.decimals, step = spec.step,
            )
            val at = pairs[row]
            val stays = when (row) {
                "paintRed" -> channelOf(colour, 16)
                "paintGreen" -> channelOf(colour, 8)
                "paintBlue" -> channelOf(colour, 0)
                else -> number(targetBase + row, spec.rest)
            }
            val line = FadeNumber(row, control, FadeValue(fadeMoveAddress(fadeId, "video/$row"), at ?: stays, at != null))
            when {
                isPaintRow(row) -> paints[row] = line
                isGradeRow(row) -> grading += line
                else -> geometry += line
            }
        }
        if (paints.size == 3) paint = FadePaint(paints.getValue("paintRed"), paints.getValue("paintGreen"), paints.getValue("paintBlue"))
    }

    return FadeReading(
        fadeId = fadeId,
        aim = aim,
        targetKind = kind,
        targetName = targetName,
        lockedOut = locked,
        duration = fieldOf(mirror, fade + "duration", locked),
        curve = fieldOf(mirror, fade + "curve", locked),
        stopWhenDone = fieldOf(mirror, fade + "stopWhenDone", locked),
        curveIntensity = fieldOf(mirror, fade + "curveIntensity", locked),
        curveShape = fieldOf(mirror, fade + "curveShape", locked),
        fallCurve = fieldOf(mirror, fade + "fallCurve", locked),
        fallIntensity = fieldOf(mirror, fade + "fallIntensity", locked),
        fallShape = fieldOf(mirror, fade + "fallShape", locked),
        law = fieldOf(mirror, fade + "law", locked),
        drawnCurve = !mirror.text(fade + "points").isNullOrBlank(),
        sections = sections,
        level = level,
        speed = speed,
        sends = sends,
        eq = eq,
        eqMoves = eqMoves,
        dyn = dyn,
        dynMoves = dynMoves,
        plugins = plugins,
        geometry = geometry,
        grading = grading,
        paint = paint,
    )
}

/** Several ticks as one gesture, one undo step (`node.setMany`, namespace draft §30.11); one as itself. */
fun ticksSent(ticks: List<Pair<String, String>>): Sent = Sent("node.setMany", ticks.flatMap { listOf(it.first, it.second) })

fun sendTicks(writes: TabWrites, ticks: List<Pair<String, String>>) {
    when (ticks.size) {
        0 -> Unit
        1 -> writes.setNow(ticks[0].first, ticks[0].second)
        else -> writes.send(ticksSent(ticks))
    }
}

/**
 * WRITES THAT TICK BEFORE THEY MOVE: the first touch or value aimed at one of [addresses]
 * sends [ticks] first - the level's and the speed's switch on, a colour's three channels
 * where it stands - so moving a control that stays is what makes it move (§26).
 */
class TickingWrites(
    private val inner: TabWrites,
    private val addresses: Set<String>,
    private val ticks: List<Pair<String, String>>,
) : TabWrites {
    private var ticked = ticks.isEmpty()

    private fun tickFor(address: String) {
        if (ticked || address !in addresses) return
        ticked = true
        sendTicks(inner, ticks)
    }

    override fun send(sent: Sent) = inner.send(sent)
    override fun set(address: String, text: String) { tickFor(address); inner.set(address, text) }
    override fun setNow(address: String, text: String): Boolean { tickFor(address); return inner.setNow(address, text) }
    override fun touch(address: String): Boolean { tickFor(address); return inner.touch(address) }
    override fun release(address: String) = inner.release(address)
}
