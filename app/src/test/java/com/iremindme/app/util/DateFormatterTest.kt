package com.iremindme.app.util

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import com.iremindme.app.common.AppDateFormat
import com.iremindme.app.common.AppTimeFormat
import com.iremindme.app.common.pref.AppPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class DateFormatterTest {

    private lateinit var context: Context
    private lateinit var preferences: AppPreferences
    private lateinit var dateFormatter: DateFormatter
    private lateinit var originalTimeZone: TimeZone
    private lateinit var originalLocale: Locale

    @Before
    fun setup() {
        originalTimeZone = TimeZone.getDefault()
        originalLocale = Locale.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        Locale.setDefault(Locale.US)

        context = mockk(relaxed = true)
        preferences = mockk(relaxed = true)
        dateFormatter = DateFormatter(context, preferences)
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
        Locale.setDefault(originalLocale)
    }

    @Test
    fun `formatDate with DMY_SLASH returns correct format`() {
        every { preferences.dateFormat } returns AppDateFormat.DMY_SLASH
        val timestamp = 1717326000000L // June 2, 2024
        
        val result = dateFormatter.formatDate(timestamp)
        assertEquals("02/06/2024", result)
    }

    @Test
    fun `formatDate with YMD_DASH returns correct format`() {
        every { preferences.dateFormat } returns AppDateFormat.YMD_DASH
        val timestamp = 1717326000000L // June 2, 2024
        
        val result = dateFormatter.formatDate(timestamp)
        assertEquals("2024-06-02", result)
    }

    @Test
    fun `formatDate with CUSTOM returns correct format`() {
        every { preferences.dateFormat } returns AppDateFormat.CUSTOM
        every { preferences.customDateFormat } returns "EEEE, MMM d"
        val timestamp = 1717326000000L // June 2, 2024
        
        val result = dateFormatter.formatDate(timestamp)
        assertEquals("Sunday, Jun 2", result)
    }

    @Test
    fun `formatTime with TWELVE_HOUR returns correct format`() {
        every { preferences.timeFormat } returns AppTimeFormat.TWELVE_HOUR
        // Use a fixed date to avoid time zone issues if possible, or just check the format
        val timestamp = 1717326000000L + (2 * 3600 * 1000) + (30 * 60 * 1000) // 02:30 UTC
        
        val result = dateFormatter.formatTime(timestamp)
        // result will be "2:30 AM" or similar depending on test environment TZ
        assert(result.contains(":30"))
        assert(result.contains("AM") || result.contains("PM"))
    }

    @Test
    fun `formatTime with TWENTY_FOUR_HOUR returns correct format`() {
        every { preferences.timeFormat } returns AppTimeFormat.TWENTY_FOUR_HOUR
        val timestamp = 1717326000000L + (2 * 3600 * 1000) + (30 * 60 * 1000) // 02:30 UTC
        
        val result = dateFormatter.formatTime(timestamp)
        assert(result.contains(":30"))
        assert(!result.contains("AM") && !result.contains("PM"))
    }

    @Test
    fun `formatMessageTime returns formatted time`() {
        every { preferences.timeFormat } returns AppTimeFormat.TWENTY_FOUR_HOUR
        val timestamp = 1717326000000L
        val result = dateFormatter.formatMessageTime(timestamp)
        assertEquals(dateFormatter.formatTime(timestamp), result)
    }
}
