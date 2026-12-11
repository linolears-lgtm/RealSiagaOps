package com.example.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Full-duplex 2-way Auto-Answer Intercom Voice Engine.
 * Captures 8kHz mono speech via AudioRecord (with AEC + NoiseSuppressor), applies VAD,
 * compresses with IMA-ADPCM, and emits chunks for Firestore transport while playing
 * incoming remote frames via AudioTrack in MODE_IN_COMMUNICATION.
 */
class IntercomAudioEngine(private val context: Context) {

    companion object {
        private const val TAG = "IntercomAudioEngine"
        private const val SAMPLE_RATE = 8000
        private const val CHUNK_SAMPLES = 2800 // 350ms per voice frame
        private const val VAD_THRESHOLD = 0.035f
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var engineScope: CoroutineScope? = null
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null

    private val muted = AtomicBoolean(false)
    private val running = AtomicBoolean(false)
    private val seqCounter = AtomicInteger(0)
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL

    private val _localRms = MutableStateFlow(0f)
    val localRms: StateFlow<Float> = _localRms.asStateFlow()

    private val _remoteRms = MutableStateFlow(0f)
    val remoteRms: StateFlow<Float> = _remoteRms.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _speakerEnabled = MutableStateFlow(true)
    val speakerEnabled: StateFlow<Boolean> = _speakerEnabled.asStateFlow()

    private val _micPermissionMissing = MutableStateFlow(false)
    val micPermissionMissing: StateFlow<Boolean> = _micPermissionMissing.asStateFlow()

    fun start(
        onEncodedFrame: suspend (seq: Int, base64Adpcm: String, rms: Float) -> Unit
    ) {
        if (running.getAndSet(true)) return
        seqCounter.set(0)
        muted.set(false)
        _isMuted.value = false
        _speakerEnabled.value = true
        _localRms.value = 0f
        _remoteRms.value = 0f

        playAutoAnswerChime()
        configureAudioRouting(speakerOn = true)
        initAudioTrack()

        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        _micPermissionMissing.value = !hasMic

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        engineScope = scope

        if (hasMic) {
            captureJob = scope.launch {
                runCaptureLoop(onEncodedFrame)
            }
        }
    }

    fun playRemoteFrame(adpcmBase64: String, rmsHint: Float) {
        if (!running.get() || adpcmBase64.isBlank()) return
        val scope = engineScope ?: return
        scope.launch {
            val pcm = ImaAdpcmCodec.decodeFromBase64(adpcmBase64)
            if (pcm.isEmpty()) return@launch
            val measured = ImaAdpcmCodec.computeNormalizedRms(pcm)
            _remoteRms.value = maxOf(rmsHint, measured)
            try {
                audioTrack?.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
            } catch (e: Exception) {
                Log.w(TAG, "AudioTrack write error: ${e.message}")
            }
            delay(180)
            _remoteRms.value = (_remoteRms.value * 0.35f).let { if (it < 0.02f) 0f else it }
        }
    }

    fun setMuted(mute: Boolean) {
        muted.set(mute)
        _isMuted.value = mute
        if (mute) _localRms.value = 0f
    }

    fun setSpeakerphone(enabled: Boolean) {
        _speakerEnabled.value = enabled
        try {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = enabled
        } catch (e: Exception) {
            Log.w(TAG, "Speakerphone toggle error: ${e.message}")
        }
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        captureJob?.cancel()
        captureJob = null
        engineScope?.cancel()
        engineScope = null

        try {
            echoCanceler?.release()
            noiseSuppressor?.release()
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {
        } finally {
            echoCanceler = null
            noiseSuppressor = null
            audioRecord = null
        }

        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {
        } finally {
            audioTrack = null
        }

        try {
            audioManager.mode = previousAudioMode
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
        } catch (_: Exception) {
        }

        _localRms.value = 0f
        _remoteRms.value = 0f
    }

    private fun configureAudioRouting(speakerOn: Boolean) {
        try {
            previousAudioMode = audioManager.mode
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = speakerOn
        } catch (e: Exception) {
            Log.w(TAG, "Audio routing error: ${e.message}")
        }
    }

    private fun initAudioTrack() {
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(CHUNK_SAMPLES * 2)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            track.play()
            audioTrack = track
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize AudioTrack", e)
        }
    }

    private suspend fun runCaptureLoop(
        onEncodedFrame: suspend (seq: Int, base64Adpcm: String, rms: Float) -> Unit
    ) {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(CHUNK_SAMPLES * 2)

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        } catch (e: SecurityException) {
            _micPermissionMissing.value = true
            return
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create AudioRecord", e)
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return
        }
        audioRecord = recorder

        try {
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(recorder.audioSessionId)?.apply {
                    enabled = true
                }
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(recorder.audioSessionId)?.apply {
                    enabled = true
                }
            }
        } catch (_: Exception) {
        }

        val buffer = ShortArray(CHUNK_SAMPLES)
        try {
            recorder.startRecording()
            while (running.get() && engineScope?.isActive == true) {
                var collected = 0
                while (collected < CHUNK_SAMPLES && running.get()) {
                    val read = recorder.read(buffer, collected, CHUNK_SAMPLES - collected)
                    if (read <= 0) {
                        delay(20)
                        break
                    }
                    collected += read
                }
                if (collected <= 0 || !running.get()) continue
                if (muted.get()) {
                    _localRms.value = 0f
                    continue
                }

                val rms = ImaAdpcmCodec.computeNormalizedRms(buffer, collected)
                _localRms.value = rms

                // Voice Activity Detection: only transmit speech above ambient noise floor
                if (rms >= VAD_THRESHOLD) {
                    val encoded = ImaAdpcmCodec.encodeToBase64(buffer, collected)
                    val seq = seqCounter.incrementAndGet()
                    try {
                        onEncodedFrame(seq, encoded, rms)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to dispatch voice frame: ${e.message}")
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Capture loop stopped: ${e.message}")
        }
    }

    private fun playAutoAnswerChime() {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 85)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 220)
            CoroutineScope(Dispatchers.IO).launch {
                delay(350)
                try { tone.release() } catch (_: Exception) {}
            }
        } catch (_: Exception) {
        }
    }
}
