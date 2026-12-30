package com.drdisagree.teledrive.core.faces

import java.util.concurrent.ConcurrentHashMap
import java.util.stream.IntStream
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Runs the two small networks that find and compare faces. A full runtime would add some 36 MB to the
 * app; these need only the few kinds of step below. Numbers stored as bytes are used as decimals.
 */
class TinyNet(private val file: OnnxFile) {

    private val lastUse = HashMap<String, Int>().apply {
        file.steps.forEachIndexed { index, step -> step.inputs.forEach { put(it, index) } }
        file.outputs.forEach { put(it, Int.MAX_VALUE) }
    }

    /** Numbers stored as bytes, as the decimals they stand for; each comes with its scale and its zero. */
    private val unpacked = ConcurrentHashMap<String, Tensor>()

    fun run(input: Tensor): Map<String, Tensor> {
        val values = HashMap<String, Tensor>()
        values[file.inputs.single()] = input
        file.steps.forEachIndexed { index, step ->
            fun get(at: Int) = step.inputs[at].let { values[it] ?: file.constants[it] ?: error("Missing $it") }
            fun packed(at: Int): Tensor {
                val name = step.inputs[at]
                return values[name] ?: unpacked.getOrPut(name) { decimals(file.constants.getValue(name), get(at + 1).data[0], get(at + 2).data[0]) }
            }

            fun maybe(at: Int) = step.inputs.getOrNull(at)?.takeIf { it.isNotEmpty() }?.let { get(at) }
            values[step.outputs[0]] = when (step.kind) {
                "Conv" -> conv(step, get(0), get(1), maybe(2)?.data)
                "QLinearConv" -> conv(step, get(0), packed(3), null)
                "BatchNormalization" -> normalize(get(0), get(1).data, get(2).data, get(3).data, get(4).data, step.decimal("epsilon", 1e-5f))
                "PRelu" -> leak(get(0), get(1).data)
                "Relu" -> each(get(0)) { if (it > 0f) it else 0f }
                "Sigmoid" -> each(get(0)) { 1f / (1f + exp(-it)) }
                "Add" -> both(get(0), get(1)) { a, b -> a + b }
                "Sub" -> both(get(0), get(1)) { a, b -> a - b }
                "Mul" -> both(get(0), get(1)) { a, b -> a * b }
                "QLinearMul" -> both(get(0), packed(3)) { a, b -> a * b }
                "QLinearAdd" -> both(get(0), packed(3)) { a, b -> a + b }
                "QuantizeLinear", "DequantizeLinear", "Dropout" -> get(0)
                "MaxPool" -> shrink(get(0))
                "Resize" -> grow(get(0))
                "Flatten" -> get(0).let { Tensor(intArrayOf(1, it.data.size), it.data) }
                "Gemm" -> matrix(get(0), get(1), maybe(2)?.data, turned = step.number("transB", 0) == 1)
                "QLinearMatMul" -> matrix(get(0), packed(3), null, turned = false)
                "Transpose" -> channelsLast(get(0), step.numbers("perm"))
                "Reshape" -> reshape(get(0), get(1).data)
                else -> error("Unknown step ${step.kind}")
            }
            step.inputs.forEach { if (lastUse[it] == index) values -= it }
        }
        return file.outputs.associateWith { values.getValue(it) }
    }

    private fun decimals(stored: Tensor, scale: Float, zero: Float) =
        Tensor(stored.shape, FloatArray(stored.data.size) { (stored.data[it] - zero) * scale })

    private inline fun each(x: Tensor, crossinline change: (Float) -> Float): Tensor {
        val result = FloatArray(x.data.size)
        for (i in result.indices) result[i] = change(x.data[i])
        return Tensor(x.shape, result)
    }

    private inline fun both(a: Tensor, b: Tensor, crossinline join: (Float, Float) -> Float): Tensor {
        if (b.data.size == 1) return b.data[0].let { value -> each(a) { join(it, value) } }
        require(a.data.size == b.data.size)
        return Tensor(a.shape, FloatArray(a.data.size) { join(a.data[it], b.data[it]) })
    }

    private fun conv(step: OnnxFile.Step, x: Tensor, weights: Tensor, bias: FloatArray?): Tensor {
        val (_, inside, height, width) = x.shape
        val (outside, perGroup, size, _) = weights.shape
        val stride = step.numbers("strides").firstOrNull() ?: 1
        val pad = step.numbers("pads").firstOrNull() ?: 0
        val groups = step.number("group", 1)
        val outHeight = (height + 2 * pad - size) / stride + 1
        val outWidth = (width + 2 * pad - size) / stride + 1
        val area = outHeight * outWidth
        val result = FloatArray(outside * area)
        val input = x.data
        val weight = weights.data
        val inArea = height * width
        val outPerGroup = outside / groups
        IntStream.range(0, outside).parallel().forEach { channel ->
            val to = channel * area
            bias?.let { result.fill(it[channel], to, to + area) }
            val first = channel / outPerGroup * perGroup
            if (size == 1 && stride == 1 && pad == 0) {
                points(input, first * inArea, inArea, weight, channel * perGroup, perGroup, result, to)
            } else {
                for (index in 0 until perGroup) {
                    window(
                        input, (first + index) * inArea, height, width, weight, (channel * perGroup + index) * size * size, size,
                        stride, pad, result, to, outHeight, outWidth
                    )
                }
            }
        }
        require(groups == 1 || inside % groups == 0)
        return Tensor(intArrayOf(1, outside, outHeight, outWidth), result)
    }

