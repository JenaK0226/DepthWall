package com.example.depthwall.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import com.example.depthwall.R
import com.example.depthwall.data.PrefsManager
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class DepthRenderer(
    private val context: Context,
    private val prefs: PrefsManager,
    private val tilt: TiltController
) : GLSurfaceView.Renderer {

    private var program = 0
    private val textures = IntArray(3) // 0: Albedo, 1: Depth, 2: Normal

    private var viewWidth = 1
    private var viewHeight = 1
    private var texWidth = 1
    private var texHeight = 1
    private var hasNormalMap = 0

    @Volatile
    private var needsTextureReload = true

    // 풀스크린 사각형: (x, y, u, v) — Android 비트맵 기준 top-left가 (0, 0)
    private val quadBuffer: FloatBuffer = ByteBuffer.allocateDirect(4 * 4 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(
                floatArrayOf(
                    -1f,  1f, 0f, 0f,
                    -1f, -1f, 0f, 1f,
                     1f,  1f, 1f, 0f,
                     1f, -1f, 1f, 1f
                )
            )
            position(0)
        }

    fun requestTextureReload() {
        needsTextureReload = true
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.05f, 0.05f, 0.08f, 1f)
        val vertSrc = readRawText(R.raw.depth_relight_vert)
        val fragSrc = readRawText(R.raw.depth_relight_frag)
        program = createProgram(vertSrc, fragSrc)

        GLES30.glGenTextures(3, textures, 0)
        needsTextureReload = true
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewWidth, viewHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (needsTextureReload) {
            reloadAllTextures()
            needsTextureReload = false
        }

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glUseProgram(program)

        // Center-Crop UV 비율 계산
        val viewAspect = viewWidth.toFloat() / viewHeight.toFloat()
        val texAspect = texWidth.toFloat() / texHeight.toFloat()
        val scaleX = if (texAspect > viewAspect) viewAspect / texAspect else 1f
        val scaleY = if (texAspect < viewAspect) texAspect / viewAspect else 1f
        GLES30.glUniform2f(loc("uUvScale"), scaleX, scaleY)

        // 텍스처 유닛 바인딩
        bindTexture(textures[0], 0, "uAlbedoMap")
        bindTexture(textures[1], 1, "uDepthMap")
        bindTexture(textures[2], 2, "uNormalMap")

        val hourOverride = if (prefs.useManualHour) prefs.manualHour else null
        val light = SolarLightCalculator.compute(hourOverride)

        GLES30.glUniform1i(loc("uHasNormalMap"), hasNormalMap)
        GLES30.glUniform1i(loc("uInvertDepth"), if (prefs.invertDepth) 1 else 0)
        GLES30.glUniform2f(loc("uTexelSize"), 1f / texWidth.toFloat(), 1f / texHeight.toFloat())
        GLES30.glUniform2f(loc("uTilt"), tilt.smoothX, tilt.smoothY)
        GLES30.glUniform1f(loc("uParallaxScale"), prefs.parallaxStrength)

        GLES30.glUniform3f(loc("uSunDir"), light.dirX, light.dirY, light.dirZ)
        GLES30.glUniform3f(loc("uSunColor"), light.colorR, light.colorG, light.colorB)
        GLES30.glUniform3f(loc("uAmbientColor"), light.ambientR, light.ambientG, light.ambientB)
        GLES30.glUniform1f(loc("uSunIntensity"), light.intensity)
        GLES30.glUniform1f(loc("uRelightStrength"), prefs.relightStrength)

        quadBuffer.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, quadBuffer)

        quadBuffer.position(2)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, quadBuffer)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    private fun reloadAllTextures() {
        val albedo = decodeSafeBitmap(prefs.albedoFile) ?: createSolidBitmap(Color.rgb(32, 38, 48))
        texWidth = albedo.width.coerceAtLeast(1)
        texHeight = albedo.height.coerceAtLeast(1)
        uploadTexture(textures[0], albedo)
        albedo.recycle()

        val depth = decodeSafeBitmap(prefs.depthFile) ?: createSolidBitmap(Color.rgb(128, 128, 128))
        uploadTexture(textures[1], depth)
        depth.recycle()

        val normal = decodeSafeBitmap(prefs.normalFile)
        if (normal != null) {
            hasNormalMap = 1
            uploadTexture(textures[2], normal)
            normal.recycle()
        } else {
            hasNormalMap = 0
            val fallback = createSolidBitmap(Color.rgb(128, 128, 255))
            uploadTexture(textures[2], fallback)
            fallback.recycle()
        }
    }

    private fun decodeSafeBitmap(file: File, maxSize: Int = 2048): Bitmap? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun createSolidBitmap(color: Int): Bitmap =
        Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    private fun uploadTexture(texId: Int, bitmap: Bitmap) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
    }

    private fun bindTexture(texId: Int, unit: Int, uniformName: String) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glUniform1i(loc(uniformName), unit)
    }

    private fun loc(name: String) = GLES30.glGetUniformLocation(program, name)

    private fun readRawText(resId: Int): String =
        context.resources.openRawResource(resId).bufferedReader().use { it.readText() }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            throw RuntimeException("Shader compile failed: $log")
        }
        return shader
    }

    private fun createProgram(vertSrc: String, fragSrc: String): Int {
        val v = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
        val f = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, v)
        GLES30.glAttachShader(prog, f)
        GLES30.glLinkProgram(prog)
        GLES30.glDeleteShader(v)
        GLES30.glDeleteShader(f)
        return prog
    }
}
