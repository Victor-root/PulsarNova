package com.supernova.launcher.tv

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.supernova.launcher.R
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

// The TV home's settings, favourites, hidden apps and when each app was last
// opened from it. Each value is Compose state, written through on change.
@Suppress("TooManyFunctions")
internal class TvStore private constructor(context: Context) {

    enum class TileSize(val widthDp: Int) { EXTRA_SMALL(124), SMALL(144), MEDIUM(176), LARGE(208) }
    enum class Background { APP, PLAIN }
    enum class Style { RAIL, CLASSIC }
    enum class Logo(@param:DrawableRes val drawable: Int) {
        PULSAR(R.drawable.ic_onboarding_logo), ANDROID(R.drawable.ic_tv_logo_android), HOME(R.drawable.ic_tv_logo_home)
    }
    enum class OptionsKey { MENU, INFO, HIDE, SEARCH, SETTINGS, ANDROID_SETTINGS }
    enum class OkHold { MENU, MOVE, INFO }
    enum class Corner { TOP_RIGHT, TOP_LEFT, BOTTOM_RIGHT, BOTTOM_LEFT }
    enum class Section(@param:StringRes val title: Int) {
        FAVOURITES(R.string.tv_row_favourites),
        RECENT(R.string.tv_row_recent),
        ALL(R.string.tv_row_all),
        // What the apps' "watch next" lists hold: what was started, then what comes next.
        RESUME(R.string.tv_row_resume),
        CONTINUE(R.string.tv_row_continue)
    }

    private val prefs = context.getSharedPreferences("tv_home", Context.MODE_PRIVATE)
    private val openedPrefs = context.getSharedPreferences("tv_home_opened", Context.MODE_PRIVATE)

    // The welcome shows once, on a fresh install. An install that already
    // had settings has been through what it needs.
    init {
        if (!prefs.contains(WELCOME_DONE)) prefs.edit { putBoolean(WELCOME_DONE, prefs.all.isNotEmpty()) }
    }
    var welcomeDone by stored(prefs.getBoolean(WELCOME_DONE, true)) { putBoolean(WELCOME_DONE, it) }

    var tileSize by stored(enumAt(TILE, TileSize.EXTRA_SMALL)) { putInt(TILE, it.ordinal) }
    var background by stored(enumAt(BACKGROUND, Background.APP)) { putInt(BACKGROUND, it.ordinal) }
    var clock by stored(prefs.getBoolean(CLOCK, true)) { putBoolean(CLOCK, it) }
    // Posters that are web addresses are fetched only when the user allows it.
    var webImages by stored(prefs.getBoolean(WEB_IMAGES, false)) { putBoolean(WEB_IMAGES, it) }
    // Whether the version and the last opening show under an app's name.
    // The fine grain over the home that hides the bands of its gradients.
    var grain by stored(prefs.getBoolean(GRAIN, true)) { putBoolean(GRAIN, it) }
    var halos by stored(prefs.getBoolean(HALOS, true)) { putBoolean(HALOS, it) }
    var appDetails by stored(prefs.getBoolean(APP_DETAILS, true)) { putBoolean(APP_DETAILS, it) }
    // Whether the home keeps nothing on hand while an app has the screen.
    var saveMemory by stored(prefs.getBoolean(SAVE_MEMORY, shortOfMemory(context))) { putBoolean(SAVE_MEMORY, it) }
    var logo by stored(enumAt(LOGO, Logo.PULSAR)) { putInt(LOGO, it.ordinal) }
    var dateFull by stored(prefs.getBoolean(DATE_FULL, false)) { putBoolean(DATE_FULL, it) }
    var style by stored(enumAt(STYLE, Style.RAIL)) { putInt(STYLE, it.ordinal) }
    var optionsKey by stored(enumAt(OPTIONS, OptionsKey.MENU)) { putInt(OPTIONS, it.ordinal) }
    var okHold by stored(enumAt(OK_HOLD, OkHold.MENU)) { putInt(OK_HOLD, it.ordinal) }
    // The way that made this the home (TvSetup), null when never noted.
    var homeMethod by stored(prefs.getString(HOME_METHOD, null)) { putString(HOME_METHOD, it) }
    // Two presses of Home open the apps used last.
    var recents by stored(prefs.getBoolean(RECENTS, false)) { putBoolean(RECENTS, it) }
    // The bell at the top of the home, and the notifications that pop up over
    // whatever is on screen.
    var bell by stored(prefs.getBoolean(BELL, true)) { putBoolean(BELL, it) }
    var popups by stored(prefs.getBoolean(POPUPS, false)) { putBoolean(POPUPS, it) }
    var popupCorner by stored(enumAt(POPUP_CORNER, Corner.TOP_RIGHT)) { putInt(POPUP_CORNER, it.ordinal) }
    // The apps kept from popping up, and every app seen posting something.
    var popupsMuted by stored(prefs.getStringSet(POPUPS_MUTED, emptySet())!!.toSet()) { putStringSet(POPUPS_MUTED, it) }
    var noticeApps by stored(prefs.getStringSet(NOTICE_APPS, emptySet())!!.toSet()) { putStringSet(NOTICE_APPS, it) }
        private set
    var sections by mutableStateOf(
        Section.entries.filter { prefs.getBoolean(SECTION + it.name, true) }.toSet()
    )
        private set
    var hidden by mutableStateOf(prefs.getStringSet(HIDDEN, emptySet())!!.toSet())
        private set
    var favourites by mutableStateOf(
        prefs.getString(FAVOURITES, "")!!.split(',').filter { it.isNotEmpty() }
    )
        private set
    // The apps' rows the user turned on or off; the others follow the app.
    var channelsShown by mutableStateOf(prefs.getStringSet(CHANNELS_SHOWN, emptySet())!!.toSet())
        private set
    // The order the user gave the apps' rows; the others follow.
    var channelOrder by mutableStateOf(prefs.getString(CHANNEL_ORDER, "")!!.split(',').filter { it.isNotEmpty() })
        private set
    var channelsHidden by mutableStateOf(prefs.getStringSet(CHANNELS_HIDDEN, emptySet())!!.toSet())
        private set
    val opened = mutableStateMapOf<String, Long>().apply {
        openedPrefs.all.forEach { (pkg, time) -> if (time is Long) put(pkg, time) }
    }

