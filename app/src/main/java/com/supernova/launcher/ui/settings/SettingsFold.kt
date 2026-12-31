package com.supernova.launcher.ui.settings

import android.view.View
import android.widget.CompoundButton
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import com.supernova.launcher.R

// A greyed row's title and control: Material's disabled emphasis.
internal const val BLOCKED_ALPHA = 0.38f

// A row that opens and closes the rows under it: its triangle
// (ic_fold_triangle) points up while open, and a screen reader hears the state
// and what a tap does. Null for a row with nothing to open.
internal fun View.bindFold(expanded: Boolean?) {
    isActivated = expanded == true
    ViewCompat.setStateDescription(
        this, expanded?.let { context.getString(if (it) R.string.a11y_expanded else R.string.a11y_collapsed) }
    )
    ViewCompat.replaceAccessibilityAction(
        this, AccessibilityActionCompat.ACTION_CLICK,
        expanded?.let { context.getString(if (it) R.string.a11y_collapse else R.string.a11y_expand) }, null
    )
}

// The stored state on the control, its listener detached meanwhile so that a
// rebind never reports a phantom toggle.
internal fun CompoundButton.sync(checked: Boolean, set: (Boolean) -> Unit) {
    setOnCheckedChangeListener(null)
    isChecked = checked
    setOnCheckedChangeListener { _, isChecked -> set(isChecked) }
}
