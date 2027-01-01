package com.supernova.launcher.ui

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.runLogged
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Which surface a label is being drawn on. DESKTOP is the base the global
// label prefs describe; the other contexts can override it per field. The
// search window's tiles are the drawer's, but for their lines.
enum class LabelContext(val onWallpaper: Boolean) {
    DESKTOP(true), DOCK(true), DRAWER(false), FOLDER(false), SEARCH(false)
}

// One context's overrides. Every null field inherits the desktop value, so an
// all-null override renders exactly like before this pref existed.
@Serializable
data class LabelOverride(
    // Label size in sp (9..18); null inherits labelSize.
    val size: Int? = null,
    // LabelFont name; null inherits labelFont.
    val font: String? = null,
    val shadow: Boolean? = null,
    val singleLine: Boolean? = null,
    // From setups saved while a page had a switch over its own label
    // options: values kept while it was off, which draw nothing.
    val off: Boolean = false
) {
    // No values kept, whether or not they are in use.
    fun isEmpty(): Boolean = size == null && font == null && shadow == null && singleLine == null

    // Whether it changes how labels draw.
    fun active(): Boolean = !off && !isEmpty()
}

// The whole per-context label document behind the labelConfig pref. ""
// decodes to all-inherit.
@Serializable
data class LabelConfig(
    val dock: LabelOverride = LabelOverride(),
    val drawer: LabelOverride = LabelOverride(),
    val folder: LabelOverride = LabelOverride(),
    // The search window's own choice of lines; null follows the drawer.
    val searchSingleLine: Boolean? = null
) {

    // The override labels draw with: an empty one while switched off.
    fun of(context: LabelContext): LabelOverride = stored(context).takeIf { it.active() } ?: EMPTY_OVERRIDE

    private fun stored(context: LabelContext): LabelOverride = when (context) {
        LabelContext.DESKTOP -> EMPTY_OVERRIDE
        LabelContext.DOCK -> dock
        LabelContext.DRAWER -> drawer
        LabelContext.FOLDER -> folder
        LabelContext.SEARCH -> of(LabelContext.DRAWER).let { it.copy(singleLine = searchSingleLine ?: it.singleLine) }
    }

    fun with(context: LabelContext, override: LabelOverride): LabelConfig = when (context) {
        LabelContext.DESKTOP -> this
        LabelContext.DOCK -> copy(dock = override)
        LabelContext.DRAWER -> copy(drawer = override)
        LabelContext.FOLDER -> copy(folder = override)
        LabelContext.SEARCH -> copy(searchSingleLine = override.singleLine)
    }

    fun encode(): String =
        if (listOf(dock, drawer, folder).all { it.isEmpty() } && searchSingleLine == null) {
            ""
        } else {
            json.encodeToString(serializer(), this)
        }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
        }

        val EMPTY = LabelConfig()
        private val EMPTY_OVERRIDE = LabelOverride()

        // Labels decode on every bind, so memoize on the raw string. Binds
        // happen on the main thread only; a stale race would just re-decode.
        private var lastRaw: String? = null
        private var lastDecoded: LabelConfig = EMPTY

        fun decode(raw: String): LabelConfig {
            if (raw.isBlank()) return EMPTY
            if (raw == lastRaw) return lastDecoded
            val decoded = runLogged("read label settings") {
                json.decodeFromString(serializer(), raw)
            }.getOrDefault(EMPTY)
            lastRaw = raw
            lastDecoded = decoded
            return decoded
        }
    }
}

// Whether a surface's labels have a shadow, and whether they keep to one line.
fun labelShadowed(context: LabelContext, prefs: LauncherPrefs): Boolean =
    LabelConfig.decode(prefs.labelConfig).of(context).shadow ?: inheritedShadow(context, prefs)

fun labelSingleLine(context: LabelContext, prefs: LauncherPrefs): Boolean =
    LabelConfig.decode(prefs.labelConfig).of(context).singleLine ?: inheritedSingleLine(context, prefs)

// The home screen's setting is for labels on the wallpaper; the drawer and
// folders, on a colour of their own, have a shadow only when asked.
private fun inheritedShadow(context: LabelContext, prefs: LauncherPrefs): Boolean =
    prefs.labelShadow && context.onWallpaper

// The dock is a row of narrow slots sized to fit however many icons the
// dockCount pref asks for, so a wrapped label there reads as a broken word
// ("Chro" over "me") and doubles the dock's height: it keeps to one line
// unless told otherwise, while every other surface follows the home screen,
// the search window by way of the drawer.
private fun inheritedSingleLine(context: LabelContext, prefs: LauncherPrefs): Boolean = when (context) {
    LabelContext.DOCK -> true
    LabelContext.SEARCH -> labelSingleLine(LabelContext.DRAWER, prefs)
    else -> prefs.labelSingleLine
}

// The label document after one surface's options change. A value set back to
// what the surface would inherit is dropped, so it follows the home screen
// again.
fun labelConfigWith(
    prefs: LauncherPrefs,
    context: LabelContext,
    change: (LabelOverride) -> LabelOverride
): LabelConfig {
    val config = LabelConfig.decode(prefs.labelConfig)
    val changed = change(config.of(context))
    val own = LabelOverride(
        size = changed.size?.takeIf { it != prefs.labelSize },
        font = changed.font?.takeIf { it != prefs.labelFont.name },
        shadow = changed.shadow?.takeIf { it != inheritedShadow(context, prefs) },
        singleLine = changed.singleLine?.takeIf { it != inheritedSingleLine(context, prefs) }
    )
    return config.with(context, own)
}
