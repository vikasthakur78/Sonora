package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppPreferencesRepository
import com.example.data.SavedEqualizerConfig
import com.example.player.EqualizerUiState
import com.example.player.SonoraEqualizerEngine
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioMenuAndPreferencesTest {

    @Test
    fun `equalizer selects preset updates bands and custom band marks custom`() {
        val bassBoost = EqualizerUiState.PRESETS.first { it.name == "Bass Boost" }
        val savedPreset = SonoraEqualizerEngine.selectPreset(bassBoost)

        assertTrue(savedPreset.enabled)
        assertEquals("Bass Boost", savedPreset.presetName)
        assertEquals(7.0f, savedPreset.bandLevelsDb[0], 0.01f)

        val customSaved = SonoraEqualizerEngine.updateBand(2, 18.0f)
        assertEquals("Custom", customSaved.presetName)
        assertEquals(12.0f, customSaved.bandLevelsDb[2], 0.01f)

        val disabled = SonoraEqualizerEngine.setEnabled(false)
        assertFalse(disabled.enabled)
    }

    @Test
    fun `app preferences repository persists theme mode and equalizer config`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AppPreferencesRepository(context)

        repo.setThemeMode(AppThemeMode.LIGHT)
        assertEquals(AppThemeMode.LIGHT, repo.themeMode.first())

        repo.setThemeMode(AppThemeMode.DARK)
        assertEquals(AppThemeMode.DARK, repo.themeMode.first())

        val eq = SavedEqualizerConfig(
            enabled = true,
            presetName = "Spatial",
            bandLevelsDb = listOf(3.5f, 1.5f, -0.5f, 2.5f, 4.0f)
        )
        repo.saveEqualizerConfig(eq)
        val loaded = repo.equalizerConfig.first()
        assertTrue(loaded.enabled)
        assertEquals("Spatial", loaded.presetName)
        assertEquals(5, loaded.bandLevelsDb.size)
        assertEquals(3.5f, loaded.bandLevelsDb[0], 0.01f)
    }
}
