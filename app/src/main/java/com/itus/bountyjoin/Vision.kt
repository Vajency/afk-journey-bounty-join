package com.itus.bountyjoin

import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc

/** One template result: score and the centre of the found image, in frame pixels. */
data class Hit(val score: Double, val cx: Int, val cy: Int, val w: Int, val h: Int)

/** OpenCV template matching, on grayscale frames. */
object Vision {

    fun full(frame: Mat): Rect = Rect(0, 0, frame.cols(), frame.rows())

    /** The Team Recruitment list area of the frame. */
    fun listArea(frame: Mat): Rect =
        rect(frame, Config.LIST_X0, Config.LIST_Y0, Config.LIST_X1, Config.LIST_Y1)

    /** A frame area from fractions of the frame size, clamped to the frame. */
    fun rect(frame: Mat, x0: Double, y0: Double, x1: Double, y1: Double): Rect {
        val w = frame.cols()
        val h = frame.rows()
        val left = (x0 * w).toInt().coerceIn(0, w - 2)
        val top = (y0 * h).toInt().coerceIn(0, h - 2)
        val right = (x1 * w).toInt().coerceIn(left + 1, w)
        val bottom = (y1 * h).toInt().coerceIn(top + 1, h)
        return Rect(left, top, right - left, bottom - top)
    }

    /** Best match of [tpl] inside [area], or null when the score is below [threshold]. */
    fun best(frame: Mat, area: Rect, tpl: Mat, threshold: Double): Hit? {
        if (area.width < tpl.cols() || area.height < tpl.rows()) return null
        val result = Mat()
        try {
            Imgproc.matchTemplate(frame.submat(area), tpl, result, Imgproc.TM_CCOEFF_NORMED)
            val mm = Core.minMaxLoc(result)
            val score = if (mm.maxVal.isNaN()) -1.0 else mm.maxVal
            if (score < threshold) return null
            return Hit(
                score,
                area.x + mm.maxLoc.x.toInt() + tpl.cols() / 2,
                area.y + mm.maxLoc.y.toInt() + tpl.rows() / 2,
                tpl.cols(),
                tpl.rows(),
            )
        } finally {
            result.release()
        }
    }

    /**
     * Every match of [tpl] inside [area] above [threshold], up to [limit] (several cards can show the same
     * tier). Each hit is erased before the next search, so two cards are found one after the other.
     */
    fun all(frame: Mat, area: Rect, tpl: Mat, threshold: Double, limit: Int): List<Hit> {
        val out = ArrayList<Hit>()
        if (area.width < tpl.cols() || area.height < tpl.rows()) return out
        val work = frame.submat(area).clone()
        try {
            repeat(limit) {
                val result = Mat()
                Imgproc.matchTemplate(work, tpl, result, Imgproc.TM_CCOEFF_NORMED)
                val mm = Core.minMaxLoc(result)
                result.release()
                if (mm.maxVal.isNaN() || mm.maxVal < threshold) return out
                val x = mm.maxLoc.x.toInt()
                val y = mm.maxLoc.y.toInt()
                out.add(
                    Hit(
                        mm.maxVal,
                        area.x + x + tpl.cols() / 2,
                        area.y + y + tpl.rows() / 2,
                        tpl.cols(),
                        tpl.rows(),
                    ),
                )
                // erase this card so the next round looks somewhere else
                val x0 = (x - tpl.cols() / 2).coerceAtLeast(0)
                val y0 = (y - tpl.rows() / 2).coerceAtLeast(0)
                val x1 = (x + tpl.cols() * 3 / 2).coerceAtMost(work.cols())
                val y1 = (y + tpl.rows() * 3 / 2).coerceAtMost(work.rows())
                if (x1 > x0 && y1 > y0) work.submat(Rect(x0, y0, x1 - x0, y1 - y0)).setTo(Scalar(-1.0))
            }
        } finally {
            work.release()
        }
        return out
    }

    /** A capture that is one flat colour is not the game (screen off, or a protected screen). */
    fun isBlank(frame: Mat): Boolean {
        if (frame.empty()) return true
        val mean = MatOfDouble()
        val std = MatOfDouble()
        try {
            Core.meanStdDev(frame, mean, std)
            val value = std.toArray().firstOrNull() ?: return true
            return value < 2.0
        } finally {
            mean.release()
            std.release()
        }
    }
}