    /** Four layers at a time, which processors turn into few instructions. */
    private fun points(input: FloatArray, from: Int, area: Int, weight: FloatArray, w: Int, count: Int, result: FloatArray, to: Int) {
        var index = 0
        while (index + 4 <= count) {
            val a = weight[w + index]
            val b = weight[w + index + 1]
            val c = weight[w + index + 2]
            val d = weight[w + index + 3]
            val i0 = from + index * area
            val i1 = i0 + area
            val i2 = i1 + area
            val i3 = i2 + area
            for (k in 0 until area) {
                result[to + k] += a * input[i0 + k] + b * input[i1 + k] + c * input[i2 + k] + d * input[i3 + k]
            }
            index += 4
        }
        while (index < count) {
            val a = weight[w + index]
            val start = from + index * area
            for (k in 0 until area) result[to + k] += a * input[start + k]
            index++
        }
    }

    private fun window(
        input: FloatArray, from: Int, height: Int, width: Int, weight: FloatArray, w: Int, size: Int, stride: Int, pad: Int,
        result: FloatArray, to: Int, outHeight: Int, outWidth: Int
    ) {
        for (row in 0 until size) for (column in 0 until size) {
            val value = weight[w + row * size + column]
            if (value == 0f) continue
            // The part of the output whose window lies inside the input at this place.
            val left = if (column >= pad) 0 else (pad - column + stride - 1) / stride
            val right = minOf(outWidth, (width - 1 + pad - column) / stride + 1)
            for (y in 0 until outHeight) {
                val source = y * stride + row - pad
                if (source < 0 || source >= height) continue
                val start = from + source * width + column - pad
                val line = to + y * outWidth
                if (stride == 1) {
                    for (at in left until right) result[line + at] += value * input[start + at]
                } else {
                    for (at in left until right) result[line + at] += value * input[start + at * stride]
                }
            }
        }
    }

    private fun normalize(x: Tensor, scale: FloatArray, shift: FloatArray, mean: FloatArray, spread: FloatArray, small: Float): Tensor {
        val area = x.data.size / scale.size
        val result = FloatArray(x.data.size)
        for (channel in scale.indices) {
            val factor = scale[channel] / sqrt(spread[channel] + small)
            val add = shift[channel] - mean[channel] * factor
            for (i in channel * area until (channel + 1) * area) result[i] = x.data[i] * factor + add
        }
        return Tensor(x.shape, result)
    }

    private fun leak(x: Tensor, slope: FloatArray): Tensor {
        val area = x.data.size / slope.size
        val result = FloatArray(x.data.size)
        for (channel in slope.indices) for (i in channel * area until (channel + 1) * area) {
            val value = x.data[i]
            result[i] = if (value < 0f) value * slope[channel] else value
        }
        return Tensor(x.shape, result)
    }

    private fun shrink(x: Tensor): Tensor {
        val (_, channels, height, width) = x.shape
        val rows = height / 2
        val columns = width / 2
        val result = FloatArray(channels * rows * columns)
        for (channel in 0 until channels) for (y in 0 until rows) for (at in 0 until columns) {
            val i = channel * height * width + y * 2 * width + at * 2
            result[(channel * rows + y) * columns + at] =
                maxOf(maxOf(x.data[i], x.data[i + 1]), maxOf(x.data[i + width], x.data[i + width + 1]))
        }
        return Tensor(intArrayOf(1, channels, rows, columns), result)
    }

    private fun grow(x: Tensor): Tensor {
        val (_, channels, height, width) = x.shape
        val result = FloatArray(channels * height * 2 * width * 2)
        for (channel in 0 until channels) for (y in 0 until height * 2) for (at in 0 until width * 2) {
            result[(channel * height * 2 + y) * width * 2 + at] = x.data[(channel * height + y / 2) * width + at / 2]
        }
        return Tensor(intArrayOf(1, channels, height * 2, width * 2), result)
    }

    /** [turned] matrices hold one row per output, the others one row per input. */
    private fun matrix(x: Tensor, weights: Tensor, bias: FloatArray?, turned: Boolean): Tensor {
        val inside = x.data.size
        val outside = weights.data.size / inside
        val result = bias?.copyOf(outside) ?: FloatArray(outside)
        for (out in 0 until outside) {
            var sum = 0f
            for (i in 0 until inside) sum += x.data[i] * if (turned) weights.data[out * inside + i] else weights.data[i * outside + out]
            result[out] += sum
        }
        return Tensor(intArrayOf(1, outside), result)
    }

    private fun channelsLast(x: Tensor, order: List<Int>): Tensor {
        require(order == listOf(0, 2, 3, 1))
        val (_, channels, height, width) = x.shape
        val area = height * width
        val result = FloatArray(x.data.size)
        for (channel in 0 until channels) for (i in 0 until area) result[i * channels + channel] = x.data[channel * area + i]
        return Tensor(intArrayOf(1, height, width, channels), result)
    }

    /** The networks are trained on one size; for another the middle number follows from the rest. */
    private fun reshape(x: Tensor, wanted: FloatArray): Tensor {
        val last = wanted.last().toInt()
        return Tensor(intArrayOf(1, x.data.size / last, last), x.data)
    }
}
