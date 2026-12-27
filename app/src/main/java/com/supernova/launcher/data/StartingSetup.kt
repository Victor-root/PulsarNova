package com.supernova.launcher.data

import com.supernova.launcher.gesture.Gesture
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.gesture.GestureBinding
import com.supernova.launcher.gesture.GestureDefaults
import com.supernova.launcher.ui.DesktopSearchBarConfig
import com.supernova.launcher.ui.DrawerSearchBarConfig
import com.supernova.launcher.ui.DrawerTabStyle
import com.supernova.launcher.ui.FolderPreviewStyle
import com.supernova.launcher.ui.FolderScroll
import com.supernova.launcher.ui.LabelConfig
import com.supernova.launcher.ui.LabelOverride
import com.supernova.launcher.ui.LaunchAnimation
import com.supernova.launcher.ui.PopupMenuStyle
import com.supernova.launcher.ui.ScrollEffect
import com.supernova.launcher.ui.SearchBarChip
import com.supernova.launcher.ui.SearchBarConfig
import com.supernova.launcher.ui.SearchBarPlacement
import com.supernova.launcher.ui.theme.AccentColor
import com.supernova.launcher.ui.theme.ColorSpec
import com.supernova.launcher.ui.theme.PaletteRole
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.SurfaceId
import com.supernova.launcher.ui.theme.SurfaceStyle

// The settings a fresh install starts with, and Reset to default returns to.
// They are written into the store, not made the defaults of LauncherPrefs:
// those say what a setting left out of an older store or backup means.
object StartingSetup {

    fun of(profile: DeviceProfile): LauncherPrefs {
        val prefs = search(look(home(profile.applyTo(LauncherPrefs()))))
        return if (profile == DeviceProfile.PHONE) phone(prefs) else prefs
    }

    // What another launcher's backup is laid over on a home screen still
    // being set up: what it leaves unsaid is not this launcher's own look.
    fun beforeImport(profile: DeviceProfile): LauncherPrefs = profile.applyTo(LauncherPrefs()).copy(
        searchBarConfig = SearchBarConfig(DesktopSearchBarConfig.FRESH, DrawerSearchBarConfig.FRESH).encode()
    )

    // The sizes that suit a phone's screen; a tablet keeps its profile's.
    private fun phone(prefs: LauncherPrefs): LauncherPrefs = prefs.copy(
        dockCount = 4,
        iconScale = 1.3f,
        folderIconScale = 0.7f,
        drawerRows = 7,
        drawerRowsLand = 4
    )

    private fun home(prefs: LauncherPrefs): LauncherPrefs = prefs.copy(
        subgrid = false,
        removeEmptyPages = true,
        widgetPadding = 0,
        dockLabels = true,
        dockPaddingV = 0,
        dockBgOpacity = 0.3f,
        badges = true,
        badgeStyle = "DOTS",
        badgeOutline = false,
        homeReturnToDefaultPage = true,
        longPressDelayMs = 200,
        launchAnimation = LaunchAnimation.SYSTEM,
        feedEnabled = false,
        feedEdgeSwipe = true,
        feedBarButtons = "DATE,SETTINGS",
        gestureBindings = setOf(
            GestureDefaults.encode(Gesture.TWO_FINGER_SWIPE_DOWN, GestureBinding(GestureAction.OPEN_DRAWER))
        )
    )

    private fun look(prefs: LauncherPrefs): LauncherPrefs = prefs.copy(
        accentColor = AccentColor.RED,
        styleConfig = StyleConfig(day, night).encode(),
        reshapeLegacy = "OFF",
        labelSingleLine = false,
        labelConfig = LabelConfig(
            dock = LabelOverride(singleLine = true),
            drawer = LabelOverride(shadow = false),
            folder = LabelOverride(shadow = false)
        ).encode(),
        folderPreviewStyle = FolderPreviewStyle.RADIAL,
        folderMatchDesktop = true,
        folderShowName = false,
        folderScroll = FolderScroll.VERTICAL,
        folderIconShape = "",
        popupStyle = PopupMenuStyle.BLOCK,
        popupCardBg = true,
        popupCornerRadius = 24
    )

