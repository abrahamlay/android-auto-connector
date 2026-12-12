package com.aaconnector.link

import android.content.Context

import android.hardware.usb.UsbAccessory
import android.util.Log
import com.aaconnector.aa.AndroidAutoServer
import com.aaconnector.connection.ConnectionPhase
import com.aaconnector.connection.ConnectionStateHolder
import com.aaconnector.connection.ProjectionPhase

import com.aaconnector.diagnostics.DiagnosticLogger
import com.aaconnector.usb.UsbAccessoryConnection
import com.aaconnector.settings.AppSettings
import com.aaconnector.video.AdaptiveBitrate
import com.aaconnector.video.CarDisplay
import com.aaconnector.video.CarScreen
import com.aaconnector.video.CarVideoEncoder
import org.json.JSONObject
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One connection to the head unit: ADB transport, PXC control, mirror
 * control/data, H.264 encoder and what's on the car screen.
 */
class CarSession(
    private val context: Context,
    private val accessory: UsbAccessory?,
    /** Wireless sessions hand the running Android Auto session to the next car link instead of closing it. */
    private val keepAndroidAuto: Boolean = false,
    private val onEnded: (String) -> Unit,
) : MirrorHost {

    private val logger = DiagnosticLogger(context, "car-session")
    private var transport: CarTransport? = null
    private var config: CaptureConfig? = null
    private var lastBitRate: Int = -1
    private var encoder: CarVideoEncoder? = null
    private var pxc: PxcChannel? = null
    private val features = CarFeatures(context)
    private val display = CarDisplay(context, onOpenAa = { openAndroidAuto() })

    /** The driver left Android Auto on purpose; stay on Closed until they tap to reopen. */
    private fun closeAa() {
        main.post { closeAndroidAutoOnMain() }
    }

    private fun closeAndroidAutoOnMain() {
        if (released) return
        openingThread?.interrupt()
        openingThread = null
        pollThread?.interrupt()
        pollThread = null
        aaWatchdog.removeCallbacksAndMessages(null)
        updateProjection(ProjectionPhase.IDLE)
        com.aaconnector.aa.AaSessionProbe.active?.stop()
        display.showStatus(CarScreen.CLOSED)
    }

    private val releaseClaimed = AtomicBoolean()
    private val released: Boolean get() = releaseClaimed.get()

    private val frameLock = Any()
    @Volatile private var dataStream: MirrorStream? = null
    private var codecConfig: ByteArray? = null
    private var configSent = false
    private val pullQueue = ArrayDeque<ByteArray>()
    private var framesSent = 0L
    private var framesEncoded = 0L
    private var frameRequests = 0L
    private var pendingRequests = 0
    private var waitingForKey = true

    fun start(): Boolean {
        val accessory = accessory ?: return false
        // P0: per-car video settings follow the connection.
        com.aaconnector.settings.PreferencesSettingsStore(context).applyActiveProfile()
        val conn = UsbAccessoryConnection.open(context, accessory) ?: run {
            logger.log("openAccessory() returned null")
            return false
        }
        logger.log("Opened accessory ${accessory.manufacturer}/${accessory.model}")
        ConnectionStateHolder.update {
            it.copy(phase = ConnectionPhase.ATTACHED, accessoryManufacturer = accessory.manufacturer,
                accessoryModel = accessory.model, lastError = null)
        }
        features.start()
        val link = if (accessory.manufacturer == QdTransport.MANUFACTURER) {
            QdTransport(conn, logger, this, ::onTransportClosed)
        } else {
            AdbTransport(conn, logger, channels(), ::onTransportClosed)
        }
        transport = link
        try {
            when (link) {
                is QdTransport -> link.start()
                is AdbTransport -> link.start()
            }
        } catch (e: RuntimeException) {
            conn.close()
            throw e
        }
        return true
    }

    /** Opens every mirror port before asking the car to connect to them. */
    fun startWireless(): Boolean {
        com.aaconnector.settings.PreferencesSettingsStore(context).applyActiveProfile()
        features.start()
        val link = SocketTransport(logger, channels(), ::onTransportClosed)
        transport = link
        return link.start()
    }

    private fun channels(): (String) -> AdbTransport.StreamHandler? {
        val pxc = PxcChannel(logger, { info -> onClientInfo(info) }, features::replyBody).also { this.pxc = it }
        val ctrl = MirrorControlChannel(logger, this, context)
        val data = MirrorDataChannel(logger, this)
        return { service ->
            when (service) {
                "tcp:10922" -> pxc
                "tcp:10921" -> ctrl
                "tcp:10920" -> data
                else -> null
            }
        }
    }

    private fun onTransportClosed(reason: String) {
        if (!releaseClaimed.compareAndSet(false, true)) return
        Log.i(TAG, "transport closed: $reason")
        release()
        onEnded(reason)
    }

    fun stop() {
        if (!releaseClaimed.compareAndSet(false, true)) return
        try {
            transport?.stop("stopped by user")
        } finally {
            release()
        }
    }

    /** P0: adaptive bitrate sampler; restarted at each encoder (re)build. */
    private var abrThread: Thread? = null

    private fun startAdaptiveBitrate(enc: CarVideoEncoder, startKbps: Int) {
        if (!AppSettings.adaptiveBitrateEnabled(context)) return
        AdaptiveBitrate.reset(startKbps)
        abrThread?.interrupt()
        abrThread = Thread({
            try {
                while (!enc.releasedForAbr()) {
                    val fps = com.aaconnector.diagnostics.PerfStats.let { it.mirrorFps() }
                    AdaptiveBitrate.onSample(fps)?.let { enc.requestBitrateChange(it) }
                    Thread.sleep(1000)
                }
            } catch (_: InterruptedException) {}
        }, "AdaptiveBitrate").also { it.isDaemon = true; it.start() }
    }

    private fun stopAdaptiveBitrate() {
        abrThread?.interrupt()
        abrThread = null
    }

    @Synchronized
    private fun release() {
        aaWatchdog.removeCallbacksAndMessages(null)
        watchdog.removeCallbacksAndMessages(null)
        main.removeCallbacksAndMessages(null)
        openingThread?.interrupt()
        pollThread?.interrupt()
        pollThread = null
        AndroidAutoServer.cancelNeedsTap(context)
        com.aaconnector.aa.AaReconnectBus.onVideoSettingsChanged = null
        // Closing an Android Auto connection mid-handshake wedges its server ("Already connected" later).
        if (!keepAndroidAuto) com.aaconnector.aa.AaSessionProbe.active?.stop()
        videoProbe?.attachVideoSink(null)
        aaDecoder?.stop()
        aaDecoder = null
        android.os.Handler(android.os.Looper.getMainLooper()).post { features.stop() }
        stopAdaptiveBitrate()
        encoder?.release()
        encoder = null
        display.release()
        synchronized(frameLock) { dataStream = null; pullQueue.clear() }
    }

    private fun onClientInfo(info: JSONObject) {
        if (released) return
        logger.log("Head unit: ${info.optString("HUName")} screenType=${info.optInt("screenType")} " +
            "mirror=${info.optBoolean("supportScreenMirroring")} touch=${info.optBoolean("supportScreenTouch")}")
        ConnectionStateHolder.update {
            val attached = if (it.phase == ConnectionPhase.DISCONNECTED || it.phase == ConnectionPhase.ERROR) ConnectionPhase.ATTACHED else it.phase
            if (released) it else it.copy(carName = info.optString("carBrand").ifBlank { null }, phase = attached, lastError = null)
        }
    }

    // --- car home screen actions ---

    private var aaDecoder: com.aaconnector.aa.AaVideoDecoder? = null

    /**
     * Starts the real AA receiver (com.aaconnector.aa.AaSessionProbe -- the
     * old AaTlsReceiver above this comment used to be wired here, but it's
     * a dead end that never got past a raw TLS handshake; superseded) and
     * shows its decoded video + live touch on the car's own screen, at
     * whatever resolution Settings > Video actually negotiates. Audio plays
     * on the *phone's* speaker -- CarbitLink's own wire protocol doesn't
     * carry audio to the car at all yet (not implemented anywhere, mirroring
     * included), so that's a separate, later piece of work.
     */
    private var openingThread: Thread? = null
    private var videoProbe: com.aaconnector.aa.AaSessionProbe? = null

    private fun openAndroidAuto() {
        main.post {
            if (released || openingThread != null) return@post
            if (com.aaconnector.aa.AaSessionProbe.active != null) {
                if (display.mode != CarDisplay.Mode.AA) showAaSurface()
                return@post
            }
            pollThread?.interrupt()
            pollThread = null
            updateProjection(ProjectionPhase.STARTING)
            display.showStatus(CarScreen.STARTING)
            val worker = Thread({
                try {
                    val listening = AndroidAutoServer.isRunning()
                    if (listening) Thread.sleep(2000)
                    val current = Thread.currentThread()
                    main.post { finishOpeningAa(current, listening) }
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }, "AA-server-check")
            openingThread = worker
            worker.start()
        }
    }

    private fun finishOpeningAa(worker: Thread, listening: Boolean) {
        if (released || openingThread !== worker) return
        openingThread = null
        if (!listening) {
            updateProjection(ProjectionPhase.WAITING)
            display.showStatus(CarScreen.WAITING)
            AndroidAutoServer.notifyNeedsTap(context)
            startServerPoll(SERVER_POLL_MS)
            return
        }
        val probe = com.aaconnector.aa.AaSessionProbe(context)
        probe.onEstablished = { if (!released) AndroidAutoServer.cancelNeedsTap(context) }
        probe.onGaveUp = { main.post { if (videoProbe === probe) onAaNotResponding() } }
        probe.start()
        showAaSurface()
    }

    private fun updateProjection(phase: ProjectionPhase) {
        ConnectionStateHolder.update { if (released) it else it.copy(projection = phase) }
    }

    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile private var pollThread: Thread? = null

    /** Server listening but every handshake failed: tell the driver, keep retrying. */
    private fun onAaNotResponding() {
        if (!mayAutoOpenAa(released, display.screen)) return
        logger.log("Android Auto video unavailable")
        updateProjection(ProjectionPhase.FAILED)
        display.showStatus(CarScreen.NOT_RESPONDING)
        AndroidAutoServer.notifyNeedsTap(context, notResponding = true)
        startServerPoll(NOT_RESPONDING_RETRY_MS)
    }

    /** While the car waits on the server, check it off the main thread and reopen Android Auto once it's up. */
    private fun startServerPoll(intervalMs: Long) {
        if (released || pollThread?.isAlive == true) return
        pollThread = Thread({
            try {
                while (true) {
                    Thread.sleep(intervalMs)
                    val screen = display.screen
                    val waiting = screen == CarScreen.WAITING || screen == CarScreen.NOT_RESPONDING
                    if (display.mode != CarDisplay.Mode.STATUS || !waiting) return@Thread
                    if (AndroidAutoServer.shouldAutoOpen(screen, AndroidAutoServer.isRunning())) {
                        main.post {
                            if (!released && display.mode == CarDisplay.Mode.STATUS &&
                                AndroidAutoServer.shouldAutoOpen(display.screen, true)
                            ) openAndroidAuto()
                        }
                        return@Thread
                    }
                }
            } catch (_: InterruptedException) {
            }
        }, "AA-server-poll").also { it.isDaemon = true; it.start() }
    }

    /**
     * Auto-recovery for a frozen (not disconnected) AA session: the TCP
     * socket can stay open with no data ever arriving again (head unit
     * reboot on the AA side, a wedged gearhead service, etc.) without
     * throwing anything AaSessionProbe's own reconnect logic would catch --
     * that logic only fires on an actual socket/TLS error. This pings a
     * session whose video went quiet and, if [aaStalled] says it's dead while
     * the car is actually showing the AA screen, tears down and restarts the
     * whole session instead of leaving a dead picture up indefinitely.
     */
    private val aaWatchdog = android.os.Handler(android.os.Looper.getMainLooper())
    // Confirmed from a real log: when gearhead's own head-unit-server is
    // wedged/recovering, a fixed 10s stall timeout fires faster than it can
    // actually come back -- every restarted probe's FIRST attempt alone (TLS
    // handshake against an unresponsive peer) was eating most of that 10s,
    // so the watchdog kept killing and replacing the probe (always logging
    // "attempt 1/8", never getting to attempt 2) every ~10-15s for 42
    // straight seconds before one attempt happened to land. That's a worse,
    // self-inflicted version of "have to restart head unit server" -- back
    // off the stall threshold on each consecutive watchdog-triggered restart
    // instead of hammering it at the same fixed interval forever.
    private var watchdogRestartStreak = 0
    private var helpedMarked = false
    private var inactiveSince = 0L
    private var statsAt = Triple(0L, 0L, 0L)

    /** One line per watchdog tick so a drive log shows the rate at every stage. */
    private fun logStats() {
        val (req, sent, enc) = statsAt
        logger.log("stats 5s: requests=${frameRequests - req} sent=${framesSent - sent} encoded=${framesEncoded - enc} " +
            "queued=${pullQueue.size} pending=$pendingRequests | ${com.aaconnector.diagnostics.PerfStats.summary()}")
        statsAt = Triple(frameRequests, framesSent, framesEncoded)
    }

    private val aaWatchdogTick = object : Runnable {
        override fun run() {
            if (released) return
            logStats()
            val probe = com.aaconnector.aa.AaSessionProbe.active
            if (!helpedMarked && display.mode == CarDisplay.Mode.AA && probe?.hasReceivedVideo == true) {
                helpedMarked = true
                com.aaconnector.settings.AppSettings.setSupportHelped(context)
            }
            if (display.mode == CarDisplay.Mode.AA) {
                if (probe == null) {
                    // Session ended on its own (AA's Exit sends SHUTDOWN_REQUEST); don't leave a frozen frame up.
                    logger.log("AA watchdog: session ended on its own -- showing Closed")
                    watchdogRestartStreak = 0
                    updateProjection(ProjectionPhase.IDLE)
                    display.showStatus(CarScreen.CLOSED)
                } else {
                    val staleMs = System.currentTimeMillis() - probe.lastVideoFrameAt
                    if (probe.isConnectionActive) inactiveSince = 0L
                    if (probe.hasReceivedVideo && !probe.isConnectionActive) {
                        // The probe owns reconnect backoff, but if it lasts this long the server is gone:
                        // fall back to the Waiting flow instead of leaving the last frame frozen.
                        val now = System.currentTimeMillis()
                        if (inactiveSince == 0L) inactiveSince = now
                        if (lostServer(connectionActive = false, inactiveForMs = now - inactiveSince)) {
                            logger.log("AA watchdog: no connection for ${now - inactiveSince}ms -- server lost")
                            inactiveSince = 0L
                            probe.stop()
                            if (mayAutoOpenAa(released, display.screen)) openAndroidAuto()
                            return
                        }
                        aaWatchdog.postDelayed(this, AA_WATCHDOG_CHECK_MS)
                        return
                    }
                    if (ConnectionStateHolder.snapshot.projection != ProjectionPhase.READY) {
                        val startupMs = staleMs
                        if (startupMs > AA_WATCHDOG_STARTUP_MS) {
                            // The server accepts but never answers ("goes deaf"); say so instead of a black screen.
                            logger.log("AA watchdog: no video after ${startupMs}ms startup grace -- not responding")
                            com.aaconnector.diagnostics.PerfStats.aaReconnects++
                            probe.stop()
                            onAaNotResponding()
                            return
                        }
                        aaWatchdog.postDelayed(this, AA_WATCHDOG_CHECK_MS)
                        return
                    }
                    val stallThreshold = (AA_WATCHDOG_STALL_MS * (1 shl watchdogRestartStreak.coerceAtMost(3)))
                        .coerceAtMost(AA_WATCHDOG_STALL_MAX_MS)
                    // Read before the ping goes out: its answer counts on the next tick.
                    val silentMs = System.currentTimeMillis() - probe.lastMessageAt
                    if (staleMs >= AA_WATCHDOG_CHECK_MS) probe.ping()
                    if (aaStalled(silentMs, staleMs, stallThreshold)) {
                        logger.log("AA watchdog: no video frame in ${staleMs}ms, silent for ${silentMs}ms (threshold ${stallThreshold}ms, " +
                            "streak $watchdogRestartStreak) -- restarting session")
                        com.aaconnector.diagnostics.PerfStats.aaReconnects++
                        watchdogRestartStreak++
                        probe.stop()
                        if (mayAutoOpenAa(released, display.screen)) openAndroidAuto()
                    } else if (staleMs < AA_WATCHDOG_CHECK_MS) {
                        // A frame actually arrived since the last tick -- the
                        // session is genuinely healthy again, not just early
                        // in its grace window. Reset the backoff.
                        watchdogRestartStreak = 0
                    }
                }
            }
            aaWatchdog.postDelayed(this, AA_WATCHDOG_CHECK_MS)
        }
    }

    private fun showAaSurface() {
        aaWatchdog.removeCallbacks(aaWatchdogTick)
        aaWatchdog.postDelayed(aaWatchdogTick, AA_WATCHDOG_CHECK_MS)
        // No mid-session resolution/DPI renegotiation exists in AA (confirmed,
        // see roadmap.md) -- the only way to apply a changed video setting is
        // a full reconnect, so arm the bus SettingsActivity signals through.
        com.aaconnector.aa.AaReconnectBus.onVideoSettingsChanged = {
            logger.log("AA video settings changed -- reconnecting session")
            // A tick before the reopen would take the stopped session for an exit and stay on Closed.
            aaWatchdog.removeCallbacks(aaWatchdogTick)
            com.aaconnector.aa.AaSessionProbe.active?.stop()
            // A warm restart needs a moment for gearhead to tear down the old session.
            aaWatchdog.postDelayed({ if (mayAutoOpenAa(released, display.screen)) openAndroidAuto() }, 1500)
        }
        val config = com.aaconnector.aa.AaServiceDiscovery.configFromSettings(context)
        val fillMode = com.aaconnector.settings.AppSettings.aaFillMode(context)
        logger.log(
            "AA config: resolution=${config.resolution.width}x${config.resolution.height} " +
                "fps=${config.frameRate} density=${config.density} " +
                "widthMargin=${config.widthMargin} heightMargin=${config.heightMargin} " +
                "autoCrop=${com.aaconnector.settings.AppSettings.aaAutoCrop(context)} fillMode=$fillMode " +
                "carScreen=${com.aaconnector.link.CarScreenInfo.width}x${com.aaconnector.link.CarScreenInfo.height}",
        )
        // A restart dismisses the old presentation while staying in AA; only a real exit
        // (showStatus sets mode away from AA first) should stop the probe in onSurface(null).
        val myProbe = com.aaconnector.aa.AaSessionProbe.active
        videoProbe = myProbe
        updateProjection(ProjectionPhase.STARTING)
        aaWatchdog.postDelayed({
            if (!released && videoProbe === myProbe && ConnectionStateHolder.snapshot.projection == ProjectionPhase.STARTING) {
                logger.log("No decoded Android Auto video within the startup timeout")
                myProbe?.stop()
                onAaNotResponding()
            }
        }, AA_WATCHDOG_STARTUP_MS)
        display.showAa(
            videoWidth = config.resolution.width,
            videoHeight = config.resolution.height,
            widthMargin = config.widthMargin,
            heightMargin = config.heightMargin,
            onFirstFrame = { if (videoProbe === myProbe) updateProjection(ProjectionPhase.READY) },
            onSurface = { surface ->
                if (surface != null) {
                    val dec = com.aaconnector.aa.AaVideoDecoder(config.resolution.width, config.resolution.height)
                    if (!released && videoProbe === myProbe) {
                        runCatching { dec.start(surface) }.onSuccess {
                            aaDecoder = dec
                            myProbe?.attachVideoSink(dec::feed)
                        }.onFailure {
                            logger.log("Android Auto decoder could not start: $it")
                            myProbe?.stop()
                            main.post { onAaNotResponding() }
                        }
                    }
                } else {
                    // End the session for real when leaving AA, not on a restart's teardown.
                    if (display.mode != com.aaconnector.video.CarDisplay.Mode.AA &&
                        com.aaconnector.aa.AaSessionProbe.active === myProbe
                    ) {
                        myProbe?.stop()
                    }
                    myProbe?.attachVideoSink(null)
                    aaDecoder?.stop()
                    aaDecoder = null
                }
            },
            onTouch = { pointers, actionIndex, action ->
                com.aaconnector.aa.AaSessionProbe.active?.sendTouch(pointers, actionIndex, action)
            },
        )
    }

    // --- MirrorHost ---

    @Synchronized
    override fun onCaptureConfig(config: CaptureConfig) {
        if (released) return
        val previous = this.config
        this.config = config
        CarScreenInfo.update(config.width, config.height)
        val fps = if (config.wantFps > 0) config.wantFps else 30
        // The car's own request, as CarbitLink sends it; the setting only covers a car that asks for none.
        val bitRate = if (config.bitRate > 0) config.bitRate else com.aaconnector.settings.AppSettings.videoBitrateKbps(context) * 1000
        // The dongle re-sends this CONFIG_CAPTURE control message on its own
        // periodically -- not just on an actual resolution/orientation change
        // -- confirmed from a real log: it showed up twice (~9s apart) during
        // a single unbroken AA session with nothing touched on either end.
        // Tearing down and reallocating the encoder/display on every one of
        // those stomped the surface AA's own video was actively streaming
        // into (BufferQueue abandoned, frames dropped), which is the visible
        // glitch/artifacting the owner reported -- and happened right before
        // that AA session died outright. Skip the rebuild when nothing the
        // encoder actually cares about changed.
        if (encoder != null && previous == config && bitRate == lastBitRate) {
            logger.log("CONFIG_CAPTURE repeated with no change -- not rebuilding encoder")
            return
        }
        lastBitRate = bitRate
        encoder?.release()
        encoder = null
        val enc = try {
            CarVideoEncoder(config.encodeWidth, config.encodeHeight, fps, bitRate, ::onEncodedFrame, logger::log).also {
                try {
                    it.start()
                } catch (error: Exception) {
                    it.release()
                    throw error
                }
            }
        } catch (e: Exception) {
            logger.log("encoder start failed: $e")
            ConnectionStateHolder.update { it.copy(lastError = "Encoder video gagal dimulai.") }
            return
        }
        if (released) {
            enc.release()
            return
        }
        synchronized(frameLock) {
            codecConfig = null
            configSent = false
            pullQueue.clear()
        }
        encoder = enc
        startAdaptiveBitrate(enc, bitRate / 1000)
        display.attach(enc.inputSurface, config.encodeWidth, config.encodeHeight)
        // First point the car display exists; once per session, since every CONFIG_CAPTURE lands here.
        if (!autoLaunchedAa) {
            autoLaunchedAa = true
            openAndroidAuto()
        }
    }

    @Volatile private var autoLaunchedAa = false

    override fun onStartVideo(): Boolean {
        encoder?.requestKeyFrame()
        return encoder != null
    }

    override fun onTouch(action: Int, x: Int, y: Int) {
        val c = config ?: return
        val enc = encoder ?: return
        // Car coordinates are in its own screen size; the encoder may be a few pixels smaller.
        val fx = x * enc.width.toFloat() / c.width
        val fy = y * enc.height.toFloat() / c.height
        display.touch(action, fx, fy)
    }

    override fun onKey(key: Int) {
        logger.log("car key $key")
        if (key == MirrorControlChannel.KEY_HOME || key == MirrorControlChannel.KEY_BACK) closeAa()
    }

    override fun onDataStreamOpen(stream: MirrorStream) {
        if (released) return
        synchronized(frameLock) {
            dataStream = stream
            configSent = false
            waitingForKey = true
            pendingRequests = 0
            pullQueue.clear()
        }
        logger.log("data stream open; encoded so far=$framesEncoded, requesting keyframe")
        encoder?.requestKeyFrame()
        display.redraw()
    }

    override fun onDataStreamClosed(stream: MirrorStream) {
        val wasActive = synchronized(frameLock) {
            if (dataStream !== stream) false else {
                dataStream = null
                true
            }
        }
        if (wasActive) ConnectionStateHolder.update {
            if (!released && it.phase == ConnectionPhase.STREAMING) it.copy(phase = ConnectionPhase.ATTACHED) else it
        }
        logger.log("data stream closed; requests=$frameRequests sent=$framesSent encoded=$framesEncoded")
    }

    override fun onFrameRequested(stream: MirrorStream) {
        frameRequests++
        if (frameRequests <= 3 || frameRequests % 100 == 0L) logger.log("frame request #$frameRequests (queued=${pullQueue.size})")
        synchronized(frameLock) {
            // CarbitLink waits up to 200 ms for the encoder instead of answering "none",
            // so hold the request and answer when the next frame lands.
            val next = pullQueue.poll()
            if (next == null) {
                pendingRequests++
                scheduleStarvationCheck(stream)
                return
            }
            sendFrameLocked(stream, next)
        }
    }

    private val watchdog = android.os.Handler(android.os.Looper.getMainLooper())

    /** If the encoder stalls, answer with an empty frame as CarbitLink does; replaying an old one jumps the picture back. */
    private fun scheduleStarvationCheck(stream: MirrorStream) {
        val sentBefore = framesSent
        watchdog.postDelayed({
            synchronized(frameLock) {
                // Anything sent since this request means the encoder is alive and the request will be answered.
                if (framesSent == sentBefore && pendingRequests > 0 && dataStream === stream) {
                    pendingRequests--
                    stream.write(MirrorDataChannel.NO_FRAME)
                    // A still screen gives the encoder nothing, so a waiting car never got a keyframe.
                    display.redraw()
                }
            }
        }, ENCODER_STALL_MS)
    }

    /** Caller holds [frameLock]. Codec config always precedes the first frame. */
    private fun sendFrameLocked(stream: MirrorStream, frame: ByteArray) {
        val cfg = codecConfig
        if (!configSent && cfg != null) {
            stream.write(MirrorDataChannel.frame(cfg) + MirrorDataChannel.frame(frame))
            configSent = true
        } else {
            stream.write(MirrorDataChannel.frame(frame))
        }
        framesSent++
        if (!released && ConnectionStateHolder.snapshot.phase != ConnectionPhase.STREAMING) {
            ConnectionStateHolder.update { if (released) it else it.copy(phase = ConnectionPhase.STREAMING, lastError = null) }
        }
        if (framesSent <= 3 || framesSent % 300 == 0L) logger.log("frame sent #$framesSent (${frame.size} bytes)")
    }

    private fun onEncodedFrame(data: ByteArray, isConfig: Boolean, isKey: Boolean) {
        if (released) return
        framesEncoded++
        if (!isConfig) com.aaconnector.diagnostics.PerfStats.recordMirrorFrame(data.size)
        if (framesEncoded <= 2) logger.log("encoder output #$framesEncoded config=$isConfig key=$isKey ${data.size} bytes")
        val pull = (config?.wantFps ?: 0) == 0
        synchronized(frameLock) {
            if (isConfig) {
                codecConfig = data
                configSent = false
                return
            }
            val stream = dataStream ?: return
            // The car's decoder needs to start on a keyframe, and to restart on one after a dropped frame.
            if (waitingForKey) {
                if (!isKey) {
                    com.aaconnector.diagnostics.PerfStats.mirrorFramesDropped++
                    encoder?.requestKeyFrame()
                    return
                }
                waitingForKey = false
            }
            if (pull) {
                if (pendingRequests > 0) {
                    pendingRequests--
                    sendFrameLocked(stream, data)
                    return
                }
                if (pullQueue.size >= MAX_PULL_QUEUE) {
                    // Every later P-frame references this dropped one, so hold them all until a keyframe.
                    if (!isKey) { waitingForKey = true; encoder?.requestKeyFrame(); return }
                    com.aaconnector.diagnostics.PerfStats.mirrorFramesDropped += pullQueue.size
                    pullQueue.clear()
                }
                pullQueue.add(data)
                return
            }
            if (stream.backlogAgeMs() > MAX_PUSH_LAG_MS) {
                if (!isKey) { waitingForKey = true; encoder?.requestKeyFrame(); return }
                stream.clearBacklog()
            }
            sendFrameLocked(stream, data)
        }
    }

    companion object {
        private const val TAG = "CarSession"
        private const val APPSTATUS_BACKGROUND = 0x20030
        private const val MAX_PULL_QUEUE = 2
        private const val ENCODER_STALL_MS = 200L
        /** A frame queued longer than this means the car fell behind: skip ahead to a fresh keyframe. */
        private const val MAX_PUSH_LAG_MS = 150L
        private const val AA_WATCHDOG_CHECK_MS = 5_000L
        private const val AA_WATCHDOG_STALL_MS = 10_000L
        private const val AA_WATCHDOG_STARTUP_MS = 60_000L
        private const val AA_WATCHDOG_STALL_MAX_MS = 60_000L
        private const val AA_VIDEO_STALL_MS = 90_000L
        private const val SERVER_POLL_MS = 2_000L
        private const val NOT_RESPONDING_RETRY_MS = 5_000L

        private const val LOST_SERVER_MS = 30_000L

        /** Automatic reopens (restarts, retries, polls) must not undo an unplug or a deliberate exit. */
        internal fun mayAutoOpenAa(released: Boolean, screen: CarScreen): Boolean =
            !released && screen != CarScreen.CLOSED && screen != CarScreen.SUPPORT

        /** A still screen is fine while Android Auto answers pings; its clock still redraws every minute. */
        internal fun aaStalled(silentMs: Long, videoStaleMs: Long, silentLimitMs: Long): Boolean =
            silentMs > silentLimitMs || videoStaleMs > AA_VIDEO_STALL_MS

        /** Reconnect backoff that long means Android Auto's server is gone, not just restarting. */
        internal fun lostServer(connectionActive: Boolean, inactiveForMs: Long): Boolean =
            !connectionActive && inactiveForMs >= LOST_SERVER_MS

        // AA's head unit server never answers again after a connection we close, so probe by bind, not connect.
        internal fun isListening(port: Int): Boolean = runCatching {
            java.net.ServerSocket(port, 1, java.net.InetAddress.getByName("127.0.0.1")).close()
            false
        }.getOrElse { it is java.net.BindException }
    }
}
