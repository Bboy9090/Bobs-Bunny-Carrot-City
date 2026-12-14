package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.Deflater
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Generates high-detail in-memory glTF 2.0 binary (.glb) buffers with embedded
 * procedural PNG PBR textures (albedo + normal maps) for Filament's AssetLoader.
 */
internal object FilamentProceduralGlb {

    fun createCosmicCourtArenaGlb(): ByteBuffer {
        val b = GlbBuilder()
        val woodAlbedo = b.addPngTexture(generateHardwoodAlbedoPng(512, 512))
        val woodNormal = b.addPngTexture(generateHardwoodNormalPng(512, 512))

        val wood = b.addMaterial(
            name = "court_hardwood_pbr",
            baseColor = floatArrayOf(1f, 1f, 1f, 1f),
            metallic = 0.06f,
            roughness = 0.22f,
            baseColorTex = woodAlbedo,
            normalTex = woodNormal
        )
        val deck = b.addMaterial("arena_deck", floatArrayOf(0.07f, 0.10f, 0.19f, 1f), metallic = 0.45f, roughness = 0.35f)
        val paint = b.addMaterial("lane_paint", floatArrayOf(0.11f, 0.23f, 0.56f, 1f), metallic = 0.12f, roughness = 0.26f)
        val lineWhite = b.addMaterial("court_line", floatArrayOf(0.98f, 0.98f, 1.0f, 1f), roughness = 0.32f, emissive = floatArrayOf(0.22f, 0.22f, 0.26f))
        val neonCyan = b.addMaterial("neon_cyan", floatArrayOf(0.14f, 0.92f, 1.0f, 1f), roughness = 0.18f, emissive = floatArrayOf(0.25f, 0.92f, 1.0f))
        val neonGold = b.addMaterial("neon_gold", floatArrayOf(1.0f, 0.78f, 0.18f, 1f), metallic = 0.55f, roughness = 0.22f, emissive = floatArrayOf(0.65f, 0.46f, 0.06f))
        val steel = b.addMaterial("stanchion_steel", floatArrayOf(0.16f, 0.18f, 0.25f, 1f), metallic = 0.82f, roughness = 0.28f)
        val padBlue = b.addMaterial("stanchion_pad", floatArrayOf(0.10f, 0.26f, 0.65f, 1f), metallic = 0.05f, roughness = 0.55f)
        val board = b.addMaterial("glass_board", floatArrayOf(0.86f, 0.94f, 1.0f, 1f), metallic = 0.18f, roughness = 0.08f)
        val rimOrange = b.addMaterial("rim_orange", floatArrayOf(1.0f, 0.36f, 0.06f, 1f), metallic = 0.6f, roughness = 0.26f)
        val bleacher = b.addMaterial("bleacher", floatArrayOf(0.14f, 0.18f, 0.30f, 1f), metallic = 0.20f, roughness = 0.55f)
        val fanColors = listOf(
            b.addMaterial("fan_orange", floatArrayOf(0.96f, 0.44f, 0.14f, 1f), roughness = 0.6f),
            b.addMaterial("fan_cyan", floatArrayOf(0.16f, 0.78f, 0.88f, 1f), roughness = 0.6f),
            b.addMaterial("fan_gold", floatArrayOf(0.96f, 0.78f, 0.20f, 1f), roughness = 0.6f),
            b.addMaterial("fan_purple", floatArrayOf(0.56f, 0.28f, 0.82f, 1f), roughness = 0.6f)
        )

        // Outer cosmic arena deck + glowing double perimeter
        b.addBox(0f, -0.34f, 0f, 40f, 0.42f, 26f, deck)
        b.addBox(0f, -0.11f, -8.2f, 30.6f, 0.08f, 0.32f, neonCyan)
        b.addBox(0f, -0.11f, 8.2f, 30.6f, 0.08f, 0.32f, neonCyan)
        b.addBox(-15.2f, -0.11f, 0f, 0.32f, 0.08f, 16.7f, neonCyan)
        b.addBox(15.2f, -0.11f, 0f, 0.32f, 0.08f, 16.7f, neonCyan)

        // UV-tiled glossy hardwood parquet court (28m x 15m, tiled 6x4)
        b.addTiledFloor(0f, 0f, 0f, 28f, 15f, 6f, 4f, wood)

        // Painted key/lane zones + free-throw circles
        b.addBox(-11.2f, 0.008f, 0f, 5.6f, 0.012f, 4.9f, paint)
        b.addBox(11.2f, 0.008f, 0f, 5.6f, 0.012f, 4.9f, paint)
        b.addRing(-8.4f, 0.016f, 0f, 1.72f, 1.84f, 0.012f, 32, lineWhite)
        b.addRing(8.4f, 0.016f, 0f, 1.72f, 1.84f, 0.012f, 32, lineWhite)

        // Crisp court lines, center circle & golden Carrot City emblem
        b.addBox(0f, 0.016f, -7.45f, 28f, 0.012f, 0.14f, lineWhite)
        b.addBox(0f, 0.016f, 7.45f, 28f, 0.012f, 0.14f, lineWhite)
        b.addBox(-13.93f, 0.016f, 0f, 0.14f, 0.012f, 15f, lineWhite)
        b.addBox(13.93f, 0.016f, 0f, 0.14f, 0.012f, 15f, lineWhite)
        b.addBox(0f, 0.016f, 0f, 0.16f, 0.012f, 15f, lineWhite)
        b.addRing(0f, 0.018f, 0f, 2.25f, 2.48f, 0.016f, 40, neonCyan)
        b.addRing(0f, 0.020f, 0f, 0.90f, 1.30f, 0.018f, 32, neonGold)

        // Smooth 3-point arcs
        b.addArc(-12.5f, 0.016f, 0f, 6.18f, 6.34f, 0.012f, -1.35f, 1.35f, 36, lineWhite)
        b.addArc(12.5f, 0.016f, 0f, 6.18f, 6.34f, 0.012f, (PI - 1.35).toFloat(), (PI + 1.35).toFloat(), 36, lineWhite)

        // Pro padded hoop stanchions, framed backboards, double rims & woven nets
        listOf(-1f, 1f).forEach { dir ->
            val postX = dir * 13.85f
            val boardX = dir * 12.95f
            val rimX = dir * 12.45f
            b.addBox(postX, 0.95f, 0f, 0.62f, 1.9f, 0.62f, padBlue)
            b.addBox(postX, 2.55f, 0f, 0.28f, 2.3f, 0.28f, steel)
            b.addBox((postX + boardX) * 0.5f, 3.48f, 0f, 1.05f, 0.20f, 0.20f, steel)
            b.addBox(boardX, 3.45f, 0f, 0.08f, 1.32f, 2.02f, board)
            b.addBox(boardX, 4.13f, 0f, 0.11f, 0.06f, 2.08f, neonCyan)
            b.addBox(boardX, 2.77f, 0f, 0.11f, 0.06f, 2.08f, neonCyan)
            b.addBox(boardX - dir * 0.048f, 3.35f, 0f, 0.02f, 0.50f, 0.66f, rimOrange)
            b.addRing(rimX, 3.05f, 0f, 0.27f, 0.34f, 0.07f, 24, rimOrange)
            b.addCylinder(rimX, 2.80f, 0f, 0.29f, 0.17f, 0.46f, 18, lineWhite)
        }

        // Tiered arena bleachers + stylized crowd spectators + overhead Cosmic Jumbotron
        for (tier in 0..3) {
            val ty = 0.32f + tier * 0.62f
            val tz = -9.6f - tier * 1.12f
            b.addBox(0f, ty, tz, 29f, 0.52f, 1.05f, bleacher)
            for (s in -12..12 step 2) {
                if ((s + tier) % 3 == 0) continue
                val sx = s.toFloat() + (tier % 2) * 0.45f
                val mat = fanColors[abs(s + tier) % fanColors.size]
                b.addCylinder(sx, ty + 0.48f, tz, 0.22f, 0.18f, 0.56f, 10, mat)
                b.addSphere(sx, ty + 0.88f, tz, 0.18f, 10, 8, neonGold)
            }
        }

        // Overhead Cosmic Jumbotron arch behind half-court
        b.addBox(-7.5f, 4.4f, -14.2f, 0.35f, 8.8f, 0.35f, steel)
        b.addBox(7.5f, 4.4f, -14.2f, 0.35f, 8.8f, 0.35f, steel)
        b.addBox(0f, 8.2f, -14.2f, 15.4f, 0.45f, 0.45f, steel)
        b.addBox(0f, 7.2f, -13.9f, 6.2f, 2.1f, 0.55f, deck)
        b.addBox(0f, 8.3f, -13.9f, 6.4f, 0.14f, 0.62f, neonGold)
        b.addBox(0f, 6.1f, -13.9f, 6.4f, 0.14f, 0.62f, neonCyan)

        // 4 corner floodlight towers
        listOf(-15.8f to -9.8f, 15.8f to -9.8f, -15.8f to 9.8f, 15.8f to 9.8f).forEach { (lx, lz) ->
            b.addBox(lx, 4.0f, lz, 0.34f, 8.0f, 0.34f, steel)
            b.addBox(lx, 8.0f, lz, 1.45f, 0.46f, 0.95f, neonCyan)
        }
        return b.buildGlb()
    }

