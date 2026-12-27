package com.gymmr.app.notify

import android.Manifest
import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.Intent
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UpdatesTest {
    private val context = RuntimeEnvironment.getApplication()
    private val notices = context.getSystemService(NotificationManager::class.java)
    private val day = 86_400_000L

    @Test
    fun scheduleSurvivesRestartAndRequiresNetwork() {
        repeat(2) { Updates.schedule(context) }
        val job = context.getSystemService(JobScheduler::class.java).allPendingJobs.single { it.service.className == UpdateJob::class.java.name }
        assertTrue(job.isPersisted)
        assertEquals(day, job.intervalMillis)
        assertEquals(JobInfo.NETWORK_TYPE_ANY, job.networkType)
    }

    @Test
    fun onlyReadsThePublicBuildNumber() {
        MockWebServer().use { server ->
            server.start()
            val url = server.url("/version.txt").toString()
            fun reply(body: String, status: Int = 200): Int? {
                server.enqueue(MockResponse.Builder().code(status).body(body).build())
                return Updates.latest(url)
            }
            assertEquals(103, reply("103\n"))
            assertNull(server.takeRequest().headers["Authorization"])
            assertNull(reply("999", 404))
            assertNull(reply("0"))
            assertNull(reply("9999999999"))
            assertNull(reply("104\nhttps://example.org/app.apk"))
            assertNull(reply("<html>"))
        }
    }

    @Test
    fun deniedPermissionFallsBackToTheAppAndRemembersDismissal() = runBlocking {
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertNull(Updates.check(context, 108, 0) { null })
        assertNull(Updates.check(context, 108, 1) { error("back off after a failure") })
        assertEquals(109, Updates.check(context, 108, 900_000) { 109 })
        assertTrue(notices.activeNotifications.isEmpty())
        Updates.acknowledge(context, 109)
        assertNull(Updates.check(context, 108, 900_001) { error("cached") })
        assertEquals(110, Updates.check(context, 108, day) { 110 })
    }

    @Test
    fun oneNotificationPerNewerReleaseAndNoneAfterUpdating() = runBlocking {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertNull(Updates.check(context, 10, 0) { 9 })
        assertTrue(notices.activeNotifications.isEmpty())
        assertNull(Updates.check(context, 10, day) { 11 })
        val notice = notices.activeNotifications.single().notification
        assertEquals(Notices.UPDATES, notice.channelId)
        val intent = shadowOf(notice.contentIntent).savedIntent
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://github.com/vinijnq/gymmr/releases/latest/download/gymmr-release.apk", intent.dataString)
        notices.cancelAll()
        assertNull(Updates.check(context, 10, 2 * day) { 11 })
        assertTrue(notices.activeNotifications.isEmpty())
        Updates.check(context, 10, 3 * day) { 12 }
        assertEquals(1, notices.activeNotifications.size)
        Updates.check(context, 12, 3 * day + 1) { error("cached") }
        assertTrue(notices.activeNotifications.isEmpty())
    }
}
