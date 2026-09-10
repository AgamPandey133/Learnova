package com.learnova.app.ui.call

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.learnova.app.data.local.PrefsManager
import com.learnova.app.data.remote.SocketManager
import com.learnova.app.data.repository.LearnovaRepository
import com.learnova.app.databinding.ActivityCallBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.webrtc.*

class CallActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PEER_ID = "peer_id"
        const val EXTRA_PEER_NAME = "peer_name"
        const val EXTRA_INCOMING_SDP = "incoming_sdp"
        const val EXTRA_INCOMING_SDP_TYPE = "incoming_sdp_type"
    }

    private lateinit var binding: ActivityCallBinding
    private lateinit var peerId: String
    private var peerName: String = "Partner"
    private var incomingSdp: String? = null
    private var incomingSdpType: String? = null

    private var eglBase: EglBase? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var videoCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var localVideoTrack: VideoTrack? = null
    private var localAudioTrack: AudioTrack? = null

    private var micEnabled = true
    private var videoEnabled = true
    private var signalEmitted = false
    private var callTerminatedByRemote = false
    private var audioManager: AudioManager? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val cam = perms[Manifest.permission.CAMERA] == true
        val mic = perms[Manifest.permission.RECORD_AUDIO] == true
        if (cam && mic) {
            startWebRTC()
        } else {
            Toast.makeText(this, "Camera & Microphone permissions are required for calls", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCallBinding.inflate(layoutInflater)
        setContentView(binding.root)

        peerId = intent.getStringExtra(EXTRA_PEER_ID) ?: run { finish(); return }
        peerName = intent.getStringExtra(EXTRA_PEER_NAME) ?: "Partner"
        incomingSdp = intent.getStringExtra(EXTRA_INCOMING_SDP)
        incomingSdpType = intent.getStringExtra(EXTRA_INCOMING_SDP_TYPE)

        binding.tvCallPeerName.text = peerName
        binding.tvCallState.text = if (incomingSdp != null) "Answering call..." else "Calling..."

        audioManager = (getSystemService(AUDIO_SERVICE) as AudioManager).apply {
            mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            isSpeakerphoneOn = true
        }

        binding.btnToggleMic.setOnClickListener {
            micEnabled = !micEnabled
            localAudioTrack?.setEnabled(micEnabled)
            binding.btnToggleMic.text = if (micEnabled) "Mic On" else "Mic Off"
        }

        binding.btnToggleVideo.setOnClickListener {
            videoEnabled = !videoEnabled
            localVideoTrack?.setEnabled(videoEnabled)
            binding.btnToggleVideo.text = if (videoEnabled) "Cam On" else "Cam Off"
        }

        binding.btnEndCall.setOnClickListener {
            SocketManager.emitEndCall(peerId)
            finish()
        }

        observeSignaling()

        val hasCam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasCam && hasMic) {
            startWebRTC()
        } else {
            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    private fun observeSignaling() {
        lifecycleScope.launch {
            SocketManager.callAccepted.collectLatest { event ->
                binding.tvCallState.text = "Connected"
                val type = SessionDescription.Type.fromCanonicalForm(event.signalType)
                val sdp = SessionDescription(type, event.sdp)
                peerConnection?.setRemoteDescription(SimpleSdpObserver(), sdp)
            }
        }
        lifecycleScope.launch {
            SocketManager.callRejected.collectLatest {
                callTerminatedByRemote = true
                Toast.makeText(this@CallActivity, "Call declined", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
        lifecycleScope.launch {
            SocketManager.callEnded.collectLatest {
                callTerminatedByRemote = true
                Toast.makeText(this@CallActivity, "Call ended", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    private fun startWebRTC() {
        eglBase = EglBase.create()
        val eglContext = eglBase!!.eglBaseContext

        binding.remoteVideoView.init(eglContext, null)
        binding.remoteVideoView.setEnableHardwareScaler(true)

        binding.localVideoView.init(eglContext, null)
        binding.localVideoView.setMirror(true)
        binding.localVideoView.setZOrderMediaOverlay(true)
        binding.localVideoView.setEnableHardwareScaler(true)

        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(applicationContext)
                .createInitializationOptions()
        )

        peerConnectionFactory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglContext))
            .createPeerConnectionFactory()

        val factory = peerConnectionFactory ?: return

        // Local audio
        val audioSource = factory.createAudioSource(MediaConstraints())
        localAudioTrack = factory.createAudioTrack("ARDAMSa0", audioSource)

        // Local video
        videoCapturer = createCameraCapturer()
        videoCapturer?.let { capturer ->
            surfaceTextureHelper = SurfaceTextureHelper.create("CaptureThread", eglContext)
            val videoSource = factory.createVideoSource(capturer.isScreencast)
            capturer.initialize(surfaceTextureHelper, applicationContext, videoSource.capturerObserver)
            capturer.startCapture(640, 480, 30)
            localVideoTrack = factory.createVideoTrack("ARDAMSv0", videoSource)
            localVideoTrack?.addSink(binding.localVideoView)
        }

        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:global.stun.twilio.com:3478").createIceServer()
        )

        val rtcConfig = PeerConnection.RTCConfiguration(iceServers)
        peerConnection = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
                if (state == PeerConnection.IceGatheringState.COMPLETE) {
                    emitLocalSignalIfNeeded()
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    runOnUiThread {
                        track.addSink(binding.remoteVideoView)
                        binding.tvCallState.text = "Connected"
                    }
                }
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                runOnUiThread {
                    if (state == PeerConnection.IceConnectionState.CONNECTED) {
                        binding.tvCallState.text = "Connected"
                    }
                }
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onIceCandidate(p0: IceCandidate?) {}
            override fun onAddStream(p0: MediaStream?) {}
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onDataChannel(p0: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
        })

        localAudioTrack?.let { peerConnection?.addTrack(it, listOf("ARDAMS")) }
        localVideoTrack?.let { peerConnection?.addTrack(it, listOf("ARDAMS")) }

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }

        if (incomingSdp == null) {
            peerConnection?.createOffer(object : SimpleSdpObserver() {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    desc ?: return
                    peerConnection?.setLocalDescription(SimpleSdpObserver(), desc)
                    scheduleIceFallback()
                }
            }, constraints)
        } else {
            val type = SessionDescription.Type.fromCanonicalForm(incomingSdpType ?: "offer")
            val remoteDesc = SessionDescription(type, incomingSdp)
            peerConnection?.setRemoteDescription(object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    peerConnection?.createAnswer(object : SimpleSdpObserver() {
                        override fun onCreateSuccess(desc: SessionDescription?) {
                            desc ?: return
                            peerConnection?.setLocalDescription(SimpleSdpObserver(), desc)
                            scheduleIceFallback()
                        }
                    }, constraints)
                }
            }, remoteDesc)
        }
    }

    private fun scheduleIceFallback() {
        lifecycleScope.launch {
            kotlinx.coroutines.delay(5000)
            emitLocalSignalIfNeeded()
        }
    }

    @Synchronized
    private fun emitLocalSignalIfNeeded() {
        if (signalEmitted) return
        val localSdp = peerConnection?.localDescription ?: return
        signalEmitted = true
        if (incomingSdp == null) {
            val me = LearnovaRepository.currentUser.value
            val myId = me?.id ?: PrefsManager.currentUserId.orEmpty()
            val myName = me?.fullName ?: "Learnova User"
            SocketManager.emitCallUser(
                userToCall = peerId,
                from = myId,
                name = myName,
                sdpType = localSdp.type.canonicalForm(),
                sdp = localSdp.description
            )
        } else {
            SocketManager.emitAnswerCall(
                to = peerId,
                sdpType = localSdp.type.canonicalForm(),
                sdp = localSdp.description
            )
            runOnUiThread { binding.tvCallState.text = "Connected" }
        }
    }

    private fun createCameraCapturer(): VideoCapturer? {
        val enumerator = Camera2Enumerator(this)
        val deviceNames = enumerator.deviceNames
        for (name in deviceNames) {
            if (enumerator.isFrontFacing(name)) {
                enumerator.createCapturer(name, null)?.let { return it }
            }
        }
        for (name in deviceNames) {
            enumerator.createCapturer(name, null)?.let { return it }
        }
        return null
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!callTerminatedByRemote) {
            SocketManager.emitEndCall(peerId)
        }
        try {
            audioManager?.let {
                @Suppress("DEPRECATION")
                it.isSpeakerphoneOn = false
                it.mode = AudioManager.MODE_NORMAL
            }
            videoCapturer?.stopCapture()
            videoCapturer?.dispose()
            surfaceTextureHelper?.dispose()
            peerConnection?.close()
            peerConnection?.dispose()
            peerConnectionFactory?.dispose()
            binding.localVideoView.release()
            binding.remoteVideoView.release()
            eglBase?.release()
        } catch (_: Exception) {}
    }

    open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(err: String?) {}
        override fun onSetFailure(err: String?) {}
    }
}
