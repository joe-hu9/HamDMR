package com.hamdmr.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.hamdmr.app.data.OfficialDataRepository
import com.hamdmr.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class DmrIdDownloadStatus(
    val active: Boolean = false,
    val downloaded: Long = 0L,
    val total: Long = 0L,
    val lastSize: Long = 0L,
    val finishedAt: Long = 0L,
    val succeeded: Boolean = false,
    val error: String = ""
)

object DmrIdDownloadState {
    private val _status = MutableStateFlow(DmrIdDownloadStatus())
    val status: StateFlow<DmrIdDownloadStatus> = _status.asStateFlow()

    fun start() {
        _status.value = DmrIdDownloadStatus(active = true)
    }

    fun progress(downloaded: Long, total: Long) {
        val current = _status.value
        _status.value = current.copy(active = true, downloaded = downloaded, total = total)
    }

    fun finish(succeeded: Boolean, lastSize: Long, finishedAt: Long, error: String = "") {
        _status.value = DmrIdDownloadStatus(
            active = false,
            downloaded = 0,
            total = 0,
            lastSize = lastSize,
            finishedAt = finishedAt,
            succeeded = succeeded,
            error = error
        )
    }
}

class DmrIdUpdateService : Service() {

    companion object {
        private const val CHANNEL_ID = "dmr_id_update"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_START = "com.hamdmr.app.action.UPDATE_DMR_ID"

        fun start(context: Context) {
            val intent = Intent(context, DmrIdUpdateService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (job?.isActive == true) return START_NOT_STICKY
        startForegroundCompat()
        acquireWakeLock()
        DmrIdDownloadState.start()
        job = scope.launch { runDownload() }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager?.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "DMR ID 更新",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("正在更新 DMR ID")
            .setContentText("正在后台下载用户数据，完成后自动结束")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HamDMR:DmrIdUpdate").apply {
            setReferenceCounted(false)
            acquire(60L * 60L * 1000L)
        }
    }

    private suspend fun runDownload() {
        val store = SettingsStore(applicationContext)
        val repository = OfficialDataRepository()
        val target = File(filesDir, "user.csv")
        var lastDownloaded = 0L
        val result = runCatching {
            repository.downloadDmrUsers(target) { downloaded, total ->
                lastDownloaded = downloaded
                DmrIdDownloadState.progress(downloaded, total)
            }
        }
        result.onSuccess { size ->
            val fileSize = if (size > 0L) size else lastDownloaded
            val now = System.currentTimeMillis()
            val settings = store.loadSettings()
            store.saveSettings(settings.copy(lastDmrUpdateAt = now))
            store.saveDataSize("dmr_id", fileSize)
            // 同步下载国服（radiowo）ID 库，失败不影响主库更新结果
            runCatching {
                repository.downloadDmrUsersCn(File(filesDir, "user_cn.csv"))
            }
            DmrIdDownloadState.finish(succeeded = true, lastSize = fileSize, finishedAt = now)
        }.onFailure {
            DmrIdDownloadState.finish(
                succeeded = false,
                lastSize = 0L,
                finishedAt = System.currentTimeMillis(),
                error = it.message ?: "网络错误"
            )
        }
        releaseWakeLock()
        withContext(Dispatchers.Main) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            stopSelf()
        }
    }

    private fun releaseWakeLock() {
        runCatching { wakeLock?.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }
}
