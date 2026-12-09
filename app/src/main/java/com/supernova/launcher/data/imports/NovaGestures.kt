package com.supernova.launcher.data.imports

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.gesture.ActionShortcut
import com.supernova.launcher.gesture.Gesture
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.gesture.GestureBinding
import com.supernova.launcher.gesture.GestureDefaults

// The gestures and the Home button as a backup binds them: each is "label$intent",
// the intent one of the launcher's own actions, an app, an app's shortcut or any
// other intent. A gesture the backup does not name, or names with something that
// has no twin here, keeps the binding it had.
internal object NovaGestures {

    private val KEYS = mapOf(
        Gesture.SWIPE_UP to "gesture_swipe_up",
        Gesture.SWIPE_DOWN to "gesture_swipe_down",
        Gesture.SWIPE_LEFT to "gesture_swipe_left",
        Gesture.SWIPE_RIGHT to "gesture_swipe_right",
        Gesture.DOUBLE_TAP to "gesture_double_tap",
        Gesture.DOUBLE_TAP_SWIPE_UP to "gesture_double_tap_swipe_up",
        Gesture.DOUBLE_TAP_SWIPE_DOWN to "gesture_double_tap_swipe_down",
        Gesture.PINCH_IN to "gesture_pinch",
        Gesture.PINCH_OUT to "gesture_pinch_out",
        Gesture.TWO_FINGER_SWIPE_UP to "gesture_two_finger_scroll_up",
        Gesture.TWO_FINGER_SWIPE_DOWN to "gesture_two_finger_scroll_down",
        Gesture.TWO_FINGER_ROTATE_CW to "gesture_rotate_cw",
        Gesture.TWO_FINGER_ROTATE_CCW to "gesture_rotate_ccw"
    )
    private const val HOME_BUTTON = "home_button_intent"
    private const val HOME_BUTTON_MAIN_PAGE = "home_button_action_default_page_only"
    private const val SWIPE_DOWN_HAPTIC = "gesture_swipe_down_haptic"
    private const val LABEL_END = "$#Intent"
    private const val DEEP_SHORTCUT = "com.android.launcher3.DEEP_SHORTCUT"
    private const val SHORTCUT_ID = "shortcut_id"
    private const val SETTINGS_ACTIVITY = ".preferences.SettingsActivity"

    fun applied(nova: Map<String, String>, prefs: LauncherPrefs, phone: LayoutConverter.Phone): LauncherPrefs {
        val named = KEYS.mapNotNull { (gesture, key) -> binding(nova[key], phone)?.let { gesture to it } }.toMap()
        val kept = prefs.gestureBindings.filterNot { entry -> named.keys.any { entry.startsWith("${it.name}:") } }
        val home = binding(nova[HOME_BUTTON], phone)
        return prefs.copy(
            gestureBindings = kept.toSet() + named.map { GestureDefaults.encode(it.key, it.value) },
            swipeDownHaptic = nova[SWIPE_DOWN_HAPTIC]?.toBooleanStrictOrNull() ?: prefs.swipeDownHaptic,
            homeButtonAction = home?.let(GestureDefaults::encodeBinding) ?: prefs.homeButtonAction,
            homeButtonOnMainPage = nova[HOME_BUTTON_MAIN_PAGE]?.toBooleanStrictOrNull() ?: prefs.homeButtonOnMainPage
        )
    }

    private fun launches(intent: IntentText) =
        intent.action == LayoutConverter.ACTION_MAIN && LayoutConverter.CATEGORY_LAUNCHER in intent.categories

    // Null for no intent, or one with no twin here.
    private fun binding(raw: String?, phone: LayoutConverter.Phone): GestureBinding? {
        val intent = IntentText.parse(raw) ?: return null
        val label = raw.orEmpty().substringBefore(LABEL_END, "").takeIf { it.isNotEmpty() }
        val own = intent.extras[LayoutConverter.OWN_ACTION]
        val pkg = intent.targetPackage
        return when {
            own != null -> LayoutConverter.ownAction(own, intent.extras[LayoutConverter.PAGE_NUMBER])
                ?.let(ActionShortcut::decode)
                ?.let { if (it.action.needsPayload) it.copy(label = label) else it }
            intent.component?.second?.endsWith(SETTINGS_ACTIVITY) == true ->
                GestureBinding(GestureAction.OPEN_SETTINGS)
            DEEP_SHORTCUT in intent.categories ->
                intent.extras[SHORTCUT_ID]?.takeIf { pkg != null && phone.installed(pkg, 0L) }?.let {
                    GestureBinding(GestureAction.LAUNCH_SHORTCUT, "$pkg|$it@0", label)
                }
            launches(intent) && pkg != null ->
                phone.activityFor(pkg, intent.component?.second, 0L)?.let {
                    GestureBinding(GestureAction.LAUNCH_APP, "$pkg/$it@0", label)
                }
            else -> GestureBinding(GestureAction.LAUNCH_INTENT, intent.uri, label)
        }
    }
}
