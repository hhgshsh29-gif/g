package com.example.bridge.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.bridge.security.BridgeSecurityPolicy
import com.example.bridge.service.BridgeNotifications
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

sealed class DeviceResult<out T> {
    data class Success<T>(val value: T) : DeviceResult<T>()
    data class Error(val httpCode: Int, val message: String) : DeviceResult<Nothing>()
}

class DeviceHardwareController(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isTorchOn = MutableStateFlow(false)
    val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()

    fun hasLocationRuntimePermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasCameraRuntimePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasNotificationRuntimePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun postNotification(title: String, message: String): DeviceResult<JSONObject> {
        if (!hasNotificationRuntimePermission()) {
            return DeviceResult.Error(403, "Permissão POST_NOTIFICATIONS não concedida pelo usuário.")
        }
        val notifId = BridgeNotifications.showBridgeAlertNotification(context, title, message)
        return DeviceResult.Success(
            JSONObject().apply {
                put("sent", true)
                put("notificationId", notifId)
            }
        )
    }

    fun showToast(message: String, longDuration: Boolean): DeviceResult<JSONObject> {
        val safeMsg = message.take(300)
        mainHandler.post {
            Toast.makeText(
                context,
                safeMsg,
                if (longDuration) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
            ).show()
        }
        return DeviceResult.Success(JSONObject().apply { put("shown", true) })
    }

    fun vibrate(durationMs: Long, amplitude: Int): DeviceResult<JSONObject> {
        val safeDuration = durationMs.coerceIn(10L, 2000L)
        val safeAmplitude = amplitude.coerceIn(1, 255)
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator == null || !vibrator.hasVibrator()) {
            return DeviceResult.Error(501, "Vibrador não disponível neste aparelho.")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(safeDuration, safeAmplitude))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(safeDuration)
        }
        return DeviceResult.Success(
            JSONObject().apply {
                put("vibrated", true)
                put("durationMs", safeDuration)
            }
        )
    }

    fun shareText(text: String, subject: String?): DeviceResult<JSONObject> {
        if (text.isBlank()) {
            return DeviceResult.Error(400, "Campo 'text' é obrigatório para compartilhar.")
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            if (!subject.isNullOrBlank()) {
                putExtra(Intent.EXTRA_SUBJECT, subject)
            }
        }
        val chooser = Intent.createChooser(sendIntent, subject?.ifBlank { null } ?: "Compartilhar")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(chooser)
            DeviceResult.Success(JSONObject().apply { put("launched", true) })
        } catch (e: Exception) {
            DeviceResult.Error(500, "Não foi possível abrir o compartilhamento: ${e.message}")
        }
    }

    fun openExternalLink(rawUrl: String): DeviceResult<JSONObject> {
        if (!BridgeSecurityPolicy.isAllowedExternalUrl(rawUrl)) {
            return DeviceResult.Error(
                403,
                "URL recusada: apenas links http:// e https:// com host válido são permitidos."
            )
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl.trim())).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            DeviceResult.Success(
                JSONObject().apply {
                    put("opened", true)
                    put("url", rawUrl.trim())
                }
            )
        } catch (e: Exception) {
            DeviceResult.Error(500, "Nenhum aplicativo disponível para abrir o link: ${e.message}")
        }
    }

    suspend fun readClipboard(activeToken: String?): DeviceResult<JSONObject> {
        return withContext(Dispatchers.Main) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return@withContext DeviceResult.Error(500, "Serviço de área de transferência indisponível.")

            val clip = clipboard.primaryClip
                ?: return@withContext DeviceResult.Success(
                    JSONObject().apply {
                        put("hasText", false)
                        put("text", "")
                    }
                )

            val extras = clip.description?.extras
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) == true
            ) {
                return@withContext DeviceResult.Error(
                    403,
                    "Leitura recusada: a área de transferência está marcada como conteúdo sensível."
                )
            }

            val text = if (clip.itemCount > 0) {
                clip.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
            } else {
                ""
            }

            if (BridgeSecurityPolicy.looksLikeSecretContent(text, activeToken)) {
                return@withContext DeviceResult.Error(
                    403,
                    "Leitura recusada: a área de transferência contém token, senha ou credencial protegida."
                )
            }

            DeviceResult.Success(
                JSONObject().apply {
                    put("hasText", text.isNotEmpty())
                    put("text", text)
                }
            )
        }
    }

    suspend fun writeClipboard(text: String, label: String?): DeviceResult<JSONObject> {
        return withContext(Dispatchers.Main) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return@withContext DeviceResult.Error(500, "Serviço de área de transferência indisponível.")
            clipboard.setPrimaryClip(ClipData.newPlainText(label?.ifBlank { "Ponte Local" } ?: "Ponte Local", text))
            DeviceResult.Success(
                JSONObject().apply {
                    put("copied", true)
                    put("length", text.length)
                }
            )
        }
    }

    suspend fun readSensorsSnapshot(moduleAuthorized: Boolean): DeviceResult<JSONObject> {
        if (!moduleAuthorized) {
            return DeviceResult.Error(
                403,
                "Permissão do módulo Sensores está desligada. Habilite em Permissões no Ponte Local."
            )
        }
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return DeviceResult.Error(501, "SensorManager indisponível neste aparelho.")

        val targetTypes = listOf(
            Sensor.TYPE_ACCELEROMETER to "accelerometer",
            Sensor.TYPE_GYROSCOPE to "gyroscope",
            Sensor.TYPE_LIGHT to "light",
            Sensor.TYPE_MAGNETIC_FIELD to "magnetic_field",
            Sensor.TYPE_PRESSURE to "pressure",
            Sensor.TYPE_PROXIMITY to "proximity"
        )

        val readings = ConcurrentHashMap<String, FloatArray>()
        val listeners = mutableListOf<SensorEventListener>()

        try {
            for ((type, key) in targetTypes) {
                val sensor = sensorManager.getDefaultSensor(type) ?: continue
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent?) {
                        if (event != null && !readings.containsKey(key)) {
                            readings[key] = event.values.copyOf()
                        }
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                if (sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)) {
                    listeners.add(listener)
                }
            }

            if (listeners.isNotEmpty()) {
                delay(380L)
            }
        } finally {
            listeners.forEach { sensorManager.unregisterListener(it) }
        }

        val allSensors = sensorManager.getSensorList(Sensor.TYPE_ALL)
        val availableArr = JSONArray()
        allSensors.take(40).forEach { s ->
            availableArr.put(
                JSONObject().apply {
                    put("name", s.name)
                    put("type", s.type)
                    put("vendor", s.vendor)
                }
            )
        }

        val readingsObj = JSONObject()
        readings.forEach { (key, values) ->
            val arr = JSONArray()
            values.forEach { v -> arr.put(v.toDouble()) }
            readingsObj.put(key, arr)
        }

        return DeviceResult.Success(
            JSONObject().apply {
                put("readings", readingsObj)
                put("availableSensorCount", allSensors.size)
                put("availableSensors", availableArr)
            }
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun readLocationSnapshot(moduleAuthorized: Boolean): DeviceResult<JSONObject> {
        if (!moduleAuthorized) {
            return DeviceResult.Error(
                403,
                "Permissão do módulo Localização está desligada. Habilite em Permissões no Ponte Local."
            )
        }
        if (!hasLocationRuntimePermission()) {
            return DeviceResult.Error(
                403,
                "Permissão de localização do Android não foi concedida."
            )
        }

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return DeviceResult.Error(501, "LocationManager indisponível.")

        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).filter { provider ->
            try {
                locationManager.isProviderEnabled(provider)
            } catch (_: Exception) {
                false
            }
        }

        var location: Location? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && providers.isNotEmpty()) {
            val activeProvider = providers.first()
            location = withTimeoutOrNull(4500L) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    try {
                        locationManager.getCurrentLocation(
                            activeProvider,
                            signal,
                            ContextCompat.getMainExecutor(context)
                        ) { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }

        if (location == null) {
            val lastKnown = providers.mapNotNull { p ->
                try {
                    locationManager.getLastKnownLocation(p)
                } catch (_: Exception) {
                    null
                }
            }.maxByOrNull { it.time }
            location = lastKnown
        }

        if (location == null) {
            return DeviceResult.Error(
                503,
                "Localização indisponível no momento (GPS/rede sem posição fixada)."
            )
        }

        return DeviceResult.Success(
            JSONObject().apply {
                put("latitude", location.latitude)
                put("longitude", location.longitude)
                put("accuracyMeters", location.accuracy.toDouble())
                put("altitudeMeters", location.altitude)
                put("provider", location.provider ?: "unknown")
                put("timestamp", location.time)
            }
        )
    }

    fun setTorch(enabled: Boolean, moduleAuthorized: Boolean): DeviceResult<JSONObject> {
        if (enabled && !moduleAuthorized) {
            return DeviceResult.Error(
                403,
                "Permissão do módulo Lanterna está desligada. Habilite em Permissões no Ponte Local."
            )
        }
        if (enabled && !hasCameraRuntimePermission()) {
            return DeviceResult.Error(
                403,
                "Permissão de Câmera do Android não foi concedida para a Lanterna."
            )
        }
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return DeviceResult.Error(501, "CameraManager indisponível.")

        return try {
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return DeviceResult.Error(501, "Este aparelho não possui lanterna (flash) disponível.")

            cameraManager.setTorchMode(cameraId, enabled)
            _isTorchOn.value = enabled
            DeviceResult.Success(
                JSONObject().apply {
                    put("enabled", enabled)
                    put("cameraId", cameraId)
                }
            )
        } catch (e: Exception) {
            DeviceResult.Error(500, "Falha ao alterar lanterna: ${e.message}")
        }
    }

    fun forceTorchOff() {
        if (!_isTorchOn.value) return
        try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return
            cameraManager.setTorchMode(cameraId, false)
        } catch (_: Exception) {
            // Best effort during emergency stop.
        } finally {
            _isTorchOn.value = false
        }
    }
}
