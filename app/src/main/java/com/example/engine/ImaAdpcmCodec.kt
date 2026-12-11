package com.example.engine

import android.util.Base64
import kotlin.math.sqrt

/**
 * Stateless-per-frame 4-bit IMA-ADPCM voice codec (8kHz mono PCM16 <-> Base64 ADPCM).
 * Each encoded packet begins with a 4-byte state header (predictor + stepIndex) so
 * packets remain cleanly decodable over real-time Firestore streams without drift.
 */
object ImaAdpcmCodec {

    private val INDEX_TABLE = intArrayOf(
        -1, -1, -1, -1, 2, 4, 6, 8,
        -1, -1, -1, -1, 2, 4, 6, 8
    )

    private val STEP_TABLE = intArrayOf(
        7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31,
        34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143,
        157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658,
        724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024,
        3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899,
        15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767
    )

    fun computeNormalizedRms(pcm: ShortArray, length: Int = pcm.size): Float {
        if (length <= 0) return 0f
        var sumSq = 0.0
        for (i in 0 until length) {
            val s = pcm[i].toDouble() / 32768.0
            sumSq += s * s
        }
        val rms = sqrt(sumSq / length)
        // Amplify slightly for clearer visual speech meter (0..1)
        return (rms * 3.5).coerceIn(0.0, 1.0).toFloat()
    }

    fun encodeToBase64(pcm: ShortArray, length: Int = pcm.size): String {
        if (length <= 0) return ""
        val nibbleCount = length - 1
        val outBytes = ByteArray(4 + (nibbleCount + 1) / 2)

        var predictor = pcm[0].toInt()
        var index = 0

        // 4-byte header: initial predictor (16-bit LE), step index, reserved
        outBytes[0] = (predictor and 0xFF).toByte()
        outBytes[1] = ((predictor shr 8) and 0xFF).toByte()
        outBytes[2] = index.toByte()
        outBytes[3] = (length and 0xFF).toByte()

        var outPos = 4
        var highNibble = false
        var currentByte = 0

        for (i in 1 until length) {
            val sample = pcm[i].toInt()
            var diff = sample - predictor
            val sign = if (diff < 0) {
                diff = -diff
                8
            } else 0

            val step = STEP_TABLE[index]
            var delta = 0
            var vpdiff = step shr 3

            if (diff >= step) {
                delta = delta or 4
                diff -= step
                vpdiff += step
            }
            val step2 = step shr 1
            if (diff >= step2) {
                delta = delta or 2
                diff -= step2
                vpdiff += step2
            }
            val step4 = step shr 2
            if (diff >= step4) {
                delta = delta or 1
                vpdiff += step4
            }

            predictor = if (sign != 0) predictor - vpdiff else predictor + vpdiff
            predictor = predictor.coerceIn(-32768, 32767)

            val code = delta or sign
            index = (index + INDEX_TABLE[code]).coerceIn(0, 88)

            if (!highNibble) {
                currentByte = code and 0x0F
                highNibble = true
            } else {
                currentByte = currentByte or ((code and 0x0F) shl 4)
                outBytes[outPos++] = currentByte.toByte()
                highNibble = false
                currentByte = 0
            }
        }
        if (highNibble && outPos < outBytes.size) {
            outBytes[outPos] = currentByte.toByte()
        }

        return Base64.encodeToString(outBytes, Base64.NO_WRAP)
    }

    fun decodeFromBase64(encoded: String): ShortArray {
        val bytes = try {
            Base64.decode(encoded, Base64.DEFAULT)
        } catch (_: Exception) {
            return ShortArray(0)
        }
        if (bytes.size < 5) return ShortArray(0)

        var predictor = (bytes[0].toInt() and 0xFF) or (bytes[1].toInt() shl 8)
        var index = (bytes[2].toInt() and 0xFF).coerceIn(0, 88)
        val payloadBytes = bytes.size - 4
        val out = ShortArray(1 + payloadBytes * 2)
        out[0] = predictor.toShort()

        var outIdx = 1
        for (i in 4 until bytes.size) {
            val b = bytes[i].toInt() and 0xFF
            for (shift in intArrayOf(0, 4)) {
                val code = (b shr shift) and 0x0F
                val step = STEP_TABLE[index]
                var vpdiff = step shr 3
                if ((code and 4) != 0) vpdiff += step
                if ((code and 2) != 0) vpdiff += step shr 1
                if ((code and 1) != 0) vpdiff += step shr 2

                predictor = if ((code and 8) != 0) predictor - vpdiff else predictor + vpdiff
                predictor = predictor.coerceIn(-32768, 32767)
                index = (index + INDEX_TABLE[code]).coerceIn(0, 88)

                if (outIdx < out.size) {
                    out[outIdx++] = predictor.toShort()
                }
            }
        }
        return out
    }
}
