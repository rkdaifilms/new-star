package com.newstar.live

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.webrtc.AudioTrack
import org.webrtc.EglBase
import org.webrtc.MediaConstraints
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class NativeWhepViewer private constructor(
    private val factory: PeerConnectionFactory,
    private val egl: EglBase,
    private val peer: PeerConnection,
    private val resourceUrl: String,
    private val videoTrack: AtomicReference<VideoTrack?>,
    private val rendererRef: AtomicReference<SurfaceViewRenderer?>
) {
    private val stopped = AtomicBoolean(false)

    fun attachRenderer(renderer: SurfaceViewRenderer) {
        if (stopped.get()) return
        if (rendererRef.getAndSet(renderer) === renderer) return
        runCatching {
            renderer.init(egl.eglBaseContext, null)
            renderer.setEnableHardwareScaler(true)
            renderer.setMirror(false)
            renderer.setScalingType(org.webrtc.RendererCommon.ScalingType.SCALE_ASPECT_FIT)
            videoTrack.get()?.addSink(renderer)
        }.onFailure { Log.w("NewStarWHEP", "Renderer attach failed", it) }
    }

    fun detachRenderer(renderer: SurfaceViewRenderer) {
        if (rendererRef.compareAndSet(renderer, null)) {
            videoTrack.get()?.removeSink(renderer)
        }
    }

    suspend fun stop() = withContext(Dispatchers.IO) {
        if (!stopped.compareAndSet(false, true)) return@withContext
        rendererRef.getAndSet(null)?.let { renderer -> runCatching { videoTrack.get()?.removeSink(renderer) } }
        runCatching {
            val connection = URL(resourceUrl).openConnection() as HttpURLConnection
            connection.requestMethod = "DELETE"
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.responseCode
            connection.disconnect()
        }
        runCatching { peer.close() }
        runCatching { peer.dispose() }
        runCatching { factory.dispose() }
        runCatching { egl.release() }
    }

    companion object {
        @Volatile private var initialized = false
        private val initLock = Any()

        private fun initialize(context: Context) {
            if (initialized) return
            synchronized(initLock) {
                if (initialized) return
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                        .createInitializationOptions()
                )
                initialized = true
            }
        }

        private suspend fun createOffer(peer: PeerConnection): SessionDescription =
            suspendCancellableCoroutine { continuation ->
                peer.createOffer(object : SdpObserver {
                    override fun onCreateSuccess(description: SessionDescription) {
                        if (continuation.isActive) continuation.resume(description)
                    }
                    override fun onSetSuccess() {}
                    override fun onCreateFailure(error: String) {
                        if (continuation.isActive) continuation.resumeWithException(IllegalStateException(error))
                    }
                    override fun onSetFailure(error: String) {}
                }, MediaConstraints())
            }

        private suspend fun setDescription(peer: PeerConnection, description: SessionDescription, local: Boolean) =
            suspendCancellableCoroutine<Unit> { continuation ->
                val observer = object : SdpObserver {
                    override fun onCreateSuccess(value: SessionDescription) {}
                    override fun onSetSuccess() {
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                    override fun onCreateFailure(error: String) {}
                    override fun onSetFailure(error: String) {
                        if (continuation.isActive) continuation.resumeWithException(IllegalStateException(error))
                    }
                }
                if (local) peer.setLocalDescription(observer, description)
                else peer.setRemoteDescription(observer, description)
            }

        suspend fun start(context: Context, whepUrl: String): NativeWhepViewer = withContext(Dispatchers.IO) {
            require(whepUrl.startsWith("https://")) { "LIVE playback URL अमान्य है।" }
            initialize(context)
            val egl = EglBase.create()
            val factory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(org.webrtc.DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
                .setVideoDecoderFactory(org.webrtc.DefaultVideoDecoderFactory(egl.eglBaseContext))
                .createPeerConnectionFactory()
            val gathered = CompletableDeferred<Unit>()
            val connected = CompletableDeferred<Unit>()
            val remoteVideo = AtomicReference<VideoTrack?>(null)
            val remoteRenderer = AtomicReference<SurfaceViewRenderer?>(null)
            var peer: PeerConnection? = null
            try {
                val iceServers = listOf(
                    PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer()
                )
                val config = PeerConnection.RTCConfiguration(iceServers).apply {
                    sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                }
                peer = factory.createPeerConnection(config, object : PeerConnection.Observer {
                    override fun onSignalingChange(state: PeerConnection.SignalingState) {}
                    override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
                        when (state) {
                            PeerConnection.IceConnectionState.CONNECTED,
                            PeerConnection.IceConnectionState.COMPLETED -> if (!connected.isCompleted) connected.complete(Unit)
                            PeerConnection.IceConnectionState.FAILED -> if (!connected.isCompleted) {
                                connected.completeExceptionally(IllegalStateException("LIVE media connection failed. Network relay connectivity is unavailable."))
                            }
                            else -> Unit
                        }
                    }
                    override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                    override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {
                        if (state == PeerConnection.IceGatheringState.COMPLETE && !gathered.isCompleted) gathered.complete(Unit)
                    }
                    override fun onIceCandidate(candidate: org.webrtc.IceCandidate) {}
                    override fun onIceCandidatesRemoved(candidates: Array<out org.webrtc.IceCandidate>) {}
                    override fun onAddStream(stream: org.webrtc.MediaStream) {}
                    override fun onRemoveStream(stream: org.webrtc.MediaStream) {}
                    override fun onDataChannel(channel: org.webrtc.DataChannel) {}
                    override fun onRenegotiationNeeded() {}
                    override fun onAddTrack(receiver: org.webrtc.RtpReceiver, streams: Array<out org.webrtc.MediaStream>) {
                        (receiver.track() as? VideoTrack)?.let { track ->
                            remoteVideo.set(track)
                            remoteRenderer.get()?.let { renderer -> track.addSink(renderer) }
                        }
                    }
                    override fun onTrack(transceiver: RtpTransceiver) {
                        (transceiver.receiver.track() as? VideoTrack)?.let { track ->
                            remoteVideo.set(track)
                            remoteRenderer.get()?.let { renderer -> track.addSink(renderer) }
                        }
                    }
                    override fun onConnectionChange(state: PeerConnection.PeerConnectionState) {
                        if (state == PeerConnection.PeerConnectionState.CONNECTED && !connected.isCompleted) connected.complete(Unit)
                        if (state == PeerConnection.PeerConnectionState.FAILED && !connected.isCompleted) {
                            connected.completeExceptionally(IllegalStateException("LIVE media connection failed."))
                        }
                    }
                }) ?: throw IllegalStateException("LIVE viewer PeerConnection create नहीं हुआ।")

                peer.addTransceiver(
                    MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                    RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
                )
                peer.addTransceiver(
                    MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                    RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
                )
                setDescription(peer, createOffer(peer), true)
                withTimeout(25000) { gathered.await() }
                val offer = peer.localDescription?.description
                    ?: throw IllegalStateException("LIVE viewer offer तैयार नहीं हुआ।")
                val response = withContext(Dispatchers.IO) {
                    val connection = URL(whepUrl).openConnection() as HttpURLConnection
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 20000
                    connection.readTimeout = 30000
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/sdp")
                    connection.setRequestProperty("Accept", "application/sdp")
                    connection.outputStream.use { it.write(offer.toByteArray(Charsets.UTF_8)) }
                    val status = connection.responseCode
                    val answer = (if (status in 200..299) connection.inputStream else connection.errorStream)
                        ?.bufferedReader()?.use { it.readText() }.orEmpty()
                    val location = connection.getHeaderField("Location")
                    connection.disconnect()
                    if (status !in 200..299) throw IllegalStateException("LIVE playback handshake failed ($status). " + answer.take(180))
                    if (answer.isBlank() || location.isNullOrBlank()) throw IllegalStateException("Cloudflare ने अधूरा WHEP session लौटाया।")
                    URL(URL(whepUrl), location).toString() to answer
                }
                setDescription(peer, SessionDescription(SessionDescription.Type.ANSWER, response.second), false)
                withTimeout(25000) { connected.await() }
                NativeWhepViewer(factory, egl, peer, response.first, remoteVideo, remoteRenderer)
            } catch (error: Exception) {
                runCatching { peer?.close(); peer?.dispose() }
                runCatching { factory.dispose() }
                runCatching { egl.release() }
                throw error
            }
        }
    }
}

