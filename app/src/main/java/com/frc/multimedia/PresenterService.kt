package com.frc.multimedia

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Servicio en primer plano del presentador: no hace nada por sí mismo, solo
 * mantiene el proceso vivo con prioridad alta mientras el teléfono espera al
 * control remoto o proyecta. Sin él, Android puede matar la app en segundo
 * plano (otra aplicación, una llamada, la pantalla bloqueada) y el remoto
 * perdería la conexión en mitad del culto.
 *
 * La lógica (servidor RFCOMM, proyección) sigue viviendo en `ConnectionManager`
 * y `ProjectionManager`. El servicio se arranca y se para desde `MainActivity`
 * junto con el modo presentador.
 */
class PresenterService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    /** `true` si Android aceptó pasar a primer plano (si no, el servicio se cierra solo). */
    private var foregroundOk = false

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Presentador", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Indica que Adoro está listo para proyectar y recibir al control remoto."
                    setShowBadge(false)
                }
            )
        }
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, buildNotification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
            )
            foregroundOk = true
        } catch (e: Exception) {
            // Android 12+ no deja arrancar un servicio en primer plano desde el
            // fondo, y Android 14+ exige el permiso de Bluetooth concedido. La app
            // sigue funcionando, solo sin la protección extra.
            Log.w(TAG, "No se pudo pasar a primer plano", e)
            stopSelf()
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_adoro)
            .setContentTitle("Adoro está listo para proyectar")
            .setContentText("Toca para volver a la app.")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /** Una orden nueva (p. ej. tras conceder el permiso de notificaciones) la vuelve a publicar. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (foregroundOk) {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AdoroPresenterService"
        private const val CHANNEL_ID = "presenter"
        private const val NOTIFICATION_ID = 1

        /** El servicio ya está arrancado: evita pedirlo de nuevo desde el fondo. */
        @Volatile
        private var running = false

        /** Arranca el servicio. Idempotente y tolerante a que Android lo rechace. */
        fun start(context: Context) {
            if (running) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, PresenterService::class.java))
                running = true
            } catch (e: Exception) {
                Log.w(TAG, "Android rechazó el servicio en primer plano", e)
            }
        }

        /** Vuelve a publicar la notificación (por ejemplo, tras conceder su permiso). */
        fun restart(context: Context) {
            if (!running) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, PresenterService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo actualizar la notificación", e)
            }
        }

        fun stop(context: Context) {
            if (!running) return
            running = false
            context.stopService(Intent(context, PresenterService::class.java))
        }
    }
}
