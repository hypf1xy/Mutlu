package com.hafif.launcher.platform

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class TorchController(context: Context) {
    private val cameraManager: CameraManager? = context.getSystemService(CameraManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val cameraId: String? = findTorchCameraId(cameraManager)

    private val _isAvailable = MutableStateFlow(cameraId != null)
    val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val _isOn = MutableStateFlow(false)
    val isOn: StateFlow<Boolean> = _isOn.asStateFlow()

    private var callback: CameraManager.TorchCallback? = null

    fun start() {
        val cm = cameraManager ?: return
        val id = cameraId ?: return
        if (callback != null) return
        val cb = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cid: String, enabled: Boolean) {
                if (cid == id) {
                    _isAvailable.value = true
                    _isOn.value = enabled
                }
            }

            override fun onTorchModeUnavailable(cid: String) {
                if (cid == id) {
                    _isAvailable.value = false
                    _isOn.value = false
                }
            }
        }
        try {
            cm.registerTorchCallback(cb, mainHandler)
            callback = cb
        } catch (_: SecurityException) {
            _isAvailable.value = false
        } catch (_: IllegalArgumentException) {
            _isAvailable.value = false
        } catch (_: RuntimeException) {
            _isAvailable.value = false
        }
    }

    fun stop() {
        val cm = cameraManager ?: return
        val cb = callback ?: return
        callback = null
        try {
            cm.unregisterTorchCallback(cb)
        } catch (_: IllegalArgumentException) {
            // Güvenli kapanış.
        } catch (_: RuntimeException) {
            // Güvenli kapanış.
        }
    }

    fun toggle(): Boolean {
        val cm = cameraManager ?: return false
        val id = cameraId ?: return false
        return try {
            val next = !_isOn.value
            cm.setTorchMode(id, next)
            _isOn.value = next
            true
        } catch (_: CameraAccessException) {
            _isAvailable.value = false
            false
        } catch (_: SecurityException) {
            _isAvailable.value = false
            false
        } catch (_: IllegalArgumentException) {
            _isAvailable.value = false
            false
        }
    }

    private fun findTorchCameraId(cm: CameraManager?): String? {
        if (cm == null) return null
        return try {
            var fallback: String? = null
            for (id in cm.cameraIdList) {
                val chars = cm.getCameraCharacteristics(id)
                if (chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) != true) continue
                if (chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) {
                    return id
                }
                if (fallback == null) fallback = id
            }
            fallback
        } catch (_: CameraAccessException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
