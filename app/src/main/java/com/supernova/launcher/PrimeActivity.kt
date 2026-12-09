package com.supernova.launcher

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.snackbar.Snackbar
import com.supernova.launcher.databinding.ActivityPrimeBinding
import com.supernova.launcher.ui.theme.ThemeEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

// The page behind the Prime entry on the Settings list: the app has no paid
// tier, and the button that refuses to sell one answers differently each tap.
class PrimeActivity : AppCompatActivity() {

    private var replies = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeEngine.applySettingsAccent(this, runBlocking { appGraph.preferences.flow.first() })
        val binding = ActivityPrimeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        // The red header sits under the status bar, so its icons are light.
        WindowCompat.getInsetsController(window, binding.root).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = resources.getBoolean(R.bool.lightSystemBars)
        }
        val heroTop = binding.primeHero.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(left = bars.left, right = bars.right, bottom = bars.bottom)
            binding.primeHero.updatePadding(top = heroTop + bars.top)
            insets
        }

        binding.perkOptions.perkText.setText(R.string.prime_perk_options)
        binding.perkFeatures.perkText.setText(R.string.prime_perk_features)
        binding.perkPrivacy.perkText.setText(R.string.prime_perk_privacy)
        binding.perkSubscription.perkText.setText(R.string.prime_perk_subscription)
        binding.perkOpen.perkText.setText(R.string.prime_perk_open)
        binding.primeButton.setOnClickListener {
            Snackbar.make(binding.root, REPLIES[replies++ % REPLIES.size], Snackbar.LENGTH_SHORT)
                .setAnchorView(binding.primeButton)
                .show()
        }
    }

    private companion object {
        val REPLIES = intArrayOf(
            R.string.prime_reply_1, R.string.prime_reply_2, R.string.prime_reply_3, R.string.prime_reply_4
        )
    }
}
