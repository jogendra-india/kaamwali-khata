package com.kaamwalikhata.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kaamwalikhata.app.crash.CrashLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class CrashLogTest {
    private val ctx = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun recordsCountsTrimsAndClears() {
        assertEquals(0, CrashLog.count(ctx))
        CrashLog.record(ctx, "main", IllegalStateException("boom"))
        CrashLog.record(ctx, "main", RuntimeException("again"))
        assertEquals(2, CrashLog.count(ctx))
        assertTrue(CrashLog.file(ctx).readText().contains("IllegalStateException: boom"))
        repeat(200) { CrashLog.record(ctx, "worker", RuntimeException("x".repeat(500))) }
        assertTrue(CrashLog.file(ctx).length() <= 64 * 1024 + 1024)
        assertTrue(CrashLog.file(ctx).readText().startsWith("=== crash "))
        CrashLog.clear(ctx)
        assertEquals(0, CrashLog.count(ctx))
    }
}
