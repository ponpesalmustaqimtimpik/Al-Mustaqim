package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.MainNavigationTab
import com.example.ui.scaffold.SimpTopAppBar
import com.example.ui.theme.SimpTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TopAppBarScrollBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun simpTopAppBar_scrollsAndCollapsesWithContentAndRestoresOnSwipeDown() {
        val dummyUser = UserProfile(
            id = "u1",
            email = "admin@almustaqim.id",
            name = "Ust. Widodo",
            phone = "08123456789",
            role = UserRole.SUPER_ADMIN
        )

        composeRule.setContent {
            SimpTheme {
                val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
                Scaffold(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    topBar = {
                        SimpTopAppBar(
                            currentUser = dummyUser,
                            activeTab = MainNavigationTab.DASHBOARD,
                            isDarkMode = true,
                            onOpenGlobalSearch = {},
                            onToggleDarkMode = {},
                            onTogglePalette = {},
                            onSignOut = {},
                            scrollBehavior = scrollBehavior
                        )
                    }
                ) { innerPadding ->
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .testTag("scrollable_body")
                    ) {
                        items(40) { index ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp)
                            ) {
                                Text("Item $index")
                            }
                        }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        val initialHeight = composeRule.onNodeWithTag("simp_top_app_bar")
            .getUnclippedBoundsInRoot().height
        assertTrue("Initial top bar height should be > 0.dp, was $initialHeight", initialHeight > 0.dp)

        composeRule.onNodeWithTag("scrollable_body").performTouchInput {
            swipeUp(startY = bottom * 0.8f, endY = top + 40f, durationMillis = 300)
        }
        composeRule.waitForIdle()

        val collapsedHeight = composeRule.onNodeWithTag("simp_top_app_bar")
            .getUnclippedBoundsInRoot().height
        assertTrue(
            "Top bar should collapse when scrolling down (initial=$initialHeight, collapsed=$collapsedHeight)",
            collapsedHeight < initialHeight
        )

        composeRule.onNodeWithTag("scrollable_body").performTouchInput {
            swipeDown(startY = top + 40f, endY = bottom * 0.8f, durationMillis = 300)
        }
        composeRule.waitForIdle()

        val restoredHeight = composeRule.onNodeWithTag("simp_top_app_bar")
            .getUnclippedBoundsInRoot().height
        assertTrue(
            "Top bar should restore when scrolling back up (collapsed=$collapsedHeight, restored=$restoredHeight)",
            restoredHeight > collapsedHeight
        )
    }
}
