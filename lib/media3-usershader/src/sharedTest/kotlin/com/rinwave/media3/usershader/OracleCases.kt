package com.rinwave.media3.usershader

/**
 * One line of `oracle-cases.txt` (src/androidTest/assets/): a shader the
 * runtime is checked on, against libplacebo's output and/or by geometry.
 * The file's header documents the format; tools/shader-oracle/make-fixtures.sh
 * reads the same file to render the references.
 */
internal data class OracleCase(
    val name: String,
    val shader: String,
    /** `colour` or `grey`: the picture is `oracle/input-<input>.png`. */
    val input: String,
    val scale: Int,
    /** `rgb` or `yuv`: how libplacebo received the picture (the reference only). */
    val planes: String,
    val pixels: Boolean,
    val geometry: Boolean,
    val max: Int = DEFAULT_MAX,
    val mean: Double = DEFAULT_MEAN,
    val outliers: Double = 0.0,
    val shift: Float = DEFAULT_SHIFT,
) {
    /** The libplacebo reference picture, present for [pixels] cases. */
    val reference: String get() = "oracle/$name.png"

    val inputPicture: String get() = "oracle/input-$input.png"

    override fun toString() = name

    internal companion object {
        const val DEFAULT_MAX = 2
        const val DEFAULT_MEAN = 0.1
        const val DEFAULT_SHIFT = 0.1f
        private const val FIXED_FIELDS = 6
        private val INPUTS = setOf("colour", "grey")
        private val PLANES = setOf("rgb", "yuv")
        private val CHECKS = mapOf(
            "pixels" to (true to false),
            "geometry" to (false to true),
            "pixels+geometry" to (true to true),
        )
        private val OPTIONS = setOf("max", "mean", "outliers", "shift")

        /** Parses the whole file; throws [IllegalArgumentException] naming the bad line. */
        fun parse(text: String): List<OracleCase> {
            val cases = text.lineSequence()
                .mapIndexedNotNull { index, line ->
                    val content = line.substringBefore('#').trim()
                    if (content.isEmpty()) null else parseLine(content, index + 1)
                }
                .toList()
            val duplicate = cases.groupBy { it.name }.filterValues { it.size > 1 }.keys
            require(duplicate.isEmpty()) { "oracle-cases.txt: duplicate case names $duplicate" }
            return cases
        }

        private fun parseLine(line: String, number: Int): OracleCase = try {
            val fields = line.split(Regex("\\s+"))
            require(fields.size >= FIXED_FIELDS) { "expected at least $FIXED_FIELDS fields, got ${fields.size}" }
            fixedFields(fields).withOptions(options(fields.drop(FIXED_FIELDS)))
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("oracle-cases.txt:$number: ${e.message}", e)
        }

        /** The six positional fields, with default tolerances. */
        private fun fixedFields(fields: List<String>): OracleCase {
            val input = fields[2]
            val scale = fields[3].toIntOrNull()?.takeIf { it == 1 || it == 2 }
            val planes = fields[4]
            val checks = CHECKS[fields[5]]
            require(scale != null) { "scale must be 1 or 2" }
            require(input in INPUTS) { "input must be one of $INPUTS" }
            require(planes in PLANES) { "planes must be one of $PLANES" }
            require(checks != null) { "checks must be one of ${CHECKS.keys}" }
            val (pixels, geometry) = checks
            require(!geometry || (input == "grey" && scale == 2)) { "the geometry check needs a grey input at scale 2" }
            return OracleCase(fields[0], fields[1], input, scale, planes, pixels, geometry)
        }

        /** `key=value` options after the positional fields. */
        private fun options(tokens: List<String>): Map<String, String> {
            val options = tokens.associate { option ->
                val key = option.substringBefore('=', "")
                val value = option.substringAfter('=', "")
                require(key.isNotEmpty() && value.isNotEmpty()) { "bad option '$option', expected key=value" }
                key to value
            }
            val unknown = options.keys - OPTIONS
            require(unknown.isEmpty()) { "unknown options $unknown" }
            return options
        }

        private fun OracleCase.withOptions(options: Map<String, String>): OracleCase {
            fun <T : Any> value(key: String, convert: (String) -> T?): T? = options[key]?.let {
                requireNotNull(convert(it)) { "bad value for $key: '$it'" }
            }
            return copy(
                max = value("max", String::toIntOrNull) ?: max,
                mean = value("mean", String::toDoubleOrNull) ?: mean,
                outliers = value("outliers", String::toDoubleOrNull) ?: outliers,
                shift = value("shift", String::toFloatOrNull) ?: shift,
            )
        }
    }
}
