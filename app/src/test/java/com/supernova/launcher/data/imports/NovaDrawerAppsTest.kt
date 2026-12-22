package com.supernova.launcher.data.imports

import com.supernova.launcher.data.AppIconSource
import com.supernova.launcher.data.AppOverride
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.LauncherPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// The apps a .novabackup renamed, or gave an icon, in the drawer and on the home screen.
class NovaDrawerAppsTest {

    private val installed = mapOf("a.a" to "a.a.A", "b.b" to "b.b.B", "other.app" to "other.app.Main")
    private val phone = LayoutConverter.Phone(
        activityFor = { pkg, cls, _ -> if (pkg in installed) cls ?: installed[pkg] else null },
        encodeIcon = { it.decodeToString() }
    )

    private fun home(id: Long, flags: Long, vararg more: Pair<String, Any?>) = Row(
        mapOf(
            "_id" to id, "itemType" to 0L, "container" to -100L, "novaFlags" to flags, "options" to 0L,
            "screen" to 1L, "cellX" to id.toDouble(), "cellY" to 0.0, "title" to "On home",
            "intent" to "#Intent;action=android.intent.action.MAIN;" +
                "category=android.intent.category.LAUNCHER;component=a.a/.A;end"
        ) + more
    )

    private fun app(component: String, title: String?, icon: Long? = null) = Row(
        mapOf(
            "componentName" to component, "profileId" to -1L, "title" to title,
            "customIconSource" to icon?.let { "icontheme_content_table://some.launcher.settings/customIcons/$it" }
        )
    )

    private val icons = listOf(
        Row(mapOf("_id" to 1L, "source" to null, "icon" to "picture".encodeToByteArray())),
        Row(
            mapOf(
                "_id" to 2L, "source" to "android.resource://other.app/mipmap/ic_launcher",
                "icon" to "cached".encodeToByteArray()
            )
        ),
        Row(
            mapOf(
                "_id" to 3L, "source" to "android.resource://gone.app/mipmap/ic_launcher",
                "icon" to "kept".encodeToByteArray()
            )
        )
    )

    private fun convert(home: List<Row>, apps: List<Row>) = LayoutConverter.convert(
        BackupLayouts.layout(
            BackupContents(tables = mapOf("favorites" to home, "allapps" to apps, "customicons" to icons))
        )!!,
        LauncherPrefs(),
        phone
    )

    @Test
    fun theDrawersNamesAndIconsComeAlong() {
        val edits = convert(
            listOf(home(0, flags = 0)),
            listOf(
                app("a.a/.A", "Files", icon = 2), app("b.b/b.b.B", "", icon = 1),
                app("b.b/b.b.Other", "Browser", icon = 3), app("gone.app/.G", "Gone")
            )
        ).appOverrides
        val otherApp = LaunchableApp("other.app", "other.app.Main", label = "")
        val own = AppOverride(
            customLabel = "Files", iconPackPackage = AppIconSource.PACK,
            iconDrawableName = AppIconSource.nameFor(otherApp)
        )
        assertEquals(
            mapOf(
                "0/a.a/a.a.A" to own,
                "0/b.b/b.b.B" to AppOverride(iconBase64 = "picture"),
                "0/b.b/b.b.Other" to AppOverride(customLabel = "Browser", iconBase64 = "kept")
            ),
            edits
        )
    }

    @Test
    fun aHomeIconKeepsThePictureItWasGiven() {
        val source = "icontheme_content_table://some.launcher.settings/customIcons/1"
        val items = convert(
            listOf(
                home(0, flags = 1, "customIconSource" to source, "icon" to "picked".encodeToByteArray()),
                home(1, flags = 2, "icon" to "drawn".encodeToByteArray())
            ),
            emptyList()
        ).items
        assertEquals(AppOverride(iconBase64 = "picked"), items[0].appEdit)
        assertNull(items[1].appEdit)
    }
}
