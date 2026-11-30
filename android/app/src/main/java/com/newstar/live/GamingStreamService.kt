package com.newstar.live

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjection
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import android.content.pm.ServiceInfo
import org.webrtc.*
import org.json.JSONArray
import org.webrtc.audio.JavaAudioDeviceModule
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class GamingStreamService : Service() {
    private var capturer: ScreenCapturerAndroid? = null
    private var egl: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var peer: PeerConnection? = null
    private var source: VideoSource? = null
    private var track: VideoTrack? = null
    private var audioSource: AudioSource? = null
    private var audioTrack: org.webrtc.AudioTrack? = null
    @Volatile private var includeMic = false
    @Volatile private var paused = false
    private var includeSystemAudio = false
    private var screenAudioCapture: GamingScreenAudioCapture? = null
    private var texture: SurfaceTextureHelper? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var whipResource: String? = null
    private val stopped = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { stopStreaming(); return START_NOT_STICKY }
        if (intent?.action == PAUSE) {
            if (track == null) emit("error", "Screen stream अभी तैयार नहीं है।")
            else {
                paused = true
                track?.setEnabled(false)
                audioTrack?.setEnabled(false)
                emit("paused", "Gaming LIVE रुकी हुई है। Resume दबाने पर इसी session से फिर शुरू होगी।")
            }
            return START_NOT_STICKY
        }
        if (intent?.action == RESUME) {
            if (track == null) emit("error", "Screen stream उपलब्ध नहीं है। LIVE दोबारा शुरू करें।")
            else {
                paused = false
                track?.setEnabled(true)
                audioTrack?.setEnabled(includeMic || includeSystemAudio)
                emit("connected", "Gaming LIVE फिर से चालू है।")
            }
            return START_NOT_STICKY
        }
        if (intent?.action == SET_MIC) {
            val requested = intent.getBooleanExtra(MIC_ENABLED, false)
            val track = audioTrack
            val permissionGranted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (track == null) {
                emit("error", "इस Gaming LIVE session में microphone track उपलब्ध नहीं है।")
            } else if (requested && !permissionGranted) {
                track.setEnabled(false)
                includeMic = false
                emit("error", "Microphone permission उपलब्ध नहीं है। Android Settings में अनुमति देने के बाद नया Gaming LIVE शुरू करें।")
            } else {
                includeMic = requested
                track.setEnabled(!paused && (requested || includeSystemAudio))
                emit(
                    "connected",
                    when {
                        requested && includeSystemAudio -> "Gaming screen, microphone और supported game audio चालू हैं।"
                        requested -> "Gaming screen और microphone चालू हैं।"
                        includeSystemAudio -> "Gaming screen और supported game audio चालू हैं; microphone mute है।"
                        else -> "Gaming screen चालू है; microphone mute है।"
                    }
                )
            }
            return START_NOT_STICKY
        }
        if (intent?.action == START) {
            val audioPermissionGranted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            includeMic = intent.getBooleanExtra(INCLUDE_MIC, false) && audioPermissionGranted
            includeSystemAudio = intent.getBooleanExtra(INCLUDE_SYSTEM_AUDIO, false) &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && audioPermissionGranted
            if (intent.getBooleanExtra(INCLUDE_SYSTEM_AUDIO, false) && !includeSystemAudio) {
                emit("audio_warning", "Game audio के लिए Android 10+ और RECORD_AUDIO permission जरूरी है। Screen LIVE जारी रहेगी।")
            }
            // WebRTC's audio device module owns the microphone AudioRecord used by
            // the PCM mixer. Android 14+ requires the microphone foreground-service
            // type whenever that recorder is active, even while mic samples are muted.
            val audioForegroundType = if (
                (includeMic || includeSystemAudio) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
            ) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            val foregroundTypes =
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or audioForegroundType
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), foregroundTypes)
            Thread {
                try { startStreaming(intent) }
                catch (e: Exception) { emit("error", e.message ?: "Native stream failed"); stopStreaming() }
            }.start()
        }
        return START_NOT_STICKY
    }

    private fun startStreaming(intent: Intent) {
        val resultCode = intent.getIntExtra(RESULT_CODE, 0)
        @Suppress("DEPRECATION")
        val permissionData = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(RESULT_DATA, Intent::class.java) else intent.getParcelableExtra(RESULT_DATA)
        val captureWidth = intent.getIntExtra(CAPTURE_WIDTH, 1920).coerceIn(640, 1920)
        val captureHeight = intent.getIntExtra(CAPTURE_HEIGHT, 1080).coerceIn(360, 1080)
        val whipUrl = intent.getStringExtra(WHIP_URL) ?: error("Missing WHIP endpoint.")
        val endpoint = java.net.URI(whipUrl)
        require(endpoint.scheme.equals("https", ignoreCase = true) && !endpoint.host.isNullOrBlank() &&
            endpoint.userInfo == null && endpoint.fragment == null) {
            "Cloudflare WHIP endpoint must be a valid HTTPS URL."
        }
        require(resultCode == android.app.Activity.RESULT_OK && permissionData != null) { "Screen permission was not granted." }

        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(applicationContext).createInitializationOptions())
        egl = EglBase.create()
        val factoryBuilder = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl!!.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl!!.eglBaseContext))
        if (includeMic || includeSystemAudio) {
            val audioBuilder = JavaAudioDeviceModule.builder(applicationContext)
                .setAudioFormat(android.media.AudioFormat.ENCODING_PCM_16BIT)
            if (includeSystemAudio && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val playbackCapture = GamingScreenAudioCapture(
                    projectionProvider = { capturer?.getMediaProjection() },
                    microphoneEnabled = { includeMic },
                    onUnavailable = { message -> emit("audio_warning", message) },
                    onReady = {
                        emit("audio_ready", "Android internal audio capture शुरू हो गया। Game की audio policy के अनुसार आवाज़ उपलब्ध हो सकती है या block हो सकती है।")
                    }
                )
                screenAudioCapture = playbackCapture
                audioBuilder.setAudioBufferCallback(playbackCapture)
            }
            audioDeviceModule = audioBuilder.createAudioDeviceModule()
            factoryBuilder.setAudioDeviceModule(audioDeviceModule!!)
        }
        factory = factoryBuilder.createPeerConnectionFactory()

        texture = SurfaceTextureHelper.create("NewStarScreenCapture", egl!!.eglBaseContext)
        source = factory!!.createVideoSource(false)
        capturer = ScreenCapturerAndroid(permissionData, object : MediaProjection.Callback() {
            override fun onStop() { emit("error", "Android screen sharing was stopped."); stopStreaming() }
        })
        capturer!!.initialize(texture!!, applicationContext, source!!.capturerObserver)
        capturer!!.startCapture(captureWidth, captureHeight, 30)
        track = factory!!.createVideoTrack("newstar-screen", source)
        if (includeMic || includeSystemAudio) {
            audioSource = factory!!.createAudioSource(MediaConstraints())
            audioTrack = factory!!.createAudioTrack("newstar-audio", audioSource!!)
            // Keep the WebRTC track alive for system audio while the creator mutes the mic.
            audioTrack!!.setEnabled(!paused)
        }

        val connected = CountDownLatch(1)
        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                if (state == PeerConnection.IceConnectionState.CONNECTED || state == PeerConnection.IceConnectionState.COMPLETED) connected.countDown()
                if (state == PeerConnection.IceConnectionState.FAILED) emit("error", "WebRTC network connection failed.")
            }
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidate(candidate: IceCandidate?) {}
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
        }
        val iceServers = parseIceServers(intent.getStringExtra(ICE_SERVERS_JSON))
        peer = factory!!.createPeerConnection(PeerConnection.RTCConfiguration(iceServers), observer)
            ?: error("Could not create WebRTC connection.")
        peer!!.addTrack(track, listOf("newstar-screen"))
        audioTrack?.let { peer!!.addTrack(it, listOf("newstar-screen")) }

        val offer = createOffer(peer!!)
        setDescription(peer!!, offer, true)
        awaitIceGathering(peer!!)
        val localSdp = peer!!.localDescription?.description ?: error("WebRTC offer is empty.")
        val connection = URL(whipUrl).openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = 15000
        connection.readTimeout = 20000
        connection.setRequestProperty("Content-Type", "application/sdp")
        connection.setRequestProperty("Accept", "application/sdp")
        connection.outputStream.use { it.write(localSdp.toByteArray(Charsets.UTF_8)) }
        val status = connection.responseCode
        if (status !in 200..299) {
            val detail = runCatching { connection.errorStream?.bufferedReader()?.readText() }.getOrNull().orEmpty()
            error("Cloudflare WHIP rejected the stream (" + status + "): " + detail.take(160))
        }
        val answer = connection.inputStream.bufferedReader().use { it.readText() }
        whipResource = connection.getHeaderField("Location")?.let { URL(URL(whipUrl), it).toString() }
        connection.disconnect()
        require(answer.isNotBlank()) { "Cloudflare returned an empty SDP answer." }
        setDescription(peer!!, SessionDescription(SessionDescription.Type.ANSWER, answer), false)
        emit("connecting", "Cloudflare accepted the screen stream; checking media connection.")
        if (!connected.await(20, TimeUnit.SECONDS)) error("Cloudflare accepted WHIP, but the WebRTC media connection did not become active.")
        emit(
            "connected",
            when {
                includeMic && includeSystemAudio -> "Gaming screen, microphone और supported game audio Cloudflare से connected हैं।"
                includeSystemAudio -> "Gaming screen और supported game audio connected हैं; microphone mute है।"
                includeMic -> "Gaming screen and microphone are connected to Cloudflare."
                else -> "Gaming screen connected to Cloudflare. Microphone is off."
            },
            whipResource ?: ""
        )
    }

    private fun parseIceServers(raw: String?): List<PeerConnection.IceServer> {
        val parsed = runCatching { JSONArray(raw ?: "[]") }.getOrNull()
        val servers = ArrayList<PeerConnection.IceServer>()
        if (parsed != null) {
            for (index in 0 until parsed.length()) {
                val item = parsed.optJSONObject(index) ?: continue
                val urlsValue = item.opt("urls")
                val urls = when (urlsValue) {
                    is JSONArray -> (0 until urlsValue.length())
                        .mapNotNull { urlsValue.optString(it).takeIf(String::isNotBlank) }
                    is String -> listOf(urlsValue).filter(String::isNotBlank)
                    else -> emptyList()
                }
                if (urls.isEmpty()) continue
                val builder = PeerConnection.IceServer.builder(urls)
                val username = item.optString("username")
                val credential = item.optString("credential")
                if (username.isNotBlank()) builder.setUsername(username)
                if (credential.isNotBlank()) builder.setPassword(credential)
                servers.add(builder.createIceServer())
            }
        }
        // Keep a safe connectivity fallback if TURN credentials are not configured.
        if (servers.isEmpty()) {
            servers.add(PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer())
        }
        return servers
    }

    private fun createOffer(pc: PeerConnection): SessionDescription {
        val latch = CountDownLatch(1)
        var result: SessionDescription? = null
        var failure: String? = null
        pc.createOffer(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription?) { result = sdp; latch.countDown() }
            override fun onSetSuccess() {}
            override fun onCreateFailure(error: String?) { failure = error; latch.countDown() }
            override fun onSetFailure(error: String?) { failure = error; latch.countDown() }
        }, MediaConstraints())
        check(latch.await(15, TimeUnit.SECONDS)) { "Timed out creating WebRTC offer." }
        return result ?: error(failure ?: "Could not create WebRTC offer.")
    }

    private fun setDescription(pc: PeerConnection, sdp: SessionDescription, local: Boolean) {
        val latch = CountDownLatch(1)
        var failure: String? = null
        val callback = object : SdpObserver {
            override fun onSetSuccess() { latch.countDown() }
            override fun onSetFailure(error: String?) { failure = error; latch.countDown() }
            override fun onCreateSuccess(sdp: SessionDescription?) {}
            override fun onCreateFailure(error: String?) {}
        }
        if (local) pc.setLocalDescription(callback, sdp) else pc.setRemoteDescription(callback, sdp)
        check(latch.await(15, TimeUnit.SECONDS)) { "Timed out applying WebRTC session description." }
        check(failure == null) { failure ?: "Could not apply WebRTC session description." }
    }

    private fun awaitIceGathering(pc: PeerConnection) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12)
        while (pc.iceGatheringState() != PeerConnection.IceGatheringState.COMPLETE && System.nanoTime() < deadline) Thread.sleep(100)
        check(pc.iceGatheringState() == PeerConnection.IceGatheringState.COMPLETE) { "ICE gathering timed out." }
    }

    private fun stopStreaming() {
        if (!stopped.compareAndSet(false, true)) return
        runCatching {
            whipResource?.let {
                val c = URL(it).openConnection() as HttpURLConnection
                c.requestMethod = "DELETE"; c.connectTimeout = 5000; c.readTimeout = 5000
                c.responseCode; c.disconnect()
            }
        }
        runCatching { screenAudioCapture?.release() }
        screenAudioCapture = null
        runCatching { capturer?.stopCapture() }
        runCatching { peer?.close() }
        runCatching { track?.dispose() }
        runCatching { audioTrack?.dispose() }
        runCatching { audioSource?.dispose() }
        runCatching { capturer?.dispose() }
        runCatching { source?.dispose() }
        runCatching { texture?.dispose() }
        runCatching { factory?.dispose() }
        runCatching { audioDeviceModule?.release() }
        runCatching { egl?.release() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(CHANNEL, "Gaming LIVE", NotificationManager.IMPORTANCE_LOW))
        val stopIntent = Intent(this, GamingStreamService::class.java).apply { action = STOP }
        val stopPendingIntent = PendingIntent.getService(
            this,
            NOTIFICATION_ID,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("New Star Gaming LIVE")
            .setContentText("Screen sharing is active")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop LIVE", stopPendingIntent)
            .build()
    }

    private fun emit(status: String, message: String, resource: String = "") {
        sendBroadcast(
            Intent(STATUS).setPackage(packageName)
                .putExtra("status", status)
                .putExtra("message", message)
                .putExtra("resource", resource)
                .putExtra("mic_available", audioTrack != null)
                .putExtra("mic_enabled", includeMic)
                .putExtra("system_audio_requested", includeSystemAudio)
        )
    }

    override fun onDestroy() { stopStreaming(); super.onDestroy() }

    companion object {
        const val START = "com.newstar.live.START"
        const val STOP = "com.newstar.live.STOP"
        const val SET_MIC = "com.newstar.live.SET_MIC"
        const val PAUSE = "com.newstar.live.PAUSE"
        const val RESUME = "com.newstar.live.RESUME"
        const val MIC_ENABLED = "mic_enabled"
        const val CAPTURE_WIDTH = "capture_width"
        const val CAPTURE_HEIGHT = "capture_height"
        const val STATUS = "com.newstar.live.STATUS"
        const val RESULT_CODE = "result_code"
        const val RESULT_DATA = "result_data"
        const val WHIP_URL = "whip_url"
        const val ICE_SERVERS_JSON = "ice_servers_json"
        const val INCLUDE_MIC = "include_mic"
        const val INCLUDE_SYSTEM_AUDIO = "include_system_audio"
        private const val CHANNEL = "newstar_gaming_live"
        private const val NOTIFICATION_ID = 7041
    }
}
