package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Generates valid in-memory glTF 2.0 binary (.glb) buffers with PBR metallic-roughness
 * and emissive materials for Filament's AssetLoader + UbershaderProvider.
 */
internal object FilamentProceduralGlb {

    fun createCosmicCourtArenaGlb(): ByteBuffer {
        val b = GlbBuilder()
        val wood = b.addMaterial("court_wood", floatArrayOf(0.84f, 0.58f, 0.28f, 1f), metallic = 0.05f, roughness = 0.26f)
        val deck = b.addMaterial("arena_deck", floatArrayOf(0.08f, 0.11f, 0.20f, 1f), metallic = 0.35f, roughness = 0.45f)
        val paint = b.addMaterial("lane_paint", floatArrayOf(0.14f, 0.24f, 0.52f, 1f), metallic = 0.10f, roughness = 0.35f)
        val lineWhite = b.addMaterial("court_line", floatArrayOf(0.96f, 0.97f, 1.0f, 1f), roughness = 0.4f, emissive = floatArrayOf(0.18f, 0.18f, 0.22f))
        val neonCyan = b.addMaterial("neon_cyan", floatArrayOf(0.14f, 0.90f, 0.98f, 1f), roughness = 0.2f, emissive = floatArrayOf(0.18f, 0.85f, 1.0f))
        val neonGold = b.addMaterial("neon_gold", floatArrayOf(1.0f, 0.78f, 0.18f, 1f), metallic = 0.4f, roughness = 0.25f, emissive = floatArrayOf(0.55f, 0.40f, 0.05f))
        val steel = b.addMaterial("stanchion_steel", floatArrayOf(0.18f, 0.20f, 0.26f, 1f), metallic = 0.75f, roughness = 0.35f)
        val board = b.addMaterial("glass_board", floatArrayOf(0.82f, 0.92f, 1.0f, 1f), metallic = 0.1f, roughness = 0.12f)
        val rimOrange = b.addMaterial("rim_orange", floatArrayOf(0.98f, 0.36f, 0.08f, 1f), metallic = 0.5f, roughness = 0.3f)
        val bleacher = b.addMaterial("bleacher", floatArrayOf(0.16f, 0.20f, 0.32f, 1f), metallic = 0.15f, roughness = 0.65f)

        // Outer cosmic arena deck & glowing perimeter border
        b.addBox(0f, -0.32f, 0f, 38f, 0.40f, 24f, deck)
        b.addBox(0f, -0.11f, -8.1f, 30.2f, 0.06f, 0.28f, neonCyan)
        b.addBox(0f, -0.11f, 8.1f, 30.2f, 0.06f, 0.28f, neonCyan)
        b.addBox(-15.0f, -0.11f, 0f, 0.28f, 0.06f, 16.4f, neonCyan)
        b.addBox(15.0f, -0.11f, 0f, 0.28f, 0.06f, 16.4f, neonCyan)

        // Main glossy hardwood court (28m x 15m)
        b.addBox(0f, -0.06f, 0f, 28f, 0.12f, 15f, wood)

        // Painted key/lane zones + free-throw circles
        b.addBox(-11.2f, 0.004f, 0f, 5.6f, 0.01f, 4.9f, paint)
        b.addBox(11.2f, 0.004f, 0f, 5.6f, 0.01f, 4.9f, paint)
        b.addRing(-8.4f, 0.012f, 0f, 1.72f, 1.82f, 0.012f, 24, lineWhite)
        b.addRing(8.4f, 0.012f, 0f, 1.72f, 1.82f, 0.012f, 24, lineWhite)

        // Sidelines, baselines, half-court line, center circle & golden emblem
        b.addBox(0f, 0.012f, -7.45f, 28f, 0.012f, 0.12f, lineWhite)
        b.addBox(0f, 0.012f, 7.45f, 28f, 0.012f, 0.12f, lineWhite)
        b.addBox(-13.94f, 0.012f, 0f, 0.12f, 0.012f, 15f, lineWhite)
        b.addBox(13.94f, 0.012f, 0f, 0.12f, 0.012f, 15f, lineWhite)
        b.addBox(0f, 0.012f, 0f, 0.14f, 0.012f, 15f, lineWhite)
        b.addRing(0f, 0.013f, 0f, 2.25f, 2.42f, 0.014f, 32, neonCyan)
        b.addRing(0f, 0.014f, 0f, 0.95f, 1.25f, 0.016f, 24, neonGold)

        // 3-point arcs at both ends
        b.addArc(-12.5f, 0.012f, 0f, 6.2f, 6.34f, 0.012f, -1.35f, 1.35f, 24, lineWhite)
        b.addArc(12.5f, 0.012f, 0f, 6.2f, 6.34f, 0.012f, (PI - 1.35).toFloat(), (PI + 1.35).toFloat(), 24, lineWhite)

        // Left & right hoop stanchions, backboards, shooter squares, rims & nets
        listOf(-1f, 1f).forEach { dir ->
            val postX = dir * 13.7f
            val boardX = dir * 12.95f
            val rimX = dir * 12.45f
            b.addBox(postX, 1.85f, 0f, 0.24f, 3.7f, 0.24f, steel)
            b.addBox((postX + boardX) * 0.5f, 3.45f, 0f, 0.95f, 0.18f, 0.18f, steel)
            b.addBox(boardX, 3.45f, 0f, 0.08f, 1.25f, 1.95f, board)
            b.addBox(boardX - dir * 0.045f, 3.35f, 0f, 0.02f, 0.48f, 0.62f, rimOrange)
            b.addRing(rimX, 3.05f, 0f, 0.28f, 0.34f, 0.06f, 20, rimOrange)
            b.addCylinder(rimX, 2.82f, 0f, 0.29f, 0.18f, 0.42f, 16, lineWhite)
        }

        // Tiered arena bleachers along far side + 4 cosmic floodlight towers
        for (tier in 0..2) {
            b.addBox(0f, 0.35f + tier * 0.65f, -9.8f - tier * 1.15f, 28f, 0.55f, 1.0f, bleacher)
        }
        listOf(-15.5f to -9.5f, 15.5f to -9.5f, -15.5f to 9.5f, 15.5f to 9.5f).forEach { (lx, lz) ->
            b.addBox(lx, 3.6f, lz, 0.32f, 7.2f, 0.32f, steel)
            b.addBox(lx, 7.2f, lz, 1.15f, 0.42f, 0.85f, neonCyan)
        }
        return b.buildGlb()
    }

