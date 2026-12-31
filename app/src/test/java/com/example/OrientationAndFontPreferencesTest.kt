package com.example

import android.content.ComponentName
import android.content.pm.ActivityInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.preferences.AppFontSizeOption
import com.example.data.preferences.AppFontWeightOption
import com.example.data.preferences.FontPreferences
import com.example.ui.components.CurvedBottomNavigation
import com.example.ui.components.NavigationTab
import com.example.ui.profile.FontStyleWeightDialog
import com.example.ui.theme.MixVideoTheme
import com.example.ui.theme.buildTypography
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class OrientationAndFontPreferencesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        FontPreferences.resetStateForTesting()
    }

    @Test
    fun mainActivityManifest_isStrictlyLockedToPortrait() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val activityInfo = context.packageManager.getActivityInfo(
            ComponentName(context, MainActivity::class.java),
            0
        )
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, activityInfo.screenOrientation)
    }

    @Test
    fun fontPreferences_persistsAllWeightsAndSizesInDataStore() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        AppFontWeightOption.entries.forEach { weight ->
            AppFontSizeOption.entries.forEach { size ->
                FontPreferences.saveToDataStore(context, weight, size)
                FontPreferences.reloadFromDiskForTesting(context)
                assertEquals(weight, FontPreferences.fontWeight.value)
                assertEquals(size, FontPreferences.fontSize.value)
            }
        }
    }

    @Test
    fun fontStyleTypography_coversAllSixWeights() {
        assertEquals(AppFontWeightOption.MEDIUM, FontPreferences.DEFAULT_WEIGHT)
        assertEquals(AppFontWeightOption.MEDIUM, FontPreferences.fontWeight.value)
        assertEquals(AppFontWeightOption.MEDIUM, AppFontWeightOption.fromName(null))
        assertEquals(listOf(300, 400, 500, 600, 700, 800), AppFontWeightOption.entries.map { it.weightValue })
        assertEquals(listOf("Small", "Normal", "Large", "Extra Large"), AppFontSizeOption.entries.map { it.label })

        val lightTypography = buildTypography(AppFontWeightOption.LIGHT)
        val extraBoldTypography = buildTypography(AppFontWeightOption.EXTRA_BOLD)
        assertEquals(AppFontWeightOption.LIGHT.composeWeight, lightTypography.bodyMedium.fontWeight)
        assertEquals(AppFontWeightOption.EXTRA_BOLD.composeWeight, extraBoldTypography.bodyMedium.fontWeight)
    }

    @Test
    fun fontStyleWeightDialog_hasNoLivePreview_isEnglishOnly_andSupportsAllOptionsAndActions() {
        var appliedWeight: AppFontWeightOption? = null
        var appliedSize: AppFontSizeOption? = null
        var dismissed = false

        // Verify no Bengali characters in font option enums or voice chip labels
        val bengaliRegex = Regex("[\\u0980-\\u09FF]")
        AppFontWeightOption.entries.forEach { opt ->
            assertTrue("Unexpected Bengali text in ${opt.displayBadge}", !bengaliRegex.containsMatchIn(opt.displayBadge))
            assertTrue("Unexpected Bengali text in ${opt.label}", !bengaliRegex.containsMatchIn(opt.label))
        }
        AppFontSizeOption.entries.forEach { opt ->
            assertTrue("Unexpected Bengali text in ${opt.label}", !bengaliRegex.containsMatchIn(opt.label))
        }
        com.example.speech.VoiceLanguageMode.entries.forEach { mode ->
            assertTrue("Unexpected Bengali text in ${mode.chipLabel}", !bengaliRegex.containsMatchIn(mode.chipLabel))
            assertTrue("Unexpected Bengali text in ${mode.displayName}", !bengaliRegex.containsMatchIn(mode.displayName))
        }

        composeRule.setContent {
            MixVideoTheme {
                FontStyleWeightDialog(
                    initialWeight = AppFontWeightOption.REGULAR,
                    initialSize = AppFontSizeOption.NORMAL,
                    onApply = { w, s ->
                        appliedWeight = w
                        appliedSize = s
                    },
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeRule.onNodeWithText("Font Style & Weight").assertIsDisplayed()
        composeRule.onNodeWithTag("font_live_preview_card").assertDoesNotExist()
        composeRule.onNodeWithText("LIVE PREVIEW").assertDoesNotExist()
        composeRule.onNodeWithText("Mix Video • Video Folders").assertDoesNotExist()
        composeRule.onNodeWithText("কোটিপতি ব্যবসায়ী • বাংলা নাটক ২০২৬").assertDoesNotExist()

        // All 6 weight options visible and selectable
        listOf(
            "Light (300)",
            "Regular (400)",
            "Medium (500)",
            "Semi Bold (600)",
            "Bold (700)",
            "Extra Bold (800)"
        ).forEach { label ->
            composeRule.onNodeWithText(label).performScrollTo().assertIsDisplayed()
        }

        // All 4 size options visible and selectable
        listOf("Small", "Normal", "Large", "X-Large").forEach { label ->
            composeRule.onNodeWithText(label).performScrollTo().assertIsDisplayed()
        }

        // Verify uniform 2x3 weight grid bounds (all 6 buttons equal width & height)
        val weightBounds = AppFontWeightOption.entries.map { opt ->
            composeRule.onNodeWithTag("font_weight_option_${opt.weightValue}").getUnclippedBoundsInRoot()
        }
        val firstWeightWidth = weightBounds.first().right.value - weightBounds.first().left.value
        val firstWeightHeight = weightBounds.first().bottom.value - weightBounds.first().top.value
        weightBounds.forEachIndexed { idx, b ->
            val w = b.right.value - b.left.value
            val h = b.bottom.value - b.top.value
            assertEquals("Weight button $idx width mismatch", firstWeightWidth, w, 1f)
            assertEquals("Weight button $idx height mismatch", firstWeightHeight, h, 1f)
        }

        // Verify uniform 4x1 size grid bounds (all 4 buttons equal width & height)
        val sizeBounds = AppFontSizeOption.entries.map { opt ->
            composeRule.onNodeWithTag("font_size_option_${opt.name.lowercase()}").getUnclippedBoundsInRoot()
        }
        val firstSizeWidth = sizeBounds.first().right.value - sizeBounds.first().left.value
        val firstSizeHeight = sizeBounds.first().bottom.value - sizeBounds.first().top.value
        sizeBounds.forEachIndexed { idx, b ->
            val w = b.right.value - b.left.value
            val h = b.bottom.value - b.top.value
            assertEquals("Size button $idx width mismatch", firstSizeWidth, w, 1f)
            assertEquals("Size button $idx height mismatch", firstSizeHeight, h, 1f)
        }

        // Verify aligned equal-height bottom action buttons (Reset, Cancel, Done)
        val resetBounds = composeRule.onNodeWithTag("font_reset_button").getUnclippedBoundsInRoot()
        val cancelBounds = composeRule.onNodeWithTag("font_cancel_button").getUnclippedBoundsInRoot()
        val doneBounds = composeRule.onNodeWithTag("font_apply_button").getUnclippedBoundsInRoot()
        assertEquals(resetBounds.top.value, cancelBounds.top.value, 1f)
        assertEquals(cancelBounds.top.value, doneBounds.top.value, 1f)
        assertEquals(
            resetBounds.bottom.value - resetBounds.top.value,
            doneBounds.bottom.value - doneBounds.top.value,
            1f
        )

        // Select Extra Bold + X-Large, then Reset restores Medium (500) while preserving selected X-Large size
        composeRule.onNodeWithTag("font_weight_option_800").performScrollTo().performClick()
        composeRule.onNodeWithTag("font_size_option_extra_large").performScrollTo().performClick()
        composeRule.onNodeWithTag("font_reset_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Done").performScrollTo().performClick()
        assertEquals(AppFontWeightOption.MEDIUM, appliedWeight)
        assertEquals(AppFontSizeOption.EXTRA_LARGE, appliedSize)

        // Cancel invokes onDismiss without applying
        appliedWeight = null
        appliedSize = null
        composeRule.onNodeWithTag("font_cancel_button").performScrollTo().performClick()
        assertTrue(dismissed)
        assertEquals(null, appliedWeight)
        assertEquals(null, appliedSize)

        // Done applies chosen draft weight and size
        composeRule.onNodeWithTag("font_weight_option_800").performScrollTo().performClick()
        composeRule.onNodeWithTag("font_size_option_extra_large").performScrollTo().performClick()
        composeRule.onNodeWithTag("font_apply_button").performScrollTo().performClick()
        assertEquals(AppFontWeightOption.EXTRA_BOLD, appliedWeight)
        assertEquals(AppFontSizeOption.EXTRA_LARGE, appliedSize)
    }

    @Test
    fun curvedBottomNavigation_switchesImmediatelyAndPreventsDuplicateTap() {
        val selectedLog = mutableListOf<NavigationTab>()
        val currentTab = androidx.compose.runtime.mutableStateOf(NavigationTab.HOME)

        composeRule.setContent {
            MixVideoTheme {
                CurvedBottomNavigation(
                    selectedTab = currentTab.value,
                    onTabSelected = { tab ->
                        selectedLog.add(tab)
                        currentTab.value = tab
                    }
                )
            }
        }

        // Redundant tap on active HOME tab must not trigger navigation
        composeRule.onNodeWithTag("nav_tab_home").performClick()
        assertTrue(selectedLog.isEmpty())

        // Rapid sequence including repeated duplicate taps on every tab
        val taps = listOf(
            NavigationTab.AUDIO,
            NavigationTab.AUDIO,
            NavigationTab.ME,
            NavigationTab.ME,
            NavigationTab.HOME,
            NavigationTab.HOME,
            NavigationTab.AUDIO,
            NavigationTab.ME,
            NavigationTab.HOME
        )
        taps.forEach { tab ->
            composeRule.onNodeWithTag(tab.testTag).performClick()
        }

        assertEquals(
            listOf(
                NavigationTab.AUDIO,
                NavigationTab.ME,
                NavigationTab.HOME,
                NavigationTab.AUDIO,
                NavigationTab.ME,
                NavigationTab.HOME
            ),
            selectedLog
        )
        assertEquals(NavigationTab.HOME, currentTab.value)
    }
}
