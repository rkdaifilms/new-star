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
import org.webrtc.audio.JavaAudioDeviceModule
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
    private var includeMic = false
    private var texture: SurfaceTextureHelper? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private val stopped = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { stopStreaming(); return START_NOT_STICKY }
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
                track.setEnabled(requested)
                includeMic = requested
                emit(
                    "connected",
                    if (requested) "Gaming screen और microphone चालू हैं।"
                    else "Gaming screen चालू है; microphone mute है।"
                )
            }
            return START_NOT_STICKY
        }
        if (intent?.action == START) {
            includeMic = intent.getBooleanExtra(INCLUDE_MIC, false) &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            val foregroundTypes = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                if (includeMic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), foregroundTypes)
            Thread {
                try { startStreaming(intent) }
                catch (e: Exception) { emit("error", e.message ?: "Native stream failed"); stopStreaming() }
            }.start()
        }
        return START_NOT_STICKY
    }

    private var sfuSessionId: String? = null
    private var sfuRoomId: String? = null
    private var sfuSession: NativeSession? = null
    private var sfuTrackMids = org.json.JSONArray()

    private fun startStreaming(intent: Intent) {
        val resultCode = intent.getIntExtra(RESULT_CODE, 0)
        @Suppress("DEPRECATION")
        val permissionData = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(RESULT_DATA, Intent::class.java) else intent.getParcelableExtra(RESULT_DATA)
        val roomId = intent.getStringExtra(ROOM_ID)?.takeIf { it.isNotBlank() }
            ?: error("Gaming LIVE room ID missing.")
        require(resultCode == android.app.Activity.RESULT_OK && permissionData != null) { "Screen permission was not granted." }
        val session = NativeSessionStore.load(this) ?: error("Login session expired. Sign in again before starting Gaming LIVE.")
        sfuRoomId = roomId
        sfuSession = session

        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(applicationContext).createInitializationOptions())
        egl = EglBase.create()
        val factoryBuilder = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl!!.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl!!.eglBaseContext))
        if (includeMic) {
            audioDeviceModule = JavaAudioDeviceModule.builder(applicationContext).createAudioDeviceModule()
            factoryBuilder.setAudioDeviceModule(audioDeviceModule!!)
        }
        factory = factoryBuilder.createPeerConnectionFactory()
        texture = SurfaceTextureHelper.create("NewStarScreenCapture", egl!!.eglBaseContext)
        source = factory!!.createVideoSource(false)
        capturer = ScreenCapturerAndroid(permissionData, object : MediaProjection.Callback() {
            override fun onStop() { emit("error", "Android screen sharing was stopped."); stopStreaming() }
        })
        capturer!!.initialize(texture!!, applicationContext, source!!.capturerObserver)
        capturer!!.startCapture(1920, 1080, 30)
        track = factory!!.createVideoTrack("newstar-screen", source)
        if (includeMic) {
            audioSource = factory!!.createAudioSource(MediaConstraints())
            audioTrack = factory!!.createAudioTrack("newstar-microphone", audioSource!!)
            audioTrack!!.setEnabled(true)
        }

        val sfuId = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            NativeLiveRepository.createSfuSession(roomId, "publisher", session)
        }
        sfuSessionId = sfuId
        val iceServers = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            NativeLiveRepository.toPeerConnectionIceServers(NativeLiveRepository.getTurnIceServers(session))
        }
        val connected = CountDownLatch(1)
        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                if (state == PeerConnection.IceConnectionState.CONNECTED || state == PeerConnection.IceConnectionState.COMPLETED) connected.countDown()
                if (state == PeerConnection.IceConnectionState.FAILED) emit("error", "Cloudflare SFU network connection failed.")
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
        peer = factory!!.createPeerConnection(PeerConnection.RTCConfiguration(iceServers), observer)
            ?: error("Could not create Cloudflare SFU peer connection.")
        val videoTransceiver = peer!!.addTransceiver(
            track, RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_ONLY)
        ) ?: error("Could not create Gaming screen media track.")
        val audioTransceiver = audioTrack?.let {
            peer!!.addTransceiver(it, RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_ONLY))
        }
        val offer = createOffer(peer!!)
        setDescription(peer!!, offer, true)
        awaitIceGathering(peer!!)
        val localSdp = peer!!.localDescription?.description ?: error("Gaming LIVE SDP offer is empty.")
        val tracks = org.json.JSONArray().put(org.json.JSONObject()
            .put("location", "local").put("trackName", "camera")
            .put("mid", videoTransceiver.mid ?: error("Gaming screen media MID missing.")))
        audioTransceiver?.let {
            tracks.put(org.json.JSONObject().put("location", "local").put("trackName", "microphone")
                .put("mid", it.mid ?: error("Gaming microphone media MID missing.")))
        }
        val response = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            NativeLiveRepository.publishSfuTracks(roomId, sfuId, localSdp, tracks, session)
        }
        val answer = response.optJSONObject("sessionDescription") ?: error("Cloudflare SFU did not return an SDP answer.")
        val answerSdp = answer.optString("sdp")
        require(answer.optString("type") == "answer" && answerSdp.isNotBlank()) { "Cloudflare SFU returned an invalid SDP answer." }
        setDescription(peer!!, SessionDescription(SessionDescription.Type.ANSWER, answerSdp), false)
        sfuTrackMids = org.json.JSONArray().apply {
            for (i in 0 until tracks.length()) put(org.json.JSONObject().put("mid", tracks.getJSONObject(i).getString("mid")))
        }
        emit("connecting", "Cloudflare SFU accepted the Gaming LIVE tracks; checking media connection.")
        if (!connected.await(25, TimeUnit.SECONDS)) error("Cloudflare SFU accepted the Gaming LIVE offer, but media did not connect.")
        emit("connected", if (includeMic) "Gaming screen and microphone are connected to New Star LIVE."
            else "Gaming screen connected to New Star LIVE. Microphone is off.")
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
        val roomId = sfuRoomId
        val sessionId = sfuSessionId
        val session = sfuSession
        val mids = sfuTrackMids
        if (roomId != null && sessionId != null && session != null) {
            Thread {
                runCatching {
                    kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                        if (mids.length() > 0) NativeLiveRepository.closeSfuSession(roomId, sessionId, mids, session)
                        else NativeLiveRepository.abandonSfuSession(roomId, sessionId, session)
                    }
                }.onFailure {
                    runCatching {
                        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                            NativeLiveRepository.abandonSfuSession(roomId, sessionId, session)
                        }
                    }
                }
            }.start()
        }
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
        sendBroadcast(Intent(STATUS).setPackage(packageName).putExtra("status", status).putExtra("message", message).putExtra("resource", resource).putExtra("mic_available", audioTrack != null).putExtra("mic_enabled", audioTrack?.enabled() == true))
    }

    override fun onDestroy() { stopStreaming(); super.onDestroy() }

    companion object {
        const val START = "com.newstar.live.START"
        const val STOP = "com.newstar.live.STOP"
        const val SET_MIC = "com.newstar.live.SET_MIC"
        const val MIC_ENABLED = "mic_enabled"
        const val STATUS = "com.newstar.live.STATUS"
        const val RESULT_CODE = "result_code"
        const val RESULT_DATA = "result_data"
        const val ROOM_ID = "room_id"
        const val INCLUDE_MIC = "include_mic"
        private const val CHANNEL = "newstar_gaming_live"
        private const val NOTIFICATION_ID = 7041
    }
}
