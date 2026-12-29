package com.calcora.app

import android.graphics.Bitmap
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.ui.geometry.Offset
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
        instrumentation.waitForIdleSync()
        // Composition idle alone does not guarantee SurfaceFlinger presented
        // the new frame (especially on a headless GPU emulator).
        Thread.sleep(450)
        rule.waitForIdle()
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
        rule.onNodeWithContentDescription("Zoom in").performClick()
        rule.onNodeWithTag("graph-canvas").performTouchInput{
            pinch(center-Offset(52f,0f),center-Offset(87f,0f),center+Offset(52f,0f),center+Offset(87f,0f),300)
        }
        rule.onNodeWithTag("graph-canvas").performTouchInput{swipe(center,center+Offset(-80f,40f),300)}
        rule.onNodeWithContentDescription("Trace curve").performClick()
        rule.onNodeWithTag("graph-canvas").performTouchInput{click(center)}
        rule.waitUntil(5000){rule.onAllNodesWithTag("trace-readout").fetchSemanticsNodes().isNotEmpty()}
        rule.onNodeWithTag("trace-readout").assertIsDisplayed()
        screenshot("graph-trace")
        rule.onNodeWithContentDescription("Trace curve").performClick()
        rule.onNodeWithContentDescription("Edit functions").performClick()
        rule.onNodeWithTag("curve-field-0").performTextReplacement("sin(x)")
        rule.onNodeWithText("Plot").performClick()
        rule.waitUntil(15000){rule.onAllNodesWithContentDescription("Plotted functions").fetchSemanticsNodes().isNotEmpty()}
        rule.onNodeWithContentDescription("Graph workspaces").performClick()
        rule.onNodeWithTag("workspace-name").performTextReplacement("Test workspace")
        rule.onNodeWithText("Save current graph").performClick()
        rule.onNodeWithText("Test workspace").assertExists()
        rule.onNodeWithText("Done").performClick()
        rule.onNodeWithContentDescription("Analyze and table").performClick()
        rule.onNode(hasText("Calculate") and SemanticsMatcher.expectValue(SemanticsProperties.Role,Role.Button)).performClick()
        rule.waitUntil(10000){rule.onAllNodesWithTag("analysis-result").fetchSemanticsNodes().isNotEmpty()}
        screenshot("graph-analysis")
        rule.onNodeWithText("Close").performClick()
        for(mode in listOf("Parametric","Polar","Points / scatter")){
            rule.onNodeWithContentDescription("Graph mode").performClick()
            rule.onNodeWithText(mode).performClick()
            rule.waitUntil(15000){rule.onAllNodesWithContentDescription("Plotted functions").fetchSemanticsNodes().isNotEmpty()}
            screenshot("graph-"+mode.substringBefore(' ').lowercase())
        }
        rule.onNodeWithContentDescription("Graph workspaces").performClick()
        rule.onNodeWithText("Test workspace").performClick()
        rule.waitUntil(15000){rule.onAllNodesWithText("sin(x)").fetchSemanticsNodes().isNotEmpty()}
        rule.onNodeWithContentDescription("Graph mode").performClick()
        rule.onNodeWithText("Implicit / inequality").performClick()
        rule.waitUntil(15000){rule.onAllNodesWithContentDescription("Plotted functions").fetchSemanticsNodes().isNotEmpty()}
        screenshot("implicit")
        rule.onNodeWithContentDescription("Graph mode").performClick()
        rule.onNodeWithText("3D surface").performClick()
        rule.waitUntil(15000){rule.onAllNodesWithContentDescription("Rendered surface").fetchSemanticsNodes().isNotEmpty()}
        rule.onNodeWithTag("graph-canvas").performTouchInput{swipe(center,center+Offset(80f,45f),300)}
        screenshot("surface")
        rule.onNodeWithContentDescription("Toggle wireframe").performClick()
        screenshot("surface-wireframe")
        rule.onNodeWithContentDescription("Toggle wireframe").performClick()
        rule.runOnIdle{rule.activity.requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE}
        rule.waitUntil(15000){rule.activity.resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE&&rule.onAllNodesWithContentDescription("Rendered surface").fetchSemanticsNodes().isNotEmpty()}
        screenshot("graph-landscape")
        rule.runOnIdle{rule.activity.requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_PORTRAIT}
        rule.waitUntil(15000){rule.activity.resources.configuration.orientation==Configuration.ORIENTATION_PORTRAIT&&rule.onAllNodesWithContentDescription("Rendered surface").fetchSemanticsNodes().isNotEmpty()}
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
