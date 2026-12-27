package com.gymmr.app.notify

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.core.net.toUri
import com.gymmr.app.BuildConfig
import com.gymmr.app.R
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Only main publishes version.txt, with the same versionCode as the signed APK beside it. */
internal object Updates {
    private const val RELEASE = "https://github.com/vinijnq/gymmr/releases/latest/download/"
    private const val JOB_ID = 1041
    private const val DAY = 24 * 60 * 60 * 1000L
    private val lock = Mutex()
    private val http by lazy {
        OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).followSslRedirects(false).build()
    }

    fun schedule(context: Context) {
        val jobs = context.getSystemService(JobScheduler::class.java)
        if (jobs.getPendingJob(JOB_ID) == null) {
            jobs.schedule(JobInfo.Builder(JOB_ID, ComponentName(context, UpdateJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(DAY)
                .setPersisted(true)
                .build())
        }
    }

    // The response is a number, never a URL. No account, credentials or app data go to GitHub.
    fun download() = Intent(Intent.ACTION_VIEW, (RELEASE + "gymmr-release.apk").toUri())

    internal fun latest(url: String = RELEASE + "version.txt"): Int? {
        val request = Request.Builder().url(url).header("Cache-Control", "no-cache").build()
        return try {
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val code = response.peekBody(32).string()
                if (!Regex("[1-9][0-9]{0,9}\\n?").matches(code)) return null
                code.trim().toIntOrNull()
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

    /** A foreground check and the daily job may coincide. Only one should ever announce a release. */
    suspend fun check(
        context: Context,
        installed: Int = BuildConfig.VERSION_CODE,
        now: Long = System.currentTimeMillis(),
        fetch: () -> Int? = { latest() },
    ): Int? = withContext(Dispatchers.IO) {
        lock.withLock {
            val prefs = prefs(context)
            var code = prefs.getInt("latest", 0)
            val interval = if (prefs.getBoolean("failed", false)) 15 * 60_000L else DAY / 2
            if (!prefs.contains("checked") || now - prefs.getLong("checked", 0) !in 0 until interval) {
                val fresh = fetch()
                prefs.edit {
                    putLong("checked", now)
                    putBoolean("failed", fresh == null)
                    if (fresh != null) {
                        code = fresh
                        putInt("latest", code)
                    }
                }
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            if (code <= installed) {
                manager.cancel(Notices.UPDATES.hashCode())
                return@withLock null
            }
            if (code <= prefs.getInt("announced", 0)) return@withLock null
            // With no permission the app can still show a dismissible notice on screen.
            if (!Notices.allowed(context) || !manager.areNotificationsEnabled()) return@withLock code
            Notices.createChannels(context)
            if (manager.getNotificationChannel(Notices.UPDATES).importance == NotificationManager.IMPORTANCE_NONE) return@withLock null
            val action = PendingIntent.getActivity(context, JOB_ID, download(), PendingIntent.FLAG_IMMUTABLE)
            val notice = Notification.Builder(context, Notices.UPDATES)
                .setSmallIcon(R.drawable.ic_notice)
                .setContentTitle("Atualização disponível")
                .setContentText("Toque para baixar a nova versão do gymmr.")
                .setContentIntent(action)
                .setAutoCancel(true)
                .build()
            try {
                manager.notify(Notices.UPDATES.hashCode(), notice)
                acknowledge(context, code)
                null
            } catch (_: SecurityException) {
                // Permission was revoked between checking and posting.
                code
            }
        }
    }

    fun acknowledge(context: Context, code: Int) = prefs(context).edit { putInt("announced", code) }
}

class UpdateJob : JobService() {
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        running = CoroutineScope(Dispatchers.Main).launch {
            Updates.check(applicationContext)
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return true
    }
}
