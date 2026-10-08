package com.hipeteam.autoledger

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(KeepDeviceAwakeRule()).around(compose)
    private fun text(id: Int) = compose.activity.getString(id)
    private fun back() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    private fun title(id: Int) = compose.onNodeWithTag("screen-title").assertTextEquals(text(id))

    @Test fun planningSurvivesRecreationAndBellOpensReviewThenBackReturnsToHistory() {
        compose.onNodeWithText(text(R.string.navigation_planning),useUnmergedTree = true).performClick()
        title(R.string.planning_title)
        compose.onNodeWithText(text(R.string.planning_add_budget)).assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        title(R.string.planning_title)
        compose.onNodeWithContentDescription(text(R.string.visual_review_action)).performClick()
        title(R.string.visual_review_action)
        compose.onNodeWithText(text(R.string.planning_add_budget)).assertDoesNotExist()
        back()
        title(R.string.ui_lich_su_giao_dich)
        back()
        title(R.string.visual_dashboard_title)
    }

    @Test fun managementPagesHaveCorrectTitlesAndBackReturnsToSettings() {
        compose.onNodeWithText(text(R.string.ui_cai_at),useUnmergedTree = true).performClick()
        compose.onNodeWithText(text(R.string.security_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.ui_danh_muc)).performScrollTo().performClick()
        title(R.string.ui_danh_muc_quy_tac)
        compose.activityRule.scenario.recreate()
        title(R.string.ui_danh_muc_quy_tac)
        back()
        title(R.string.ui_cai_at)
        compose.onNodeWithText(text(R.string.accounts_title)).performScrollTo().performClick()
        title(R.string.accounts_title)
        back()
        title(R.string.ui_cai_at)
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText(text(R.string.health_title)))
        compose.onNodeWithText(text(R.string.health_title)).performScrollTo().performClick()
        title(R.string.health_title)
        back()
        title(R.string.ui_cai_at)
        back()
        title(R.string.visual_dashboard_title)
    }
}
