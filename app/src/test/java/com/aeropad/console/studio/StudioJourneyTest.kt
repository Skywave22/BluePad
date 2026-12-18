package com.aeropad.console.studio

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import com.aeropad.console.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35], qualifiers="w412dp-h892dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioJourneyTest {
    @get:Rule val studio = createAndroidComposeRule<MainActivity>()
    private fun shot(name:String) {
        studio.waitForIdle()
        val out=File("build/reports/studio/$name.png");out.parentFile?.mkdirs()
        studio.runOnIdle {
            val window = studio.activity.window.decorView
            val image = Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888)
            window.draw(android.graphics.Canvas(image))
            out.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            image.recycle()
        }
    }
    private fun awaitTheme(mode:com.aeropad.console.model.ThemeMode) {
        val app=studio.runOnIdle { androidx.lifecycle.ViewModelProvider(studio.activity,com.aeropad.console.di.StudioGraph)[com.aeropad.console.viewmodel.SettingsViewModel::class.java].app }
        // DataStore finishes on IO, then posts its result to the Android main
        // looper. Robolectric's paused looper must run, not merely the frame clock.
        studio.waitUntil(5000L){studio.runOnIdle { app.value.theme==mode }}
        studio.mainClock.advanceTimeBy(600L)
        studio.waitForIdle()
    }
    @Test fun homeAndSearchableControls() {
        studio.onNodeWithText("Settings").performClick()
        studio.onNodeWithText("Light").performClick()
        awaitTheme(com.aeropad.console.model.ThemeMode.LIGHT)
        studio.onNodeWithText("Home").performClick()
        studio.onNodeWithText("Control center").assertIsDisplayed()
        shot("01-control-center")
        studio.onNodeWithText("Trackpad",useUnmergedTree=true).performClick()
        studio.onNodeWithText("Drag to move").assertIsDisplayed()
        studio.onNodeWithText("Precision").performClick()
        shot("02-trackpad")
        studio.onNodeWithContentDescription("Back").performClick()
        studio.onNodeWithText("View all").performClick()
        studio.onNodeWithContentDescription("Find a control").performTextInput("numpad")
        studio.onNodeWithText("Numpad").assertIsDisplayed().performClick()
        studio.onNodeWithText("NUM").assertIsDisplayed()
        studio.onNodeWithContentDescription("Backspace").assertIsDisplayed()
        studio.onNodeWithText("Enter").assertIsDisplayed()
        val keyOneBounds = studio.onNodeWithText("1").fetchSemanticsNode().boundsInRoot
        val keyZeroBounds = studio.onNodeWithText("0").fetchSemanticsNode().boundsInRoot
        val enterBounds = studio.onNodeWithText("Enter").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(
            "Enter key must span rows 4 and 5",
            enterBounds.height > keyOneBounds.height * 1.8f
        )
        org.junit.Assert.assertEquals(keyOneBounds.top, enterBounds.top, 2f)
        org.junit.Assert.assertEquals(keyZeroBounds.bottom, enterBounds.bottom, 2f)
        shot("02b-fullscreen-numpad")
    }
    @Test fun pairingAndHardwareDecks() {
        studio.onNodeWithText("Pair device").performClick()
        studio.onNodeWithText("Device pairing").assertIsDisplayed()
        studio.onNodeWithText("macOS").performScrollTo().performClick()
        studio.onNodeWithText("Open System Settings → Bluetooth, then look under Nearby Devices.").assertExists()
        shot("05-device-pairing")
        studio.onNodeWithContentDescription("Back").performClick()
        studio.onNodeWithText("Gamepad").performClick()
        studio.onNodeWithContentDescription("A button").performClick()
        studio.onNodeWithText("Pro tuning").performScrollTo().performClick()
        studio.onNodeWithText("Pro gamepad").assertIsDisplayed()
        studio.onNodeWithText("Done").performClick()
        shot("06-gamepad")
        studio.onNodeWithContentDescription("Back").performClick()
        studio.onNodeWithText("Media remote").performClick()
        studio.onNodeWithText("Play / pause").performClick()
        studio.onNodeWithText("OFFLINE INPUT PREVIEW").assertExists()
        shot("07-media-remote")
        studio.onNodeWithContentDescription("Back").performClick()
        studio.onNodeWithText("Keyboard").performClick()
        studio.onNodeWithText("F-keys").performClick()
        studio.onNodeWithText("F12").performScrollTo().assertIsDisplayed()
    }

    @Test fun televisionProfilesAndOfflineTransport() {
        studio.onNodeWithText("Living room").performClick()
        studio.onNodeWithText("Open remote").performClick()
        studio.onNodeWithText("Remote deck").assertIsDisplayed()
        studio.onNodeWithText("Android TV").performClick()
        studio.onNodeWithText("Samsung").performClick()
        studio.onNodeWithText("Infrared").performClick()
        studio.onNodeWithText("IR · 38 kHz").assertExists()
        studio.onNodeWithText("Bluetooth").performClick()
        studio.onNodeWithText("OK").performClick()
        studio.onNodeWithText("Preview · OK").assertExists()
        shot("08-living-room")
        studio.onNodeWithText("Type on TV").performScrollTo().performClick()
        studio.onNodeWithText("Text for your TV…").performTextInput("Hello TV!")
        studio.onNodeWithText("Hello TV!").assertIsDisplayed()
        studio.onNodeWithText("Done").performClick()
        studio.onNodeWithContentDescription("Back").performClick()
        studio.onNodeWithText("Desk").performClick()
    }

    @Test fun modifierNumberRowAndTwoFingerSecondaryClick() {
        studio.onNodeWithText("Desk").performClick()
        studio.onNodeWithText("Keyboard").performClick()
        studio.onNodeWithText("Open QWERTY board").performClick()
        studio.onAllNodesWithText("Shift")[0].performClick()
        studio.onNodeWithText("1").assertDoesNotExist()
        studio.onNodeWithText("!").assertExists()
        studio.onNodeWithText("!").performClick()
        studio.onNodeWithText("1").assertExists()
        studio.onNodeWithContentDescription("Back").performClick()
        studio.onNodeWithContentDescription("Back").performClick()
        studio.onNodeWithText("Trackpad").performClick()
        val recorder=com.aeropad.console.di.StudioGraph.macroRecorder
        recorder.start()
        studio.onNodeWithContentDescription("Trackpad: drag to move, tap to click, hold for secondary click").performTouchInput {
            down(0,center-Offset(45f,0f));down(1,center+Offset(45f,0f));advanceEventTime(60);up(1);up(0)
        }
        studio.mainClock.advanceTimeBy(400)
        val clicks=recorder.stop().filterIsInstance<com.aeropad.console.model.macros.MacroStep.MouseClick>()
        org.junit.Assert.assertEquals(listOf(2),clicks.map{it.buttonMask})
    }

    @Test
    @Config(sdk=[35], qualifiers="w892dp-h412dp-land-xhdpi")
    fun landscapePutsWorkspaceBesideLaunchersWithoutCoveringControls() {
        val profile=studio.onNodeWithText("Control center").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val modules=studio.onNodeWithText("Quick controls").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("Workspace and launchers should occupy separate columns",profile.right<=modules.left)
        val home=studio.onNodeWithText("Home").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("The landscape rail must be outside the content",home.right<profile.left)
        shot("09-landscape-workspace")
        studio.onNodeWithText("Trackpad").performClick()
        studio.onNodeWithContentDescription("Horizontal scroll strip").assertIsDisplayed()
        studio.onNodeWithContentDescription("Vertical scroll strip").assertIsDisplayed()
        studio.onNodeWithContentDescription("Open full keyboard").performClick()
        studio.onNodeWithText("Full Keyboard").assertIsDisplayed()
    }

    @Test fun launcherFindsControlsAndSwitchesWithoutGrowingBackStack() {
        studio.onNodeWithContentDescription("Open control launcher").performClick()
        studio.onNodeWithContentDescription("Search controls and tools").performTextInput("slides")
        studio.onNodeWithText("Presenter").performClick()
        studio.onNodeWithText("Start timer").assertIsDisplayed().performClick()
        studio.onNodeWithText("Pause timer").performClick()
        studio.onNodeWithText("Resume timer").assertIsDisplayed()
        studio.onNodeWithContentDescription("Reset timer").performClick()
        studio.onNodeWithText("Start timer").assertIsDisplayed()
        shot("10-presenter")
        studio.onNodeWithContentDescription("Switch control").performClick()
        studio.onNodeWithContentDescription("Search controls and tools").performTextInput("touchpad mouse")
        studio.onNodeWithText("Trackpad").performClick()
        studio.onNodeWithText("Drag to move").assertIsDisplayed()
        studio.onNodeWithContentDescription("Back").performClick()
        studio.onNodeWithText("Control center").assertIsDisplayed()
        studio.onNodeWithContentDescription("Open control launcher").performClick()
        studio.onNodeWithText("RECENTLY USED").assertIsDisplayed()
        studio.onNodeWithText("Clear history").performClick()
        studio.onNodeWithText("RECENTLY USED").assertDoesNotExist()
    }

    @Test fun macroDraftHasReachableStepsAndProtectsBackNavigation() {
        studio.onNodeWithContentDescription("Open control launcher").performClick()
        studio.onNodeWithContentDescription("Search controls and tools").performTextInput("sequence")
        studio.onNodeWithText("Create repeatable action sequences").performClick()
        studio.onNodeWithContentDescription("New macro").performClick()
        studio.onNodeWithText("Add step").performClick()
        studio.onNodeWithText("Enter").performClick()
        studio.onNodeWithText("1 of 64 steps").assertIsDisplayed()
        studio.onNodeWithContentDescription("Back").performClick()
        studio.onNodeWithText("Keep your macro edits?").assertIsDisplayed()
        studio.onNodeWithText("Keep editing").performClick()
        studio.onNodeWithContentDescription("Save").performClick()
        studio.waitUntil(5000L){studio.onAllNodesWithText("Macros").fetchSemanticsNodes().isNotEmpty()}
        studio.onNodeWithContentDescription("Options for New macro").performClick()
        studio.onNodeWithText("Delete").performClick()
        studio.onNodeWithText("Delete macro?").assertIsDisplayed()
        studio.onNodeWithText("Keep macro").performClick()
        studio.onNodeWithContentDescription("Options for New macro").assertIsDisplayed()
    }

    @Test fun calculatorUsesLocalInputAndRecallsResultsWithoutAHost(){
        studio.onNodeWithContentDescription("Open control launcher").performClick()
        studio.onNodeWithContentDescription("Search controls and tools").performTextInput("arithmetic")
        studio.onNodeWithText("Keypad & local calculator").performClick()
        studio.onNodeWithText("Calculator").performClick()
        listOf("2","+","3","×","4","=").forEach { studio.onNodeWithText(it).performClick() }
        studio.onNodeWithContentDescription("Calculator value: 14").assertIsDisplayed()
        shot("11-desk-calculator")
        studio.onNodeWithText("AC").performClick()
        studio.onNodeWithContentDescription("Calculation history").performClick()
        studio.onNodeWithText("2 + 3 × 4").performClick()
        studio.onNodeWithContentDescription("Calculator value: 14").assertIsDisplayed()
    }

    @Test fun keyEditorCommitsOnceAndCancelLeavesNoSideEffects(){
        studio.onNodeWithContentDescription("Open control launcher").performClick()
        studio.onNodeWithContentDescription("Search controls and tools").performTextInput("qwerty")
        studio.onNodeWithText("A complete, remappable board").performClick()
        studio.onNodeWithContentDescription("Edit keys").performClick()
        studio.waitUntil(5000){studio.onAllNodesWithText("q").fetchSemanticsNodes().isNotEmpty()}
        val recorder=com.aeropad.console.di.StudioGraph.macroRecorder;recorder.start()
        studio.onNodeWithText("q").performScrollTo().performClick()
        studio.onNodeWithText("Label").performTextReplacement("Desk key")
        studio.onNodeWithText("Save key").performClick()
        studio.waitUntil(5000){studio.onAllNodesWithText("Desk key").fetchSemanticsNodes().isNotEmpty() && studio.onAllNodesWithText("Customize key").fetchSemanticsNodes().isEmpty()}
        studio.onNodeWithText("Desk key").performClick()
        studio.onNodeWithText("Label").performTextReplacement("Discarded")
        studio.onNodeWithText("Cancel").performClick()
        studio.onNodeWithText("Desk key").assertExists();studio.onNodeWithText("Discarded").assertDoesNotExist()
        org.junit.Assert.assertTrue("Editing must never send or record a host keystroke",recorder.stop().isEmpty())
        studio.onNodeWithText("Restore defaults").performScrollTo().performClick()
        studio.onNodeWithText("Restore").performClick()
        studio.waitUntil(5000){studio.onAllNodesWithText("q").fetchSemanticsNodes().isNotEmpty()}
    }

    @Test fun pinOrderingAndViewModeAreSavedPerWorkspace(){
        studio.onNodeWithText("Desk").performClick()
        studio.onNodeWithContentDescription("Customize quick controls").performClick()
        studio.onNodeWithContentDescription("Move Keyboard up").performClick()
        studio.onNodeWithText("Save quick controls  ·  4/4").performClick()
        val k=studio.onNodeWithText("Keyboard").fetchSemanticsNode().boundsInRoot
        val m=studio.onNodeWithText("Trackpad").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("Updated pin order must be visible",k.top<m.top)
        studio.onNodeWithContentDescription("Use card view").performClick()
        studio.onNodeWithText("Living room").performClick()
        studio.onNodeWithContentDescription("Use card view").assertExists()
        studio.onNodeWithText("Desk").performClick()
        studio.onNodeWithContentDescription("Use list view").assertExists().performClick()
        studio.onNodeWithContentDescription("Customize quick controls").performClick()
        studio.onNodeWithContentDescription("Restore workspace defaults").performClick()
        studio.onNodeWithText("Save quick controls  ·  4/4").performClick()
    }

    @Test fun layoutCreationAndPreferences() {
        studio.onNodeWithText("Layouts").performClick()
        studio.onNodeWithText("Layout console").assertIsDisplayed()
        shot("03-layout-studio")
        studio.onNodeWithContentDescription("Create a layout").performClick()
        studio.onNodeWithText("Layout name").performTextInput("Reading desk")
        studio.onNodeWithText("Trackpad + keys").performClick()
        studio.onNodeWithText("Create layout").performClick()
        // createNamed commits the new layout on a background dispatcher before
        // the editor route opens — wait for the editor instead of assuming the
        // Compose clock covers the round-trip (same pattern as the Save below).
        studio.waitUntil(5000L) { studio.onAllNodesWithText("Add control").fetchSemanticsNodes().isNotEmpty() }
        studio.onNodeWithText("Reading desk").assertIsDisplayed()
        studio.onNodeWithText("Add control").performClick()
        studio.onNodeWithText("A key, mouse click, media action or macro").performClick()
        studio.onNodeWithText("UNSAVED").assertIsDisplayed()
        studio.onNodeWithContentDescription("Save").performClick()
        // The SQLite commit happens on Dispatchers.IO, outside the Compose clock.
        studio.waitUntil(5000L) { studio.onAllNodesWithText("SAVED",useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty() }
        studio.onNodeWithText("SAVED",useUnmergedTree=true).assertIsDisplayed()
        studio.onNodeWithContentDescription("Back").performClick()
        studio.onNodeWithText("Reading desk").assertIsDisplayed()
        studio.onNodeWithText("Settings").performClick()
        studio.onNodeWithText("Preferences").assertIsDisplayed()
        studio.onNodeWithText("Dark").performClick()
        awaitTheme(com.aeropad.console.model.ThemeMode.DARK)
        studio.onNodeWithText("Home").performClick()
        studio.onNodeWithText("Control center").assertIsDisplayed()
        shot("04-dark-workspace")
    }
    @Test fun extendedReportsToggleJourney() {
        // D3 — the multi-touch (extended HID reports) toggle must be reachable
        // from Settings, persist through the DataStore, and flip back cleanly.
        // Home → Preferences hub → Advanced settings screen (the toggle lives
        // there, below the fold of the hub's lazy list — item index 9).
        studio.onNodeWithText("Settings").performClick()
        studio.waitUntil(5000L){ studio.onAllNodesWithText("Preferences").fetchSemanticsNodes().isNotEmpty() }
        // the row sits below the fold of the hub's lazy list — swipe it into view
        val hubList=studio.onNode(androidx.compose.ui.test.hasScrollAction())
        var tries=0
        while(studio.onAllNodesWithText("Advanced settings").fetchSemanticsNodes().isEmpty()&&tries<5){
            hubList.performTouchInput{
                down(percentOffset(0.5f,0.85f))
                listOf(0.7f,0.55f,0.4f,0.25f).forEach{f->moveTo(percentOffset(0.5f,f))}
                up()
            }
            studio.waitForIdle();tries++
        }
        studio.onNodeWithText("Advanced settings").performClick()
        studio.waitUntil(5000L){ studio.onAllNodesWithText("Extended HID reports").fetchSemanticsNodes().isNotEmpty() }
        val vm=studio.runOnIdle{androidx.lifecycle.ViewModelProvider(studio.activity,com.aeropad.console.di.StudioGraph)[com.aeropad.console.viewmodel.SettingsViewModel::class.java]}
        val initial=studio.runOnIdle{vm.app.value.extendedReports}
        studio.onNodeWithText("Extended HID reports").performScrollTo().assertIsDisplayed()
        val textNode=studio.onNodeWithText("Extended HID reports").fetchSemanticsNode()
        val rowNode=textNode.parent?:error("toggle row not found")
        // ToggleRow lays out title + Switch inside plain Rows that add no
        // semantics, so both appear as flat children of the scroll container:
        // take the first toggleable AFTER our title text.
        val kids=rowNode.children
        val idx=kids.indexOfFirst{it.id==textNode.id}
        val switchNode=kids.drop(idx+1).firstOrNull{
            runCatching{it.config[androidx.compose.ui.semantics.SemanticsProperties.ToggleableState]}.isSuccess&&
            runCatching{it.config[androidx.compose.ui.semantics.SemanticsActions.OnClick]}.isSuccess
        }?:error("switch not found after idx=$idx")
        val onClick=switchNode.config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action?:error("no click action")
        studio.runOnIdle{onClick()}
        studio.waitUntil(5000L){studio.runOnIdle{vm.app.value.extendedReports!=initial}}
        studio.mainClock.advanceTimeBy(600L);studio.waitForIdle()
        studio.runOnIdle{onClick()}
        studio.waitUntil(5000L){studio.runOnIdle{vm.app.value.extendedReports==initial}}
        studio.mainClock.advanceTimeBy(600L);studio.waitForIdle()
        shot("05-multi-touch-toggle")
    }

    @Test fun gamepadBuilderConsoleJourney() {
        org.junit.Assert.assertEquals(
            "AeroPad",
            studio.activity.getString(com.aeropad.console.R.string.app_name)
        )
        studio.onNodeWithText("Play").performClick()
        studio.onNodeWithText("Gamepad Builder").performClick()
        studio.waitUntil(5000L) {
            studio.onAllNodesWithText("GTA Layout").fetchSemanticsNodes().isNotEmpty()
        }
        studio.onNodeWithText("Build your gamepad.").assertIsDisplayed()
        shot("06-gamepad-console-hub")

        // Open GTA Layout in the Hardware Console Editor
        studio.onNodeWithContentDescription("Edit GTA Layout").performClick()
        studio.waitUntil(5000L) {
            studio.onAllNodesWithText("Controls").fetchSemanticsNodes().isNotEmpty()
        }
        studio.onNodeWithText("Controls").assertIsDisplayed()
        studio.onNodeWithText("Modules").performClick()
        studio.onNodeWithText("Convert Stick → ◀ / ▶ Buttons").assertIsDisplayed()
        shot("07-gamepad-console-editor")

        // Toggle into live Test play mode and back out to Hub
        studio.onNodeWithText("Test").performClick()
        studio.waitForIdle()
        studio.onNodeWithContentDescription("Back").performClick()
        studio.waitUntil(5000L) {
            studio.onAllNodesWithText("Build your gamepad.").fetchSemanticsNodes().isNotEmpty()
        }

        // Launch live Console Player and open Pro Tuning sheet
        studio.onNodeWithContentDescription("Play GTA Layout").performClick()
        studio.waitUntil(5000L) {
            studio.onAllNodesWithText("Pro tuning").fetchSemanticsNodes().isNotEmpty()
        }
        shot("08-gamepad-console-player")
        studio.onNodeWithText("Pro tuning").performClick()
        studio.onNodeWithText("Pro gamepad tuning").assertIsDisplayed()
        studio.onNodeWithText("Done").performClick()
        studio.onNodeWithContentDescription("Back").performClick()
        studio.onNodeWithText("Build your gamepad.").assertIsDisplayed()
    }

    @Test
    @Config(sdk=[35], qualifiers="w892dp-h412dp-land-xhdpi")
    fun gamepadBuilderLandscapeConsoleJourney() {
        studio.onNodeWithText("Play").performClick()
        studio.onNodeWithText("Gamepad Builder").performClick()
        studio.waitUntil(5000L) {
            studio.onAllNodesWithText("GTA Layout").fetchSemanticsNodes().isNotEmpty()
        }
        shot("12-gamepad-console-hub-landscape")

        studio.onNodeWithContentDescription("Edit GTA Layout").performClick()
        studio.waitUntil(5000L) {
            studio.onAllNodesWithText("Controls").fetchSemanticsNodes().isNotEmpty()
        }
        shot("13-gamepad-console-editor-landscape")
        studio.onNodeWithContentDescription("Full deck view").performClick()
        studio.waitForIdle()
        studio.onNodeWithContentDescription("Show workbench").performClick()
        studio.onNodeWithContentDescription("Back").performClick()
        studio.waitUntil(5000L) {
            studio.onAllNodesWithText("GTA Layout").fetchSemanticsNodes().isNotEmpty()
        }

        studio.onNodeWithContentDescription("Play GTA Layout").performClick()
        studio.waitUntil(5000L) {
            studio.onAllNodesWithText("Pro tuning").fetchSemanticsNodes().isNotEmpty()
        }
        shot("14-gamepad-console-player-landscape")
    }
}
