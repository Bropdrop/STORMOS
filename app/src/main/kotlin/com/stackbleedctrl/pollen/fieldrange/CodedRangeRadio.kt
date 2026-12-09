package com.stackbleedctrl.pollen.fieldrange

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.os.SystemClock
import android.provider.Settings
import androidx.annotation.RequiresApi
import java.util.UUID

enum class RangePhase { IDLE, STARTING, LISTENING, SCANNING, CONNECTING, READY, AWAITING_ECHO, ENDED }
enum class RangeIssue { UNSUPPORTED, PERMISSION, BLUETOOTH_OFF, LOCATION_OFF, BUSY, FAILED, TIMED_OUT, DISCONNECTED, CODE_OR_ECHO }
data class RangePeer(val id: String, val label: String)
data class RangeRadioState(
    val phase: RangePhase = RangePhase.IDLE, val peers: List<RangePeer> = emptyList(),
    val receiverCode: String = "", val txPhy: Int? = null, val rxPhy: Int? = null,
    val attempts: Int = 0, val replies: Int = 0, val lastRttMs: Long? = null,
    val lastEchoCoded: Boolean? = null, val issue: RangeIssue? = null
)

internal val RANGE_SERVICE: UUID = UUID.fromString("bf6768ee-3ea2-43c0-97ad-d67a74db05cb")
internal val RANGE_CHARACTERISTIC: UUID = UUID.fromString("6b877ed2-9ad6-495e-8571-08c4b4788278")

/** Marshals binder callbacks onto the UI thread and discards callbacks from stopped sessions. */
internal class RangeSession(
    private val main: Handler, private val active: () -> Boolean,
    val update: ((RangeRadioState) -> RangeRadioState) -> Unit,
    val end: (RangeIssue) -> Unit
) {
    fun post(delayMs: Long = 0L, action: () -> Unit) {
        main.postAtTime({
            if (active()) try {
                action()
            } catch (_: SecurityException) {
                end(RangeIssue.PERMISSION)
            } catch (_: RuntimeException) {
                end(RangeIssue.FAILED)
            }
        }, this, SystemClock.uptimeMillis() + delayMs)
    }
    fun clear() { main.removeCallbacksAndMessages(this) }
}

/** Foreground-only practice channel. Its sole GATT characteristic accepts synthetic echo frames. */
@SuppressLint("MissingPermission")
class CodedRangeRadio(context: Context, private val onState: (RangeRadioState) -> Unit) {
    private val context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var state = RangeRadioState()
    private var session: RangeSession? = null
    private var scan: ScanCallback? = null
    private var powerObserver: BroadcastReceiver? = null
    private var adapter: BluetoothAdapter? = null
    private var receiver: CodedRangeReceiver? = null
    private var sender: CodedRangeSender? = null
    private val devices = linkedMapOf<String, BluetoothDevice>()

    fun listen() = start(true)
    fun discover() = start(false)

    private fun start(listening: Boolean) {
        check(Looper.myLooper() == main.looper)
        release()
        emit(RangeRadioState(phase = RangePhase.STARTING))
        if (Build.VERSION.SDK_INT < 26) return finish(RangeIssue.UNSUPPORTED)
        lateinit var current: RangeSession
        current = RangeSession(main, { session === current }, { change -> emit(change(state)) }, ::finish)
        session = current
        current.post {
            val manager = context.getSystemService(BluetoothManager::class.java)
            val radio = manager?.adapter ?: return@post finish(RangeIssue.UNSUPPORTED)
            adapter = radio
            val problem = unavailable(radio, listening)
            if (problem != null) return@post finish(problem)
            observeAdapterPower(radio, current)
            current.post(30 * 60_000L) { finish(RangeIssue.TIMED_OUT) }
            if (listening) {
                val code = RangeEcho.newCode()
                emit(state.copy(receiverCode = code))
                receiver = CodedRangeReceiver(context, manager, radio, code, current)
                receiver?.start()
            } else {
                scan(radio, current)
            }
        }
    }

