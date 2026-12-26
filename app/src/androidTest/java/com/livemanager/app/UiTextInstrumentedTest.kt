package com.livemanager.app

import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UiTextInstrumentedTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun coreViewLabelsAreTranslatedForEverySupportedLanguage() {
        val expected = mapOf(
            "en" to "Add task for today",
            "ja" to "今日のタスクを追加",
            "es" to "Añadir tarea para hoy",
            "tr" to "Bugün için görev ekle"
        )
        expected.forEach { (language, translation) ->
            val configuration = Configuration(context.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(language))
            }
            val localized = context.createConfigurationContext(configuration)
            assertEquals(translation, UiText.translate(localized, "إضافة مهمة لليوم"))
            assertNotEquals("إضافة مهمة لليوم", UiText.translate(localized, "إضافة مهمة لليوم"))
        }
    }

    @Test
    fun dynamicLabelsKeepTheirValuesAndTranslateTheirPrefix() {
        val configuration = Configuration(context.resources.configuration).apply {
            setLocale(Locale.ENGLISH)
        }
        val localized = context.createConfigurationContext(configuration)
        assertEquals("Results: 12", UiText.translate(localized, "النتائج: 12"))
        assertEquals("Recorded time: 00:10:00", UiText.translate(localized, "الوقت المسجل: 00:10:00"))
    }
}