@Composable
internal fun NativeWhepLivePlayer(whepUrl: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var viewer by remember(whepUrl) { mutableStateOf<NativeWhepViewer?>(null) }
    var loading by remember(whepUrl) { mutableStateOf(true) }
    var notice by remember(whepUrl) { mutableStateOf("LIVE stream से connect हो रहा है…") }
    val renderer = remember(whepUrl) { SurfaceViewRenderer(context) }

    LaunchedEffect(whepUrl) {
        loading = true
        try {
            viewer = NativeWhepViewer.start(context, whepUrl)
            notice = "● LIVE"
        } catch (error: Exception) {
            notice = error.message ?: "LIVE stream connect नहीं हुआ।"
        } finally {
            loading = false
        }
    }
    DisposableEffect(viewer, renderer) {
        viewer?.attachRenderer(renderer)
        onDispose { viewer?.detachRenderer(renderer) }
    }
    DisposableEffect(whepUrl, renderer) {
        onDispose {
            renderer.release()
            val active = viewer
            if (active != null) {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
                    runCatching { active.stop() }
                }
            }
        }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AndroidView(factory = { renderer }, modifier = Modifier.fillMaxWidth().height(220.dp))
        if (loading) CircularProgressIndicator()
        Text(notice, style = MaterialTheme.typography.bodySmall,
            color = if (notice.startsWith("●")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