    fun createBasketballGlb(): ByteBuffer {
        val b = GlbBuilder()
        val ballTex = b.addPngTexture(generateBasketballPng(256, 256))
        val orange = b.addMaterial("basketball_pbr", floatArrayOf(1f, 1f, 1f, 1f), roughness = 0.44f, baseColorTex = ballTex)
        val seam = b.addMaterial("seam", floatArrayOf(0.08f, 0.07f, 0.07f, 1f), roughness = 0.65f)
        b.addSphere(0f, 0f, 0f, 0.25f, 24, 16, orange)
        b.addRing(0f, 0f, 0f, 0.244f, 0.256f, 0.026f, 24, seam)
        return b.buildGlb()
    }

    fun createCarrotCollectibleGlb(): ByteBuffer {
        val b = GlbBuilder()
        val carrot = b.addMaterial("carrot_orange", floatArrayOf(1.0f, 0.50f, 0.06f, 1f), roughness = 0.24f, emissive = floatArrayOf(0.32f, 0.14f, 0.0f))
        val leaf = b.addMaterial("carrot_leaf", floatArrayOf(0.18f, 0.86f, 0.28f, 1f), roughness = 0.35f)
        b.addCylinder(0f, 0f, 0f, 0.02f, 0.20f, 0.60f, 14, carrot)
        b.addBox(0f, 0.38f, 0f, 0.16f, 0.24f, 0.16f, leaf)
        return b.buildGlb()
    }

