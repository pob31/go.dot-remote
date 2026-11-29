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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pob31.godot.remote.localization.loc
import com.pob31.godot.remote.ui.theme.GodotColors
import com.pob31.godot.remote.ui.theme.GodotMetrics

/** Which section is enlarged (null: none) and how to enlarge or close one. */
data class EnlargeState(val enlarged: String?, val onChange: (String?) -> Unit)

/** The tab's enlarge state, or null where sections cannot be enlarged (a test, a sheet that has no room). */
val LocalEnlarge = compositionLocalOf<EnlargeState?> { null }

/** A section drawn enlarged: its graphs and faders larger. */
val LocalBig = compositionLocalOf { false }

@Composable
fun eqGraphHeight(): Dp = if (LocalBig.current) 620.dp else 220.dp

@Composable
fun dynGraphHeight(): Dp = if (LocalBig.current) 420.dp else 200.dp

/**
 * THE BUTTON IN A SECTION'S HEADING: "Enlarge" with four corners pointing out, or - on the
 * section enlarged - "Close" with a cross. Words beside the mark, never a colour alone.
 */
@Composable
fun EnlargeButton(key: String) {
    val state = LocalEnlarge.current ?: return
    val open = state.enlarged == key
    val words = loc(if (open) "cues.enlarge.close" else "cues.enlarge.open")
    Row(
        Modifier
            .heightIn(min = GodotMetrics.touch)
            .background(GodotColors.panelHigh, RoundedCornerShape(6.dp))
            .border(1.dp, GodotColors.rule, RoundedCornerShape(6.dp))
            .semantics { contentDescription = words }
            .clickable(role = Role.Button) { state.onChange(if (open) null else key) }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(18.dp)) {
            val w = size.width
            val stroke = 2.dp.toPx()
            val ink = GodotColors.ink
            if (open) {
                drawLine(ink, Offset(w * 0.15f, w * 0.15f), Offset(w * 0.85f, w * 0.85f), stroke, StrokeCap.Round)
                drawLine(ink, Offset(w * 0.85f, w * 0.15f), Offset(w * 0.15f, w * 0.85f), stroke, StrokeCap.Round)
            } else {
                val arm = w * 0.35f
                for ((x, y) in listOf(0f to 0f, w to 0f, 0f to w, w to w)) {
                    val dx = if (x == 0f) arm else -arm
                    val dy = if (y == 0f) arm else -arm
                    drawLine(ink, Offset(x, y), Offset(x + dx, y), stroke, StrokeCap.Round)
                    drawLine(ink, Offset(x, y), Offset(x, y + dy), stroke, StrokeCap.Round)
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(words, color = GodotColors.ink)
    }
}
