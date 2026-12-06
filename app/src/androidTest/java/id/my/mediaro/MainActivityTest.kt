package id.my.mediaro

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeScreenChecksUrlLocally() {
        composeTestRule
            .onNodeWithText("Simpan media sosial, tetap di perangkatmu.")
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithTag("home-analyze-button")
            .assertIsNotEnabled()

        composeTestRule
            .onNodeWithTag("home-url-input")
            .performTextInput("https://youtu.be/dQw4w9WgXcQ")
        composeTestRule
            .onNodeWithTag("home-url-input")
            .assertTextContains("https://youtu.be/dQw4w9WgXcQ")
        composeTestRule
            .onNodeWithTag("home-analyze-button")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()

        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            val loading = composeTestRule
                .onAllNodesWithTag("scraper-loading")
                .fetchSemanticsNodes()
                .isNotEmpty()
            val result = composeTestRule
                .onAllNodesWithTag("scraper-result")
                .fetchSemanticsNodes()
                .isNotEmpty()
            loading || result
        }

        val loading = composeTestRule
            .onAllNodesWithTag("scraper-loading")
            .fetchSemanticsNodes()
            .isNotEmpty()
        val result = composeTestRule
            .onAllNodesWithTag("scraper-result")
            .fetchSemanticsNodes()
            .isNotEmpty()
        assertTrue(loading || result)
    }

    @Test
    fun bottomNavigationOpensSettings() {
        composeTestRule
            .onNodeWithText("Pengaturan")
            .performClick()
        composeTestRule
            .onNodeWithText("Atur tampilan dan pelajari cara MediaRo bekerja.")
            .assertIsDisplayed()
    }

    @Test
    fun selectedThemePersistsAfterActivityRecreation() {
        composeTestRule
            .onNodeWithText("Pengaturan")
            .performClick()
        composeTestRule
            .onNodeWithTag("theme-mode-dark")
            .performClick()
        waitForDarkThemeSelected()
        composeTestRule
            .onNodeWithTag("theme-mode-dark")
            .assertIsSelected()

        composeTestRule.activityRule.scenario.recreate()

        waitForDarkThemeSelected()
        composeTestRule
            .onNodeWithTag("theme-mode-dark")
            .assertIsSelected()
    }

    private fun waitForDarkThemeSelected() {
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule
                .onAllNodesWithTag("theme-mode-dark")
                .fetchSemanticsNodes()
                .any { node ->
                    node.config.getOrNull(SemanticsProperties.Selected) == true
                }
        }
    }
}
