package com.supernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.supernova.launcher.ui.SearchBarConfig
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.SurfaceId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class StartingSetupTest {

    private val phone = StartingSetup.of(DeviceProfile.PHONE)

    @Test
    fun `it comes back whole from the store`() {
        val store = mutablePreferencesOf().also { LauncherPreferences.writeAll(it, phone) }
        assertEquals(phone, LauncherPreferences.decode(store))
    }

    @Test
    fun `a tablet keeps its own grid and icon sizes`() {
        val tablet = StartingSetup.of(DeviceProfile.EXPANDED)
        val profile = DeviceProfile.EXPANDED.applyTo(phone)
        assertEquals(profile, tablet)
    }

    @Test
    fun `the drawer looks different at night and no bar is on the home screen`() {
        val styles = StyleConfig.decode(phone.styleConfig)
        assertNotEquals(styles.styleFor(SurfaceId.DRAWER), styles.styleFor(SurfaceId.DRAWER, night = true))
        assertEquals("NONE", SearchBarConfig.decode(phone.searchBarConfig).desktop.placement)
    }

    @Test
    fun `a search window dark by day as the setup had it turns light, one picked stays`() {
        val today = StyleConfig.decode(phone.styleConfig)
        val dark = today.styleFor(SurfaceId.SEARCH_WINDOW, night = true)
        val before = today.with(SurfaceId.SEARCH_WINDOW, dark)
        assertEquals(today, StyleConfig.decode(StartingSetup.withLightSearchWindow(before.encode())))
        val picked = today.with(SurfaceId.SEARCH_WINDOW, dark.copy(alpha = 0.5f)).encode()
        assertEquals(picked, StartingSetup.withLightSearchWindow(picked))
    }

    @Test
    fun `no app of anyone's is in it`() {
        assertEquals(emptySet<String>(), phone.hiddenApps + phone.badgeApps + phone.drawerGroups)
        assertEquals("", phone.iconPack)
        assertEquals(emptyList<String>(), phone.gestureBindings.filter { it.contains("LAUNCH") })
    }
}
