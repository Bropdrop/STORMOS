package com.stackbleedctrl.pollen.fieldrange

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertisingSet
import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.AdvertisingSetParameters
import android.content.Context
import android.os.ParcelUuid
import android.os.SystemClock
import androidx.annotation.RequiresApi

@RequiresApi(26)
@SuppressLint("MissingPermission")
internal class CodedRangeReceiver(
    private val context: Context, private val manager: BluetoothManager,
    private val adapter: BluetoothAdapter, private val code: String,
    private val session: RangeSession
) {
    private var server: BluetoothGattServer? = null
    private var advertising = false
    private var restartAfterDisconnect = false
    private var everAdvertised = false
    private var restartId = 0
    private var advertisingSet: AdvertisingSet? = null
    private val connected = mutableSetOf<BluetoothDevice>()
    private var owner: BluetoothDevice? = null
    private var reply: ByteArray? = null
    private var replyExpiry = 0L
    private val characteristic = BluetoothGattCharacteristic(RANGE_CHARACTERISTIC,
        BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_WRITE,
        BluetoothGattCharacteristic.PERMISSION_READ or BluetoothGattCharacteristic.PERMISSION_WRITE)

    fun start() {
        server = manager.openGattServer(context, callback)
        val service = BluetoothGattService(RANGE_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        check(service.addCharacteristic(characteristic))
        if (server?.addService(service) != true) return session.end(RangeIssue.FAILED)
        session.post(25_000) { if (!everAdvertised) session.end(RangeIssue.TIMED_OUT) }
    }

    private val advertCallback = object : AdvertisingSetCallback() {
        override fun onAdvertisingSetStarted(set: AdvertisingSet?, actualTxPower: Int, status: Int) = session.post {
            if (status != ADVERTISE_SUCCESS || set == null) {
                session.end(if (status == ADVERTISE_FAILED_FEATURE_UNSUPPORTED) RangeIssue.UNSUPPORTED else RangeIssue.FAILED)
            } else {
                advertisingSet = set
                everAdvertised = true
                session.update { it.copy(phase = RangePhase.LISTENING) }
            }
        }
        override fun onAdvertisingSetStopped(set: AdvertisingSet) = session.post {
            if (restartAfterDisconnect) {
                restartAfterDisconnect = false
                advertising = false
                advertisingSet = null
                advertise()
            } else {
                session.end(RangeIssue.FAILED)
            }
        }

        override fun onAdvertisingEnabled(set: AdvertisingSet, enabled: Boolean, status: Int) = session.post {
            if (status != ADVERTISE_SUCCESS) session.end(RangeIssue.FAILED)
        }
    }

    private fun advertise() {
        val advertiser = adapter.bluetoothLeAdvertiser ?: return session.end(RangeIssue.UNSUPPORTED)
        val parameters = AdvertisingSetParameters.Builder()
            .setLegacyMode(false).setConnectable(true).setScannable(false)
            .setPrimaryPhy(BluetoothDevice.PHY_LE_CODED).setSecondaryPhy(BluetoothDevice.PHY_LE_CODED)
            .setInterval(AdvertisingSetParameters.INTERVAL_MEDIUM)
            .setTxPowerLevel(AdvertisingSetParameters.TX_POWER_HIGH).build()
        val data = AdvertiseData.Builder().addServiceUuid(ParcelUuid(RANGE_SERVICE))
            .setIncludeDeviceName(false).setIncludeTxPowerLevel(false).build()
        advertising = true
        advertiser.startAdvertisingSet(parameters, data, null, null, null, advertCallback)
    }

    private val callback = object : BluetoothGattServerCallback() {
        override fun onServiceAdded(status: Int, service: BluetoothGattService) = session.post {
            if (status != BluetoothGatt.GATT_SUCCESS || service.uuid != RANGE_SERVICE) session.end(RangeIssue.FAILED)
            else if (!advertising) advertise()
        }

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) = session.post {
            if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                if (device !in connected && connected.size >= 4) {
                    server?.cancelConnection(device)
                } else {
                    connected.add(device)
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                val wasConnected = connected.remove(device)
                if (owner == device) {
                    owner = null
                    reply = null
                    session.update { it.copy(txPhy = null, rxPhy = null) }
                }
                // Some controllers stop a connectable set on link establishment. Restore a
                // fresh set with the same practice code when the last connected phone leaves.
                if (wasConnected && connected.isEmpty() && advertisingSet != null && !restartAfterDisconnect) {
                    restartAfterDisconnect = true
                    val attempt = ++restartId
                    session.update { it.copy(phase = RangePhase.STARTING) }
                    adapter.bluetoothLeAdvertiser?.stopAdvertisingSet(advertCallback)
                    session.post(15_000) {
                        if (restartId == attempt && (restartAfterDisconnect || advertisingSet == null)) {
                            session.end(RangeIssue.TIMED_OUT)
                        }
                    }
                }
            }
        }

        override fun onCharacteristicWriteRequest(device: BluetoothDevice, id: Int, target: BluetoothGattCharacteristic,
                                                  prepared: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray) {
            // Only one fixed-size echo request is accepted on this service.
            val bytes = if (value.size == 20) value.copyOf() else null
            session.post {
                if (!responseNeeded) return@post
                val valid = device in connected && target.uuid == RANGE_CHARACTERISTIC && target.service?.uuid == RANGE_SERVICE &&
                    !prepared && offset == 0 && bytes != null && (owner == null || owner == device)
                val answer = if (valid && bytes != null) RangeEcho.reply(code, bytes) else null
                if (answer == null) {
                    respond(device, id, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED)
                    return@post
                }
                owner = device
                reply = answer
                replyExpiry = SystemClock.elapsedRealtime() + 15_000
                if (server?.sendResponse(device, id, BluetoothGatt.GATT_SUCCESS, 0, null) != true) reply = null
            }
        }

        override fun onCharacteristicReadRequest(device: BluetoothDevice, id: Int, offset: Int,
                                                 target: BluetoothGattCharacteristic) = session.post {
            val value = reply
            if (device != owner || target.uuid != RANGE_CHARACTERISTIC || target.service?.uuid != RANGE_SERVICE ||
                offset != 0 || value == null || SystemClock.elapsedRealtime() >= replyExpiry) {
                respond(device, id, BluetoothGatt.GATT_READ_NOT_PERMITTED)
            } else {
                reply = null
                server?.sendResponse(device, id, BluetoothGatt.GATT_SUCCESS, 0, value)
            }
        }

        override fun onExecuteWrite(device: BluetoothDevice, id: Int, execute: Boolean) =
            session.post { respond(device, id, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED) }

        override fun onDescriptorReadRequest(device: BluetoothDevice, id: Int, offset: Int,
                                             descriptor: BluetoothGattDescriptor) =
            session.post { respond(device, id, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED) }

        override fun onDescriptorWriteRequest(device: BluetoothDevice, id: Int, descriptor: BluetoothGattDescriptor,
                                              prepared: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray) =
            session.post { if (responseNeeded) respond(device, id, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED) }
    }

    private fun respond(device: BluetoothDevice, id: Int, status: Int) {
        server?.sendResponse(device, id, status, 0, null)
    }

    fun close() {
        if (advertising) runCatching { adapter.bluetoothLeAdvertiser?.stopAdvertisingSet(advertCallback) }
        advertising = false
        advertisingSet = null
        for (device in connected) runCatching { server?.cancelConnection(device) }
        connected.clear()
        runCatching { server?.close() }
        server = null
        reply = null
        owner = null
    }
}
