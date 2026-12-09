package com.supernova.launcher.data.imports

import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.gesture.ActionShortcut
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.ui.FolderPreviewStyle
import com.supernova.launcher.ui.FolderScroll
import com.supernova.launcher.ui.IndicatorStyle
import com.supernova.launcher.ui.LabelConfig
import com.supernova.launcher.ui.LabelFont
import com.supernova.launcher.ui.SearchBarConfig
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.SurfaceId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// A .novabackup as its launcher showed it: its pages, dock, folders and look.
class NovaImportTest {

    private var nextId = 0
    private val phone = LayoutConverter.Phone(encodeIcon = { "icon" }, newId = { "id${nextId++}" })

    private fun app(component: String) =
        "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;component=$component;end"

    private fun action(name: String) =
        "Label\$#Intent;action=com.teslacoilsw.launcher.ACTION;S.LAUNCHER_ACTION=$name;end"

    private fun row(id: Long, type: Int, container: Long, vararg more: Pair<String, Any?>) = Row(
        mapOf(
            "_id" to id, "itemType" to type.toLong(), "container" to container, "zOrder" to 0L,
            "novaFlags" to 0L, "options" to 0L
        ) + more
    )

    private val prefs = mapOf(
        "desktop_grid" to "6x5",
        "dock_grid_cols" to "4",
        "workspace_screen_count" to "2",
        "desktop_cellspecs" to "1.3030567:true:13.0:-1:true:sans-serif-condensed:false:false",
        "dock_cellspecs" to "1.25:true:13.0:#ffffffff:true:sans-serif-condensed:true:true",
        "drawer_cellspecs" to "1.25:true:13.0:#40302:false:sans-serif-condensed:false:true",
        "folder_cellspecs" to "0.7:true:13.0:262914:false:sans-serif-condensed:false:true",
        "folder_window_config" to "WINDOW:255:-26624:48:true:false:3:4:VERTICAL:true",
        "desktop_width_margin" to "NONE",
        "desktop_scroll_indicator" to "LINE",
        "searchbar_placement" to "NONE",
        "folder_icon_config" to "DEFAULT:RADIAL_5:true:#40302:255:true:false",
        "night_mode" to "AUTO",
        "night_mode_auto_folder" to "true",
        "night_mode_bg_color" to "-13619152"
    )

    private fun convert(rows: List<Row>) = LayoutConverter.convert(
        BackupLayouts.layout(BackupContents(tables = mapOf("favorites" to rows), prefs = prefs))!!,
        LauncherPrefs(),
        phone
    )

    @Test
    fun pageIdsCloseUpAndHiddenDockRowsStayOut() {
        val result = convert(
            listOf(
                row(1, 0, -100, "screen" to 3L, "cellX" to 1.0, "cellY" to 0.0, "intent" to app("a.a/.A")),
                row(2, 0, -100, "screen" to 4L, "cellX" to 0.0, "cellY" to 2.0, "intent" to app("b.b/.B")),
                row(3, 0, -101, "screen" to 0L, "cellX" to 3.0, "intent" to app("c.c/.C")),
                // Past the dock's four columns, and on a dock page that launcher does not show.
                row(4, 0, -101, "screen" to 0L, "cellX" to 4.0, "intent" to app("d.d/.D")),
                row(5, 0, -101, "screen" to 1L, "cellX" to 2.0, "intent" to app("e.e/.E"))
            )
        )
        val pages = result.items.filter { it.container == ContainerType.WORKSPACE }
            .associate { it.packageName to it.page }
        assertEquals(mapOf("a.a" to 0, "b.b" to 1), pages)
        assertEquals(listOf("c.c"), result.items.filter { it.container == ContainerType.DOCK }.map { it.packageName })
        assertEquals(4, result.prefs.dockCount)
        assertEquals(1, result.prefs.dockPages)
    }