    private inline fun <reified E : Enum<E>> enumAt(key: String, default: E): E =
        enumValues<E>().getOrNull(prefs.getInt(key, default.ordinal)) ?: default

    // A setting read once, then kept as Compose state and written through.
    private fun <T> stored(initial: T, save: SharedPreferences.Editor.(T) -> Unit) =
        object : ReadWriteProperty<Any?, T> {
            private val state = mutableStateOf(initial)
            override fun getValue(thisRef: Any?, property: KProperty<*>): T = state.value
            override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
                state.value = value
                prefs.edit { save(value) }
            }
        }

    // False when it would leave the home with no row of apps at all.
    fun setSection(section: Section, shown: Boolean): Boolean {
        val next = if (shown) sections + section else sections - section
        if ((next - Section.RESUME - Section.CONTINUE).isEmpty()) return false
        sections = next
        prefs.edit { putBoolean(SECTION + section.name, shown) }
        return true
    }

    fun showChannel(key: String, shown: Boolean) {
        channelsShown = if (shown) channelsShown + key else channelsShown - key
        channelsHidden = if (shown) channelsHidden - key else channelsHidden + key
        prefs.edit {
            putStringSet(CHANNELS_SHOWN, channelsShown)
            putStringSet(CHANNELS_HIDDEN, channelsHidden)
        }
    }

    fun saveChannelOrder(keys: List<String>) {
        channelOrder = keys
        prefs.edit { putString(CHANNEL_ORDER, keys.joinToString(",")) }
    }

    fun hide(pkg: String) {
        hidden = hidden + pkg
        prefs.edit { putStringSet(HIDDEN, hidden) }
    }

    fun showAll() {
        hidden = emptySet()
        prefs.edit { putStringSet(HIDDEN, hidden) }
    }

    fun toggleFavourite(pkg: String) {
        saveFavourites(if (pkg in favourites) favourites - pkg else favourites + pkg)
    }

    // Whether the favourites were ever set, be it to none.
    val favouritesSet get() = prefs.contains(FAVOURITES)

    fun saveFavourites(list: List<String>) {
        favourites = list
        prefs.edit { putString(FAVOURITES, list.joinToString(",")) }
    }

    fun rememberNoticeApps(packages: List<String>) {
        if (!noticeApps.containsAll(packages)) noticeApps = noticeApps + packages
    }

    // The app last opened from here, while nothing else was since.
    var away: String? = null

    fun markOpened(pkg: String, time: Long) {
        away = pkg
        opened[pkg] = time
        openedPrefs.edit { putLong(pkg, time) }
    }

    // An uninstalled app leaves no trace behind.
    fun forget(pkg: String) {
        if (pkg in favourites) saveFavourites(favourites - pkg)
        if (pkg in hidden) {
            hidden = hidden - pkg
            prefs.edit { putStringSet(HIDDEN, hidden) }
        }
        if (pkg in popupsMuted) popupsMuted = popupsMuted - pkg
        if (pkg in noticeApps) noticeApps = noticeApps - pkg
        if (opened.remove(pkg) != null) openedPrefs.edit { remove(pkg) }
    }

    companion object {
        @Volatile
        private var shared: TvStore? = null

        // One for the process: the home and the notification listener both
        // read it.
        fun of(context: Context): TvStore = shared ?: synchronized(this) {
            shared ?: TvStore(context.applicationContext).also { shared = it }
        }

        // Many cheap boxes do not say they are short of memory: their size does.
        private const val LITTLE_MEMORY = 1_500_000_000L

        private fun shortOfMemory(context: Context): Boolean {
            val manager = context.getSystemService(ActivityManager::class.java)
            val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
            return manager.isLowRamDevice || memory.totalMem < LITTLE_MEMORY
        }

        private const val TILE = "tile_size"
        private const val BACKGROUND = "background"
        private const val CLOCK = "clock"
        private const val WEB_IMAGES = "web_images"
        private const val APP_DETAILS = "app_details"
        private const val HALOS = "halos"
        private const val SAVE_MEMORY = "save_memory"
        private const val GRAIN = "grain"
        private const val WELCOME_DONE = "welcome_done"
        private const val LOGO = "logo"
        private const val DATE_FULL = "date_full"
        private const val STYLE = "style"
        private const val OPTIONS = "options_key"
        private const val OK_HOLD = "ok_hold"
        private const val SECTION = "section_"
        private const val HIDDEN = "hidden"
        private const val FAVOURITES = "favourites"
        private const val CHANNEL_ORDER = "channel_order"
        private const val CHANNELS_SHOWN = "channels_shown"
        private const val CHANNELS_HIDDEN = "channels_hidden"
        private const val BELL = "bell"
        private const val POPUPS = "popups"
        private const val RECENTS = "recents"
        private const val HOME_METHOD = "home_method"
        private const val POPUP_CORNER = "popup_corner"
        private const val POPUPS_MUTED = "popups_muted"
        private const val NOTICE_APPS = "notice_apps"
    }
}
