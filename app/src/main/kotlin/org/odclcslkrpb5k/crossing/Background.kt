package org.odclcslkrpb5k.crossing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import kotlin.random.Random
import org.odclcslkrpb5k.crossing.core.Board
import org.odclcslkrpb5k.crossing.core.Ground
import org.odclcslkrpb5k.crossing.core.Land
import org.odclcslkrpb5k.crossing.core.Level

/**
 * A crossing's rows drawn once into a bitmap the size of the board, [cell] pixels a cell, so each
 * frame only copies it, in its land's colors: grass, snow or sand with specks; roads, sled runs or
 * wet sand with marks; streams, icy rivers or the sea with ripples; ice with shine; and the goal as
 * a rainbow band. The decoration comes from the crossing's number, so it always looks the same.
 */
object Background {
    fun draw(level: Level, cell: Int): Bitmap {
        val bitmap = createBitmap(Board.COLS * cell, Board.ROWS * cell)
        val rows =
            Rows(
                Canvas(bitmap),
                Paint(),
                Random(level.number),
                cell.toFloat(),
                bitmap.width.toFloat(),
                Palette.of(level.land),
            )
        level.lanes.forEachIndexed { row, lane ->
            val top = row * cell.toFloat()
            when (lane.ground) {
                Ground.GOAL -> rows.goal(top)
                Ground.GRASS -> rows.grass(top)
                Ground.ROAD -> rows.road(top)
                Ground.STREAM -> rows.stream(top)
                Ground.ICE -> rows.ice(top)
            }
        }
        return bitmap
    }

    private class Rows(
        val canvas: Canvas,
        val paint: Paint,
        val random: Random,
        val cell: Float,
        val width: Float,
        val colors: Palette,
    ) {
        fun goal(top: Float) {
            val band = cell / RAINBOW.size
            RAINBOW.forEachIndexed { i, color ->
                paint.color = color
                canvas.drawRect(0f, top + i * band, width, top + (i + 1) * band, paint)
            }
        }

        fun grass(top: Float) {
            fill(top, colors.ground)
            paint.color = colors.speck
            val size = cell / TUFT_SIZE
            repeat(Board.COLS * TUFTS_PER_CELL) {
                val x = random.nextFloat() * width
                val y = top + random.nextFloat() * (cell - size)
                canvas.drawRect(x, y, x + size, y + size, paint)
            }
        }

        fun road(top: Float) {
            fill(top, colors.road)
            paint.color = colors.dash
            val y = top + cell / 2f
            for (col in 0 until Board.COLS) {
                val x = col * cell + cell / DASH_INSET
                canvas.drawRect(
                    x,
                    y - cell / DASH_THICK,
                    x + cell / 2f,
                    y + cell / DASH_THICK,
                    paint,
                )
            }
        }

        fun stream(top: Float) {
            fill(top, colors.water)
            paint.color = colors.ripple
            repeat(Board.COLS * RIPPLES_PER_CELL) {
                val x = random.nextFloat() * width
                val y = top + random.nextFloat() * cell
                canvas.drawRect(x, y, x + cell / RIPPLE_LONG, y + cell / RIPPLE_THICK, paint)
            }
        }

        /** Pale ice with diagonal glints: slippery to look at. */
        fun ice(top: Float) {
            fill(top, ICE)
            paint.color = GLINT
            val size = cell / GLINT_SIZE
            repeat(Board.COLS * GLINTS_PER_CELL) {
                val x = random.nextFloat() * width
                val y = top + random.nextFloat() * (cell - size * GLINT_STEPS)
                for (i in 0 until GLINT_STEPS) canvas.drawRect(
                    x + i * size,
                    y + i * size,
                    x + (i + 1) * size,
                    y + (i + 1) * size,
                    paint,
                )
            }
        }

        private fun fill(top: Float, color: Int) {
            paint.color = color
            canvas.drawRect(0f, top, width, top + cell, paint)
        }
    }

    private val RAINBOW =
        listOf(
            0xFFE53935.toInt(),
            0xFFFF8F00.toInt(),
            0xFFFDD835.toInt(),
            0xFF43A047.toInt(),
            0xFF1E88E5.toInt(),
            0xFF7A4BE0.toInt(),
        )
    private const val ICE = 0xFFD6F0FA.toInt()
    private const val GLINT = 0xFFFFFFFF.toInt()
    private const val GLINT_SIZE = 16f
    private const val GLINTS_PER_CELL = 1
    private const val GLINT_STEPS = 3
    private const val TUFTS_PER_CELL = 3
    private const val TUFT_SIZE = 12f
    private const val DASH_INSET = 4f
    private const val DASH_THICK = 24f
    private const val RIPPLES_PER_CELL = 2
    private const val RIPPLE_LONG = 3f
    private const val RIPPLE_THICK = 20f
}

/** A land's colors: its safe ground and specks, its road and marks, its water and ripples. */
class Palette(
    val ground: Int,
    val speck: Int,
    val road: Int,
    val dash: Int,
    val water: Int,
    val ripple: Int,
) {
    companion object {
        fun of(land: Land): Palette =
            when (land) {
                Land.MEADOW -> MEADOW
                Land.SNOW -> SNOW
                Land.BEACH -> BEACH
            }

        private val MEADOW =
            Palette(
                ground = 0xFF8BC34A.toInt(),
                speck = 0xFF689F38.toInt(),
                road = 0xFFBCAAA4.toInt(),
                dash = 0xFFFFFFFF.toInt(),
                water = 0xFF4FC3F7.toInt(),
                ripple = 0xFFB3E5FC.toInt(),
            )
        private val SNOW =
            Palette(
                ground = 0xFFF5F9FC.toInt(),
                speck = 0xFFCFD8DC.toInt(),
                road = 0xFFB0BEC5.toInt(),
                dash = 0xFFECEFF1.toInt(),
                water = 0xFF0277BD.toInt(),
                ripple = 0xFF4FC3F7.toInt(),
            )
        private val BEACH =
            Palette(
                ground = 0xFFFFE0B2.toInt(),
                speck = 0xFFFFCC80.toInt(),
                road = 0xFFD7B98E.toInt(),
                dash = 0xFFC8A472.toInt(),
                water = 0xFF26A69A.toInt(),
                ripple = 0xFFB2DFDB.toInt(),
            )
    }
}