    @Test
    fun foldersKeepTheirTapSwipesAndIcon() {
        val result = convert(
            listOf(
                // Opens on a swipe, drawn as its first item.
                row(
                    10, 2, -100, "screen" to 3L, "cellX" to 0.0, "cellY" to 0.0, "title" to "Cover",
                    "options" to 8L, "novaFlags" to 6L, "flingUpIntent" to action("FIRST_ITEM_IN_FOLDER"),
                    "flingDownIntent" to "ECOVACS\$${app("x.x/.X")}"
                ),
                row(11, 0, 10, "rank" to 0L, "intent" to app("a.a/.A")),
                // Cached drawing only: the grid shows; a swipe up opens the first item.
                row(
                    20, 2, -100, "screen" to 3L, "cellX" to 1.0, "cellY" to 0.0, "title" to "Grid",
                    "novaFlags" to 2L, "icon" to byteArrayOf(1), "flingUpIntent" to action("FIRST_ITEM_IN_FOLDER")
                ),
                row(21, 0, 20, "rank" to 0L, "intent" to app("b.b/.B")),
                // An icon the user picked.
                row(
                    30, 2, -100, "screen" to 3L, "cellX" to 2.0, "cellY" to 0.0, "novaFlags" to 7L,
                    "icon" to byteArrayOf(1)
                ),
                row(31, 0, 30, "rank" to 0L, "intent" to app("c.c/.C")),
                // Opens on a swipe.
                row(
                    40, 2, -100, "screen" to 3L, "cellX" to 3.0, "cellY" to 0.0, "title" to "Remotes",
                    "options" to 8L, "novaFlags" to 2L
                ),
                row(41, 0, 40, "rank" to 0L, "intent" to app("d.d/.D"))
            )
        )
        val folders = result.items.filter { it.itemType == ItemType.FOLDER }.associateBy { it.label }
        val cover = folders.getValue("Cover")
        assertTrue(cover.swipeToOpen)
        assertFalse(cover.previewIcon)
        assertNull(cover.swipeAction)
        assertEquals("x.x/x.x.X", cover.swipeActionDown)
        assertEquals("ECOVACS", cover.swipeLabelDown)
        val grid = folders.getValue("Grid")
        assertFalse(grid.swipeToOpen)
        assertFalse(grid.previewIcon)
        assertNull(grid.iconBase64)
        assertEquals(ActionShortcut.encode(GestureAction.LAUNCH_FOLDER_ITEM, "0"), grid.swipeAction)
        val picked = folders.getValue("")
        assertEquals("icon", picked.iconBase64)
        // Opens on a swipe without the first-item flag: it keeps its preview.
        assertTrue(folders.getValue("Remotes").swipeToOpen)
        assertTrue(folders.getValue("Remotes").previewIcon)
    }

    @Test
    fun appsFollowTheirLabelUnlessRenamed() {
        val labelled = LayoutConverter.Phone(
            encodeIcon = { "icon" },
            newId = { "id${nextId++}" },
            appLabel = { pkg, _, _ -> mapOf("a.a" to "Calendar", "b.b" to "Mail")[pkg] }
        )
        val rows = listOf(
            row(1, 0, -100, "screen" to 3L, "title" to "Agenda", "intent" to app("a.a/.A")),
            row(
                2, 0, -100, "screen" to 3L, "cellX" to 1.0, "title" to "Post", "novaFlags" to 2L,
                "intent" to app("b.b/.B")
            ),
            row(3, 0, -100, "screen" to 3L, "cellX" to 2.0, "title" to "Gone", "intent" to app("c.c/.C"))
        )
        val items = LayoutConverter.convert(
            BackupLayouts.layout(BackupContents(tables = mapOf("favorites" to rows), prefs = prefs))!!,
            LauncherPrefs(),
            labelled
        ).items.associateBy { it.packageName }
        assertEquals("Calendar", items.getValue("a.a").label)
        assertNull(items.getValue("a.a").appEdit)
        assertEquals("Mail", items.getValue("b.b").label)
        assertEquals("Post", items.getValue("b.b").appEdit?.customLabel)
        assertEquals("Gone", items.getValue("c.c").label)
    }

    @Test
    fun lookComesOver() {
        val prefs = convert(listOf(row(1, 0, -100, "screen" to 3L, "intent" to app("a.a/.A")))).prefs
        assertEquals(1.3030567f, prefs.iconScale)
        assertEquals(13, prefs.labelSize)
        assertTrue(prefs.labelShadow)
        assertFalse(prefs.labelSingleLine)
        assertEquals(LabelFont.CONDENSED, prefs.labelFont)
        assertEquals("", prefs.labelColor)
        assertTrue(prefs.dockLabels)
        assertTrue(prefs.dockMatchDesktop)
        assertTrue(prefs.drawerMatchDesktop)
        assertTrue(prefs.folderMatchDesktop)
        val labels = LabelConfig.decode(prefs.labelConfig)
        assertEquals(true, labels.dock.singleLine)
        assertEquals(false, labels.drawer.shadow)
        assertNull(labels.drawer.size)
        assertEquals(0, prefs.desktopPaddingH)
        assertEquals(0, prefs.desktopPaddingV)
        assertFalse(prefs.iconSwipeIndicator)
        assertEquals(IndicatorStyle.LINE, prefs.pageIndicatorStyle)
        assertFalse(prefs.folderShowName)
        assertEquals(FolderScroll.VERTICAL, prefs.folderScroll)
        assertEquals(List(4) { 48f }, StyleConfig.decode(prefs.styleConfig).styleFor(SurfaceId.FOLDER).cornerRadii)
        assertEquals("NONE", SearchBarConfig.decode(prefs.searchBarConfig).desktop.placement)
        assertEquals(FolderPreviewStyle.RADIAL, prefs.folderPreviewStyle)
        assertEquals("#FF303030", prefs.folderPlateColor)
        assertEquals("#FF303030", prefs.folderBgColor)
    }
}
