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
            val url = server.url("/updates.txt").toString()
            fun reply(body: String, status: Int = 200): Release? {
                server.enqueue(MockResponse.Builder().code(status).body(body).build())
                return Updates.latest(url)
            }
            assertEquals(Release(103, 100), reply("103 100\n"))
            assertEquals(Release(103), reply("103 0"))
            assertNull(reply("103 104"))
            assertNull(reply("103 -1"))
            assertNull(reply("103 0 extra"))
            assertNull(reply("9999999999 0"))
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
        assertNull(Updates.check(context, 108) { null })
        assertNull(Updates.check(context, 108) { null })
        assertEquals(109, Updates.check(context, 108) { Release(109) })
        assertTrue(notices.activeNotifications.isEmpty())
        Updates.acknowledge(context, 109)
        assertNull(Updates.check(context, 108) { Release(109) })
        assertEquals(110, Updates.check(context, 108) { Release(110) })
    }

    @Test
    fun everyOpeningChecksAndOfflineDoesNotBypassTheMinimum() = runBlocking {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        var calls = 0
        Updates.acknowledge(context, 110)
        Updates.check(context, 108) { calls++; Release(109) }
        Updates.check(context, 108) { calls++; Release(110, 109) }
        assertEquals(2, calls)
        assertTrue(Updates.required(context, 108))
        Updates.check(context, 108) { null }
        Updates.check(context, 108) { Release(109) }
        assertTrue(Updates.required(context, 108))
        Updates.check(context, 108) { Release(111, 109) }
        assertTrue(Updates.required(context, 108))
        assertTrue(!Updates.required(context, 109))
    }

    @Test
    fun oneNotificationPerNewerReleaseAndNoneAfterUpdating() = runBlocking {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertNull(Updates.check(context, 10) { Release(9) })
        assertTrue(notices.activeNotifications.isEmpty())
        assertNull(Updates.check(context, 10) { Release(11) })
        val notice = notices.activeNotifications.single().notification
        assertEquals(Notices.UPDATES, notice.channelId)
        val intent = shadowOf(notice.contentIntent).savedIntent
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://github.com/vinijnq/gymmr/releases/latest/download/gymmr-release.apk", intent.dataString)
        notices.cancelAll()
        assertNull(Updates.check(context, 10) { Release(11) })
        assertTrue(notices.activeNotifications.isEmpty())
        Updates.check(context, 10) { Release(12) }
        assertEquals(1, notices.activeNotifications.size)
        Updates.check(context, 12) { Release(12) }
        assertTrue(notices.activeNotifications.isEmpty())
    }
}
