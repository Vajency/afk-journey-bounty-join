package com.itus.bountyjoin

import android.content.Context
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/**
 * Loads the small images from assets/templates.
 *
 * Each image is cut from a 2048 px wide screenshot, so it is kept at that size ("full") and also shrunk by
 * [Config.MATCH_SCALE] ("half") for the 1024 px wide frame. Grayscale, because the app compares shapes and
 * brightness, not colours.
 */
class Templates(private val context: Context) {

    private val labelsFull = HashMap<String, Mat>()
    private val labelsHalf = HashMap<String, Mat>()
    private var joinHalf: Mat? = null
    private var readyHalf: Mat? = null
    private val withImage = HashSet<String>()

    /** Widest and tallest tier label at full size; the window used to read a label is built from these. */
    var widestLabel = 0
        private set
    var tallestLabel = 0
        private set

    fun labelHalf(id: String): Mat? = labelsHalf[id]

    fun labelFull(id: String): Mat? = labelsFull[id]

    fun join(): Mat? = joinHalf

    fun ready(): Mat? = readyHalf

    /** Tier ids that have a working image. */
    fun available(): Set<String> = withImage

    fun load() {
        for (tier in Tiers.all) {
            val full = read(tier.templateFile) ?: continue
            widestLabel = maxOf(widestLabel, full.cols())
            tallestLabel = maxOf(tallestLabel, full.rows())
            labelsFull[tier.id] = full
            labelsHalf[tier.id] = shrink(full)
            withImage.add(tier.id)
        }
        joinHalf = read("btn_join.png")?.let { val small = shrink(it); it.release(); small }
        readyHalf = read("btn_ready.png")?.let { val small = shrink(it); it.release(); small }
    }

    private fun read(fileName: String): Mat? = try {
        val bytes = context.assets.open("templates/" + fileName).use { it.readBytes() }
        val buffer = MatOfByte(*bytes)
        val image = Imgcodecs.imdecode(buffer, Imgcodecs.IMREAD_GRAYSCALE)
        buffer.release()
        if (image.empty()) {
            image.release()
            null
        } else {
            image
        }
    } catch (e: Exception) {
        null
    }

    /** Copy of [image] at half size. The caller keeps (or releases) the original. */
    private fun shrink(image: Mat): Mat {
        val small = Mat()
        Imgproc.resize(image, small, Size(), Config.MATCH_SCALE, Config.MATCH_SCALE, Imgproc.INTER_AREA)
        return small
    }

    fun release() {
        for (image in labelsFull.values) image.release()
        for (image in labelsHalf.values) image.release()
        labelsFull.clear()
        labelsHalf.clear()
        withImage.clear()
        joinHalf?.release()
        readyHalf?.release()
        joinHalf = null
        readyHalf = null
    }
}