    fun createPortalPadGlb(): ByteBuffer {
        val b = GlbBuilder()
        val ring = b.addMaterial("portal_ring", floatArrayOf(1.0f, 0.68f, 0.12f, 1f), metallic = 0.4f, roughness = 0.18f, emissive = floatArrayOf(0.75f, 0.42f, 0.05f))
        val core = b.addMaterial("portal_core", floatArrayOf(0.14f, 0.90f, 1.0f, 1f), roughness = 0.15f, emissive = floatArrayOf(0.20f, 0.85f, 1.0f))
        b.addRing(0f, 0.05f, 0f, 2.2f, 2.70f, 0.12f, 36, ring)
        b.addCylinder(0f, 0.03f, 0f, 2.2f, 2.2f, 0.04f, 28, core)
        return b.buildGlb()
    }

    private fun generateHardwoodAlbedoPng(w: Int, h: Int): ByteArray {
        val pixels = ByteArray(w * h * 4)
        val plankH = h / 8
        for (y in 0 until h) {
            val row = y / plankH
            val rowLocalY = y % plankH
            for (x in 0 until w) {
                val stagger = (row * 97) % w
                val plankW = w / 3
                val col = ((x + stagger) % w) / plankW
                val colLocalX = ((x + stagger) % w) % plankW
                val seed = ((row * 31 + col * 17) and 15) / 15.0f
                val grain = sin((y * 0.45 + sin(x * 0.04 + row) * 2.5)).toFloat() * 0.04f
                val isSeam = rowLocalY <= 1 || colLocalX <= 1
                val baseR = if (isSeam) 0.42f else (0.78f + seed * 0.12f + grain)
                val baseG = if (isSeam) 0.28f else (0.54f + seed * 0.10f + grain * 0.8f)
                val baseB = if (isSeam) 0.14f else (0.26f + seed * 0.06f + grain * 0.5f)
                val idx = (y * w + x) * 4
                pixels[idx] = (baseR.coerceIn(0f, 1f) * 255f).toInt().toByte()
                pixels[idx + 1] = (baseG.coerceIn(0f, 1f) * 255f).toInt().toByte()
                pixels[idx + 2] = (baseB.coerceIn(0f, 1f) * 255f).toInt().toByte()
                pixels[idx + 3] = 255.toByte()
            }
        }
        return encodeRgbaPng(w, h, pixels)
    }