    fun createBasketballGlb(): ByteBuffer {
        val b = GlbBuilder()
        val orange = b.addMaterial("basketball", floatArrayOf(0.95f, 0.42f, 0.08f, 1f), roughness = 0.52f)
        val seam = b.addMaterial("seam", floatArrayOf(0.10f, 0.09f, 0.09f, 1f), roughness = 0.7f)
        b.addSphere(0f, 0f, 0f, 0.25f, 16, 12, orange)
        b.addRing(0f, 0f, 0f, 0.242f, 0.254f, 0.024f, 20, seam)
        return b.buildGlb()
    }

    fun createCarrotCollectibleGlb(): ByteBuffer {
        val b = GlbBuilder()
        val carrot = b.addMaterial("carrot_orange", floatArrayOf(1.0f, 0.48f, 0.06f, 1f), roughness = 0.32f, emissive = floatArrayOf(0.28f, 0.12f, 0.0f))
        val leaf = b.addMaterial("carrot_leaf", floatArrayOf(0.18f, 0.82f, 0.26f, 1f), roughness = 0.45f)
        b.addCylinder(0f, 0f, 0f, 0.02f, 0.18f, 0.56f, 10, carrot)
        b.addBox(0f, 0.36f, 0f, 0.14f, 0.22f, 0.14f, leaf)
        return b.buildGlb()
    }

    fun createPortalPadGlb(): ByteBuffer {
        val b = GlbBuilder()
        val ring = b.addMaterial("portal_ring", floatArrayOf(1.0f, 0.64f, 0.10f, 1f), metallic = 0.3f, roughness = 0.2f, emissive = floatArrayOf(0.65f, 0.35f, 0.04f))
        val core = b.addMaterial("portal_core", floatArrayOf(0.12f, 0.88f, 0.98f, 1f), roughness = 0.2f, emissive = floatArrayOf(0.16f, 0.75f, 0.95f))
        b.addRing(0f, 0.05f, 0f, 2.2f, 2.65f, 0.10f, 28, ring)
        b.addCylinder(0f, 0.03f, 0f, 2.2f, 2.2f, 0.04f, 24, core)
        return b.buildGlb()
    }

