package core.data.testing

private const val DEEP_NESTING_DEPTH: Int = 20_000

/** A JSON array nested too deeply to parse, with distinct keys so a zip holding it is no compression bomb. */
fun createDeeplyNestedJsonArray(): String = buildString {
    repeat(DEEP_NESTING_DEPTH) { index: Int ->
        append("[\"")
        append((index.toLong() * 2_654_435_761L).toString(radix = 36))
        append("\",")
    }
    append("0")
    repeat(DEEP_NESTING_DEPTH) { append(']') }
}
