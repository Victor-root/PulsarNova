package com.supernova.launcher.tv

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// The recent apps' screen, see-through over the app they were called from. A
// screen and a task of its own, as Android always draws the home under the
// apps (TvHomeKey).
class TvRecentsActivity : ComponentActivity() {

    // What is under the list: the app Home was pressed in, null on the home
    // itself. [back] puts the app in front again; [uncovered]: nothing of it
    // is left under the list.
    internal class Under(val app: TvLeftApp?, val back: () -> Unit, val uncovered: () -> Unit)

    private var under: Under? = null
    private lateinit var state: TvRecentsState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val under = next
        next = null
        this.under = under
        state = TvRecentsState(host)
        // Made again by Android on its own, there is nothing to list over.
        if (under == null) return finish()
        onBackPressedDispatcher.addCallback(this) { state.back() }
        val store = TvStore.of(this)
        val arts = TvArts(lifecycleScope, TvPosters(this, lifecycleScope) { false })
        setContent { TvRecentsScreen(state, store, arts) { under.app?.cover() } }
        load(under)
    }

    private fun load(under: Under) = lifecycleScope.launch {
        val app = under.app
        // The app's picture first: once the list draws, it would be in it.
        val shot = app?.let { withTimeoutOrNull(SHOT_WAIT_MS) { it.shot.await() } }
        val used = app?.used?.await() ?: withContext(Dispatchers.IO) { TvRecents.used(this@TvRecentsActivity) }
        val apps = TvApps.known(this@TvRecentsActivity).associateBy { it.packageName }
        val closed = withContext(Dispatchers.IO) { TvRecents.closed(this@TvRecentsActivity) }
        val current = used.firstOrNull()?.packageName.takeIf { app != null }
        val listed = TvRecents.listed(used, apps.keys, if (current == null) closed else closed - current)
            .map { TvRecent(apps.getValue(it.packageName), it.time, it.packageName == current) }
        if (shot != null && current != null) state.shots[current] = shot.asImageBitmap()
        state.show(listed)
        withContext(Dispatchers.IO) { TvShots.keep(this@TvRecentsActivity, listed.map { it.key }.toSet()) }
        snapshotFlow { state.items.filterIndexed { i, _ -> i in state.index - NEAR..state.index + NEAR } }
            .collect(::pictures)
    }

    // The pictures of the cards in sight and of the next ones, no more.
    private suspend fun pictures(near: List<TvRecent>) {
        val kept = near.map { it.key }
        state.shots.keys.retainAll { it in kept || it == state.full }
        kept.filter { it !in state.shots }.forEach { key ->
            val image = withContext(Dispatchers.IO) { TvShots.load(this@TvRecentsActivity, key) }
            if (image != null) state.shots[key] = image.asImageBitmap()
        }
    }

    // (Lint takes the super call for one into androidx.core's restricted API.)
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean = state.handle(event) || super.dispatchKeyEvent(event)

    // An app chosen here, or the home, has the screen.
    override fun onStop() {
        super.onStop()
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        under?.uncovered?.invoke()
    }

    private val host = object : TvRecentsHost {
        override fun start(app: TvApp) {
            // The app as it was, not from its start.
            val intent = Intent(app.launchIntent)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_TASK_ON_HOME)
            try {
                startActivity(intent)
                TvStore.of(this@TvRecentsActivity).markOpened(app.packageName, System.currentTimeMillis())
            } catch (ignored: ActivityNotFoundException) {
                finish()
            } catch (ignored: SecurityException) {
                finish()
            }
        }

        override fun backToApp() {
            under?.back?.invoke()
            leave()
        }

        override fun close(recent: TvRecent) {
            if (recent.current) under?.uncovered?.invoke()
            lifecycleScope.launch(Dispatchers.IO) { TvRecents.close(applicationContext, recent.key) }
        }

        override fun leave() {
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    internal companion object {
        // The app's picture takes about 100 ms.
        private const val SHOT_WAIT_MS = 400L
        private const val NEAR = 2
        private var next: Under? = null

        fun open(home: Activity, under: Under) {
            next = under
            home.startActivity(
                Intent(home, TvRecentsActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            )
        }
    }
}
