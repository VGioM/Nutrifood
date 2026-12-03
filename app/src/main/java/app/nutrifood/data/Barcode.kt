package app.nutrifood.data

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer

/**
 * Lecture d'un code-barres alimentaire (EAN-13, EAN-8, UPC) dans l'image de la caméra (plan Y,
 * en niveaux de gris). L'image du capteur est souvent tournée d'un quart de tour par rapport à
 * l'écran : on la remet droite, puis on essaie aussi tournée (code tenu verticalement).
 */
class BarcodeDecoder {
    private val reader = MultiFormatReader().apply {
        setHints(mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E),
            DecodeHintType.TRY_HARDER to true,
        ))
    }

    // Tampons réutilisés d'une image à l'autre (pas de nouvelle allocation à chaque image de la caméra)
    private var bufA = ByteArray(0)
    private var bufB = ByteArray(0)

    /** [y] : plan de luminance ([rowStride] octets par ligne) ; [rotation] : degrés pour la remettre droite (0, 90, 180, 270). */
    fun decode(y: ByteArray, width: Int, height: Int, rowStride: Int, rotation: Int): String? {
        val n = width * height
        if (bufA.size != n) { bufA = ByteArray(n); bufB = ByteArray(n) }
        val packed = if (rowStride == width && y.size >= n) y else { pack(y, width, height, rowStride, bufA); bufA }
        val upright = if (rotation % 360 == 0) packed else rotate(packed, width, height, rotation, if (packed === bufA) bufB else bufA)
        val (w, h) = if (rotation % 180 == 0) width to height else height to width
        tryDecode(upright, w, h)?.let { return it }
        // Code tenu dans l'autre sens
        val side = rotate(upright, w, h, 90, if (upright === bufA) bufB else bufA)
        return tryDecode(side, h, w)
    }

    private fun tryDecode(lum: ByteArray, w: Int, h: Int): String? = try {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(PlanarYUVLuminanceSource(lum, w, h, 0, 0, w, h, false)))).text
            ?.takeIf { Levels.validBarcode(it) }
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
    }

    companion object {
        /** Lignes collées les unes aux autres (sans les octets de remplissage en fin de ligne). */
        fun pack(y: ByteArray, width: Int, height: Int, rowStride: Int, out: ByteArray = ByteArray(width * height)): ByteArray {
            for (r in 0 until height) {
                val n = minOf(width, y.size - r * rowStride).coerceAtLeast(0)
                System.arraycopy(y, r * rowStride, out, r * width, n)
            }
            return out
        }

        /** Rotation de l'image dans le sens des aiguilles d'une montre, écrite dans [d]. */
        fun rotate(src: ByteArray, w: Int, h: Int, degrees: Int, d: ByteArray = ByteArray(w * h)): ByteArray {
            when (((degrees % 360) + 360) % 360) {
                90 -> for (y in 0 until h) for (x in 0 until w) d[x * h + (h - 1 - y)] = src[y * w + x]
                180 -> for (i in 0 until w * h) d[w * h - 1 - i] = src[i]
                270 -> for (y in 0 until h) for (x in 0 until w) d[(w - 1 - x) * h + y] = src[y * w + x]
                else -> System.arraycopy(src, 0, d, 0, w * h)
            }
            return d
        }
    }
}
