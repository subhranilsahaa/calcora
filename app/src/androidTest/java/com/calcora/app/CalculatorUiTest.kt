package com.calcora.app

import android.graphics.Bitmap
import android.view.WindowInsets
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CalculatorUiTest {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()

    private fun screenshot(name:String){
        rule.waitForIdle()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val dir=File(instrumentation.targetContext.getExternalFilesDir(null),"screenshots").apply{mkdirs()}
        val image=instrumentation.uiAutomation.takeScreenshot() ?: return
        File(dir,"$name.png").outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
        image.recycle()
    }

    private fun navigate(page:String){
        rule.onNodeWithContentDescription("Open navigation menu").performClick()
        rule.onNodeWithTag("nav:$page").assertIsDisplayed().performClick()
        rule.waitForIdle()
    }

    @Test fun keypadFitsAndGraphIsUsable(){
        rule.onNodeWithTag("key:=").assertIsDisplayed()
        rule.onNodeWithTag("key:0").assertIsDisplayed()
        rule.onNodeWithTag("key:AC").performClick()
        rule.onNodeWithTag("key:7").performClick()
        rule.onNodeWithTag("key:+").performClick()
        rule.onNodeWithTag("key:8").performClick()
        rule.waitUntil(5000){rule.onAllNodesWithText("=  15").fetchSemanticsNodes().isNotEmpty()}
        rule.onNodeWithTag("key:=").performClick()
        rule.waitUntil(5000){rule.onAllNodesWithText("=  15").fetchSemanticsNodes().isNotEmpty()}
        screenshot("calculator")
        rule.onNodeWithContentDescription("Open navigation menu").performClick()
        rule.onNodeWithTag("nav:CALCULATOR").assertIsDisplayed()
        rule.onNodeWithTag("nav:GRAPH").assertIsDisplayed()
        rule.onNodeWithTag("nav:TOOLS").assertIsDisplayed()
        rule.onNodeWithTag("nav:HISTORY").assertIsDisplayed()
        screenshot("navigation")
        rule.onNode(hasContentDescription("Close navigation menu") and SemanticsMatcher.expectValue(SemanticsProperties.Role,Role.Button)).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("key:=").assertIsDisplayed()
        rule.onNodeWithTag("expression").performClick()
        rule.onNodeWithTag("expression").performClick()
        rule.waitForIdle()
        rule.runOnIdle{assertFalse(rule.activity.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime())==true)}
        rule.onNodeWithContentDescription("System keyboard").performClick()
        rule.onNodeWithTag("expression-editor").assertIsDisplayed()
        rule.onNodeWithTag("expression-editor").performTextReplacement("7+8")
        rule.onNodeWithText("Apply").performClick()
        rule.waitUntil(5000){rule.onAllNodesWithTag("key:=").fetchSemanticsNodes().isNotEmpty()}
        rule.onNodeWithTag("key:=").assertIsDisplayed()
        navigate("GRAPH")
        rule.onNodeWithTag("graph-canvas").assertIsDisplayed()
        rule.onNodeWithText("sin(x)").assertIsDisplayed()
        rule.waitUntil(15000){rule.onAllNodesWithContentDescription("Plotted functions").fetchSemanticsNodes().isNotEmpty()}
        screenshot("graph")
        rule.onNodeWithText("3D").performClick()
        rule.waitUntil(15000){rule.onAllNodesWithContentDescription("Rendered surface").fetchSemanticsNodes().isNotEmpty()}
        screenshot("surface")
        navigate("TOOLS")
        rule.onNodeWithText("Matrices").assertIsDisplayed()
        screenshot("tools")
        navigate("HISTORY")
        rule.onNodeWithText("7+8").assertIsDisplayed()
        navigate("CALCULATOR")
        rule.onNodeWithTag("key:=").assertIsDisplayed()
        rule.onNodeWithText("=  15").assertIsDisplayed()
    }
}
