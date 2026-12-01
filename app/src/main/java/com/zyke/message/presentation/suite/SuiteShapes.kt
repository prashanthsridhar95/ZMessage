package com.zyke.message.presentation.suite

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

private const val STEPS = 72
private const val EXPONENT = 3.5

/**
 * The signature shape of the suite: a superellipse (exponent 3.5), rounder than a rounded square and squarer than a circle,
 * so an avatar, a keypad key and a date badge read as one family. It stretches to any rectangle.
 */
object PebbleShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(pebblePath(size))
}

/** The pebble as a path inside [size], for drawing (illustrations) as well as clipping. */
fun pebblePath(size: Size): Path {
    val halfWidth = size.width / 2f
    val halfHeight = size.height / 2f
    val power = 2.0 / EXPONENT
    return Path().apply {
        for (step in 0 until STEPS) {
            val angle = 2.0 * PI * step / STEPS
            val c = cos(angle)
            val s = sin(angle)
            val x = halfWidth + halfWidth * (sign(c) * abs(c).pow(power)).toFloat()
            val y = halfHeight + halfHeight * (sign(s) * abs(s).pow(power)).toFloat()
            if (step == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}
