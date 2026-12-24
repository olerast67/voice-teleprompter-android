package com.olerast.suflyor.speech

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * Streaming sample rate conversion with a windowed sinc filter: sherpa-onnx converts the microphone's 44.1 or 48 kHz
 * by itself, tinyasr takes only 16 kHz. Keeps its state between chunks, so their borders are inaudible.
 */
internal class Resampler(val from: Int, to: Int) {
    private val up: Int
    private val down: Int
    private val half: Int

    /** One set of filter weights per position of an output sample between two input samples. */
    private val phases: Array<FloatArray>
    private var buffer: FloatArray

    /** Input index (in [buffer]) and phase of the next output sample. */
    private var at: Int
    private var phase = 0

    init {
        var a = from
        var b = to
        while (b != 0) a = b.also { b = a % b }
        up = to / a
        down = from / a
        // The filter cuts just below half of the lower rate.
        val cutoff = 0.92 * minOf(1.0, to.toDouble() / from)
        half = ceil(ZEROS / cutoff).toInt()
        phases = Array(up) { p ->
            val weights = DoubleArray(2 * half) { k ->
                val x = (k - half + 1) - p.toDouble() / up
                val sinc = if (x == 0.0) 1.0 else sin(PI * cutoff * x) / (PI * cutoff * x)
                sinc * (0.5 + 0.5 * cos(PI * x / half))
            }
            val sum = weights.sum()
            FloatArray(weights.size) { (weights[it] / sum).toFloat() }
        }
        buffer = FloatArray(half)
        at = half
    }

    fun process(input: FloatArray): FloatArray {
        val data = buffer + input
        val out = FloatArray(((data.size.toLong() * up) / down + 1).toInt())
        var n = 0
        while (at + half < data.size) {
            val weights = phases[phase]
            var sum = 0f
            val start = at - half + 1
            for (k in weights.indices) sum += weights[k] * data[start + k]
            out[n++] = sum
            phase += down
            at += phase / up
            phase %= up
        }
        val keep = (at - half + 1).coerceIn(0, data.size)
        buffer = data.copyOfRange(keep, data.size)
        at -= keep
        return out.copyOf(n)
    }

    private companion object {
        const val ZEROS = 12
    }
}
