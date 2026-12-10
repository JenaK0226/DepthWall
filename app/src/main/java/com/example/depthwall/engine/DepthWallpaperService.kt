package com.example.depthwall.engine

import android.content.Context
import android.content.SharedPreferences
import android.opengl.GLSurfaceView
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import com.example.depthwall.data.PrefsManager

class DepthWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = DepthEngine()

    inner class DepthEngine : Engine() {
        private lateinit var prefs: PrefsManager
        private lateinit var tilt: TiltController
        private lateinit var renderer: DepthRenderer
        private lateinit var glView: WallpaperGLSurfaceView

        private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == PrefsManager.KEY_ASSET_VERSION) {
                renderer.requestTextureReload()
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            prefs = PrefsManager(this@DepthWallpaperService)
            tilt = TiltController(this@DepthWallpaperService)
            renderer = DepthRenderer(this@DepthWallpaperService, prefs, tilt)

            glView = WallpaperGLSurfaceView(this@DepthWallpaperService).apply {
                setEGLContextClientVersion(3)
                preserveEGLContextOnPause = true
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            }
            prefs.prefs.registerOnSharedPreferenceChangeListener(prefListener)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            if (visible) {
                tilt.start()
                glView.onResume()
            } else {
                tilt.stop()
                glView.onPause()
            }
        }

        override fun onDestroy() {
            prefs.prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
            tilt.stop()
            glView.onDestroy()
            super.onDestroy()
        }

        inner class WallpaperGLSurfaceView(context: Context) : GLSurfaceView(context) {
            override fun getHolder(): SurfaceHolder = surfaceHolder
            fun onDestroy() {
                super.onDetachedFromWindow()
            }
        }
    }
}
