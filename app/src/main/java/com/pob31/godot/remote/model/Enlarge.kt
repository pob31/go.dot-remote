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

/*  A SECTION OF THE INSPECTOR ENLARGED TO FILL THE TAB (the author, 2026-11-29: "a full
    screen enlarge button per section and a close button once the section is enlarged. This
    could help have a larger Eq panel, sends and so on. This for fades and regular cues").
    Each section has a key; the tab keeps the one enlarged, and lets it go when the cue
    picked next has no section of that key. */

const val SECTION_SENDS = "sends"
const val SECTION_EQ = "eq"
const val SECTION_DYN = "dyn"
const val SECTION_DCA = "dca"
const val SECTION_CHANNELS = "channels"

/** A fade's sections' keys start so; its curve (duration, shape) is one of them. */
const val FADE_KEY = "fade."
const val FADE_CURVE = "fade.curve"

fun fadeSectionKey(section: FadeSection): String = FADE_KEY + section.name.lowercase()

/** The section of the inspector [line] is drawn in, or null for a row drawn on its own. */
fun sectionKeyOf(line: InspectorLine): String? = when (line) {
    is InspectorLine.Sends -> SECTION_SENDS
    is InspectorLine.Eq -> SECTION_EQ
    is InspectorLine.Dyn -> SECTION_DYN
    is InspectorLine.Dca -> SECTION_DCA
    is InspectorLine.Channels -> SECTION_CHANNELS
    else -> null
}

/** Every section [inspection] has that may be enlarged, in the order it draws them. */
fun enlargeableSections(inspection: Inspection?): List<String> {
    if (inspection == null) return emptyList()
    val out = ArrayList<String>()
    inspection.fade?.let { fade ->
        out += FADE_CURVE
        fade.sections.forEach { out += fadeSectionKey(it.section) }
    }
    inspection.lines.mapNotNullTo(out) { sectionKeyOf(it) }
    return out
}

/** What stays enlarged when the inspection is [inspection]: [enlarged] while it has that section, else nothing. */
fun keptEnlarged(enlarged: String?, inspection: Inspection?): String? =
    enlarged?.takeIf { it in enlargeableSections(inspection) }
