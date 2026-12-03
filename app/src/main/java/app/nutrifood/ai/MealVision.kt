package app.nutrifood.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** Nombre à virgule sur 16 bits (IEEE 754 « half ») → Float. */
fun halfToFloat(h: Int): Float {
    val sign = if (h and 0x8000 != 0) -1f else 1f
    val exp = (h shr 10) and 0x1F
    val frac = h and 0x3FF
    return sign * when (exp) {
        0 -> frac / 1024f * 6.1035156e-5f           // nombres très petits (sous-normaux)
        31 -> if (frac == 0) Float.POSITIVE_INFINITY else Float.NaN
        else -> (1f + frac / 1024f) * Math.scalb(1f, exp - 15)
    }
}

/**
 * Reconnaissance d'un plat en photo, sur le téléphone : la photo est comparée aux descriptions de
 * 1 100 aliments de la table Ciqual (MobileCLIP). Donne des suggestions ; l'utilisateur choisit.
 */
class MealVision(private val context: Context) {
    data class Guess(val code: String, val name: String, val score: Float)

    private val env = OrtEnvironment.getEnvironment()
    private var mapped: ByteBuffer? = null

    private val session: OrtSession by lazy {
        val buf = context.assets.openFd("models/clip_image.onnx").use { fd ->
            java.io.FileInputStream(fd.fileDescriptor).channel.use { ch -> ch.map(java.nio.channels.FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length) }
        }
        mapped = buf
        env.createSession(buf, OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        })
    }

    /** Vecteurs des aliments (float16) et leurs noms. */
    private val dishes: Pair<Array<FloatArray>, List<Pair<String, String>>> by lazy {
        val raw = context.assets.open("models/dishes.bin").use { it.readBytes() }
        val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        val n = bb.int; val d = bb.int
        val vecs = Array(n) { FloatArray(d) { halfToFloat(bb.short.toInt() and 0xFFFF) } }
        val names = context.assets.open("models/dishes.tsv").bufferedReader().readLines().filter { it.isNotBlank() }.map { l ->
            l.substringBefore('\t') to l.substringAfter('\t')
        }
        vecs to names
    }

    @Synchronized
    fun guess(src: Bitmap, top: Int = 8): List<Guess> {
        val e = embed(src)
        val (vecs, names) = dishes
        return vecs.indices.map { i -> var s = 0f; val v = vecs[i]; for (k in e.indices) s += e[k] * v[k]; i to s }
            .sortedByDescending { it.second }.take(top).map { (i, s) -> Guess(names[i].first, names[i].second, s) }
    }

    private fun embed(src: Bitmap): FloatArray {
        val size = 256
        val scale = size.toFloat() / minOf(src.width, src.height)
        val crop = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        Canvas(crop).drawBitmap(src, Matrix().apply {
            postScale(scale, scale)
            postTranslate((size - src.width * scale) / 2f, (size - src.height * scale) / 2f)
        }, Paint(Paint.FILTER_BITMAP_FLAG))
        val px = IntArray(size * size).also { crop.getPixels(it, 0, size, 0, 0, size, size) }
        crop.recycle()
        val plane = size * size
        val buf = ByteBuffer.allocateDirect(3 * plane * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (i in 0 until plane) {
            val p = px[i]
            buf.put(i, ((p shr 16) and 0xFF) / 255f)
            buf.put(plane + i, ((p shr 8) and 0xFF) / 255f)
            buf.put(2 * plane + i, (p and 0xFF) / 255f)
        }
        OnnxTensor.createTensor(env, buf, longArrayOf(1, 3, size.toLong(), size.toLong())).use { t ->
            session.run(mapOf("pixel_values" to t)).use { r ->
                @Suppress("UNCHECKED_CAST")
                val v = (r[0].value as Array<FloatArray>)[0]
                val n = sqrt(v.sumOf { (it * it).toDouble() }).toFloat().coerceAtLeast(1e-6f)
                return FloatArray(v.size) { v[it] / n }
            }
        }
    }
}
