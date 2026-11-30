package com.newstar.live

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.webrtc.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Cloudflare Stream WHEP host playback; distinct from the SFU guest-track subscriber. */
internal class NativeWhepViewer private constructor(
    private val factory: PeerConnectionFactory,
    private val egl: EglBase,
    private val peer: PeerConnection,
    private val endpoint: String
) {
    private val stopped = AtomicBoolean(false)
    private val mutableConnectionState = MutableStateFlow("Cloudflare LIVE से connection बनाया जा रहा है…")
    val connectionState = mutableConnectionState.asStateFlow()
    @Volatile private var resourceUrl: String? = null
    @Volatile private var renderer: SurfaceViewRenderer? = null
    @Volatile private var video: VideoTrack? = null

    fun attach(target: SurfaceViewRenderer) {
        check(!stopped.get())
        target.init(egl.eglBaseContext, null)
        target.setEnableHardwareScaler(true)
        target.setMirror(false)
        renderer?.let { old -> video?.removeSink(old) }
        renderer = target
        video?.addSink(target)
    }

    fun detach(target: SurfaceViewRenderer) {
        if (renderer !== target) return
        video?.removeSink(target)
        renderer = null
    }

    private fun updateIceState(state: PeerConnection.IceConnectionState) {
        if (stopped.get()) return
        mutableConnectionState.value = when (state) {
            PeerConnection.IceConnectionState.NEW -> "LIVE host से connection तैयार हो रहा है…"
            PeerConnection.IceConnectionState.CHECKING -> "LIVE host से सुरक्षित connection बनाया जा रहा है…"
            PeerConnection.IceConnectionState.CONNECTED, PeerConnection.IceConnectionState.COMPLETED -> "LIVE host connected"
            PeerConnection.IceConnectionState.DISCONNECTED -> "Network connection रुका है; reconnect का इंतज़ार है…"
            PeerConnection.IceConnectionState.FAILED -> "LIVE connection fail हुआ। Network जाँचकर दोबारा कोशिश करें।"
            PeerConnection.IceConnectionState.CLOSED -> "LIVE playback बंद है।"
        }
    }

    private fun updatePeerState(state: PeerConnection.PeerConnectionState) {
        if (stopped.get()) return
        when (state) {
            PeerConnection.PeerConnectionState.CONNECTING -> mutableConnectionState.value = "LIVE host से connect हो रहा है…"
            PeerConnection.PeerConnectionState.CONNECTED -> mutableConnectionState.value = "LIVE host connected"
            PeerConnection.PeerConnectionState.DISCONNECTED -> mutableConnectionState.value = "Network connection रुका है; reconnect का इंतज़ार है…"
            PeerConnection.PeerConnectionState.FAILED -> mutableConnectionState.value = "LIVE connection fail हुआ। Network जाँचकर दोबारा कोशिश करें।"
            PeerConnection.PeerConnectionState.CLOSED -> mutableConnectionState.value = "LIVE playback बंद है।"
            else -> Unit
        }
    }

    private fun onTrack(track: MediaStreamTrack) {
        when (track.kind()) {
            "video" -> {
                val next = track as? VideoTrack ?: return
                video?.let { old -> renderer?.let(old::removeSink) }
                video = next
                renderer?.let(next::addSink)
            }
            "audio" -> (track as? AudioTrack)?.setEnabled(true)
        }
    }

    suspend fun stop() {
        if (!stopped.compareAndSet(false, true)) return
        renderer?.let { target -> runCatching { video?.removeSink(target) } }
        mutableConnectionState.value = "LIVE playback बंद है।"
        renderer = null
        video = null
        resourceUrl?.let { location ->
            withContext(Dispatchers.IO) { runCatching { http("DELETE", location, null) } }
        }
        runCatching { peer.close(); peer.dispose() }
        runCatching { factory.dispose() }
        runCatching { egl.release() }
    }

    companion object {
        @Volatile private var initialized = false

        private fun init(context: Context) {
            if (initialized) return
            synchronized(NativeWhepViewer::class.java) {
                if (!initialized) {
                    PeerConnectionFactory.initialize(
                        PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                            .createInitializationOptions()
                    )
                    initialized = true
                }
            }
        }

        private suspend fun description(peer: PeerConnection, value: SessionDescription, local: Boolean) =
            suspendCancellableCoroutine<Unit> { c ->
                val cb = object : SdpObserver {
                    override fun onCreateSuccess(s: SessionDescription) {}
                    override fun onSetSuccess() { if (c.isActive) c.resume(Unit) }
                    override fun onCreateFailure(e: String) { if (c.isActive) c.resumeWithException(IllegalStateException(e)) }
                    override fun onSetFailure(e: String) { if (c.isActive) c.resumeWithException(IllegalStateException(e)) }
                }
                if (local) peer.setLocalDescription(cb, value) else peer.setRemoteDescription(cb, value)
            }

        private suspend fun offer(peer: PeerConnection) = suspendCancellableCoroutine<SessionDescription> { c ->
            peer.createOffer(object : SdpObserver {
                override fun onCreateSuccess(s: SessionDescription) { if (c.isActive) c.resume(s) }
                override fun onSetSuccess() {}
                override fun onCreateFailure(e: String) { if (c.isActive) c.resumeWithException(IllegalStateException(e)) }
                override fun onSetFailure(e: String) { if (c.isActive) c.resumeWithException(IllegalStateException(e)) }
            }, MediaConstraints())
        }

        private fun http(method: String, url: String, sdp: String?): Triple<Int, String?, String> {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.requestMethod = method
                c.connectTimeout = 15000
                c.readTimeout = 20000
                c.setRequestProperty("Accept", "application/sdp")
                if (sdp != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/sdp")
                    c.outputStream.use { it.write(sdp.toByteArray(Charsets.UTF_8)) }
                }
                val status = c.responseCode
                val stream = if (status in 200..299) c.inputStream else c.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                return Triple(status, c.getHeaderField("Location"), body)
            } finally { c.disconnect() }
        }

        suspend fun start(
            context: Context,
            endpoint: String,
            iceServers: List<PeerConnection.IceServer> = listOf(
                PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer()
            )
        ): NativeWhepViewer = withContext(Dispatchers.IO) {
            require(endpoint.startsWith("https://")) { "Cloudflare WHEP playback URL अमान्य है।" }
            init(context)
            val egl = EglBase.create()
            val factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
            val observer = object : PeerConnection.Observer {
                var viewer: NativeWhepViewer? = null
                override fun onSignalingChange(s: PeerConnection.SignalingState) {}
                override fun onIceConnectionChange(s: PeerConnection.IceConnectionState) { viewer?.updateIceState(s) }
                override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) {}
                override fun onIceCandidate(candidate: IceCandidate) {}
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) {}
                override fun onAddStream(stream: MediaStream) {}
                override fun onRemoveStream(stream: MediaStream) {}
                override fun onDataChannel(channel: DataChannel) {}
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(receiver: RtpReceiver, streams: Array<out MediaStream>) {
                    receiver.track()?.let { viewer?.onTrack(it) }
                }
                override fun onTrack(transceiver: RtpTransceiver) {
                    transceiver.receiver.track()?.let { viewer?.onTrack(it) }
                }
                override fun onConnectionChange(s: PeerConnection.PeerConnectionState) { viewer?.updatePeerState(s) }
                override fun onStandardizedIceConnectionChange(s: PeerConnection.IceConnectionState) {}
            }
            val config = PeerConnection.RTCConfiguration(iceServers)
                .apply { sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN }
            val peer = factory.createPeerConnection(config, observer)
                ?: run { factory.dispose(); egl.release(); error("WebRTC peer connection नहीं बन पाया।") }
            val viewer = NativeWhepViewer(factory, egl, peer, endpoint)
            observer.viewer = viewer
            try {
                val recv = RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
                peer.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO, recv)
                peer.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO, recv)
                description(peer, offer(peer), true)
                withTimeout(20000) {
                    while (peer.iceGatheringState() != PeerConnection.IceGatheringState.COMPLETE) delay(100)
                }
                val localSdp = peer.localDescription?.description ?: error("WHEP local SDP उपलब्ध नहीं है।")
                val response = http("POST", endpoint, localSdp)
                check(response.first in 200..299) { "Cloudflare WHEP playback अस्वीकार हुआ (HTTP ${response.first})।" }
                check(response.third.isNotBlank()) { "Cloudflare WHEP ने SDP answer नहीं लौटाया।" }
                response.second?.takeIf { it.isNotBlank() }?.let {
                    viewer.resourceUrl = URL(URL(endpoint), it).toString()
                }
                description(peer, SessionDescription(SessionDescription.Type.ANSWER, response.third), false)
                viewer
            } catch (e: Exception) {
                runCatching { viewer.stop() }
                throw e
            }
        }
    }
}

