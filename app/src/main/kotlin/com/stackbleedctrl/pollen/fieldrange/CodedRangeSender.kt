package com.stackbleedctrl.pollen.fieldrange

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi

@RequiresApi(26)
@SuppressLint("MissingPermission")
internal class CodedRangeSender(
    private val context: Context, private val peer: BluetoothDevice, private val code: String,
    private val session: RangeSession
) {
    private enum class Step { BASELINE, WRITE, READ, FINAL_PHY }
    private class Attempt(val challenge: ByteArray) {
        var step = Step.BASELINE
        var started = 0L
        var elapsed = 0L
        var stayedCoded = true
    }
    private var gatt: BluetoothGatt? = null
    private var target: BluetoothGattCharacteristic? = null
    private var pending: Attempt? = null

    fun start() {
        gatt = peer.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE,
            BluetoothDevice.PHY_LE_CODED_MASK)
        if (gatt == null) session.end(RangeIssue.FAILED)
    }

    fun probe() {
        val link = gatt ?: return session.end(RangeIssue.DISCONNECTED)
        if (target == null || pending != null) return session.end(RangeIssue.BUSY)
        val attempt = Attempt(RangeEcho.challenge(code))
        pending = attempt
        link.readPhy()
        session.post(15_000) {
            if (pending === attempt) {
                // An echo already verified before an unavailable final PHY reading is still a
                // direct return. Close the link so a late PHY callback can't serve a later probe.
                if (attempt.step == Step.FINAL_PHY) complete(attempt, false)
                session.end(RangeIssue.TIMED_OUT)
            }
        }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(link: BluetoothGatt, status: Int, newState: Int) = session.post {
            if (link !== gatt) return@post
            if (status != BluetoothGatt.GATT_SUCCESS || newState == BluetoothProfile.STATE_DISCONNECTED) {
                if (pending?.step == Step.FINAL_PHY) pending?.let { complete(it, false) }
                session.end(RangeIssue.DISCONNECTED)
            } else if (newState == BluetoothProfile.STATE_CONNECTED) {
                link.setPreferredPhy(BluetoothDevice.PHY_LE_CODED_MASK, BluetoothDevice.PHY_LE_CODED_MASK,
                    BluetoothDevice.PHY_OPTION_S8)
                if (!link.discoverServices()) session.end(RangeIssue.FAILED)
            }
        }

        override fun onServicesDiscovered(link: BluetoothGatt, status: Int) = session.post {
            if (link !== gatt) return@post
            val found = link.getService(RANGE_SERVICE)?.getCharacteristic(RANGE_CHARACTERISTIC)
            val needed = BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_READ
            if (status != BluetoothGatt.GATT_SUCCESS || found == null || found.properties and needed != needed) {
                session.end(RangeIssue.FAILED)
            } else {
                target = found
                session.update { it.copy(phase = RangePhase.READY) }
            }
        }

        override fun onPhyUpdate(link: BluetoothGatt, txPhy: Int, rxPhy: Int, status: Int) = session.post {
            if (link === gatt) observePhy(txPhy, rxPhy, status)
        }

        override fun onPhyRead(link: BluetoothGatt, txPhy: Int, rxPhy: Int, status: Int) = session.post {
            if (link !== gatt) return@post
            val coded = observePhy(txPhy, rxPhy, status)
            val attempt = pending ?: return@post
            when (attempt.step) {
                Step.BASELINE -> write(link, attempt)
                Step.FINAL_PHY -> complete(attempt, coded && attempt.stayedCoded)
                else -> Unit
            }
        }

        override fun onCharacteristicWrite(link: BluetoothGatt, characteristic: BluetoothGattCharacteristic,
                                           status: Int) = session.post {
            val attempt = pending ?: return@post
            if (link !== gatt || !isTarget(characteristic) || attempt.step != Step.WRITE) return@post
            if (status != BluetoothGatt.GATT_SUCCESS) {
                session.end(if (status == BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED) RangeIssue.CODE_OR_ECHO else RangeIssue.FAILED)
                return@post
            }
            attempt.step = Step.READ
            if (!link.readCharacteristic(characteristic)) session.end(RangeIssue.FAILED)
        }

        @Deprecated("Android 26–32 read callback")
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(link: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT < 33) read(link, characteristic, characteristic.value, status)
        }

        override fun onCharacteristicRead(link: BluetoothGatt, characteristic: BluetoothGattCharacteristic,
                                          value: ByteArray, status: Int) = read(link, characteristic, value, status)
    }

    private fun isTarget(candidate: BluetoothGattCharacteristic) =
        candidate.uuid == RANGE_CHARACTERISTIC && candidate.service?.uuid == RANGE_SERVICE

    private fun observePhy(tx: Int, rx: Int, status: Int): Boolean {
        val valid = status == BluetoothGatt.GATT_SUCCESS
        val coded = valid && tx == BluetoothDevice.PHY_LE_CODED && rx == BluetoothDevice.PHY_LE_CODED
        if (!coded) pending?.stayedCoded = false
        session.update { it.copy(txPhy = tx.takeIf { valid }, rxPhy = rx.takeIf { valid }) }
        return coded
    }

    @Suppress("DEPRECATION")
    private fun write(link: BluetoothGatt, attempt: Attempt) {
        val characteristic = target ?: return session.end(RangeIssue.FAILED)
        attempt.step = Step.WRITE
        attempt.started = SystemClock.elapsedRealtime()
        val type = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        val sent = if (Build.VERSION.SDK_INT >= 33) {
            link.writeCharacteristic(characteristic, attempt.challenge, type) == BluetoothStatusCodes.SUCCESS
        } else {
            characteristic.writeType = type
            characteristic.setValue(attempt.challenge) && link.writeCharacteristic(characteristic)
        }
        if (!sent) session.end(RangeIssue.FAILED)
    }

    private fun read(link: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray?, status: Int) {
        val response = value?.takeIf { it.size == 20 }?.copyOf()
        session.post {
            val attempt = pending ?: return@post
            if (link !== gatt || !isTarget(characteristic) || attempt.step != Step.READ) return@post
            if (status != BluetoothGatt.GATT_SUCCESS || response == null || !RangeEcho.validReply(code, attempt.challenge, response)) {
                session.end(RangeIssue.CODE_OR_ECHO)
                return@post
            }
            attempt.elapsed = SystemClock.elapsedRealtime() - attempt.started
            attempt.step = Step.FINAL_PHY
            try {
                link.readPhy()
            } catch (error: RuntimeException) {
                // The authenticated response already arrived; the PHY stayed unverified.
                complete(attempt, false)
                throw error
            }
        }
    }

    private fun complete(attempt: Attempt, coded: Boolean) {
        pending = null
        session.update { it.copy(phase = RangePhase.READY, replies = it.replies + 1,
            lastRttMs = attempt.elapsed, lastEchoCoded = coded) }
    }

    fun close() {
        val old = gatt
        gatt = null
        pending = null
        target = null
        runCatching { old?.disconnect() }
        runCatching { old?.close() }
    }
}
