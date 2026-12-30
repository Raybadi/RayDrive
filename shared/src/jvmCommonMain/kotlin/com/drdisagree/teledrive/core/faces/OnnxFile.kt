package com.drdisagree.teledrive.core.faces


/** A stored network: its steps in order and the numbers they were trained to. */
class OnnxFile(val steps: List<Step>, val constants: Map<String, Tensor>, val inputs: List<String>, val outputs: List<String>) {

    class Step(val kind: String, val inputs: List<String>, val outputs: List<String>, private val options: Map<String, Any>) {

        fun number(name: String, default: Int): Int = (options[name] as? Long)?.toInt() ?: default

        fun decimal(name: String, default: Float): Float = options[name] as? Float ?: default

        fun numbers(name: String): List<Int> = (options[name] as? List<*>)?.map { (it as Long).toInt() }.orEmpty()
    }

    companion object {

        /** Reads only what a network needs to run; the rest of the format is passed over. */
        fun read(bytes: ByteArray): OnnxFile {
            val steps = mutableListOf<Step>()
            val constants = HashMap<String, Tensor>()
            val inputs = mutableListOf<String>()
            val outputs = mutableListOf<String>()
            Fields(bytes).each { field, _, message ->
                if (field == GRAPH) message!!.each { part, _, inner ->
                    when (part) {
                        1 -> steps += step(inner!!)
                        5 -> tensor(inner!!).let { (name, tensor) -> constants[name] = tensor }
                        11 -> name(inner!!)?.let { inputs += it }
                        12 -> name(inner!!)?.let { outputs += it }
                    }
                }
            }
            require(steps.isNotEmpty()) { "Not a network" }
            return OnnxFile(steps, constants, inputs - constants.keys, outputs)
        }

        private fun name(fields: Fields): String? {
            var found: String? = null
            fields.each { field, _, inner -> if (field == 1) found = inner!!.text() }
            return found
        }

        private fun step(fields: Fields): Step {
            var kind = ""
            val inputs = mutableListOf<String>()
            val outputs = mutableListOf<String>()
            val options = HashMap<String, Any>()
            fields.each { field, _, inner ->
                when (field) {
                    1 -> inputs += inner!!.text()
                    2 -> outputs += inner!!.text()
                    4 -> kind = inner!!.text()
                    5 -> option(inner!!)?.let { (name, value) -> options[name] = value }
                }
            }
            return Step(kind, inputs, outputs, options)
        }

        private fun option(fields: Fields): Pair<String, Any>? {
            var name = ""
            var value: Any? = null
            val many = mutableListOf<Long>()
            fields.each { field, number, inner ->
                when (field) {
                    1 -> name = inner!!.text()
                    2 -> value = Float.fromBits(number.toInt())
                    3 -> value = number
                    8 -> if (inner == null) many += number else inner.numbers(many)
                }
            }
            return (value ?: many.takeIf { it.isNotEmpty() })?.let { name to it }
        }

        private fun tensor(fields: Fields): Pair<String, Tensor> {
            val shape = mutableListOf<Long>()
            var type = 0
            var name = ""
            var raw: Fields? = null
            val floats = mutableListOf<Float>()
            val whole = mutableListOf<Long>()
            fields.each { field, number, inner ->
                when (field) {
                    1 -> if (inner == null) shape += number else inner.numbers(shape)
                    2 -> type = number.toInt()
                    4 -> if (inner == null) floats += Float.fromBits(number.toInt()) else inner.floats(floats)
                    5, 7 -> if (inner == null) whole += number else inner.numbers(whole)
                    8 -> name = inner!!.text()
                    9 -> raw = inner
                }
            }
            val size = shape.fold(1L) { all, one -> all * one }.toInt()
            val data = raw?.values(type, size) ?: if (type == FLOAT) floats.toFloatArray() else FloatArray(whole.size) { whole[it].toFloat() }
            require(data.size == size) { "Broken numbers in $name" }
            return name to Tensor(IntArray(shape.size) { shape[it].toInt() }, data)
        }

        private const val GRAPH = 7
        internal const val FLOAT = 1
        internal const val UINT8 = 2
        internal const val INT8 = 3
        internal const val INT32 = 6
        internal const val INT64 = 7
    }

    /** The bytes between two marks of a protocol buffer. */
    private class Fields(private val bytes: ByteArray, private var at: Int = 0, private val end: Int = bytes.size) {

        fun each(use: (field: Int, number: Long, inner: Fields?) -> Unit) {
            while (at < end) {
                val key = varint()
                val field = (key ushr 3).toInt()
                when ((key and 7).toInt()) {
                    0 -> use(field, varint(), null)
                    1 -> use(field, little(8), null)
                    2 -> {
                        val size = varint().toInt()
                        require(size >= 0 && at + size <= end) { "Broken file" }
                        val inner = Fields(bytes, at, at + size)
                        at += size
                        use(field, 0, inner)
                    }
                    5 -> use(field, little(4), null)
                    else -> throw IllegalArgumentException("Broken file")
                }
            }
        }

        fun text() = bytes.decodeToString(at, end)

        fun numbers(into: MutableList<Long>) {
            while (at < end) into += varint()
        }

        fun floats(into: MutableList<Float>) {
            while (at < end) into += Float.fromBits(little(4).toInt())
        }

        fun values(type: Int, size: Int): FloatArray = FloatArray(size) {
            when (type) {
                FLOAT -> Float.fromBits(little(4).toInt())
                UINT8 -> (little(1).toInt() and 0xFF).toFloat()
                INT8 -> little(1).toByte().toFloat()
                INT32 -> little(4).toInt().toFloat()
                INT64 -> little(8).toFloat()
                else -> throw IllegalArgumentException("Unknown kind of number $type")
            }
        }

        private fun little(count: Int): Long {
            require(at + count <= end) { "Broken file" }
            var value = 0L
            repeat(count) { value = value or ((bytes[at++].toLong() and 0xFF) shl (8 * it)) }
            return value
        }

        private fun varint(): Long {
            var value = 0L
            var shift = 0
            while (true) {
                require(at < end && shift < 64) { "Broken file" }
                val byte = bytes[at++].toLong()
                value = value or ((byte and 0x7F) shl shift)
                if (byte >= 0) return value
                shift += 7
            }
        }
    }
}

class Tensor(val shape: IntArray, val data: FloatArray)
