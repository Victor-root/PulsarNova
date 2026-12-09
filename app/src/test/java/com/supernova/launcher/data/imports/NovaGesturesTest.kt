package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.gesture.Gesture
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.gesture.GestureBinding
import com.supernova.launcher.gesture.GestureDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

// The gestures of a .novabackup and its Home button, as that launcher wrote them.
class NovaGesturesTest {

    private fun own(label: String, name: String, extras: String = "") =
        "$label\$#Intent;action=a.ACTION;component=a.a/.Handler;S.LAUNCHER_ACTION=$name;$extras" + "end"

    private fun applied(vararg pairs: Pair<String, String>, phone: LayoutConverter.Phone = LayoutConverter.Phone()) =
        NovaGestures.applied(mapOf(*pairs), LauncherPrefs(), phone)

    private fun bindings(prefs: LauncherPrefs) = GestureDefaults.decode(prefs.gestureBindings)

    @Test
    fun everyGestureKeyIsRead() {
        val prefs = applied(
            "gesture_swipe_up" to own("Up", "EXPAND_STATUS_BAR"),
            "gesture_swipe_down" to own("Down", "APP_SEARCH"),
            "gesture_swipe_left" to own("Left", "NOVA_NOW"),
            "gesture_swipe_right" to own("Right", "TOGGLE_DOCK"),
            "gesture_double_tap" to own("Tap", "SCREEN_OFF"),
            "gesture_double_tap_swipe_up" to own("Tap up", "GOTO_DEFAULT_SCREEN"),
            "gesture_double_tap_swipe_down" to own("Tap down", "SHOW_RECENT_APPS"),
            "gesture_pinch" to own("In", "SHOW_PREVIEWS"),
            "gesture_pinch_out" to own("Out", "ASSIST"),
            "gesture_two_finger_scroll_up" to own("Two up", "TOGGLE_STATUS_BAR"),
            "gesture_two_finger_scroll_down" to own("Two down", "EXPAND_STATUS_SETTINGS_BAR"),
            "gesture_rotate_cw" to own("Cw", "APP_DRAWER"),
            "gesture_rotate_ccw" to own("Ccw", "NOVA_SETTINGS")
        )
        assertEquals(
            mapOf(
                Gesture.SWIPE_UP to GestureAction.EXPAND_NOTIFICATIONS,
                Gesture.SWIPE_DOWN to GestureAction.OPEN_SEARCH,
                Gesture.SWIPE_LEFT to GestureAction.OPEN_FEED,
                Gesture.SWIPE_RIGHT to GestureAction.TOGGLE_DOCK,
                Gesture.DOUBLE_TAP to GestureAction.LOCK_SCREEN,
                Gesture.DOUBLE_TAP_SWIPE_UP to GestureAction.DEFAULT_PAGE,
                Gesture.DOUBLE_TAP_SWIPE_DOWN to GestureAction.RECENTS,
                Gesture.PINCH_IN to GestureAction.DESKTOP_PREVIEWS,
                Gesture.PINCH_OUT to GestureAction.ASSISTANT,
                Gesture.TWO_FINGER_SWIPE_UP to GestureAction.TOGGLE_STATUS_BAR,
                Gesture.TWO_FINGER_SWIPE_DOWN to GestureAction.QUICK_SETTINGS,
                Gesture.TWO_FINGER_ROTATE_CW to GestureAction.OPEN_DRAWER,
                Gesture.TWO_FINGER_ROTATE_CCW to GestureAction.OPEN_SETTINGS
            ),
            bindings(prefs).mapValues { it.value.action }
        )
    }

    @Test
    fun aGestureTheBackupDoesNotNameKeepsItsBinding() {
        val prefs = applied("gesture_double_tap" to own("Tap", "SCREEN_OFF"))
        assertEquals(GestureAction.DESKTOP_PREVIEWS, bindings(prefs)[Gesture.PINCH_IN]?.action)
        assertEquals(GestureAction.OPEN_DRAWER, bindings(prefs)[Gesture.SWIPE_UP]?.action)
    }