    private data class MatSpec(
        val name: String,
        val baseColor: FloatArray,
        val metallic: Float,
        val roughness: Float,
        val emissive: FloatArray
    )

    private data class PrimData(
        val matIndex: Int,
        val posBytes: ByteArray,
        val normBytes: ByteArray,
        val idxBytes: ByteArray,
        val vertexCount: Int,
        val indexCount: Int,
        val minPos: FloatArray,
        val maxPos: FloatArray
    )

    private class GlbBuilder {
        private val materials = mutableListOf<MatSpec>()
        private val primitives = mutableListOf<PrimData>()

        fun addMaterial(
            name: String,
            baseColor: FloatArray,
            metallic: Float = 0.05f,
            roughness: Float = 0.5f,
            emissive: FloatArray = floatArrayOf(0f, 0f, 0f)
        ): Int {
            materials += MatSpec(name, baseColor, metallic, roughness, emissive)
            return materials.lastIndex
        }

        fun addBox(cx: Float, cy: Float, cz: Float, w: Float, h: Float, d: Float, mat: Int) {
            val hx = w * 0.5f; val hy = h * 0.5f; val hz = d * 0.5f
            val pos = ArrayList<Float>(72)
            val norm = ArrayList<Float>(72)
            val idx = ArrayList<Short>(36)

            fun quad(nx: Float, ny: Float, nz: Float, p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray) {
                val base = (pos.size / 3).toShort()
                for (p in listOf(p0, p1, p2, p3)) {
                    pos.add(cx + p[0]); pos.add(cy + p[1]); pos.add(cz + p[2])
                    norm.add(nx); norm.add(ny); norm.add(nz)
                }
                idx.add(base); idx.add((base + 1).toShort()); idx.add((base + 2).toShort())
                idx.add(base); idx.add((base + 2).toShort()); idx.add((base + 3).toShort())
            }

            quad(0f, 0f, 1f, floatArrayOf(-hx, -hy, hz), floatArrayOf(hx, -hy, hz), floatArrayOf(hx, hy, hz), floatArrayOf(-hx, hy, hz))
            quad(0f, 0f, -1f, floatArrayOf(hx, -hy, -hz), floatArrayOf(-hx, -hy, -hz), floatArrayOf(-hx, hy, -hz), floatArrayOf(hx, hy, -hz))
            quad(0f, 1f, 0f, floatArrayOf(-hx, hy, hz), floatArrayOf(hx, hy, hz), floatArrayOf(hx, hy, -hz), floatArrayOf(-hx, hy, -hz))
            quad(0f, -1f, 0f, floatArrayOf(-hx, -hy, -hz), floatArrayOf(hx, -hy, -hz), floatArrayOf(hx, -hy, hz), floatArrayOf(-hx, -hy, hz))
            quad(1f, 0f, 0f, floatArrayOf(hx, -hy, hz), floatArrayOf(hx, -hy, -hz), floatArrayOf(hx, hy, -hz), floatArrayOf(hx, hy, hz))
            quad(-1f, 0f, 0f, floatArrayOf(-hx, -hy, -hz), floatArrayOf(-hx, -hy, hz), floatArrayOf(-hx, hy, hz), floatArrayOf(-hx, hy, -hz))
            commitPrimitive(mat, pos, norm, idx)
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
                idx.add(base); idx.add((base + 1).toShort()); idx.add((base + 2).toShort())
                idx.add(base); idx.add((base + 2).toShort()); idx.add((base + 3).toShort())
            }
            commitPrimitive(mat, pos, norm, idx)
        }

