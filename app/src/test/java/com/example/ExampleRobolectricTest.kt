package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.AppLanguage
import com.example.localization.LocaleHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name and localized strings load cleanly in English and Hindi`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("MedSure", context.getString(R.string.app_name))

        val enCtx = LocaleHelper.localizedContext(context, AppLanguage.ENGLISH)
        val hiCtx = LocaleHelper.localizedContext(context, AppLanguage.HINDI)

        assertEquals("Today's Medicines", enCtx.getString(R.string.today_title))
        assertEquals("आज की दवाइयाँ", hiCtx.getString(R.string.today_title))
        assertEquals("Add Medicine", enCtx.getString(R.string.action_add_medicine))
        assertEquals("दवा जोड़ें", hiCtx.getString(R.string.action_add_medicine))
        assertEquals("Taken", enCtx.getString(R.string.action_taken))
        assertEquals("दवा ले ली", hiCtx.getString(R.string.action_taken))
        assertTrue(hiCtx.getString(R.string.acknowledgement_kinetrexa).contains("Kinetrexa"))
    }
}
