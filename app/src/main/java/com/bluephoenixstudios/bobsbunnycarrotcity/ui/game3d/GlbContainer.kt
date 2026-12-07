package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

/**
 * Strict GLB 2 container reader for real packaged model bytes.
 *
 * This does NOT decode vertex attributes or render skinned characters.
 * Rendering is a separate release gate; callers must never substitute
 * a procedural scene and claim a GLB was displayed.
 */
object GlbContainer {
    private const val MAGIC = 0x46546C67L
    private const val JSON_CHUNK = 0x4E4F534AL
    private const val BIN_CHUNK = 0x004E4942L

    data class Parsed(val json: String, val binary: ByteArray)

    private fun u32(bytes: ByteArray, offset: Int): Long =
        (bytes[offset].toLong() and 0xffL) or
            ((bytes[offset + 1].toLong() and 0xffL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xffL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xffL) shl 24)

    fun parse(bytes: ByteArray): Parsed {
        require(bytes.size >= 20) { "GLB header too short" }
        require(u32(bytes, 0) == MAGIC) { "GLB magic mismatch" }
        require(u32(bytes, 4) == 2L) { "Only GLB 2 is supported" }
        require(u32(bytes, 8) == bytes.size.toLong()) { "GLB advertised size differs from byte count" }

        var offset = 12
        var json: String? = null
        var binary: ByteArray? = null
        var firstChunk = true
        while (offset < bytes.size) {
            require(offset.toLong() + 8L <= bytes.size.toLong()) { "Truncated GLB chunk header" }
            val length = u32(bytes, offset)
            val type = u32(bytes, offset + 4)
            val start = offset.toLong() + 8L
            val end = start + length
            require(length % 4L == 0L && end <= bytes.size.toLong()) { "Truncated or misaligned GLB chunk" }
            require(!firstChunk || type == JSON_CHUNK) { "JSON must be first chunk" }
            val payload = bytes.copyOfRange(start.toInt(), end.toInt())
            when (type) {
                JSON_CHUNK -> {
                    require(json == null && firstChunk) { "Duplicate or late JSON chunk" }
                    json = payload.toString(Charsets.UTF_8).trimEnd(' ', '\u0000')
                    require(json.startsWith("{") && json.endsWith("}")) { "GLB JSON content is malformed" }
                }
                BIN_CHUNK -> {
                    require(binary == null && !firstChunk) { "Duplicate or early BIN chunk" }
                    binary = payload
                }
                else -> throw IllegalArgumentException("Unsupported GLB chunk: $type")
            }
            firstChunk = false
            offset = end.toInt()
        }
        require(json != null && binary != null && binary.isNotEmpty()) { "GLB missing JSON or BIN chunk" }
        return Parsed(json = json, binary = binary)
    }
}
