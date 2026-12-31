package com.example

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.preferences.AppPreferences
import com.example.security.PrivateVaultManager
import com.example.ui.theme.MixVideoTheme
import com.example.ui.vault.PrivateFolderScreen
import com.example.ui.vault.VaultSecuritySettingsDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w360dp-h640dp-xhdpi")
@Suppress("DEPRECATION")
class PrivateFolderFontScalingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var appContext: Context

    @Before
    fun setUp() {
        appContext = ApplicationProvider.getApplicationContext()
        appContext.getSharedPreferences("mix_video_vault_secure_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun versionRemains20_9_40() {
        assertEquals("20.9.41", BuildConfig.VERSION_NAME)
        assertEquals(200941, BuildConfig.VERSION_CODE)
    }

    private fun renderVaultWithFontScale(scale: Float) {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            val testDensity = androidx.compose.runtime.remember(baseDensity, scale) {
                Density(density = baseDensity.density, fontScale = scale)
            }
            CompositionLocalProvider(LocalDensity provides testDensity) {
                MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false) {
                    PrivateFolderScreen(
                        onBack = {},
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun assertNoHorizontalOverlap(leftTag: String, rightTag: String, rowLabel: String) {
        val leftBounds = composeRule.onNodeWithTag(leftTag).getUnclippedBoundsInRoot()
        val rightBounds = composeRule.onNodeWithTag(rightTag).getUnclippedBoundsInRoot()
        assertTrue(
            "$rowLabel overlap: $leftTag.right=${leftBounds.right} > $rightTag.left=${rightBounds.left}",
            leftBounds.right <= rightBounds.left
        )
    }

    @Test
    fun lockedKeypad_smallFontScale085_noOverlapAndAllKeysAccessible() {
        renderVaultWithFontScale(0.85f)

        composeRule.onNodeWithTag("vault_pin_key_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_pin_key_2").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_pin_key_3").performScrollTo().assertIsDisplayed()
        assertNoHorizontalOverlap("vault_pin_key_1", "vault_pin_key_2", "row1-1-2")
        assertNoHorizontalOverlap("vault_pin_key_2", "vault_pin_key_3", "row1-2-3")

        composeRule.onNodeWithTag("vault_pin_key_bio").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_pin_key_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_pin_key_del").performScrollTo().assertIsDisplayed()
        assertNoHorizontalOverlap("vault_pin_key_bio", "vault_pin_key_0", "row4-bio-0")
        assertNoHorizontalOverlap("vault_pin_key_0", "vault_pin_key_del", "row4-0-del")
    }

    @Test
    fun lockedKeypad_extraLargeFontScale200_fitsWithoutOverlapAndUnlocks() {
        renderVaultWithFontScale(2.0f)

        val rootRight = composeRule.onRoot().getUnclippedBoundsInRoot().right

        listOf(
            Triple("vault_pin_key_1", "vault_pin_key_2", "vault_pin_key_3"),
            Triple("vault_pin_key_4", "vault_pin_key_5", "vault_pin_key_6"),
            Triple("vault_pin_key_7", "vault_pin_key_8", "vault_pin_key_9"),
            Triple("vault_pin_key_bio", "vault_pin_key_0", "vault_pin_key_del")
        ).forEachIndexed { rowIdx, (a, b, c) ->
            composeRule.onNodeWithTag(a).performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag(b).performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag(c).performScrollTo().assertIsDisplayed()
            assertNoHorizontalOverlap(a, b, "row$rowIdx-$a-$b")
            assertNoHorizontalOverlap(b, c, "row$rowIdx-$b-$c")
            val cBounds = composeRule.onNodeWithTag(c).getUnclippedBoundsInRoot()
            assertTrue("row$rowIdx right edge clipped: ${cBounds.right} > $rootRight", cBounds.right <= rootRight)
        }

        // Create and confirm PIN at 2.0x font scale
        repeat(4) { composeRule.onNodeWithTag("vault_pin_key_1").performScrollTo().performClick() }
        composeRule.waitForIdle()
        repeat(4) { composeRule.onNodeWithTag("vault_pin_key_1").performScrollTo().performClick() }
        composeRule.waitForIdle()

        composeRule.waitUntil(15_000) {
            runCatching {
                composeRule.onNodeWithTag("vault_security_settings_button").assertExists()
                true
            }.getOrDefault(false)
        }

        // Top bar security button must remain completely inside the viewport
        val secBounds = composeRule.onNodeWithTag("vault_security_settings_button").getUnclippedBoundsInRoot()
        assertTrue("Security button clipped: right=${secBounds.right} > rootRight=$rootRight", secBounds.right <= rootRight)
        composeRule.onNodeWithTag("vault_security_settings_button").assertIsDisplayed()

        // Filter tabs (ScrollableTabRow at 2.0x) are all accessible
        composeRule.onNodeWithTag("vault_filter_tabs").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_filter_tab_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_filter_tab_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_filter_tab_2").performScrollTo().assertIsDisplayed()

        // Empty state button & Import FAB are accessible
        composeRule.onNodeWithTag("vault_empty_import_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_import_fab").assertIsDisplayed()
    }

    @Test
    fun securitySettingsDialog_fontScale100_rendersCleanly() {
        val vaultManager = PrivateVaultManager(appContext)
        composeRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false) {
                VaultSecuritySettingsDialog(
                    vaultManager = vaultManager,
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_security_scroll_container").assertExists()
        composeRule.onNodeWithTag("vault_current_pin_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_change_pin_submit").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_generate_recovery_code").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun securitySettingsDialog_extraLargeFontScale200_scrollableAndRecoveryCodeNoOverlap() {
        val vaultManager = PrivateVaultManager(appContext)
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            val testDensity = androidx.compose.runtime.remember(baseDensity) {
                Density(density = baseDensity.density, fontScale = 2.0f)
            }
            CompositionLocalProvider(LocalDensity provides testDensity) {
                MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false) {
                    VaultSecuritySettingsDialog(
                        vaultManager = vaultManager,
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("vault_security_scroll_container").assertExists()
        composeRule.onNodeWithTag("vault_current_pin_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_change_pin_submit").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_generate_recovery_code").performScrollTo().assertIsDisplayed().performClick()

        composeRule.waitUntil(10_000) {
            runCatching {
                composeRule.onNodeWithTag("vault_generated_recovery_code").assertExists()
                true
            }.getOrDefault(false)
        }

        val codeBounds = composeRule.onNodeWithTag("vault_generated_recovery_code").performScrollTo().getUnclippedBoundsInRoot()
        val copyBounds = composeRule.onNodeWithText("Copy").performScrollTo().getUnclippedBoundsInRoot()
        val noOverlap = codeBounds.right <= copyBounds.left || codeBounds.bottom <= copyBounds.top
        assertTrue("Recovery code ($codeBounds) overlaps Copy button ($copyBounds)", noOverlap)
    }

    @Test
    fun pinRecoveryDialog_extraLargeFontScale200_scrollableAndButtonsVisible() {
        val vaultManager = PrivateVaultManager(appContext)
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            val testDensity = androidx.compose.runtime.remember(baseDensity) {
                Density(density = baseDensity.density, fontScale = 2.0f)
            }
            CompositionLocalProvider(LocalDensity provides testDensity) {
                MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false) {
                    com.example.ui.vault.VaultPinRecoveryDialog(
                        vaultManager = vaultManager,
                        onRecovered = {},
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("vault_recovery_scroll_container").assertExists()
        composeRule.onNodeWithTag("vault_recovery_code_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_recovery_new_pin_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_recovery_confirm_pin_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_recovery_submit").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w915dp-h412dp-xhdpi")
    fun lockedKeypad_landscape_extraLargeFontScale200_allControlsAccessible() {
        renderVaultWithFontScale(2.0f)

        composeRule.onNodeWithTag("vault_pin_scroll_container").assertExists()
        composeRule.onNodeWithTag("vault_pin_key_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_pin_key_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_pin_key_del").performScrollTo().assertIsDisplayed()
    }
}