    private fun generateHardwoodNormalPng(w: Int, h: Int): ByteArray {
        val pixels = ByteArray(w * h * 4)
        val plankH = h / 8
        for (y in 0 until h) {
            val row = y / plankH
            val rowLocalY = y % plankH
            for (x in 0 until w) {
                val stagger = (row * 97) % w
                val plankW = w / 3
                val colLocalX = ((x + stagger) % w) % plankW
                var nx = 0.5f
                var ny = 0.5f
                if (rowLocalY <= 2) ny = 0.30f else if (rowLocalY >= plankH - 2) ny = 0.70f
                if (colLocalX <= 2) nx = 0.30f else if (colLocalX >= plankW - 2) nx = 0.70f
                val idx = (y * w + x) * 4
                pixels[idx] = (nx * 255f).toInt().toByte()
                pixels[idx + 1] = (ny * 255f).toInt().toByte()
                pixels[idx + 2] = 250.toByte()
                pixels[idx + 3] = 255.toByte()
            }
        }
        return encodeRgbaPng(w, h, pixels)
    }

    private fun generateBasketballPng(w: Int, h: Int): ByteArray {
        val pixels = ByteArray(w * h * 4)
        for (y in 0 until h) {
            val v = y.toFloat() / h
            for (x in 0 until w) {
                val u = x.toFloat() / w
                val pebble = (((x * 13 xor y * 29) and 7) / 7f - 0.5f) * 0.08f
                val isSeam = abs(u - 0.25f) < 0.015f || abs(u - 0.75f) < 0.015f || abs(v - 0.5f) < 0.018f
                val r = if (isSeam) 0.12f else (0.94f + pebble)
                val g = if (isSeam) 0.10f else (0.42f + pebble * 0.6f)
                val b = if (isSeam) 0.10f else (0.08f + pebble * 0.3f)
                val idx = (y * w + x) * 4
                pixels[idx] = (r.coerceIn(0f, 1f) * 255f).toInt().toByte()
                pixels[idx + 1] = (g.coerceIn(0f, 1f) * 255f).toInt().toByte()
                pixels[idx + 2] = (b.coerceIn(0f, 1f) * 255f).toInt().toByte()
                pixels[idx + 3] = 255.toByte()
            }
        }
        return encodeRgbaPng(w, h, pixels)
    }