    private fun observeAdapterPower(radio: BluetoothAdapter, current: RangeSession) {
        val observer = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) current.post {
                    if (!radio.isEnabled) finish(RangeIssue.BLUETOOTH_OFF)
                }
            }
        }
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        // Bluetooth broadcasts may originate from the privileged Bluetooth process. Always
        // verify the adapter's actual state instead of trusting an intent's contents.
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(observer, filter, Context.RECEIVER_EXPORTED)
        else {
            @Suppress("DEPRECATION")
            context.registerReceiver(observer, filter)
        }
        powerObserver = observer
    }

    @RequiresApi(26)
    private fun unavailable(radio: BluetoothAdapter, listening: Boolean): RangeIssue? {
        fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        if (Build.VERSION.SDK_INT >= 31) {
            val role = if (listening) Manifest.permission.BLUETOOTH_ADVERTISE else Manifest.permission.BLUETOOTH_SCAN
            if (!granted(Manifest.permission.BLUETOOTH_CONNECT) || !granted(role)) return RangeIssue.PERMISSION
        } else if (!listening) {
            val locationGranted = granted(Manifest.permission.ACCESS_FINE_LOCATION) ||
                (Build.VERSION.SDK_INT < 29 && granted(Manifest.permission.ACCESS_COARSE_LOCATION))
            if (!locationGranted) return RangeIssue.PERMISSION
            val locationOn = if (Build.VERSION.SDK_INT >= 28) {
                context.getSystemService(LocationManager::class.java)?.isLocationEnabled == true
            } else {
                @Suppress("DEPRECATION")
                Settings.Secure.getInt(context.contentResolver, Settings.Secure.LOCATION_MODE, 0) != 0
            }
            if (!locationOn) return RangeIssue.LOCATION_OFF
        }
        if (!radio.isEnabled) return RangeIssue.BLUETOOTH_OFF
        if (!radio.isLeCodedPhySupported || (listening && !radio.isLeExtendedAdvertisingSupported)) {
            return RangeIssue.UNSUPPORTED
        }
        return null
    }

    @RequiresApi(26)
    private fun scan(radio: BluetoothAdapter, current: RangeSession) {
        val scanner = radio.bluetoothLeScanner ?: return finish(RangeIssue.UNSUPPORTED)
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) = current.post {
                if (scan !== this || result.isLegacy || !result.isConnectable ||
                    result.primaryPhy != BluetoothDevice.PHY_LE_CODED ||
                    result.scanRecord?.serviceUuids?.contains(ParcelUuid(RANGE_SERVICE)) != true) return@post
                if (result.device in devices.values || devices.size >= 16) return@post
                // Local opaque number; Bluetooth addresses and user-assigned names stay off-screen.
                val id = (devices.size + 1).toString()
                devices[id] = result.device
                emit(state.copy(peers = state.peers + RangePeer(id, id)))
            }
            override fun onScanFailed(errorCode: Int) = current.post {
                if (scan === this) finish(RangeIssue.FAILED)
            }
        }
        scan = callback
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(RANGE_SERVICE)).build()
        val settings = ScanSettings.Builder().setLegacy(false).setPhy(BluetoothDevice.PHY_LE_CODED)
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(listOf(filter), settings, callback)
        emit(state.copy(phase = RangePhase.SCANNING))
        current.post(120_000) { if (scan === callback) finish(RangeIssue.TIMED_OUT) }
    }

    fun select(peerId: String, receiverCode: String) {
        check(Looper.myLooper() == main.looper)
        if (Build.VERSION.SDK_INT < 26 || state.phase != RangePhase.SCANNING) return
        val peer = devices[peerId] ?: return
        if (!RangeEcho.isValidCode(receiverCode)) {
            emit(state.copy(issue = RangeIssue.CODE_OR_ECHO))
            return
        }
        val current = session ?: return
        stopScan()
        emit(state.copy(phase = RangePhase.CONNECTING, peers = emptyList(), issue = null))
        current.post {
            sender = CodedRangeSender(context, peer, receiverCode, current)
            sender?.start()
        }
        current.post(35_000) { if (state.phase == RangePhase.CONNECTING) finish(RangeIssue.TIMED_OUT) }
    }

    fun sendProbe() {
        check(Looper.myLooper() == main.looper)
        if (Build.VERSION.SDK_INT < 26 || state.phase != RangePhase.READY) return
        val current = session ?: return
        emit(state.copy(phase = RangePhase.AWAITING_ECHO, attempts = state.attempts + 1, issue = null))
        current.post { sender?.probe() }
    }

    fun stop() {
        check(Looper.myLooper() == main.looper)
        if (session != null) finish(null)
    }

    private fun finish(issue: RangeIssue?) {
        release()
        emit(state.copy(phase = RangePhase.ENDED, receiverCode = "", peers = emptyList(),
            txPhy = null, rxPhy = null, issue = issue))
    }

    private fun emit(next: RangeRadioState) { state = next; onState(next) }
    private fun stopScan() {
        val callback = scan
        scan = null
        if (callback != null) runCatching { adapter?.bluetoothLeScanner?.stopScan(callback) }
        devices.clear()
    }
    private fun release() {
        val old = session
        session = null
        old?.clear()
        powerObserver?.let { runCatching { context.unregisterReceiver(it) } }
        powerObserver = null
        stopScan()
        if (Build.VERSION.SDK_INT >= 26) {
            receiver?.close()
            sender?.close()
        }
        receiver = null
        sender = null
        adapter = null
    }
}
