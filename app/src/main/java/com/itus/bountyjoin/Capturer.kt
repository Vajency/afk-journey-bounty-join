package com.itus.bountyjoin

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.util.DisplayMetrics
import android.view.Display
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Grabs the screen through MediaProjection and keeps two grayscale pictures of the newest frame:
 *
 *  * [full] - resized to [Config.REF_WIDTH] (2048) px wide, the size the template images have.
 *    Reading the tier label here is the accurate part, because the label text is only ~30 px high.
 *  * [half] - resized to [Config.MATCH_WIDTH] (1024) px wide, the size templates are shrunk to.
 *    Used to look for things quickly (candidate pills, the Join button, the Ready button).
 *
 * Tap points are given in [half] pixels and mapped back to real screen pixels.
 */
class Capturer(private val context: Context, private val projection: MediaProjection) {

    private var screenWidth = 0
    private var screenHeight = 0
    private var dpi = 0
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null

    private var fullFrame: Mat? = null
    private var halfFrame: Mat? = null

    private fun realSize(): IntArray {
        val metrics = DisplayMetrics()
        val manager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val display = manager.getDisplay(Display.DEFAULT_DISPLAY)
        @Suppress("DEPRECATION")
        display.getRealMetrics(metrics)
        return intArrayOf(metrics.widthPixels, metrics.heightPixels, metrics.densityDpi)
    }

    /** Makes (or remakes, after a rotation) the virtual display that copies the screen. */
    private fun ensureSize() {
        val size = realSize()
        val w = size[0]
        val h = size[1]
        val d = size[2]
        if (w == screenWidth && h == screenHeight && reader != null) return
        screenWidth = w
        screenHeight = h
        dpi = d
        val fresh = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        val old = display
        if (old == null) {
            display = projection.createVirtualDisplay(
                "BountyJoin",
                w,
                h,
                d,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                fresh.surface,
                null,
                null,
            )
        } else {
            old.resize(w, h, d)
            old.surface = fresh.surface
        }
        reader?.close()
        reader = fresh
        fullFrame?.release()
        halfFrame?.release()
        fullFrame = null
        halfFrame = null
    }

    /** Takes the newest frame if the reader has one. */
    private fun pull() {
        val r = reader ?: return
        val image = try {
            r.acquireLatestImage()
        } catch (e: Exception) {
            null
        } ?: return
        try {
            val plane = image.planes[0]
            val rgba = Mat(image.height, image.width, CvType.CV_8UC4, plane.buffer, plane.rowStride.toLong())
            val copy = rgba.submat(0, image.height, 0, image.width).clone()
            rgba.release()
            val gray = Mat()
            Imgproc.cvtColor(copy, gray, Imgproc.COLOR_RGBA2GRAY)
            copy.release()

            fullFrame?.release()
            halfFrame?.release()
            fullFrame = resize(gray, Config.REF_WIDTH)
            halfFrame = resize(gray, Config.MATCH_WIDTH)
            gray.release()
        } finally {
            image.close()
        }
    }

    private fun resize(gray: Mat, width: Int): Mat {
        val height = Math.round(gray.rows().toDouble() * width / gray.cols()).toInt().coerceAtLeast(1)
        val out = Mat()
        val interpolation = if (gray.cols() > width) Imgproc.INTER_AREA else Imgproc.INTER_LINEAR
        Imgproc.resize(gray, out, Size(width.toDouble(), height.toDouble()), 0.0, 0.0, interpolation)
        return out
    }

    /** Waits up to 3 s for the very first frame, then returns the small one. */
    @Synchronized
    fun capture(): Mat {
        ensureSize()
        val deadline = System.currentTimeMillis() + 3000
        while (halfFrame == null) {
            pull()
            if (halfFrame != null) break
            if (System.currentTimeMillis() > deadline) {
                throw Stop("Screen capture gave no image. Start again and allow screen capture.")
            }
            try {
                Thread.sleep(20)
            } catch (e: InterruptedException) {
                throw Stop("Stopped.")
            }
        }
        pull()
        return halfFrame ?: throw Stop("Screen capture gave no image. Start again and allow screen capture.")
    }

    /** Small grayscale frame (MATCH_WIDTH wide), for quick matching and for tap points. */
    fun half(): Mat = halfFrame ?: throw Stop("No screen frame yet. Start again.")

    /** Full size grayscale frame (REF_WIDTH wide), for reading the tier labels. */
    fun full(): Mat = fullFrame ?: half()

    /** Small-frame pixel -> real screen pixel, for taps. */
    @Synchronized
    fun toScreen(x: Int, y: Int): IntArray {
        val frame = halfFrame
        if (frame == null || frame.cols() == 0 || frame.rows() == 0) return intArrayOf(x, y)
        val sx = screenWidth.toDouble() / frame.cols()
        val sy = screenHeight.toDouble() / frame.rows()
        return intArrayOf(
            (x * sx).toInt().coerceIn(0, maxOf(0, screenWidth - 1)),
            (y * sy).toInt().coerceIn(0, maxOf(0, screenHeight - 1)),
        )
    }

    fun release() {
        try {
            display?.release()
        } catch (e: Exception) {
        }
        try {
            reader?.close()
        } catch (e: Exception) {
        }
        try {
            projection.stop()
        } catch (e: Exception) {
        }
        display = null
        reader = null
        fullFrame?.release()
        halfFrame?.release()
        fullFrame = null
        halfFrame = null
    }
}
