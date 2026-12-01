package com.ahmed.qabda

import android.app.Notification
import android.app.Service
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.SystemClock
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import com.google.mediapipe.framework.image.MediaImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.*
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.sqrt

class QabdaCameraService : LifecycleService() {
    companion object {
        const val ACTION_START = "com.ahmed.qabda.START"
        const val ACTION_STOP = "com.ahmed.qabda.STOP"
        const val ACTION_STATUS = "com.ahmed.qabda.STATUS"
        const val EXTRA_STATUS = "status"
        private const val CHANNEL_ID = "qabda_camera"
        private const val SERVICE_ID = "com.ahmed.qabda.transfer"
    }

    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private var cameraProvider: ProcessCameraProvider? = null
    private var handLandmarker: HandLandmarker? = null
    private var lastGestureAt = 0L
    private var lastGesture = ""
    private var connections: ConnectionsClient? = null
    private var connectedEndpoint: String? = null
    private val endpoints = linkedSetOf<String>()
    private val receivedPayloads = mutableMapOf<Long, Payload>()
    @Volatile private var receiveArmed = false
    private var pendingReceivedFile: File? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return Service.START_NOT_STICKY
        }
        createNotificationChannel()
        startForeground(41, buildNotification("الكاميرا والاتصال القريب قيد التشغيل"))
        try {
            connections = Nearby.getConnectionsClient(this)
            startNearby()
            startCamera()
            sendStatus("قبضة تعمل: وجّه الكف نحو الكاميرا")
        } catch (e: Exception) {
            sendStatus("تعذر بدء الخدمة: ${e.localizedMessage ?: "تحقق من الأذونات"}")
            stopSelf()
        }
        return Service.START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "قبضة - اكتشاف الإيماءات", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(message: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("قبضة QABDA")
            .setContentText(message)
            .setOngoing(true)
            .build()

    private fun sendStatus(value: String) {
        sendBroadcast(Intent(ACTION_STATUS).setPackage(packageName).putExtra(EXTRA_STATUS, value))
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).notify(41, buildNotification(value))
        }
    }

    private fun startCamera() {
        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build())
            .setRunningMode(RunningMode.VIDEO)
            .setNumHands(1)
            .setMinHandDetectionConfidence(0.55f)
            .setMinHandPresenceConfidence(0.55f)
            .setMinTrackingConfidence(0.5f)
            .build()
        handLandmarker = HandLandmarker.createFromOptions(this, options)
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                cameraProvider = providerFuture.get()
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(cameraExecutor) { proxy ->
                    val mediaImage = proxy.image
                    if (mediaImage == null) {
                        proxy.close()
                    } else {
                        try {
                            val mpImage = MediaImageBuilder(mediaImage).build()
                            val processing = ImageProcessingOptions.builder()
                                .setRotationDegrees(proxy.imageInfo.rotationDegrees)
                                .build()
                            val timestamp = SystemClock.uptimeMillis()
                            val result = handLandmarker?.detectForVideo(mpImage, processing, timestamp)
                            if (result != null) onHandResult(result)
                        } catch (e: Exception) {
                            sendStatus("تعذر تحليل إطار الكاميرا: ${e.localizedMessage}")
                        } finally {
                            proxy.close()
                        }
                    }
                }
                cameraProvider?.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
            } catch (e: Exception) {
                sendStatus("تعذر تشغيل الكاميرا الأمامية: ${e.localizedMessage}")
            }
        }, mainExecutor)
    }

    private fun onHandResult(result: HandLandmarkerResult) {
        val hand = result.landmarks().firstOrNull() ?: return
        if (hand.size < 21) return
        val wrist = hand[0]
        val tips = intArrayOf(8, 12, 16, 20)
        val pips = intArrayOf(6, 10, 14, 18)
        var curled = 0
        var extended = 0
        for (i in tips.indices) {
            val tip = hand[tips[i]]
            val pip = hand[pips[i]]
            val tipDistance = distance(tip.x(), tip.y(), wrist.x(), wrist.y())
            val pipDistance = distance(pip.x(), pip.y(), wrist.x(), wrist.y())
            if (tipDistance < pipDistance * 0.92f) curled++ else if (tipDistance > pipDistance * 1.12f) extended++
        }
        val gesture = when {
            curled >= 3 -> "FIST"
            extended >= 3 -> "PALM"
            else -> ""
        }
        val now = SystemClock.elapsedRealtime()
        if (gesture.isNotEmpty() && (gesture != lastGesture || now - lastGestureAt > 1800L)) {
            lastGesture = gesture
            lastGestureAt = now
            if (gesture == "FIST") onFist()
            if (gesture == "PALM") onOpenPalm()
        }
        if (gesture.isEmpty() && now - lastGestureAt > 450L) lastGesture = ""
    }

    private fun distance(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x1 - x2
        val dy = y1 - y2
        return sqrt(dx * dx + dy * dy)
    }

    private fun onFist() {
        val raw = getSharedPreferences("qabda", MODE_PRIVATE).getString("selected_image", null)
        if (raw.isNullOrBlank()) {
            sendStatus("رصدنا قبضة اليد. شارك صورة إلى قبضة أو اختر صورة أولاً")
            return
        }
        val endpoint = connectedEndpoint
        if (endpoint == null) {
            sendStatus("رصدنا القبضة، لكن لا يوجد هاتف متصل بعد")
            return
        }
        cameraExecutor.execute {
            try {
                val source = Uri.parse(raw)
                val file = File(cacheDir, "qabda-send-${System.currentTimeMillis()}.jpg")
                contentResolver.openInputStream(source).use { input ->
                    requireNotNull(input) { "تعذر قراءة الصورة المحددة" }.let { stream ->
                        file.outputStream().use { output -> stream.copyTo(output) }
                    }
                }
                connections?.sendPayload(endpoint, Payload.fromFile(file))
                sendStatus("تم إرسال الصورة إلى الهاتف المتصل")
            } catch (e: Exception) {
                sendStatus("فشل إرسال الصورة: ${e.localizedMessage}")
            }
        }
    }

    private fun onOpenPalm() {
        receiveArmed = true
        sendStatus("رصدنا الكف المفتوح: وضع استقبال الصور مفعّل")
        pendingReceivedFile?.let { saveToGallery(it); pendingReceivedFile = null }
    }

    private fun startNearby() {
        val client = connections ?: return
        val strategy = Strategy.P2P_POINT_TO_POINT
        val advertising = AdvertisingOptions.Builder().setStrategy(strategy).build()
        val discovery = DiscoveryOptions.Builder().setStrategy(strategy).build()
        client.startAdvertising("QABDA-${Build.MODEL}", SERVICE_ID, connectionLifecycle, advertising)
            .addOnFailureListener { sendStatus("تعذر إعلان الهاتف القريب: ${it.localizedMessage}") }
        client.startDiscovery(SERVICE_ID, endpointDiscovery, discovery)
            .addOnFailureListener { sendStatus("تعذر البحث عن الهاتف الآخر: ${it.localizedMessage}") }
    }

    private val endpointDiscovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val client = connections ?: return
            if (connectedEndpoint == null && !endpoints.contains(endpointId)) {
                endpoints.add(endpointId)
                client.requestConnection("QABDA-${Build.MODEL}", endpointId, connectionLifecycle)
                    .addOnFailureListener {
                        endpoints.remove(endpointId)
                        sendStatus("تعذر طلب الاتصال بالهاتف القريب: ${it.localizedMessage}")
                    }
            }
        }
        override fun onEndpointLost(endpointId: String) { endpoints.remove(endpointId) }
    }

    private val connectionLifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            connections?.acceptConnection(endpointId, payloadCallback)
                ?.addOnFailureListener { sendStatus("تعذر قبول اتصال الهاتف الآخر") }
        }
        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.isSuccess()) {
                connectedEndpoint = endpointId
                sendStatus("اتصل الهاتف القريب بنجاح")
            } else {
                endpoints.remove(endpointId)
                sendStatus("تعذر إنشاء الاتصال. أعد المحاولة")
            }
        }
        override fun onDisconnected(endpointId: String) {
            if (connectedEndpoint == endpointId) connectedEndpoint = null
            endpoints.remove(endpointId)
            sendStatus("انقطع اتصال الهاتف الآخر. يجري البحث مجدداً")
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type == Payload.Type.FILE) receivedPayloads[payload.id] = payload
        }
        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.status == PayloadTransferUpdate.Status.SUCCESS) {
                val payload = receivedPayloads.remove(update.payloadId) ?: return
                try {
                    val file = payload.asFile()?.asJavaFile() ?: throw IllegalStateException("ملف الصورة المستلمة غير متاح")
                    if (receiveArmed) saveToGallery(file) else {
                        pendingReceivedFile = File(cacheDir, "qabda-received-${System.currentTimeMillis()}.jpg")
                        file.copyTo(pendingReceivedFile!!, overwrite = true)
                        sendStatus("وصلت صورة. افتح كفك أمام الكاميرا لحفظها في المعرض")
                    }
                } catch (e: Exception) {
                    sendStatus("وصلت بيانات الصورة لكن تعذر حفظها: ${e.localizedMessage}")
                }
            } else if (update.status == PayloadTransferUpdate.Status.FAILURE) {
                receivedPayloads.remove(update.payloadId)
                sendStatus("فشل نقل الصورة")
            }
        }
    }

    private fun saveToGallery(file: File) {
        try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "QABDA-${System.currentTimeMillis()}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/QABDA")
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("تعذر إنشاء ملف الصورة")
            contentResolver.openOutputStream(uri).use { output ->
                requireNotNull(output) { "تعذر فتح ملف الحفظ" }.write(file.readBytes())
            }
            receiveArmed = false
            sendStatus("اكتمل الاستقبال وحُفظت الصورة في Pictures/QABDA")
        } catch (e: Exception) {
            sendStatus("تعذر حفظ الصورة: ${e.localizedMessage}")
        }
    }

    override fun onDestroy() {
        try {
            cameraProvider?.unbindAll()
            handLandmarker?.close()
            connections?.stopAdvertising()
            connections?.stopDiscovery()
            connectedEndpoint?.let { connections?.disconnectFromEndpoint(it) }
        } catch (_: Exception) {}
        cameraExecutor.shutdown()
        super.onDestroy()
    }
}