@Composable
internal fun NativeWhepLiveViewer(whepUrl: String, session: NativeSession) {
    val context = LocalContext.current
    var viewer by remember(whepUrl) { mutableStateOf<NativeWhepViewer?>(null) }
    var loading by remember(whepUrl) { mutableStateOf(false) }
    var message by remember(whepUrl) { mutableStateOf("LIVE host से connect किया जा रहा है…") }

    LaunchedEffect(whepUrl, session.userId, session.accessToken) {
        if (!whepUrl.startsWith("https://")) {
            message = "इस LIVE room का WHEP playback URL उपलब्ध नहीं है।"
            return@LaunchedEffect
        }
        loading = true
        try {
            val iceServers = NativeLiveRepository.getIceServers(session)
            viewer = NativeWhepViewer.start(context, whepUrl, iceServers)
            message = "SDP exchange पूरा हुआ; media connection का इंतज़ार है…"
        } catch (e: Exception) {
            message = e.message ?: "LIVE playback connect नहीं हो पाया।"
        } finally { loading = false }
    }
    DisposableEffect(whepUrl, session.userId, viewer) {
        onDispose {
            viewer?.let { active ->
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { runCatching { active.stop() } }
            }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (loading) CircularProgressIndicator()
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        viewer?.let { active ->
            val connectionState by active.connectionState.collectAsState()
            Text(connectionState, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val renderer = remember(active) { SurfaceViewRenderer(context) }
            DisposableEffect(active, renderer) {
                active.attach(renderer)
                onDispose { active.detach(renderer); runCatching { renderer.release() } }
            }
            AndroidView(factory = { renderer }, modifier = Modifier.fillMaxWidth().height(220.dp))
        }
    }
}
