package com.stackbleedctrl.pollen.oslayer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.stackbleedctrl.pollen.MainActivity
import com.stackbleedctrl.pollen.NearbyStartup
import com.stackbleedctrl.pollen.R
import com.stackbleedctrl.pollen.core.model.PhoneEvent
import com.stackbleedctrl.pollen.swarm.SwarmCoordinator
import com.stackbleedctrl.pollen.tracing.PollenTracer
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

@AndroidEntryPoint
class PollenBrainService : Service() {
    @Inject lateinit var bus: BrainEventBus
    @Inject lateinit var brain: PollenBrain
    @Inject lateinit var actions: ActionExecutor
    @Inject lateinit var swarm: SwarmCoordinator
    @Inject lateinit var tracer: PollenTracer

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var foregroundReady = false

    private fun startupAllowed() = NearbyStartup.fieldEnabled(this) && NearbyStartup.permissionsGranted(this)

    override fun onCreate() {
        super.onCreate()
        if (!startupAllowed()) {
            stopSelf()
            return
        }
        createChannel()
        try {
            startForeground(1001, notification(getString(R.string.field_service_active)))
            foregroundReady = true
        } catch (error: SecurityException) {
            swarm.fieldServiceFailed("Foreground service permission denied (${error.javaClass.simpleName})")
            stopSelf()
            return
        } catch (error: IllegalStateException) {
            swarm.fieldServiceFailed("Foreground service start restricted (${error.javaClass.simpleName})")
            stopSelf()
            return
        }

        bus.events.onEach { event ->
            when (event) {
                is BrainEvent.FieldResult, is BrainEvent.FieldRequest -> Unit
                is BrainEvent.InputEvent -> handle(event.event)
                is BrainEvent.MeshStatus -> updateNotification(notificationStatus(event.text))
                is BrainEvent.DecisionMade -> updateNotification(event.decision.summary)
                is BrainEvent.PeerCountChanged -> updateNotification(getString(R.string.field_peer_count, event.count))
            }
        }.launchIn(scope)

        bus.tryEmit(BrainEvent.MeshStatus("Brain service created"))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!foregroundReady || !startupAllowed()) {
            stopSelf()
            return START_NOT_STICKY
        }
        bus.tryEmit(BrainEvent.MeshStatus("Brain service started"))

        // Repeated commands also retry failed SDK roles without dropping an active connection.
        swarm.start()

        val raw = intent?.getStringExtra(EXTRA_USER_INTENT)
        if (!raw.isNullOrBlank()) {
            bus.tryEmit(BrainEvent.InputEvent(PhoneEvent.UserIntent(raw)))
        }

        return START_STICKY
    }

    override fun onDestroy() {
        swarm.stop()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun handle(event: PhoneEvent) {
        scope.launch {
            tracer.trace("brain", "event=${event.summary()}")
            val decision = brain.decide(event)
            actions.execute(decision)
            bus.emit(BrainEvent.DecisionMade(decision))
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.field_notification_channel),
                NotificationManager.IMPORTANCE_MIN
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(text: String): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val launch = PendingIntent.getActivity(
            this,
            1001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(launch)
            .build()
    }

    private fun notificationStatus(event: String): String {
        val label = when (event.substringBefore('|')) {
            "POLLEN_TASK_RESULT" -> R.string.field_task_result
            "POLLEN_PEER_LABEL" -> R.string.field_peer_seen
            "POLLEN_RELAY_FORWARDED" -> R.string.field_packet_relayed
            "POLLEN_DISTRESS_SIGNAL" -> R.string.field_signal_received
            "POLLEN_SEEK_CONTACT" -> R.string.field_contact_seen
            "POLLEN_COORDINATE_REQUEST" -> R.string.field_location_requested
            else -> return event
        }
        return getString(label)
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)?.notify(1001, notification(text))
    }

    companion object {
        private const val CHANNEL_ID = "pollen_brain"
        const val EXTRA_USER_INTENT = "extra_user_intent"
    }
}