    @Test
    fun anActionWithNoTwinKeepsTheBinding() {
        val prefs = applied("gesture_swipe_up" to own("AI", "NOVA_AI"))
        assertEquals(GestureAction.OPEN_DRAWER, bindings(prefs)[Gesture.SWIPE_UP]?.action)
    }

    @Test
    fun theSettingsScreenStartedAsAnActivityIsTheSettingsAction() {
        val prefs = applied(
            "gesture_two_finger_scroll_up" to
                "Settings\$#Intent;action=android.intent.action.MAIN;component=a.a/.preferences.SettingsActivity;end"
        )
        assertEquals(GestureAction.OPEN_SETTINGS, bindings(prefs)[Gesture.TWO_FINGER_SWIPE_UP]?.action)
    }

    @Test
    fun aPageJumpKeepsItsPageAndName() {
        val prefs = applied("gesture_double_tap_swipe_down" to own("Page 2", "GOTO_SCREEN", "i.PAGE_NUMBER=1;"))
        assertEquals(
            GestureBinding(GestureAction.JUMP_TO_PAGE, "1", "Page 2"),
            bindings(prefs)[Gesture.DOUBLE_TAP_SWIPE_DOWN]
        )
    }

    @Test
    fun anAppAndAnAppShortcutAreLaunched() {
        val prefs = applied(
            "gesture_rotate_ccw" to
                "Calendar\$#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;" +
                "component=c.c/c.c.Main;end",
            "gesture_rotate_cw" to
                "New event\$#Intent;action=android.intent.action.MAIN;category=com.android.launcher3.DEEP_SHORTCUT;" +
                "package=c.c;component=c.c/c.c.Main;S.shortcut_id=new_event;end"
        )
        assertEquals(
            GestureBinding(GestureAction.LAUNCH_APP, "c.c/c.c.Main@0", "Calendar"),
            bindings(prefs)[Gesture.TWO_FINGER_ROTATE_CCW]
        )
        assertEquals(
            GestureBinding(GestureAction.LAUNCH_SHORTCUT, "c.c|new_event@0", "New event"),
            bindings(prefs)[Gesture.TWO_FINGER_ROTATE_CW]
        )
    }

    @Test
    fun anAppThatIsGoneKeepsTheBinding() {
        val gone = LayoutConverter.Phone(activityFor = { _, _, _ -> null }, installed = { _, _ -> false })
        val prefs = applied(
            "gesture_double_tap" to
                "Lock\$#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;" +
                "component=c.c/c.c.Main;end",
            phone = gone
        )
        assertEquals(GestureAction.NONE, bindings(prefs)[Gesture.DOUBLE_TAP]?.action)
    }

    @Test
    fun theHomeButtonTakesAnyAction() {
        val prefs = applied(
            "home_button_intent" to own("Now", "NOVA_NOW"),
            "home_button_action_default_page_only" to "true",
            "gesture_swipe_down_haptic" to "false"
        )
        assertEquals("OPEN_FEED", prefs.homeButtonAction)
        assertEquals(true, prefs.homeButtonOnMainPage)
        assertFalse(prefs.swipeDownHaptic)
    }

    @Test
    fun theDefaultsAreTheOtherLaunchersDefaults() {
        val prefs = LauncherPrefs()
        assertEquals("OPEN_SEARCH", prefs.homeButtonAction)
        assertFalse(prefs.homeButtonOnMainPage)
        val defaults = bindings(prefs)
        assertEquals(GestureAction.DESKTOP_PREVIEWS, defaults[Gesture.PINCH_IN]?.action)
        assertEquals(GestureAction.RECENTS, defaults[Gesture.PINCH_OUT]?.action)
        assertEquals(GestureAction.OPEN_SETTINGS, defaults[Gesture.TWO_FINGER_SWIPE_UP]?.action)
        assertEquals(GestureAction.OPEN_SEARCH, defaults[Gesture.TWO_FINGER_SWIPE_DOWN]?.action)
    }
}