        fun addCylinder(cx: Float, cy: Float, cz: Float, rBot: Float, rTop: Float, h: Float, segs: Int, mat: Int) {
            val pos = ArrayList<Float>()
            val norm = ArrayList<Float>()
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
                idx.add(base); idx.add((base + 1).toShort()); idx.add((base + 2).toShort())
                idx.add(base); idx.add((base + 2).toShort()); idx.add((base + 3).toShort())
            }
            commitPrimitive(mat, pos, norm, idx)
        }

        fun addSphere(cx: Float, cy: Float, cz: Float, r: Float, slices: Int, stacks: Int, mat: Int) {
            val pos = ArrayList<Float>()
            val norm = ArrayList<Float>()
            val idx = ArrayList<Short>()
            for (st in 0..stacks) {
                val phi = (PI * st / stacks).toFloat()
                val y = cos(phi)
                val sinPhi = sin(phi)
                for (sl in 0..slices) {
                    val theta = (2.0 * PI * sl / slices).toFloat()
                    val x = cos(theta) * sinPhi
                    val z = sin(theta) * sinPhi
                    pos.add(cx + r * x); pos.add(cy + r * y); pos.add(cz + r * z)
                    norm.add(x); norm.add(y); norm.add(z)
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
            commitPrimitive(mat, pos, norm, idx)
        }

        private fun commitPrimitive(mat: Int, pos: List<Float>, norm: List<Float>, idx: List<Short>) {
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
            val iBuf = ByteBuffer.allocate(idx.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            idx.forEach { iBuf.putShort(it) }
            primitives += PrimData(
                matIndex = mat,
                posBytes = pBuf.array(),
                normBytes = nBuf.array(),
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
            var viewIdx = 0
            var accIdx = 0

            fun appendView(bytes: ByteArray, target: Int): Int {
                while (bin.size() % 4 != 0) bin.write(0)
                val offset = bin.size()
                bin.write(bytes)
                if (viewIdx > 0) bufferViewsJson.append(',')
                bufferViewsJson.append(
                    """{"buffer":0,"byteOffset":$offset,"byteLength":${bytes.size},"target":$target}"""
                )
                return viewIdx++
            }

            primitives.forEachIndexed { pi, p ->
                val pv = appendView(p.posBytes, 34962)
                val nv = appendView(p.normBytes, 34962)
                val iv = appendView(p.idxBytes, 34963)

                val pAcc = accIdx++
                val nAcc = accIdx++
                val iAcc = accIdx++
                if (pAcc > 0) accessorsJson.append(',')
                accessorsJson.append(
                    """{"bufferView":$pv,"componentType":5126,"count":${p.vertexCount},"type":"VEC3","min":[${p.minPos[0]},${p.minPos[1]},${p.minPos[2]}],"max":[${p.maxPos[0]},${p.maxPos[1]},${p.maxPos[2]}]},""" +
                        """{"bufferView":$nv,"componentType":5126,"count":${p.vertexCount},"type":"VEC3"},""" +
                        """{"bufferView":$iv,"componentType":5123,"count":${p.indexCount},"type":"SCALAR"}"""
                )
                if (pi > 0) primsJson.append(',')
                primsJson.append("""{"attributes":{"POSITION":$pAcc,"NORMAL":$nAcc},"indices":$iAcc,"material":${p.matIndex}}""")
            }

            while (bin.size() % 4 != 0) bin.write(0)
            val binBytes = bin.toByteArray()

            val matsJson = materials.joinToString(",") { m ->
                """{"name":"${m.name}","doubleSided":true,"pbrMetallicRoughness":{"baseColorFactor":[${m.baseColor[0]},${m.baseColor[1]},${m.baseColor[2]},${m.baseColor[3]}],"metallicFactor":${m.metallic},"roughnessFactor":${m.roughness}},"emissiveFactor":[${m.emissive[0]},${m.emissive[1]},${m.emissive[2]}]}"""
            }

            val jsonStr =
                """{"asset":{"version":"2.0","generator":"BobsBunnyProceduralGlb"},"scene":0,"scenes":[{"nodes":[0]}],"nodes":[{"mesh":0}],"meshes":[{"primitives":[$primsJson]}],"materials":[$matsJson],"buffers":[{"byteLength":${binBytes.size}}],"bufferViews":[$bufferViewsJson],"accessors":[$accessorsJson]}"""

            val jsonRaw = jsonStr.toByteArray(Charsets.UTF_8)
            val jsonPad = (4 - (jsonRaw.size % 4)) % 4
            val jsonChunkLen = jsonRaw.size + jsonPad
            val totalLen = 12 + 8 + jsonChunkLen + 8 + binBytes.size

            val out = ByteBuffer.allocateDirect(totalLen).order(ByteOrder.LITTLE_ENDIAN)
            out.putInt(0x46546C67) // glTF
            out.putInt(2)
            out.putInt(totalLen)
            out.putInt(jsonChunkLen)
            out.putInt(0x4E4F534A) // JSON
            out.put(jsonRaw)
            repeat(jsonPad) { out.put(0x20.toByte()) }
            out.putInt(binBytes.size)
            out.putInt(0x004E4942) // BIN
            out.put(binBytes)
            out.flip()
            return out
        }
    }
}
