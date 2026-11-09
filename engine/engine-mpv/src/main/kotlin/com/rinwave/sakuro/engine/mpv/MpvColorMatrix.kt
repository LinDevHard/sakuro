package com.rinwave.sakuro.engine.mpv

/** mpv's name for an untagged colour matrix in `video-dec-params/colormatrix`. */
private const val MPV_MATRIX_UNKNOWN = "auto"
private const val MPV_MATRIX_BT601 = "bt.601"
private const val MPV_MATRIX_BT709 = "bt.709"

/** The mpv video filter label used for the untagged-matrix override (see [untaggedMatrixFilter]). */
internal const val COLOR_MATRIX_FILTER_LABEL = "sakuro-colormatrix"

/**
 * YUV→RGB matrix to force for a stream whose matrix is untagged, or `null` to keep mpv's guess.
 *
 * Both engines must agree on untagged content. Media3 hands the frame to Android, which fills a
 * missing matrix by frame size (`ColorUtils::setDefaultCodecColorAspectsIfNeeded`): BT.601 only
 * up to 720×576 (either orientation), BT.709 above. mpv guesses BT.601 for anything narrower
 * than 1280 px and no taller than 576 px, so e.g. 854×480 comes out BT.601 in mpv and BT.709 in
 * Media3. This returns Android's choice whenever it differs from mpv's guess.
 *
 * Android also picks BT.2020 for untagged ≥4K frames; that case is left to mpv (BT.709) until
 * it is checked against the Media3 output.
 *
 * @param decoderMatrix `video-dec-params/colormatrix`: what the decoder and container signal,
 *   before mpv fills in guesses. Any value other than `auto` is a tag and is never overridden.
 * @param width coded frame width (`video-dec-params/w`).
 * @param height coded frame height (`video-dec-params/h`).
 */
internal fun untaggedMatrixOverride(decoderMatrix: String?, width: Int, height: Int): String? {
    if (decoderMatrix != MPV_MATRIX_UNKNOWN || width <= 0 || height <= 0) return null
    val android = androidDefaultMatrix(width, height)
    return android.takeIf { it != mpvGuessedMatrix(width, height) }
}

/** The `vf` entry that applies [untaggedMatrixOverride], or `null` when no override is needed. */
internal fun untaggedMatrixFilter(decoderMatrix: String?, width: Int, height: Int): String? =
    untaggedMatrixOverride(decoderMatrix, width, height)
        ?.let { "@$COLOR_MATRIX_FILTER_LABEL:format=colormatrix=$it" }

// Android: ColorUtils::setDefaultCodecColorAspectsIfNeeded (BT.2020 branch intentionally omitted).
private fun androidDefaultMatrix(width: Int, height: Int): String {
    val sd = (width <= SD_MAX_WIDTH && height <= PAL_MAX_HEIGHT) ||
        (height <= SD_MAX_WIDTH && width <= PAL_MAX_HEIGHT)
    return if (sd) MPV_MATRIX_BT601 else MPV_MATRIX_BT709
}

// mpv: mp_csp_guess_colorspace (video/csputils.c).
private fun mpvGuessedMatrix(width: Int, height: Int): String =
    if (width >= MPV_HD_MIN_WIDTH || height > PAL_MAX_HEIGHT) MPV_MATRIX_BT709 else MPV_MATRIX_BT601

private const val SD_MAX_WIDTH = 720
private const val PAL_MAX_HEIGHT = 576
private const val MPV_HD_MIN_WIDTH = 1280
