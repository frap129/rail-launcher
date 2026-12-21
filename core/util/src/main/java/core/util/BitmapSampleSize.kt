package core.util

/**
 * The power-of-two sample size that brings [width] x [height] down towards [targetWidth] x
 * [targetHeight]. The size doubles while the decoded dimensions still cover a target: with
 * [mustFitBothDimensions], both dimensions stay at or above their target; otherwise either
 * dimension does. Returns 1 when either target is not positive.
 */
fun bitmapSampleSize(width: Int, height: Int, targetWidth: Int, targetHeight: Int, mustFitBothDimensions: Boolean): Int {
    if (targetWidth <= 0 || targetHeight <= 0) return 1
    var sampleSize: Int = 1
    while (true) {
        val nextSize: Int = sampleSize * 2
        val widthFits: Boolean = width / nextSize >= targetWidth
        val heightFits: Boolean = height / nextSize >= targetHeight
        val shouldDouble: Boolean = if (mustFitBothDimensions) widthFits && heightFits else widthFits || heightFits
        if (!shouldDouble) return sampleSize
        sampleSize = nextSize
    }
}
