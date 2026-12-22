package com.ridertracker

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.Before
import org.junit.runner.RunWith
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

@RunWith(AndroidJUnit4::class)
class NavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Before fun resetTestRecords() = kotlinx.coroutines.runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as RiderApp
        app.ready.await()
        app.repository.dao.openSessions().forEach { app.repository.stop(it.id) }
        app.repository.restore(Records())
    }
    private fun screenshot(name: String) {
        compose.waitForIdle()
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(ctx.filesDir,"$name.png")
        val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
    }
    @Test fun launcherNavigationAndForms() {
        compose.onNodeWithTag("page-title").assertIsDisplayed()
        screenshot("home")
        compose.onNodeWithText("Rapido",useUnmergedTree = true).performClick()
        compose.onNodeWithText("Start Shift").assertIsDisplayed()
        screenshot("rapido")
        compose.onNodeWithText("‹ Home").performClick()
        compose.onNodeWithText("Swiggy",useUnmergedTree = true).performClick()
        compose.onNodeWithText("Start Shift").assertIsDisplayed()
        compose.onNodeWithText("‹ Home").performClick()
        compose.onNodeWithText("Petrol",useUnmergedTree = true).performClick()
        compose.onNodeWithText("Start Tracking").assertIsDisplayed()
        compose.onNodeWithText("Add petrol expense").performScrollTo().performClick()
        compose.onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog())).assertCountEquals(1)
        compose.onNodeWithText("No completed Petrol Tracking session for this date. You can still save an amount.").assertExists()
        compose.onNodeWithText("Amount (₹)").performTextInput("150.25")
        screenshot("petrol-expense")
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Amount (₹)").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("‹ Home").performClick()
        compose.onNodeWithText("Daily Earnings",useUnmergedTree = true).performClick()
        compose.onNodeWithText("Swiggy Earnings (₹)").performTextInput("200.20")
        compose.onNodeWithText("Rapido Earnings (₹)").performTextInput("100.10")
        compose.onNodeWithText("₹300.30").assertExists()
        compose.onNodeWithText("Save earnings").performScrollTo().performClick()
        compose.onNodeWithText("‹ Home").performClick()
        compose.onNodeWithText("Weekly").performScrollTo().performClick()
        compose.onNodeWithText("Daily work distance (km)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Open navigation menu").performClick()
        compose.onNodeWithTag("menu-Settings").performClick()
        compose.onNodeWithText("Export JSON backup").assertIsDisplayed()
    }
    @Test fun sideMenuDestinations() {
        listOf("Daily History","Weekly Report","Export / Backup","Settings","Help").forEach { destination ->
            compose.onNodeWithContentDescription("Open navigation menu").performClick()
            if(destination == "Daily History") screenshot("navigation-menu")
            compose.onNodeWithTag("menu-$destination").performClick()
            when(destination) {
                "Daily History" -> compose.onNodeWithText("Open a module from Home to edit manual records or manage shift history.").performScrollTo().assertIsDisplayed()
                "Weekly Report" -> compose.onNodeWithText("Daily work distance (km)").performScrollTo().assertIsDisplayed()
                "Export / Backup", "Settings" -> compose.onNodeWithText("Export JSON backup").assertIsDisplayed()
                "Help" -> compose.onNodeWithText("GPS & permissions").assertIsDisplayed()
            }
            compose.onNodeWithText("‹ Home").performClick()
        }
        compose.onNodeWithText("Rapido",useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Swiggy",useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Daily").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Weekly").assertIsDisplayed()
    }
    @Test fun expenseDisplaysRecordedStartAndStop() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as RiderApp
        val now = System.currentTimeMillis()
        kotlinx.coroutines.runBlocking {
            app.repository.start(Kind.PERSONAL,now-120000)
            app.repository.stop(app.repository.dao.openSessions().single().id,now-90000)
            app.repository.start(Kind.PERSONAL,now-60000)
            app.repository.stop(app.repository.dao.openSessions().single().id,now-30000)
        }
        compose.onNodeWithText("Petrol",useUnmergedTree = true).performClick()
        compose.onNodeWithText("Add petrol expense").performScrollTo().performClick()
        fun format(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd MMM, HH:mm:ss"))
        compose.onNode(hasText(format(now-60000)) and hasAnyAncestor(isDialog())).assertExists()
        compose.onNode(hasText(format(now-30000)) and hasAnyAncestor(isDialog())).assertExists()
        compose.onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog())).assertCountEquals(1)
        compose.onNodeWithText("Amount (₹)").performTextInput("250.75")
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Amount (₹)").fetchSemanticsNodes().isEmpty() }
        kotlinx.coroutines.runBlocking {
            val saved = app.repository.dao.allExpenses().single()
            org.junit.Assert.assertEquals(now-60000,saved.trackingStartMs)
            org.junit.Assert.assertEquals(now-30000,saved.trackingEndMs)
            org.junit.Assert.assertEquals(25075,saved.paise)
            org.junit.Assert.assertEquals("",saved.time)
        }
    }
}
