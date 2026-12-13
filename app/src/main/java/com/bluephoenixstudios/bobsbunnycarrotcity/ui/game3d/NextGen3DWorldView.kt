package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CarrotCityHubEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CityDistrict
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CosmicCourtEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CourtTeam
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class VerticalSliceSceneMode {
    CARROT_CITY_OPEN_ZONE,
    COSMIC_COURT_2V2
}

@Composable
fun NextGen3DWorldView(
    sceneMode: VerticalSliceSceneMode,
    cityEngine: CarrotCityHubEngine,
    courtEngine: CosmicCourtEngine,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val renderer = remember(cityEngine, courtEngine) {
        NextGen3DWorldRenderer(cityEngine, courtEngine)
    }
    renderer.sceneMode = sceneMode

    val glView = remember(renderer) {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    DisposableEffect(lifecycleOwner, glView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView.onPause()
        }
    }

    AndroidView(
        factory = { glView },
        modifier = modifier.fillMaxSize()
    )
}

private class NextGen3DWorldRenderer(
    private val cityEngine: CarrotCityHubEngine,
    private val courtEngine: CosmicCourtEngine
) : GLSurfaceView.Renderer {

    @Volatile
    var sceneMode: VerticalSliceSceneMode = VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE

    private lateinit var shader: DioramaShader
    private lateinit var box: Mesh3D
    private lateinit var sphere: Mesh3D
    private lateinit var cylinder: Mesh3D
    private lateinit var cone: Mesh3D

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        shader = DioramaShader()
        box = MeshPrimitives.createBox()
        sphere = MeshPrimitives.createSphere()
        cylinder = MeshPrimitives.createCylinder()
        cone = MeshPrimitives.createCone()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 48f, aspect, 0.5f, 120f)
    }

    override fun onDrawFrame(gl: GL10?) {
        when (sceneMode) {
            VerticalSliceSceneMode.CARROT_CITY_OPEN_ZONE -> drawCarrotCityScene()
            VerticalSliceSceneMode.COSMIC_COURT_2V2 -> drawCosmicCourtScene()
        }
    }

    private fun drawMesh(
        mesh: Mesh3D,
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float, a: Float = 1f,
        rotX: Float = 0f, rotY: Float = 0f, rotZ: Float = 0f
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f)
        if (rotZ != 0f) Matrix.rotateM(modelMatrix, 0, rotZ, 0f, 0f, 1f)
        if (rotX != 0f) Matrix.rotateM(modelMatrix, 0, rotX, 1f, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)

        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(shader.mvpLoc, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(shader.modelLoc, 1, false, modelMatrix, 0)
        GLES30.glUniform4f(shader.colorLoc, r, g, b, a)
        mesh.draw(shader.posLoc, shader.normLoc)
    }

    private fun drawCarrotCityScene() {
        GLES30.glClearColor(0.24f, 0.58f, 0.92f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glUseProgram(shader.programId)
        GLES30.glUniform3f(shader.lightDirLoc, 0.4f, 0.85f, 0.5f)

        val yawRad = Math.toRadians(cityEngine.cameraYawDeg.toDouble())
        val pitchRad = Math.toRadians(cityEngine.cameraPitchDeg.toDouble())
        val camDist = 13.5f
        val camX = cityEngine.playerX - (sin(yawRad) * cos(pitchRad)).toFloat() * camDist
        val camY = cityEngine.playerY + 1.6f + sin(pitchRad).toFloat() * camDist
        val camZ = cityEngine.playerZ + (cos(yawRad) * cos(pitchRad)).toFloat() * camDist

        Matrix.setLookAtM(
            viewMatrix, 0,
            camX, camY, camZ,
            cityEngine.playerX, cityEngine.playerY + 1.1f, cityEngine.playerZ,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val t = cityEngine.frameTick * 0.05f

        // Open-Zone Carrot City Ground & District Plaza
        drawMesh(box, 0f, -0.35f, 0f, 54f, 0.7f, 42f, 0.24f, 0.65f, 0.30f)
        drawMesh(box, 0f, -0.02f, 0f, 16f, 0.08f, 12f, 0.88f, 0.82f, 0.68f)

        // Street Basketball Court landmark in Sports Complex district
        val cx = CityDistrict.SPORTS_COMPLEX.centerX
        val cz = CityDistrict.SPORTS_COMPLEX.centerZ
        drawMesh(box, cx, 0.02f, cz, 8.5f, 0.08f, 5.5f, 0.86f, 0.52f, 0.22f)
        drawMesh(cylinder, cx + 3.6f, 1.5f, cz, 0.16f, 3.0f, 0.16f, 0.2f, 0.2f, 0.25f)
        drawMesh(box, cx + 3.4f, 2.9f, cz, 0.12f, 0.9f, 1.3f, 1f, 1f, 1f)
        drawMesh(cylinder, cx + 3.0f, 2.65f, cz, 0.55f, 0.08f, 0.55f, 1.0f, 0.42f, 0.0f)

        // City Buildings & Golden Compass Observatory
        val buildings = listOf(
            Triple(-16f, -12f, 6.5f), Triple(-8f, -14f, 8.2f),
            Triple(2f, -15f, 9.5f), Triple(12f, -13f, 7.8f),
            Triple(18f, -4f, 6.2f), Triple(-18f, 8f, 5.8f)
        )
        for ((bx, bz, bh) in buildings) {
            drawMesh(box, bx, bh * 0.5f, bz, 4.2f, bh, 4.2f, 0.25f, 0.34f, 0.56f)
            drawMesh(cone, bx, bh + 0.8f, bz, 4.6f, 1.6f, 4.6f, 1.0f, 0.50f, 0.10f, rotY = 45f)
        }

        // NPCs
        for (npc in cityEngine.npcs) {
            drawMesh(cylinder, npc.x, 0.65f, npc.z, 0.55f, 1.3f, 0.55f, 0.18f, 0.80f, 0.52f)
            drawMesh(sphere, npc.x, 1.5f, npc.z, 0.52f, 0.52f, 0.52f, 0.98f, 0.85f, 0.65f)
            if (!npc.rewardClaimed) {
                drawMesh(sphere, npc.x, 2.35f + sin(t * 2f) * 0.12f, npc.z, 0.26f, 0.26f, 0.26f, 1f, 0.84f, 0f)
            }
        }

        // Collectibles
        for ((idx, c) in cityEngine.collectibles.withIndex()) {
            if (c.collected) continue
            val spin = (t * 95f + idx * 30f) % 360f
            val r = 1.0f
            val g = if (c.isGoldenShard) 0.84f else 0.45f
            val b = if (c.isGoldenShard) 0.0f else 0.05f
            drawMesh(cone, c.x, c.y + 0.35f + sin(t * 2f + idx) * 0.1f, c.z, 0.3f, 0.55f, 0.3f, r, g, b, rotX = 180f, rotY = spin)
        }

        // Enemies
        for (e in cityEngine.enemies) {
            if (e.defeated) continue
            if (e.flattenedTimer > 0f) {
                drawMesh(cylinder, e.x, 0.12f, e.z, 0.9f, 0.22f, 0.9f, 1f, 0.45f, 0f)
            } else {
                drawMesh(cylinder, e.x, e.y + 0.55f, e.z, 0.55f, 1.1f, 0.55f, 0.88f, 0.30f, 0.05f)
                drawMesh(sphere, e.x, e.y + 1.25f, e.z, 0.50f, 0.48f, 0.50f, 0.96f, 0.48f, 0.08f)
            }
        }

        // Partner Character (Roxy Sparks / Brick Badger)
        drawArticulatedCharacter(
            x = cityEngine.partnerX,
            y = cityEngine.partnerY,
            z = cityEngine.partnerZ,
            yawDeg = cityEngine.facingYawDeg,
            isRunning = cityEngine.partnerAssistTimer > 0f,
            isBurrowing = false,
            jacketR = 0.0f, jacketG = 0.78f, jacketB = 0.92f,
            t = t
        )

        // Canonical Bob (or switched active hero)
        drawArticulatedCharacter(
            x = cityEngine.playerX,
            y = cityEngine.playerY,
            z = cityEngine.playerZ,
            yawDeg = cityEngine.facingYawDeg,
            isRunning = abs(cityEngine.playerVx) > 0.3f || abs(cityEngine.playerVz) > 0.3f,
            isBurrowing = cityEngine.isBurrowing,
            jacketR = 1.0f, jacketG = 0.43f, jacketB = 0.0f,
            t = t
        )
    }

    private fun drawCosmicCourtScene() {
        GLES30.glClearColor(0.08f, 0.10f, 0.24f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glUseProgram(shader.programId)
        GLES30.glUniform3f(shader.lightDirLoc, 0.2f, 0.95f, 0.4f)

        val camX = (courtEngine.ballX * 0.45f).coerceIn(-6f, 6f)
        Matrix.setLookAtM(
            viewMatrix, 0,
            camX, 11.5f, 17.5f,
            camX, 0.8f, 0f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Hardwood + Neon Street Court Floor
        drawMesh(box, 0f, -0.25f, 0f, 29f, 0.5f, 16f, 0.82f, 0.54f, 0.26f)
        drawMesh(cylinder, 0f, 0.02f, 0f, 3.6f, 0.04f, 3.6f, 0.12f, 0.28f, 0.56f)

        // Left & Right Hoops / Backboards
        for (side in listOf(-1f, 1f)) {
            val hx = side * CosmicCourtEngine.HOME_TARGET_HOOP_X
            drawMesh(cylinder, hx + side * 0.8f, 1.8f, 0f, 0.22f, 3.6f, 0.22f, 0.22f, 0.26f, 0.32f)
            drawMesh(box, hx + side * 0.35f, 3.45f, 0f, 0.12f, 1.3f, 2.0f, 0.95f, 0.97f, 1.0f)
            drawMesh(cylinder, hx, CosmicCourtEngine.HOOP_Y, 0f, 0.72f, 0.08f, 0.72f, 1.0f, 0.42f, 0.0f)
        }

        // 4 Players (2v2)
        val t = courtEngine.timeRemainingSeconds
        for (p in courtEngine.players) {
            val isRenegade = p.team == CourtTeam.RENEGADES
            drawArticulatedCharacter(
                x = p.x,
                y = p.y,
                z = p.z,
                yawDeg = if (isRenegade) 90f else -90f,
                isRunning = abs(p.vx) > 0.2f,
                isBurrowing = false,
                jacketR = if (isRenegade) 1.0f else 0.55f,
                jacketG = if (isRenegade) 0.43f else 0.15f,
                jacketB = if (isRenegade) 0.0f else 0.85f,
                t = t
            )
        }

        // Real 3D Basketball
        drawMesh(sphere, courtEngine.ballX, courtEngine.ballY, courtEngine.ballZ, 0.46f, 0.46f, 0.46f, 1.0f, 0.46f, 0.04f)
    }

    private fun drawArticulatedCharacter(
        x: Float, y: Float, z: Float,
        yawDeg: Float,
        isRunning: Boolean,
        isBurrowing: Boolean,
        jacketR: Float, jacketG: Float, jacketB: Float,
        t: Float
    ) {
        drawMesh(cylinder, x, 0.02f, z, 0.7f, 0.03f, 0.7f, 0.04f, 0.04f, 0.08f, 0.45f)
        if (isBurrowing) {
            drawMesh(sphere, x, y + 0.22f, z, 0.9f, 0.44f, 0.9f, 0.36f, 0.24f, 0.16f)
            drawMesh(cylinder, x - 0.12f, y + 0.58f, z, 0.11f, 0.42f, 0.09f, 0.96f, 0.84f, 0.55f)
            drawMesh(cylinder, x + 0.12f, y + 0.58f, z, 0.11f, 0.42f, 0.09f, 0.96f, 0.84f, 0.55f)
            return
        }
        val stride = if (isRunning) sin(t * 9f) * 28f else 0f
        // Navy pants + White/Yellow shoes
        drawMesh(cylinder, x - 0.13f, y + 0.34f, z, 0.15f, 0.48f, 0.15f, 0.09f, 0.13f, 0.25f, rotX = stride, rotY = yawDeg)
        drawMesh(cylinder, x + 0.13f, y + 0.34f, z, 0.15f, 0.48f, 0.15f, 0.09f, 0.13f, 0.25f, rotX = -stride, rotY = yawDeg)
        drawMesh(box, x - 0.13f, y + 0.08f, z + 0.05f, 0.18f, 0.14f, 0.28f, 1f, 1f, 1f, rotY = yawDeg)
        drawMesh(box, x + 0.13f, y + 0.08f, z + 0.05f, 0.18f, 0.14f, 0.28f, 1f, 0.84f, 0f, rotY = yawDeg)
        // Torso + Yellow Scarf
        drawMesh(cylinder, x, y + 0.86f, z, 0.44f, 0.52f, 0.34f, jacketR, jacketG, jacketB, rotY = yawDeg)
        drawMesh(cylinder, x, y + 1.14f, z, 0.36f, 0.12f, 0.34f, 1.0f, 0.84f, 0.0f, rotY = yawDeg)
        // Head + Aviator Cap + Yellow Goggles + Ears
        drawMesh(sphere, x, y + 1.38f, z, 0.46f, 0.44f, 0.44f, 0.96f, 0.84f, 0.55f, rotY = yawDeg)
        drawMesh(sphere, x, y + 1.48f, z, 0.48f, 0.28f, 0.46f, 0.36f, 0.25f, 0.22f, rotY = yawDeg)
        drawMesh(cylinder, x - 0.11f, y + 1.84f, z, 0.11f, 0.52f, 0.09f, 0.96f, 0.84f, 0.55f, rotZ = 8f)
        drawMesh(cylinder, x + 0.11f, y + 1.84f, z, 0.11f, 0.52f, 0.09f, 0.96f, 0.84f, 0.55f, rotZ = -8f)
    }
}
