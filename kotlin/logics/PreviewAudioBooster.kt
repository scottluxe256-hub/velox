package com.scott.aeroshi.logics

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Audio booster ringan & natural (+8 dB flat, tanpa MBC) khusus sesi ExoPlayer di preview.
 * - Tidak memakai ForegroundService / session global 0 / silent loop.
 * - Saat speaker HP aktif: mengarahkan rute ke speaker mode game/movie + boost +8 dB bersih.
 * - Saat TWS/headset/eksternal aktif: rute kembali normal & seluruh efek langsung OFF + release.
 */
class PreviewAudioBooster(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var dynamicsProcessing: DynamicsProcessing? = null
    private var fallbackEnhancer: LoudnessEnhancer? = null
    private var fallbackEqualizer: Equalizer? = null

    private var attachedSessionId: Int = 0
    private var isActive: Boolean = false
    private var callbackRegistered: Boolean = false
    private var onSpeakerRouteChanged: ((Boolean) -> Unit)? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            applyOutputRouteState()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            applyOutputRouteState()
        }
    }

    fun attach(sessionId: Int, onSpeakerRouteChanged: ((Boolean) -> Unit)? = null) {
        this.onSpeakerRouteChanged = onSpeakerRouteChanged
        if (sessionId <= 0) return
        if (isActive && attachedSessionId == sessionId && callbackRegistered) {
            applyOutputRouteState()
            return
        }
        releaseEffects()
        unregisterDeviceCallback()
        attachedSessionId = sessionId
        isActive = true
        registerDeviceCallback()
        applyOutputRouteState()
    }

    fun release() {
        isActive = false
        attachedSessionId = 0
        onSpeakerRouteChanged = null
        unregisterDeviceCallback()
        releaseEffects()
    }

    private fun applyOutputRouteState() {
        if (!isActive || attachedSessionId <= 0) return
        val useSpeaker = isBuiltInSpeaker(audioManager)
        onSpeakerRouteChanged?.invoke(useSpeaker)
        if (useSpeaker) {
            if (!hasAnyEffect()) {
                initEffects(attachedSessionId)
            } else {
                setEffectsEnabled(true)
            }
        } else {
            // TWS / Bluetooth / kabel / USB / HDMI aktif -> matikan dan lepas DSP agar aman & hemat RAM
            releaseEffects()
        }
    }

    private fun initEffects(sessionId: Int) {
        releaseEffects()

        // 1. Mesin utama (Android 9+): Karakter loudspeaker natural ala YouTube/Game
        //    - Pre-EQ 3-band: rapikan sub-bass mubazir (<85 Hz) biar speaker HP nggak pecah,
        //      angkat tipis vokal/detail di mid-high.
        //    - MBC 3-band lembut: angkat suara pelan & jaga suara keras tetap bulat tanpa pumping.
        //    - Limiter cepat (release 40 ms): cegah clipping tanpa bikin volume terasa mendem/drop.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            var createdDp: DynamicsProcessing? = null
            try {
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_TIME_RESOLUTION,
                    2,        // Stereo-safe
                    true, 3,  // Pre-EQ 3-band aktif (contour ringan speaker HP)
                    true, 3,  // MBC 3-band aktif (kompresi halus ala YouTube/MLBB)
                    false, 0, // Post-EQ off
                    true,     // Limiter pengaman on
                ).build()

                val dp = DynamicsProcessing(0, sessionId, config)
                createdDp = dp
                dp.setInputGainAllChannelsTo(TARGET_GAIN_DB)

                // MBC 3-band: sedikit diturunkan dari racikan AudioBoosterService (+12dB)
                // supaya tetap lantang setara VLC/YouTube tapi tidak terasa over.
                val thresholds = floatArrayOf(-20.0f, -22.0f, -20.0f)
                val ratios     = floatArrayOf(2.8f,   3.0f,   2.5f)
                val postGains  = floatArrayOf(3.5f,   4.0f,   3.0f)

                val mbc = config.getMbcByChannelIndex(0)
                mbc.setEnabled(true)
                for (band in 0 until 3) {
                    mbc.getBand(band).apply {
                        isEnabled = true
                        attackTime = 3.0f
                        releaseTime = 70.0f
                        threshold = thresholds[band]
                        ratio = ratios[band]
                        kneeWidth = 6.0f
                        postGain = postGains[band]
                    }
                }
                dp.setMbcAllChannelsTo(mbc)

                // Limiter pengaman di -0.3 dBFS dengan release cepat (35 ms)
                val limiter = config.getLimiterByChannelIndex(0)
                limiter.setEnabled(true)
                limiter.setAttackTime(1.0f)
                limiter.setReleaseTime(LIMITER_RELEASE_MS)
                limiter.setRatio(10.0f)
                limiter.setThreshold(LIMITER_THRESHOLD_DB)
                limiter.setPostGain(0.0f)
                dp.setLimiterAllChannelsTo(limiter)

                if (dp.setEnabled(true) == AudioEffect.SUCCESS && dp.enabled) {
                    dynamicsProcessing = dp
                    return
                }
                safeReleaseEffect(dp)
            } catch (_: Throwable) {
                safeReleaseEffect(createdDp)
            }
        }

        // 2. Fallback utama: LoudnessEnhancer tepat +8 dB (800 mB)
        var createdEnhancer: LoudnessEnhancer? = null
        try {
            val enhancer = LoudnessEnhancer(sessionId)
            createdEnhancer = enhancer
            enhancer.setTargetGain(TARGET_GAIN_MB)
            if (enhancer.setEnabled(true) == AudioEffect.SUCCESS && enhancer.enabled) {
                fallbackEnhancer = enhancer
                return
            }
            safeReleaseEffect(enhancer)
        } catch (_: Throwable) {
            safeReleaseEffect(createdEnhancer)
        }

        // 3. Fallback terakhir jika LoudnessEnhancer tidak tersedia: Equalizer flat (maks +8 dB)
        var createdEq: Equalizer? = null
        try {
            val eq = Equalizer(0, sessionId)
            createdEq = eq
            val range = eq.bandLevelRange
            if (range.size >= 2 && range[1] > 0) {
                val boost = (range[1] * 0.50f).toInt().coerceIn(0, TARGET_GAIN_MB).toShort()
                val bands = eq.numberOfBands
                for (i in 0 until bands) {
                    eq.setBandLevel(i.toShort(), boost)
                }
            }
            if (eq.setEnabled(true) == AudioEffect.SUCCESS && eq.enabled) {
                fallbackEqualizer = eq
                return
            }
            safeReleaseEffect(eq)
        } catch (_: Throwable) {
            safeReleaseEffect(createdEq)
        }
    }

    private fun hasAnyEffect(): Boolean =
        dynamicsProcessing != null || fallbackEnhancer != null || fallbackEqualizer != null

    private fun setEffectsEnabled(enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try { dynamicsProcessing?.setEnabled(enabled) } catch (_: Throwable) { }
        }
        try { fallbackEnhancer?.setEnabled(enabled) } catch (_: Throwable) { }
        try { fallbackEqualizer?.setEnabled(enabled) } catch (_: Throwable) { }
    }

    private fun releaseEffects() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            safeReleaseEffect(dynamicsProcessing)
        }
        dynamicsProcessing = null
        safeReleaseEffect(fallbackEnhancer)
        fallbackEnhancer = null
        safeReleaseEffect(fallbackEqualizer)
        fallbackEqualizer = null
    }

    private fun safeReleaseEffect(effect: AudioEffect?) {
        if (effect == null) return
        try { effect.setEnabled(false) } catch (_: Throwable) { }
        try { effect.release() } catch (_: Throwable) { }
    }

    private fun registerDeviceCallback() {
        if (callbackRegistered) return
        val manager = audioManager ?: return
        try {
            manager.registerAudioDeviceCallback(deviceCallback, mainHandler)
            callbackRegistered = true
        } catch (_: Throwable) { }
    }

    private fun unregisterDeviceCallback() {
        if (!callbackRegistered) return
        val manager = audioManager ?: return
        try {
            manager.unregisterAudioDeviceCallback(deviceCallback)
        } catch (_: Throwable) { }
        callbackRegistered = false
    }

    companion object {
        private const val TARGET_GAIN_DB = 9.0f
        private const val TARGET_GAIN_MB = 800
        private const val LIMITER_THRESHOLD_DB = -0.3f
        private const val LIMITER_RELEASE_MS = 35.0f

        fun isBuiltInSpeaker(context: Context): Boolean {
            val manager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            return isBuiltInSpeaker(manager)
        }

        private fun isBuiltInSpeaker(manager: AudioManager?): Boolean {
            if (manager == null) return false
            val outputs = try {
                manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            } catch (_: Throwable) {
                return false
            }
            if (outputs.isEmpty()) return true
            return outputs.none { isExternalOutputType(it.type) }
        }

        private fun isExternalOutputType(type: Int): Boolean {
            if (type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                type == AudioDeviceInfo.TYPE_USB_ACCESSORY ||
                type == AudioDeviceInfo.TYPE_LINE_ANALOG ||
                type == AudioDeviceInfo.TYPE_LINE_DIGITAL ||
                type == AudioDeviceInfo.TYPE_AUX_LINE ||
                type == AudioDeviceInfo.TYPE_HDMI ||
                type == AudioDeviceInfo.TYPE_HDMI_ARC
            ) {
                return true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                type == AudioDeviceInfo.TYPE_USB_HEADSET
            ) {
                return true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                type == AudioDeviceInfo.TYPE_HEARING_AID
            ) {
                return true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                    type == AudioDeviceInfo.TYPE_HDMI_EARC)
            ) {
                return true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                type == AudioDeviceInfo.TYPE_BLE_BROADCAST
            ) {
                return true
            }
            return false
        }
    }
}
