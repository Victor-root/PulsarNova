package com.supernova.launcher.data.imports

import com.supernova.launcher.data.ContainerType
import com.supernova.launcher.data.CustomShapeSpec
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.SearchWindowMode
import com.supernova.launcher.data.SearchWindowTab
import com.supernova.launcher.gesture.ActionShortcut
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.ui.DockBgStyle
import com.supernova.launcher.ui.DrawerStyle
import com.supernova.launcher.ui.DrawerBarPlacement
import com.supernova.launcher.ui.DrawerTabBar
import com.supernova.launcher.ui.DrawerTransition
import com.supernova.launcher.ui.FolderPreviewStyle
import com.supernova.launcher.ui.FolderScroll
import com.supernova.launcher.ui.IndicatorStyle
import com.supernova.launcher.ui.LabelConfig
import com.supernova.launcher.ui.LabelContext
import com.supernova.launcher.ui.LabelFont
import com.supernova.launcher.ui.LaunchAnimation
import com.supernova.launcher.ui.PopupMenuStyle
import com.supernova.launcher.ui.ScrollEffect
import com.supernova.launcher.ui.StatusBarIcons
import com.supernova.launcher.ui.SearchBarConfig
import com.supernova.launcher.ui.drawerSideDp
import com.supernova.launcher.ui.labelShadowed
import com.supernova.launcher.ui.theme.ColorSpec
import com.supernova.launcher.ui.theme.PaletteRole
import com.supernova.launcher.ui.theme.PaletteSourceMode
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.SurfaceId
import com.supernova.launcher.ui.theme.SurfaceStyle
import com.supernova.launcher.ui.theme.ThemeMode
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
        "popup_menu_style_config" to "false:false:24:-1:262914",
        "desktop_width_margin" to "NONE",
        "desktop_scroll_indicator" to "LINE",
        "searchbar_placement" to "NONE",
        "immersive_drawer_search" to "false",
        "drawer_searchbar_position" to "NONE",
        "drawer_tabbar_position" to "BOTTOM",
        "drawer_animation" to "FADE",
        "drawer_scroll_effect" to "WIPE",
        "drawer_predictive_apps" to "false",
        "drawer_work_tab" to "false",
        "drawer_search_keyboard_incognito" to "false",
        "drawer_pull_to_search" to "true",
        "drawer_user_reset" to "false",
        "drawer_infinite_scroll" to "true",
        "desktop_indicator_drawerdock_swipe" to "true",
        "drawer_swipe_haptic" to "false",
        "home_button_intent" to
            "Search\$#Intent;action=a.ACTION;component=a.a/.Handler;S.LAUNCHER_ACTION=APP_SEARCH;end",
        "home_button_action_default_page_only" to "false",
        "appsearch_default_tab" to "RECENT",
        "drawer_search_window_radius" to "16",
        "folder_icon_config" to "DEFAULT:RADIAL_5:true:#40302:255:true:false",
        "adaptive_icon_reshape" to "OFF",
        "icon_normalization" to "false",
        "night_mode" to "AUTO",
        "night_mode_auto_folder" to "true",
        "night_mode_bg_color" to "-13619152"
    )

    private fun convert(rows: List<Row>, vararg changed: Pair<String, String>) = LayoutConverter.convert(
        BackupLayouts.layout(BackupContents(tables = mapOf("favorites" to rows), prefs = prefs + changed))!!,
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
    fun dockPagesThatLauncherShowsComeOver() {
        val result = convert(
            listOf(
                row(1, 0, -101, "screen" to 0L, "cellX" to 3.0, "intent" to app("c.c/.C")),
                row(2, 0, -101, "screen" to 1L, "cellX" to 2.0, "intent" to app("e.e/.E")),
                row(3, 0, -101, "screen" to 2L, "cellX" to 0.0, "intent" to app("f.f/.F"))
            ),
            "dock_pages_count" to "2"
        )
        assertEquals(mapOf("c.c" to 3, "e.e" to 6), result.items.associate { it.packageName to it.rank })
        assertEquals(2, result.prefs.dockPages)
    }

    @Test
    fun foldersKeepTheirTapSwipesAndIcon() {
        val result = convert(
            listOf(
                // Opens on a swipe, drawn as its first item.
                row(
                    10, 2, -100, "screen" to 3L, "cellX" to 0.0, "cellY" to 0.0, "title" to "Cover",
                    "novaFlags" to 6L, "flingUpIntent" to action("FIRST_ITEM_IN_FOLDER"),
                    "flingDownIntent" to "ECOVACS\$${app("x.x/.X")}"
                ),
                row(11, 0, 10, "rank" to 0L, "intent" to app("a.a/.A")),
                // Cached drawing only: the grid shows; a swipe up opens the first item.
                row(
                    20, 2, -100, "screen" to 3L, "cellX" to 1.0, "cellY" to 0.0, "title" to "Grid",
                    "novaFlags" to 2L, "icon" to byteArrayOf(1), "flingUpIntent" to action("FIRST_ITEM_IN_FOLDER")
                ),
                row(21, 0, 20, "rank" to 0L, "intent" to app("b.b/.B")),
                // An icon the user picked, opening on a swipe.
                row(
                    30, 2, -100, "screen" to 3L, "cellX" to 2.0, "cellY" to 0.0, "novaFlags" to 7L,
                    "icon" to byteArrayOf(1)
                ),
                row(31, 0, 30, "rank" to 0L, "intent" to app("c.c/.C")),
                // Opens on a tap whatever its options say.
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
        assertTrue(picked.swipeToOpen)
        assertFalse(folders.getValue("Remotes").swipeToOpen)
    }

    @Test
    fun aWidgetsPaddingTurnedOffComesOver() {
        val widget = "appWidgetProvider" to "com.w/com.w.P"
        val result = convert(
            listOf(
                row(10, 4, -100, "screen" to 3L, "cellX" to 0.0, "cellY" to 0.0, "novaFlags" to 1L, widget),
                row(11, 4, -100, "screen" to 3L, "cellX" to 0.0, "cellY" to 1.0, widget)
            )
        )
        assertEquals(listOf(0, null), result.items.sortedBy { it.cellY }.map { it.widgetPadding })
    }

    @Test
    fun theDrawerStylesComeOver() {
        fun style(stored: String) = NovaLook.applied(mapOf("drawer_style" to stored), LauncherPrefs()).drawerStyle
        assertEquals(DrawerStyle.PAGED_GRID, style("HORIZONTAL_PAGINATED"))
        assertEquals(DrawerStyle.VERTICAL_LIST, style("VERTICAL_LIST"))
        assertEquals(DrawerStyle.VERTICAL_GRID, style("VERTICAL"))
    }

    @Test
    fun launchRotationAndWallpaperScrollingComeOver() {
        fun applied(vararg pairs: Pair<String, String>) = NovaLook.applied(mapOf(*pairs), LauncherPrefs())
        assertEquals(LaunchAnimation.SYSTEM, applied("activity_animation" to "SYSTEM").launchAnimation)
        assertEquals(LaunchAnimation.ADAPTIVE_ICON, applied("activity_animation" to "PSEUDO_PIE").launchAnimation)
        assertEquals(LaunchAnimation.REVEAL, applied("activity_animation" to "MARSHMALLOW").launchAnimation)
        assertEquals(LaunchAnimation.ZOOM, applied("activity_animation" to "JELLYBEAN").launchAnimation)
        assertEquals(LaunchAnimation.BLINK, applied("activity_animation" to "ICS").launchAnimation)
        assertEquals(LaunchAnimation.SLIDE_LEFT, applied("activity_animation" to "SLIDE").launchAnimation)
        assertEquals("AUTO_ROTATE", applied("screen_orientation" to "UNSPECIFIED").homeOrientation)
        assertEquals("DEFAULT", applied("screen_orientation" to "NOSENSOR").homeOrientation)
        assertEquals("LANDSCAPE", applied("screen_orientation" to "LANDSCAPE").homeOrientation)
        assertEquals("REVERSE", applied("wallpaper_scrolling" to "REVERSE").wallpaperScrollMode)
        assertEquals("OFF", applied("wallpaper_scrolling" to "DISABLED").wallpaperScrollMode)
    }

    @Test
    fun theDockComesOver() {
        fun applied(vararg pairs: Pair<String, String>) = NovaLook.applied(mapOf(*pairs), LauncherPrefs())
        val on = "true:{{0:ROUND}:{0:ROUND}:{0:ROUND}:{0:ROUND}:true:{0.0:0.0:0.0:0.0:0.0:0.0:0.0:0.0}}:8:true"
        val corners = "{0:ROUND}:{0:ROUND}:{0:ROUND}:false:{0.0:0.0:0.0:0.0:0.0:0.0:0.0:0.0}"
        val rounded = "true:{{2:SQUIRCLE}:$corners}:0:false"
        val off = "false:{{0:ROUND}:{0:ROUND}:{0:ROUND}:{0:ROUND}:true:{0.0:0.0:0.0:0.0:0.0:0.0:0.0:0.0}}:0:false"
        applied("dock_background" to on).let {
            assertEquals(DockBgStyle.ON, it.dockBgStyle)
            assertEquals(CustomShapeSpec.SQUARE, CustomShapeSpec.decode(it.dockBgCorners))
            assertTrue(it.dockBgPadding)
            assertTrue(it.dockBgBehindNav)
        }
        applied("dock_background" to rounded).let {
            assertEquals(DockBgStyle.ON, it.dockBgStyle)
            assertEquals(
                CustomShapeSpec(listOf(2, 0, 0, 0), listOf("SQUIRCLE", "ROUND", "ROUND", "ROUND")),
                CustomShapeSpec.decode(it.dockBgCorners)
            )
            assertFalse(it.dockBgPadding)
            assertFalse(it.dockBgBehindNav)
        }
        assertEquals(DockBgStyle.NONE, applied("dock_background" to off).dockBgStyle)
        val floats = "{0.0:0.0:0.0:0.0:0.0:0.0:0.0:0.0}"
        val shaped = "true:{{50:CROP}:{100:SQUIRCLE}:{25:ROUND}:{0:ROUND}:false:$floats}:0:false"
        assertEquals(
            CustomShapeSpec(listOf(50, 100, 25, 0), listOf("CUT", "SQUIRCLE", "ROUND", "ROUND")),
            CustomShapeSpec.decode(applied("dock_background" to shaped).dockBgCorners)
        )
        val flags = applied(
            "dock_pages_count" to "3", "dock_infinite_scroll" to "true", "dock_overlay" to "true",
            "dock_autoclose" to "true", "dock_remember_position" to "true"
        )
        assertEquals(3, flags.dockPages)
        assertTrue(flags.dockInfiniteScroll)
        assertTrue(flags.dockOverlay)
        assertTrue(flags.dockAutoClose)
        assertTrue(flags.dockRememberPosition)
    }

    @Test
    fun aFolderIconKeepsItsLayoutAndShape() {
        val app = listOf(row(1, 0, -100, "screen" to 3L, "intent" to app("a.a/.A")))
        fun icon(config: String) = convert(app, "folder_icon_config" to config).prefs
            .let { it.folderPreviewStyle to it.folderIconShape }

        assertEquals(FolderPreviewStyle.RADIAL to "CIRCLE", icon("DEFAULT:RADIAL_5:true:#40302:255:true:false"))
        assertEquals(FolderPreviewStyle.GRID_3X3 to "HEXAGON", icon("HEXAGON:GRID_9:true:#40302:255:true:false"))
        assertEquals(FolderPreviewStyle.LINE to "PLATFORM", icon("FOLDER_PLATFORM:LINE:true:#40302:255:true:false"))
    }

    @Test
    fun lookComesOver() {
        val prefs = convert(listOf(row(1, 0, -100, "screen" to 3L, "intent" to app("a.a/.A")))).prefs
        assertEquals(1.3030567f, prefs.iconScale)
        assertEquals(24, prefs.popupCornerRadius)
        assertEquals(PopupMenuStyle.PILLS, prefs.popupStyle)
        assertFalse(prefs.popupGroupShortcuts)
        assertEquals(13, prefs.labelSize)
        assertTrue(prefs.labelShadow)
        assertFalse(prefs.labelSingleLine)
        assertEquals(LabelFont.CONDENSED, prefs.labelFont)
        assertEquals("", prefs.labelColor)
        assertTrue(prefs.dockLabels)
        assertTrue(prefs.dockMatchDesktop)
        assertTrue(prefs.drawerMatchDesktop)
        assertEquals(8, prefs.drawerSideDp())
        assertTrue(prefs.drawerEvenRows)
        assertFalse(prefs.drawerAutoKeyboard)
        assertTrue(prefs.folderMatchDesktop)
        val labels = LabelConfig.decode(prefs.labelConfig)
        assertEquals(true, labels.dock.singleLine)
        assertFalse(labelShadowed(LabelContext.DRAWER, prefs))
        assertNull(labels.drawer.size)
        assertEquals(0, prefs.desktopPaddingH)
        assertEquals(0, prefs.desktopPaddingV)
        assertFalse(prefs.iconSwipeIndicator)
        assertEquals(IndicatorStyle.LINE, prefs.pageIndicatorStyle)
        assertFalse(prefs.folderShowName)
        assertEquals(FolderScroll.VERTICAL, prefs.folderScroll)
        assertEquals(0, prefs.folderColumns)
        assertEquals(List(4) { 48f }, StyleConfig.decode(prefs.styleConfig).styleFor(SurfaceId.FOLDER).cornerRadii)
        assertEquals("NONE", SearchBarConfig.decode(prefs.searchBarConfig).desktop.placement)
        assertEquals(SearchWindowMode.WINDOW, prefs.searchWindowMode)
        val drawerBar = SearchBarConfig.decode(prefs.searchBarConfig).drawer
        assertEquals(DrawerBarPlacement.HIDDEN, DrawerBarPlacement.fromConfig(drawerBar))
        assertEquals(DrawerTabBar.BOTTOM, prefs.drawerTabBar)
        assertEquals(DrawerTransition.FADE, prefs.drawerTransition)
        assertEquals(ScrollEffect.WIPE, prefs.drawerPageEffect)
        assertFalse(prefs.drawerFrequentRow)
        assertFalse(prefs.drawerWorkTab)
        assertFalse(prefs.searchPrivateKeyboard)
        assertTrue(prefs.drawerPullToSearch)
        assertTrue(prefs.drawerRememberPosition)
        assertTrue(prefs.drawerInfiniteScroll)
        assertTrue(prefs.drawerSwipeIndicator)
        assertFalse(prefs.drawerSwipeHaptic)
        assertEquals("OPEN_SEARCH", prefs.homeButtonAction)
        assertFalse(prefs.homeButtonOnMainPage)
        assertEquals(SearchWindowTab.RECENT, prefs.searchWindowTab)
        assertEquals(
            List(4) { 16f },
            StyleConfig.decode(prefs.styleConfig).styleFor(SurfaceId.SEARCH_WINDOW).cornerRadii
        )
        assertEquals(FolderPreviewStyle.RADIAL, prefs.folderPreviewStyle)
        assertTrue(prefs.folderMatchWindowColor)
        assertEquals(ThemeMode.AUTO, prefs.themeMode)
        assertEquals("OFF", prefs.reshapeLegacy)
        assertFalse(prefs.iconNormalization)
    }

    @Test
    fun pageIndicatorKeepsItsShape() {
        fun shape(raw: String) =
            NovaLook.applied(mapOf("desktop_scroll_indicator" to raw), LauncherPrefs()).pageIndicatorStyle
        assertEquals(IndicatorStyle.NONE, shape("NONE"))
        assertEquals(IndicatorStyle.DOTS, shape("DOT"))
        assertEquals(IndicatorStyle.CIRCLE, shape("CIRCLE"))
        assertEquals(IndicatorStyle.LINE, shape("LINE"))
    }

    private fun popup(config: String) =
        NovaLook.applied(mapOf("popup_menu_style_config" to config), LauncherPrefs())

    @Test
    fun popupMenuWithItsCardIsOneSlabAndWithoutItBubbles() {
        assertEquals(PopupMenuStyle.BLOCK, popup("true:false:8:-1:262914").popupStyle)
        assertEquals(PopupMenuStyle.PILLS, popup("false:false:8:-1:262914").popupStyle)
        assertEquals(PopupMenuStyle.PILLS, NovaLook.applied(emptyMap(), LauncherPrefs()).popupStyle)
    }

    @Test
    fun popupMenuGroupingAndRadiusComeOver() {
        val grouped = popup("true:true:12:-1:262914")
        assertTrue(grouped.popupGroupShortcuts)
        assertEquals(12, grouped.popupCornerRadius)
    }

    private fun colours(vararg more: Pair<String, String>) =
        NovaColors.applied(mapOf(*more), LauncherPrefs())

    // Slots 2 (drawer) and 4 (folders) of a list; the others are empty.
    private fun scheme(drawer: String, folders: String) = "::$drawer::$folders"

    @Test
    fun modeFollowsTheBackup() {
        mapOf(
            "DEFAULT" to ThemeMode.SYSTEM, "NEVER" to ThemeMode.LIGHT, "ALWAYS" to ThemeMode.DARK,
            "AUTO" to ThemeMode.AUTO
        ).forEach { (name, mode) -> assertEquals(mode, colours("night_mode" to name).themeMode) }
        val schedule = colours("night_mode" to "CUSTOM")
        assertEquals(ThemeMode.SCHEDULE, schedule.themeMode)
        assertEquals(1320, schedule.themeScheduleStart)
        assertEquals(360, schedule.themeScheduleEnd)
        val set = colours(
            "night_mode" to "CUSTOM", "night_mode_custom_sunrise" to "421", "night_mode_custom_sunset" to "1382"
        )
        assertEquals(1382, set.themeScheduleStart)
        assertEquals(421, set.themeScheduleEnd)
    }

    @Test
    fun paletteSourceFollowsTheBackup() {
        assertEquals(PaletteSourceMode.SYSTEM, colours().paletteSource)
        assertEquals(PaletteSourceMode.WALLPAPER, colours("color_palette_mode" to "1").paletteSource)
        val custom = colours("color_palette_mode" to "-1638277")
        assertEquals(PaletteSourceMode.CUSTOM, custom.paletteSource)
        assertEquals("#E7007B", custom.paletteSeed)
    }

    @Test
    fun surfacesWearTheirDayAndNightColours() {
        // Folders: tile 2 by day, 0xFF303030 by night; drawer: a tile at alpha 0xDC, then a fixed colour.
        val tileTwo = "{0:72057598316118018:288230376151711744:360287974481872166:360287974481872166:40:20}"
        val grey = "{0:4281348144:288230376151711744:360287974481872166:360287974481872166:40:20}"
        val dim = "{0:72057597728915461:4283650899:72057598316118042:72057598316118042:41:20}"
        val fixed = "{0:360287974481872166:288230376151711744:360287974481872166:360287974481872166:40:20}"
        val config = StyleConfig.decode(
            colours("color_scheme_day" to scheme(dim, tileTwo), "color_scheme_night" to scheme(fixed, grey)).styleConfig
        )
        val folderDay = config.styleFor(SurfaceId.FOLDER)
        assertEquals(ColorSpec(PaletteRole.PRIMARY, 90), folderDay.surface)
        assertEquals(1f, folderDay.alpha)
        assertEquals(ColorSpec(fixed = "#FFD64526"), folderDay.accent)
        assertEquals(ColorSpec(), folderDay.text)
        assertEquals(40, folderDay.minContrast)
        assertEquals(ColorSpec(fixed = "#FF303030"), config.styleFor(SurfaceId.FOLDER, night = true).surface)
        val drawerDay = config.styleFor(SurfaceId.DRAWER)
        assertEquals(ColorSpec(PaletteRole.PRIMARY, 60), drawerDay.surface)
        assertEquals(0xDC / 255f, drawerDay.alpha)
        assertEquals(ColorSpec(fixed = "#FFD64526"), config.styleFor(SurfaceId.DRAWER, night = true).surface)
        assertEquals(ColorSpec(PaletteRole.TERTIARY, 90), drawerDay.accent)
    }

    @Test
    fun folderColoursLeaveItsCornersAlone() {
        val corners = StyleConfig.EMPTY.with(SurfaceId.FOLDER, SurfaceStyle(cornerRadii = List(4) { 48f }))
        val folder = "{0:0:360287974484606975:72057598316118023:72057598316118023:40:20}"
        val out = NovaColors.applied(
            mapOf("color_scheme_day" to scheme("", folder)),
            LauncherPrefs(styleConfig = corners.encode())
        )
        val style = StyleConfig.decode(out.styleConfig).styleFor(SurfaceId.FOLDER)
        assertEquals(List(4) { 48f }, style.cornerRadii)
        assertEquals(ColorSpec(PaletteRole.PRIMARY, 40), style.accent)
    }

    @Test
    fun homeScreenKeepsItsAccentOnly() {
        // Slot 1: a white fixed text, a palette tile 7 accent.
        val home = "{0:0:360287974484606975:72057598316118023:72057598316118023:40:20}"
        val config = StyleConfig.decode(colours("color_scheme_day" to ":$home").styleConfig)
        assertEquals(SurfaceStyle(accent = ColorSpec(PaletteRole.PRIMARY, 40)), config.styleFor(SurfaceId.HOME))
    }

    @Test
    fun homeScreenMarginsAreNamedStepsInDp() {
        fun applied(vararg pairs: Pair<String, String>) = NovaLook.applied(mapOf(*pairs), LauncherPrefs())
        val prefs = applied("desktop_width_margin" to "LARGE", "desktop_height_margin" to "XMEDIUM")
        assertEquals(16, prefs.desktopPaddingH)
        assertEquals(12, prefs.desktopPaddingV)
        assertEquals(24, applied("desktop_width_margin" to "XLARGE").desktopPaddingH)
        assertEquals(0, applied().desktopPaddingV)
        assertEquals(16, applied("dock_width_margin" to "LARGE").dockPaddingH)
        assertEquals(0, applied("dock_width_margin" to "AUTO").dockPaddingH)
        assertEquals(8, applied().dockPaddingV)
        assertEquals(0, applied("dock_height_margin" to "NONE").dockPaddingV)
        assertEquals(24, applied("dock_height_margin" to "XLARGE").dockPaddingV)
    }

    @Test
    fun theLockAndNewAppsSwitchesAreRead() {
        fun applied(vararg pairs: Pair<String, String>) = NovaLook.applied(mapOf(*pairs), LauncherPrefs())
        val on = applied("desktop_lock" to "true", "auto_add_shortcuts" to "true")
        assertTrue(on.desktopLocked)
        assertTrue(on.autoAddApps)
        val off = applied()
        assertFalse(off.desktopLocked)
        assertFalse(off.autoAddApps)
    }

    @Test
    fun statusBarIconsFollowTheWallpaperUnlessForced() {
        fun applied(vararg pairs: Pair<String, String>) = NovaLook.applied(mapOf(*pairs), LauncherPrefs())
        assertEquals(StatusBarIcons.WALLPAPER, applied("notification_bar_dark_icons" to "AUTO").darkStatusIcons)
        assertEquals(StatusBarIcons.LIGHT, applied("notification_bar_dark_icons" to "ON").darkStatusIcons)
        assertEquals(StatusBarIcons.DARK, applied("notification_bar_dark_icons" to "OFF").darkStatusIcons)
        assertEquals(StatusBarIcons.WALLPAPER, applied().darkStatusIcons)
    }
}