    private fun encodeRgbaPng(w: Int, h: Int, rgba: ByteArray): ByteArray {
        val raw = ByteArray(h * (1 + w * 4))
        for (y in 0 until h) {
            raw[y * (1 + w * 4)] = 0
            System.arraycopy(rgba, y * w * 4, raw, y * (1 + w * 4) + 1, w * 4)
        }
        val deflater = Deflater(Deflater.BEST_SPEED)
        deflater.setInput(raw)
        deflater.finish()
        val comp = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            comp.write(buf, 0, count)
        }
        deflater.end()

        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        fun chunk(tag: String, data: ByteArray) {
            val len = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(data.size).array()
            val tagBytes = tag.toByteArray(Charsets.US_ASCII)
            val crc = CRC32().apply { update(tagBytes); update(data) }.value.toInt()
            val crcBytes = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(crc).array()
            out.write(len); out.write(tagBytes); out.write(data); out.write(crcBytes)
        }
        val ihdr = ByteBuffer.allocate(13).order(ByteOrder.BIG_ENDIAN)
            .putInt(w).putInt(h).put(8).put(6).put(0).put(0).put(0).array()
        chunk("IHDR", ihdr)
        chunk("IDAT", comp.toByteArray())
        chunk("IEND", ByteArray(0))
        return out.toByteArray()
    }

    private data class MatSpec(
        val name: String,
        val baseColor: FloatArray,
        val metallic: Float,
        val roughness: Float,
        val emissive: FloatArray,
        val baseColorTex: Int? = null,
        val normalTex: Int? = null
    )

    private data class PrimData(
        val matIndex: Int,
        val posBytes: ByteArray,
        val normBytes: ByteArray,
        val uvBytes: ByteArray,
        val idxBytes: ByteArray,
        val vertexCount: Int,
        val indexCount: Int,
        val minPos: FloatArray,
        val maxPos: FloatArray
    )

    private class GlbBuilder {
        private val materials = mutableListOf<MatSpec>()
        private val primitives = mutableListOf<PrimData>()
        private val pngImages = mutableListOf<ByteArray>()

        fun addPngTexture(pngBytes: ByteArray): Int {
            pngImages += pngBytes
            return pngImages.lastIndex
        }

        fun addMaterial(
            name: String,
            baseColor: FloatArray,
            metallic: Float = 0.05f,
            roughness: Float = 0.45f,
            emissive: FloatArray = floatArrayOf(0f, 0f, 0f),
            baseColorTex: Int? = null,
            normalTex: Int? = null
        ): Int {
            materials += MatSpec(name, baseColor, metallic, roughness, emissive, baseColorTex, normalTex)
            return materials.lastIndex
        }

        fun addTiledFloor(cx: Float, cy: Float, cz: Float, w: Float, d: Float, tileU: Float, tileV: Float, mat: Int) {
            val hx = w * 0.5f; val hz = d * 0.5f
            val pos = listOf(
                cx - hx, cy, cz + hz,
                cx + hx, cy, cz + hz,
                cx + hx, cy, cz - hz,
                cx - hx, cy, cz - hz
            )
            val norm = listOf(0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f)
            val uvs = listOf(0f, 0f, tileU, 0f, tileU, tileV, 0f, tileV)
            val idx = listOf<Short>(0, 1, 2, 0, 2, 3)
            commitPrimitive(mat, pos, norm, uvs, idx)
        }

        fun addBox(cx: Float, cy: Float, cz: Float, w: Float, h: Float, d: Float, mat: Int) {
            val hx = w * 0.5f; val hy = h * 0.5f; val hz = d * 0.5f
            val pos = ArrayList<Float>(72)
            val norm = ArrayList<Float>(72)
            val uvs = ArrayList<Float>(48)
            val idx = ArrayList<Short>(36)

            fun quad(nx: Float, ny: Float, nz: Float, p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray) {
                val base = (pos.size / 3).toShort()
                val quadUvs = listOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
                for (p in listOf(p0, p1, p2, p3)) {
                    pos.add(cx + p[0]); pos.add(cy + p[1]); pos.add(cz + p[2])
                    norm.add(nx); norm.add(ny); norm.add(nz)
                }
                uvs.addAll(quadUvs)
                idx.add(base); idx.add((base + 1).toShort()); idx.add((base + 2).toShort())
                idx.add(base); idx.add((base + 2).toShort()); idx.add((base + 3).toShort())
            }

            quad(0f, 0f, 1f, floatArrayOf(-hx, -hy, hz), floatArrayOf(hx, -hy, hz), floatArrayOf(hx, hy, hz), floatArrayOf(-hx, hy, hz))
            quad(0f, 0f, -1f, floatArrayOf(hx, -hy, -hz), floatArrayOf(-hx, -hy, -hz), floatArrayOf(-hx, hy, -hz), floatArrayOf(hx, hy, -hz))
            quad(0f, 1f, 0f, floatArrayOf(-hx, hy, hz), floatArrayOf(hx, hy, hz), floatArrayOf(hx, hy, -hz), floatArrayOf(-hx, hy, -hz))
            quad(0f, -1f, 0f, floatArrayOf(-hx, -hy, -hz), floatArrayOf(hx, -hy, -hz), floatArrayOf(hx, -hy, hz), floatArrayOf(-hx, -hy, hz))
            quad(1f, 0f, 0f, floatArrayOf(hx, -hy, hz), floatArrayOf(hx, -hy, -hz), floatArrayOf(hx, hy, -hz), floatArrayOf(hx, hy, hz))
            quad(-1f, 0f, 0f, floatArrayOf(-hx, -hy, -hz), floatArrayOf(-hx, -hy, hz), floatArrayOf(-hx, hy, hz), floatArrayOf(-hx, hy, -hz))
            commitPrimitive(mat, pos, norm, uvs, idx)
        }

        fun addRing(cx: Float, cy: Float, cz: Float, rIn: Float, rOut: Float, h: Float, segs: Int, mat: Int) {
            addArc(cx, cy, cz, rIn, rOut, h, 0f, (2.0 * PI).toFloat(), segs, mat)
        }

        fun addArc(
            cx: Float,
            cy: Float,
            cz: Float,
            rIn: Float,
            rOut: Float,
            h: Float,
            startRad: Float,
            endRad: Float,
            segs: Int,
            mat: Int
        ) {
            val pos = ArrayList<Float>()
            val norm = ArrayList<Float>()
            val uvs = ArrayList<Float>()
            val idx = ArrayList<Short>()
            val hy = h * 0.5f
            for (i in 0 until segs) {
                val a0 = startRad + (endRad - startRad) * (i.toFloat() / segs)
                val a1 = startRad + (endRad - startRad) * ((i + 1).toFloat() / segs)
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val base = (pos.size / 3).toShort()
                val pts = listOf(
                    floatArrayOf(cx + rIn * c0, cy + hy, cz + rIn * s0),
                    floatArrayOf(cx + rOut * c0, cy + hy, cz + rOut * s0),
                    floatArrayOf(cx + rOut * c1, cy + hy, cz + rOut * s1),
                    floatArrayOf(cx + rIn * c1, cy + hy, cz + rIn * s1)
                )
                for (p in pts) {
                    pos.add(p[0]); pos.add(p[1]); pos.add(p[2])
                    norm.add(0f); norm.add(1f); norm.add(0f)
                }
                uvs.addAll(listOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f))
                idx.add(base); idx.add((base + 1).toShort()); idx.add((base + 2).toShort())
                idx.add(base); idx.add((base + 2).toShort()); idx.add((base + 3).toShort())
            }
            commitPrimitive(mat, pos, norm, uvs, idx)
        }

        fun addCylinder(cx: Float, cy: Float, cz: Float, rBot: Float, rTop: Float, h: Float, segs: Int, mat: Int) {
            val pos = ArrayList<Float>()
            val norm = ArrayList<Float>()
            val uvs = ArrayList<Float>()
            val idx = ArrayList<Short>()
            val hy = h * 0.5f
            for (i in 0 until segs) {
                val a0 = (2.0 * PI * i / segs).toFloat()
                val a1 = (2.0 * PI * (i + 1) / segs).toFloat()
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val base = (pos.size / 3).toShort()
                val verts = listOf(
                    floatArrayOf(cx + rBot * c0, cy - hy, cz + rBot * s0, c0, 0.2f, s0),
                    floatArrayOf(cx + rBot * c1, cy - hy, cz + rBot * s1, c1, 0.2f, s1),
                    floatArrayOf(cx + rTop * c1, cy + hy, cz + rTop * s1, c1, 0.2f, s1),
                    floatArrayOf(cx + rTop * c0, cy + hy, cz + rTop * s0, c0, 0.2f, s0)
                )
                for (v in verts) {
                    val len = sqrt(v[3] * v[3] + v[4] * v[4] + v[5] * v[5]).coerceAtLeast(1e-5f)
                    pos.add(v[0]); pos.add(v[1]); pos.add(v[2])
                    norm.add(v[3] / len); norm.add(v[4] / len); norm.add(v[5] / len)
                }
                uvs.addAll(listOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f))
                idx.add(base); idx.add((base + 1).toShort()); idx.add((base + 2).toShort())
                idx.add(base); idx.add((base + 2).toShort()); idx.add((base + 3).toShort())
            }
            commitPrimitive(mat, pos, norm, uvs, idx)
        }

        fun addSphere(cx: Float, cy: Float, cz: Float, r: Float, slices: Int, stacks: Int, mat: Int) {
            val pos = ArrayList<Float>()
            val norm = ArrayList<Float>()
            val uvs = ArrayList<Float>()
            val idx = ArrayList<Short>()
            for (st in 0..stacks) {
                val phi = (PI * st / stacks).toFloat()
                val y = cos(phi)
                val sinPhi = sin(phi)
                val v = st.toFloat() / stacks
                for (sl in 0..slices) {
                    val theta = (2.0 * PI * sl / slices).toFloat()
                    val x = cos(theta) * sinPhi
                    val z = sin(theta) * sinPhi
                    pos.add(cx + r * x); pos.add(cy + r * y); pos.add(cz + r * z)
                    norm.add(x); norm.add(y); norm.add(z)
                    uvs.add(sl.toFloat() / slices); uvs.add(v)
                }
            }
            val stride = slices + 1
            for (st in 0 until stacks) {
                for (sl in 0 until slices) {
                    val a = (st * stride + sl).toShort()
                    val b = (a + stride).toShort()
                    idx.add(a); idx.add(b); idx.add((a + 1).toShort())
                    idx.add((a + 1).toShort()); idx.add(b); idx.add((b + 1).toShort())
                }
            }
            commitPrimitive(mat, pos, norm, uvs, idx)
        }

        private fun commitPrimitive(mat: Int, pos: List<Float>, norm: List<Float>, uvs: List<Float>, idx: List<Short>) {
            val minPos = floatArrayOf(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
            val maxPos = floatArrayOf(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY)
            val pBuf = ByteBuffer.allocate(pos.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (i in pos.indices step 3) {
                val x = pos[i]; val y = pos[i + 1]; val z = pos[i + 2]
                if (x < minPos[0]) minPos[0] = x; if (x > maxPos[0]) maxPos[0] = x
                if (y < minPos[1]) minPos[1] = y; if (y > maxPos[1]) maxPos[1] = y
                if (z < minPos[2]) minPos[2] = z; if (z > maxPos[2]) maxPos[2] = z
                pBuf.putFloat(x); pBuf.putFloat(y); pBuf.putFloat(z)
            }
            val nBuf = ByteBuffer.allocate(norm.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            norm.forEach { nBuf.putFloat(it) }
            val uBuf = ByteBuffer.allocate(uvs.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            uvs.forEach { uBuf.putFloat(it) }
            val iBuf = ByteBuffer.allocate(idx.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            idx.forEach { iBuf.putShort(it) }
            primitives += PrimData(
                matIndex = mat,
                posBytes = pBuf.array(),
                normBytes = nBuf.array(),
                uvBytes = uBuf.array(),
                idxBytes = iBuf.array(),
                vertexCount = pos.size / 3,
                indexCount = idx.size,
                minPos = minPos,
                maxPos = maxPos
            )
        }

        fun buildGlb(): ByteBuffer {
            val bin = ByteArrayOutputStream()
            val bufferViewsJson = StringBuilder()
            val accessorsJson = StringBuilder()
            val primsJson = StringBuilder()
            val imagesJson = StringBuilder()
            val texturesJson = StringBuilder()
            var viewIdx = 0
            var accIdx = 0

            fun appendView(bytes: ByteArray, target: Int?): Int {
                while (bin.size() % 4 != 0) bin.write(0)
                val offset = bin.size()
                bin.write(bytes)
                if (viewIdx > 0) bufferViewsJson.append(',')
                if (target != null) {
                    bufferViewsJson.append("""{"buffer":0,"byteOffset":$offset,"byteLength":${bytes.size},"target":$target}""")
                } else {
                    bufferViewsJson.append("""{"buffer":0,"byteOffset":$offset,"byteLength":${bytes.size}}""")
                }
                return viewIdx++
            }

            pngImages.forEachIndexed { ii, png ->
                val iv = appendView(png, null)
                if (ii > 0) { imagesJson.append(','); texturesJson.append(',') }
                imagesJson.append("""{"bufferView":$iv,"mimeType":"image/png"}""")
                texturesJson.append("""{"sampler":0,"source":$ii}""")
            }

            primitives.forEachIndexed { pi, p ->
                val pv = appendView(p.posBytes, 34962)
                val nv = appendView(p.normBytes, 34962)
                val uv = appendView(p.uvBytes, 34962)
                val iv = appendView(p.idxBytes, 34963)

                val pAcc = accIdx++
                val nAcc = accIdx++
                val uAcc = accIdx++
                val iAcc = accIdx++
                if (pAcc > 0) accessorsJson.append(',')
                accessorsJson.append(
                    """{"bufferView":$pv,"componentType":5126,"count":${p.vertexCount},"type":"VEC3","min":[${p.minPos[0]},${p.minPos[1]},${p.minPos[2]}],"max":[${p.maxPos[0]},${p.maxPos[1]},${p.maxPos[2]}]},""" +
                        """{"bufferView":$nv,"componentType":5126,"count":${p.vertexCount},"type":"VEC3"},""" +
                        """{"bufferView":$uv,"componentType":5126,"count":${p.vertexCount},"type":"VEC2"},""" +
                        """{"bufferView":$iv,"componentType":5123,"count":${p.indexCount},"type":"SCALAR"}"""
                )
                if (pi > 0) primsJson.append(',')
                primsJson.append("""{"attributes":{"POSITION":$pAcc,"NORMAL":$nAcc,"TEXCOORD_0":$uAcc},"indices":$iAcc,"material":${p.matIndex}}""")
            }

            while (bin.size() % 4 != 0) bin.write(0)
            val binBytes = bin.toByteArray()

            val matsJson = materials.joinToString(",") { m ->
                val baseTexPart = m.baseColorTex?.let { ""","baseColorTexture":{"index":$it}""" } ?: ""
                val normTexPart = m.normalTex?.let { ""","normalTexture":{"index":$it,"scale":1.2}""" } ?: ""
                """{"name":"${m.name}","doubleSided":true,"pbrMetallicRoughness":{"baseColorFactor":[${m.baseColor[0]},${m.baseColor[1]},${m.baseColor[2]},${m.baseColor[3]}],"metallicFactor":${m.metallic},"roughnessFactor":${m.roughness}$baseTexPart}$normTexPart,"emissiveFactor":[${m.emissive[0]},${m.emissive[1]},${m.emissive[2]}]}"""
            }

            val imgSection = if (pngImages.isNotEmpty()) {
                ""","samplers":[{"magFilter":9729,"minFilter":9987,"wrapS":10497,"wrapT":10497}],"images":[$imagesJson],"textures":[$texturesJson]"""
            } else ""

            val jsonStr =
                """{"asset":{"version":"2.0","generator":"BobsBunnyProceduralGlb"},"scene":0,"scenes":[{"nodes":[0]}],"nodes":[{"mesh":0}],"meshes":[{"primitives":[$primsJson]}],"materials":[$matsJson]$imgSection,"buffers":[{"byteLength":${binBytes.size}}],"bufferViews":[$bufferViewsJson],"accessors":[$accessorsJson]}"""

            val jsonRaw = jsonStr.toByteArray(Charsets.UTF_8)
            val jsonPad = (4 - (jsonRaw.size % 4)) % 4
            val jsonChunkLen = jsonRaw.size + jsonPad
            val totalLen = 12 + 8 + jsonChunkLen + 8 + binBytes.size

            val out = ByteBuffer.allocateDirect(totalLen).order(ByteOrder.LITTLE_ENDIAN)
            out.putInt(0x46546C67)
            out.putInt(2)
            out.putInt(totalLen)
            out.putInt(jsonChunkLen)
            out.putInt(0x4E4F534A)
            out.put(jsonRaw)
            repeat(jsonPad) { out.put(0x20.toByte()) }
            out.putInt(binBytes.size)
            out.putInt(0x004E4942)
            out.put(binBytes)
            out.flip()
            return out
        }
    }
}
