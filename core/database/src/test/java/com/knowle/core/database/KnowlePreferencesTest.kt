package com.knowle.core.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KnowlePreferencesTest {
    @Test
    fun themeAndLanguageSurviveRepositoryRecreation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("knowle_settings", Context.MODE_PRIVATE).edit().clear().commit()

        val firstInstance = KnowlePreferences(context)
        firstInstance.setThemePalette(2)
        firstInstance.setInterfaceLanguage("en")

        // A new repository instance simulates the app creating its preferences layer again.
        val recreatedInstance = KnowlePreferences(context)
        assertEquals(2, recreatedInstance.themePalette.first())
        assertEquals("en", recreatedInstance.interfaceLanguage.first())
    }

    @Test
    fun themePaletteIsClampedToSupportedRange() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = KnowlePreferences(context)
        preferences.setThemePalette(99)
        assertEquals(2, preferences.themePalette.first())
    }
}