    private fun search(prefs: LauncherPrefs): LauncherPrefs = prefs.copy(
        drawerPageEffect = ScrollEffect.WIPE,
        drawerTabStyle = DrawerTabStyle.CLASSIC,
        drawerFrequentRow = false,
        drawerFrequentShortcuts = false,
        drawerWorkTab = false,
        drawerPaddingH = 8,
        drawerActionButtons = "PLAY_STORE",
        smartFolders = false,
        searchWindowMode = SearchWindowMode.WINDOW,
        searchCards = false,
        searchCalculator = false,
        searchPrivateKeyboard = false,
        // No bar on the home screen until one is placed.
        searchBarConfig = SearchBarConfig(
            desktop = DesktopSearchBarConfig.FRESH.copy(
                placement = SearchBarPlacement.NONE.name, chips = listOf(SearchBarChip.VOICE.name)
            ),
            drawer = DrawerSearchBarConfig(placement = "HIDDEN")
        ).encode()
    )

    // The setup used to start with the search window as dark by day as by
    // night. One still wearing that plate gets today's; any other stays.
    fun withLightSearchWindow(styleConfig: String): String {
        val styles = StyleConfig.decode(styleConfig)
        val worn = styles.styleFor(SurfaceId.SEARCH_WINDOW)
        if (worn.copy(cornerRadii = null) != plate(INK)) return styleConfig
        return styles.with(SurfaceId.SEARCH_WINDOW, plate(WHITE).copy(cornerRadii = worn.cornerRadii)).encode()
    }

    private const val RED = "#FFD64526"
    private const val INK = "#FF0A0A0A"
    private const val SLATE = "#FF303030"
    private const val WHITE = "#FFFFFFFF"
    private const val MIN_CONTRAST = 40
    private const val LIGHT_TONE = 90
    private const val HOME_TONE = 40
    private const val DRAWER_ALPHA = 0.35f
    private const val DRAWER_FIELD_ALPHA = 0.2f

    private fun plate(surface: ColorSpec, accent: ColorSpec = ColorSpec(fixed = RED), alpha: Float = 1f) =
        SurfaceStyle(surface = surface, accent = accent, alpha = alpha, minContrast = MIN_CONTRAST)

    private fun plate(color: String, alpha: Float = 1f) = plate(ColorSpec(fixed = color), alpha = alpha)

    private val shared: Map<SurfaceId, SurfaceStyle> = ColorSpec(fixed = WHITE).let { white ->
        mapOf(
            SurfaceId.SEARCH_BAR to plate(SLATE),
            SurfaceId.DOCK to plate(ColorSpec(fixed = "#FF3F51B5"), accent = white).copy(text = white),
            SurfaceId.HOME to SurfaceStyle(accent = ColorSpec(PaletteRole.PRIMARY, HOME_TONE))
        )
    }

    private val day: Map<SurfaceId, SurfaceStyle> = shared + mapOf(
        SurfaceId.FOLDER to ColorSpec(PaletteRole.PRIMARY, LIGHT_TONE).let { plate(it, accent = it) },
        SurfaceId.DRAWER to plate("#59000000", DRAWER_ALPHA),
        SurfaceId.DRAWER_SEARCH_BAR to plate("#33FFFFFF", DRAWER_FIELD_ALPHA),
        SurfaceId.POPUP to plate(ColorSpec(fixed = WHITE), accent = ColorSpec()),
        SurfaceId.SEARCH_WINDOW to plate(WHITE)
    )

    private val night: Map<SurfaceId, SurfaceStyle> = shared + mapOf(
        SurfaceId.FOLDER to plate(SLATE),
        SurfaceId.DRAWER to plate(SLATE),
        SurfaceId.DRAWER_SEARCH_BAR to plate(WHITE),
        SurfaceId.POPUP to plate(SLATE),
        SurfaceId.SEARCH_WINDOW to plate(INK)
    )
}
