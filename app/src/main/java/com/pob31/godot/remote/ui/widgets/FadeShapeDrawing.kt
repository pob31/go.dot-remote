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

package com.pob31.godot.remote.ui.widgets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pob31.godot.remote.model.FadeShapePoints
import com.pob31.godot.remote.ui.theme.GodotColors

/**
 * A FADE'S CUSTOM SHAPE, DRAWN (Go.dot's namespace draft §158), as the desktop's: the time
 * across, how far along up - or, for the falling shape, from the top-left down, as QLab
 * draws its second curve. The ends are the shape's; a tap adds a point, a drag moves the
 * nearest between its neighbours, a double tap takes one off - and the row is written when
 * the finger lifts, one write a gesture.
 */
@Composable
fun FadeShapeDrawing(
    text: String,
    falling: Boolean,
    enabled: Boolean,
    description: String,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var points by remember(text) { mutableStateOf(FadeShapePoints.read(text) ?: emptyList()) }
    var dragging by remember { mutableIntStateOf(-1) }
    val reach = 28f

    fun toScreen(t: Double, v: Double, width: Float, height: Float, pad: Float): Offset {
        val level = if (falling) 1.0 - v else v
        return Offset(pad + t.toFloat() * (width - 2 * pad), height - pad - level.toFloat() * (height - 2 * pad))
    }

    fun fromScreen(at: Offset, width: Float, height: Float, pad: Float): Pair<Double, Double> {
        val t = ((at.x - pad) / (width - 2 * pad)).toDouble().coerceIn(0.001, 0.999)
        val level = ((height - pad - at.y) / (height - 2 * pad)).toDouble().coerceIn(0.0, 1.0)
        return t to (if (falling) 1.0 - level else level)
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(150.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .background(GodotColors.panelIn, RoundedCornerShape(6.dp))
            .semantics { contentDescription = description }
            .pointerInput(enabled, falling) {
                if (!enabled) return@pointerInput
                val pad = 12f
                detectTapGestures(
                    onTap = { at ->
                        val w = size.width.toFloat(); val h = size.height.toFloat()
                        if (points.none { toScreen(it.first, it.second, w, h, pad).minus(at).getDistance() <= reach }) {
                            points = (points + fromScreen(at, w, h, pad)).sortedBy { it.first }
                            onSend(FadeShapePoints.text(points))
                        }
                    },
                    onDoubleTap = { at ->
                        val w = size.width.toFloat(); val h = size.height.toFloat()
                        val hit = points.indexOfFirst { toScreen(it.first, it.second, w, h, pad).minus(at).getDistance() <= reach }
                        if (hit >= 0) {
                            points = points.filterIndexed { k, _ -> k != hit }
                            onSend(FadeShapePoints.text(points))
                        }
                    },
                )
            }
            .pointerInput(enabled, falling) {
                if (!enabled) return@pointerInput
                val pad = 12f
                detectDragGestures(
                    onDragStart = { at ->
                        val w = size.width.toFloat(); val h = size.height.toFloat()
                        dragging = points.indexOfFirst { toScreen(it.first, it.second, w, h, pad).minus(at).getDistance() <= reach }
                    },
                    onDragEnd = {
                        if (dragging >= 0) onSend(FadeShapePoints.text(points))
                        dragging = -1
                    },
                    onDragCancel = { dragging = -1 },
                ) { change, _ ->
                    val k = dragging
                    if (k < 0) return@detectDragGestures
                    val w = size.width.toFloat(); val h = size.height.toFloat()
                    val (t, v) = fromScreen(change.position, w, h, pad)
                    // Between its neighbours in time, so the drawing reads in the order it was drawn.
                    val lowest = if (k == 0) 0.001 else points[k - 1].first + 0.001
                    val highest = if (k + 1 >= points.size) 0.999 else points[k + 1].first - 0.001
                    points = points.toMutableList().also { it[k] = t.coerceIn(lowest, maxOf(lowest, highest)) to v }
                    change.consume()
                }
            }
    ) {
        val pad = 12f
        val w = size.width; val h = size.height
        val rule = GodotColors.rule
        drawRect(rule, topLeft = Offset(pad, pad), size = androidx.compose.ui.geometry.Size(w - 2 * pad, h - 2 * pad), style = Stroke(1f))
        drawLine(rule, Offset(pad, h / 2), Offset(w - pad, h / 2), 0.5f)
        drawLine(rule, Offset(w / 2, pad), Offset(w / 2, h - pad), 0.5f)

        val line = Path().apply {
            val start = toScreen(0.0, 0.0, w, h, pad)
            moveTo(start.x, start.y)
            for ((t, v) in points) toScreen(t, v, w, h, pad).let { lineTo(it.x, it.y) }
            toScreen(1.0, 1.0, w, h, pad).let { lineTo(it.x, it.y) }
        }
        drawPath(line, GodotColors.fade, style = Stroke(5f))
        for ((t, v) in points) drawCircle(GodotColors.ink, radius = 9f, center = toScreen(t, v, w, h, pad))
    }
}
