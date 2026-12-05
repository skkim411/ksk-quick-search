package com.ksk.quicksearch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import androidx.core.view.WindowCompat
import com.ksk.quicksearch.ui.SettingsRoute
import com.ksk.quicksearch.ui.theme.BgColor
import com.ksk.quicksearch.ui.theme.KskTheme

class SettingsActivity : ComponentActivity() {

    private val resumeTick = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        setContent {
            KskTheme {
                Box(Modifier.fillMaxSize().background(BgColor)) {
                    SettingsRoute(
                        resumeTick = resumeTick.value,
                        onBack = { finish() }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.value = resumeTick.value + 1
    }
}
