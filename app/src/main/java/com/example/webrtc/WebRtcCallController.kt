package com.example.webrtc

import android.content.Context
import android.media.AudioManager
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

class WebRtcCallController(
  private val context: Context,
  private val onLocalIceCandidate: (sdpMid: String, sdpMLineIndex: Int, candidate: String) -> Unit,
) {
  val eglBase: EglBase? = runCatching { EglBase.create() }.getOrNull()

  private var factory: PeerConnectionFactory? = null
  private var peerConnection: PeerConnection? = null
  private var audioSource: AudioSource? = null
  private var localAudioTrack: AudioTrack? = null
  private var videoSource: VideoSource? = null
  private var localVideoTrack: VideoTrack? = null
  private var remoteVideoTrack: VideoTrack? = null
  private var videoCapturer: CameraVideoCapturer? = null
  private var surfaceTextureHelper: SurfaceTextureHelper? = null

  private var localRenderer: SurfaceViewRenderer? = null
  private var remoteRenderer: SurfaceViewRenderer? = null

  private val _isMuted = MutableStateFlow(false)
  val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

  private val _isSpeakerOn = MutableStateFlow(false)
  val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

  private val _isVideoEnabled = MutableStateFlow(true)
  val isVideoEnabled: StateFlow<Boolean> = _isVideoEnabled.asStateFlow()

  private val _connectionState = MutableStateFlow("INITIALIZING")
  val connectionState: StateFlow<String> = _connectionState.asStateFlow()

  private val addedCandidates = mutableSetOf<String>()

  fun initialize(isVideoCall: Boolean) {
    _isVideoEnabled.value = isVideoCall
    setSpeakerphone(isVideoCall)

    runCatching {
      PeerConnectionFactory.initialize(
        PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
          .createInitializationOptions()
      )
      val eglCtx = eglBase?.eglBaseContext
      val encoderFactory = DefaultVideoEncoderFactory(eglCtx, true, true)
      val decoderFactory = DefaultVideoDecoderFactory(eglCtx)
      val pf =
        PeerConnectionFactory.builder()
          .setVideoEncoderFactory(encoderFactory)
          .setVideoDecoderFactory(decoderFactory)
          .createPeerConnectionFactory()
      factory = pf

      val iceServers =
        listOf(
          PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
          PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
        )
      val rtcConfig =
        PeerConnection.RTCConfiguration(iceServers).apply {
          sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
          continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

      val pc =
        pf.createPeerConnection(
          rtcConfig,
          object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
              _connectionState.value = state?.name ?: "UNKNOWN"
            }
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidate(candidate: IceCandidate?) {
              if (candidate != null) {
                onLocalIceCandidate(candidate.sdpMid ?: "0", candidate.sdpMLineIndex, candidate.sdp)
              }
            }
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
            override fun onTrack(transceiver: RtpTransceiver?) {
              val track = transceiver?.receiver?.track()
              if (track is VideoTrack) {
                remoteVideoTrack = track
                remoteRenderer?.let { renderer ->
                  runCatching { track.addSink(renderer) }
                }
              }
            }
          },
        )
      peerConnection = pc

      val aSource = pf.createAudioSource(MediaConstraints())
      audioSource = aSource
      val aTrack = pf.createAudioTrack("CHATGRAM_AUDIO", aSource)
      aTrack.setEnabled(true)
      localAudioTrack = aTrack
      pc?.addTrack(aTrack, listOf("CHATGRAM_STREAM"))

      if (isVideoCall) {
        startCameraCapture(pf, pc)
      }
      _connectionState.value = "READY"
    }.onFailure { e ->
      Log.w(TAG, "WebRTC init warning (continuing signaling): ${e.message}")
      _connectionState.value = "SIGNALING_ONLY"
    }
  }

  private fun startCameraCapture(pf: PeerConnectionFactory, pc: PeerConnection?) {
    runCatching {
      val enumerator = Camera2Enumerator(context)
      val deviceNames = enumerator.deviceNames
      val frontCam = deviceNames.firstOrNull { enumerator.isFrontFacing(it) } ?: deviceNames.firstOrNull()
      if (frontCam != null) {
        val capturer = enumerator.createCapturer(frontCam, null)
        if (capturer != null) {
          videoCapturer = capturer
          val textureHelper = SurfaceTextureHelper.create("ChatgramCapture", eglBase?.eglBaseContext)
          surfaceTextureHelper = textureHelper
          val vSource = pf.createVideoSource(capturer.isScreencast)
          videoSource = vSource
          capturer.initialize(textureHelper, context, vSource.capturerObserver)
          capturer.startCapture(640, 480, 24)
          val vTrack = pf.createVideoTrack("CHATGRAM_VIDEO", vSource)
          vTrack.setEnabled(true)
          localVideoTrack = vTrack
          localRenderer?.let { vTrack.addSink(it) }
          pc?.addTrack(vTrack, listOf("CHATGRAM_STREAM"))
        }
      }
    }.onFailure { e ->
      Log.w(TAG, "Camera capture unavailable: ${e.message}")
    }
  }

  fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
    localRenderer = renderer
    val ctx = eglBase?.eglBaseContext ?: return
    runCatching {
      renderer.init(ctx, null)
      renderer.setMirror(true)
      renderer.setZOrderMediaOverlay(true)
      localVideoTrack?.addSink(renderer)
    }
  }

  fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
    remoteRenderer = renderer
    val ctx = eglBase?.eglBaseContext ?: return
    runCatching {
      renderer.init(ctx, null)
      remoteVideoTrack?.addSink(renderer)
    }
  }

  suspend fun createOfferSdp(): String? {
    val pc = peerConnection ?: return null
    val result = CompletableDeferred<String?>()
    val constraints =
      MediaConstraints().apply {
        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
        mandatory.add(
          MediaConstraints.KeyValuePair(
            "OfferToReceiveVideo",
            if (_isVideoEnabled.value) "true" else "false",
          )
        )
      }
    pc.createOffer(
      object : SimpleSdpObserver() {
        override fun onCreateSuccess(sdp: SessionDescription?) {
          if (sdp == null) {
            result.complete(null)
            return
          }
          pc.setLocalDescription(
            object : SimpleSdpObserver() {
              override fun onSetSuccess() {
                result.complete(sdp.description)
              }
              override fun onSetFailure(error: String?) {
                result.complete(null)
              }
            },
            sdp,
          )
        }
        override fun onCreateFailure(error: String?) {
          result.complete(null)
        }
      },
      constraints,
    )
    return result.await()
  }

  suspend fun acceptOfferAndCreateAnswer(offerSdp: String): String? {
    val pc = peerConnection ?: return null
    val setRemoteDone = CompletableDeferred<Boolean>()
    pc.setRemoteDescription(
      object : SimpleSdpObserver() {
        override fun onSetSuccess() {
          setRemoteDone.complete(true)
        }
        override fun onSetFailure(error: String?) {
          setRemoteDone.complete(false)
        }
      },
      SessionDescription(SessionDescription.Type.OFFER, offerSdp),
    )
    if (!setRemoteDone.await()) return null

    val answerDone = CompletableDeferred<String?>()
    pc.createAnswer(
      object : SimpleSdpObserver() {
        override fun onCreateSuccess(sdp: SessionDescription?) {
          if (sdp == null) {
            answerDone.complete(null)
            return
          }
          pc.setLocalDescription(
            object : SimpleSdpObserver() {
              override fun onSetSuccess() {
                answerDone.complete(sdp.description)
              }
              override fun onSetFailure(error: String?) {
                answerDone.complete(null)
              }
            },
            sdp,
          )
        }
        override fun onCreateFailure(error: String?) {
          answerDone.complete(null)
        }
      },
      MediaConstraints(),
    )
    return answerDone.await()
  }

  fun applyRemoteAnswer(answerSdp: String) {
    val pc = peerConnection ?: return
    if (pc.remoteDescription != null) return
    pc.setRemoteDescription(
      SimpleSdpObserver(),
      SessionDescription(SessionDescription.Type.ANSWER, answerSdp),
    )
  }

  fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidate: String) {
    val key = "$sdpMid:$sdpMLineIndex:$candidate"
    if (!addedCandidates.add(key)) return
    peerConnection?.addIceCandidate(IceCandidate(sdpMid, sdpMLineIndex, candidate))
  }

  fun toggleMute() {
    val next = !_isMuted.value
    _isMuted.value = next
    localAudioTrack?.setEnabled(!next)
  }

  fun toggleVideo() {
    val next = !_isVideoEnabled.value
    _isVideoEnabled.value = next
    localVideoTrack?.setEnabled(next)
  }

  fun switchCamera() {
    runCatching { videoCapturer?.switchCamera(null) }
  }

  fun toggleSpeaker() {
    setSpeakerphone(!_isSpeakerOn.value)
  }

  @Suppress("DEPRECATION")
  private fun setSpeakerphone(enabled: Boolean) {
    _isSpeakerOn.value = enabled
    runCatching {
      val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
      audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
      audioManager?.isSpeakerphoneOn = enabled
    }
  }

  fun release() {
    runCatching {
      val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
      audioManager?.mode = AudioManager.MODE_NORMAL
    }
    runCatching { localRenderer?.let { localVideoTrack?.removeSink(it) } }
    runCatching { remoteRenderer?.let { remoteVideoTrack?.removeSink(it) } }
    runCatching { localRenderer?.release() }
    runCatching { remoteRenderer?.release() }
    runCatching { videoCapturer?.stopCapture() }
    runCatching { videoCapturer?.dispose() }
    runCatching { surfaceTextureHelper?.dispose() }
    runCatching { localVideoTrack?.dispose() }
    runCatching { videoSource?.dispose() }
    runCatching { localAudioTrack?.dispose() }
    runCatching { audioSource?.dispose() }
    runCatching { peerConnection?.close() }
    runCatching { peerConnection?.dispose() }
    runCatching { factory?.dispose() }
    runCatching { eglBase?.release() }
    peerConnection = null
    factory = null
    videoCapturer = null
  }

  private open class SimpleSdpObserver : SdpObserver {
    override fun onCreateSuccess(sdp: SessionDescription?) {}
    override fun onSetSuccess() {}
    override fun onCreateFailure(error: String?) {}
    override fun onSetFailure(error: String?) {}
  }

  companion object {
    private const val TAG = "WebRtcCallController"
  }
}
