package com.ksk.quicksearch

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.ksk.quicksearch.ui.SearchRoute
import com.ksk.quicksearch.ui.theme.KskTheme

/**
 * 검색 화면. 앱 아이콘 / 1×1 위젯 / 퀵세팅 타일 / One Hand Operation+ 제스처 어디서든
 * 이 액티비티가 뜨자마자 검색창에 포커스가 잡히고 키보드가 올라옵니다.
 */
class SearchActivity : ComponentActivity() {

    private val initialQuery = mutableStateOf("")
    private val resumeTick = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        initialQuery.value = intent?.getStringExtra(EXTRA_QUERY).orEmpty()

        setContent {
            KskTheme {
                SearchRoute(
                    initialQuery = initialQuery.value,
                    resumeTick = resumeTick.value,
                    onSettings = {
                        startActivity(Intent(this, SettingsActivity::class.java))
                    },
                    onClose = { finish() },
                    onShowKeyboard = { showKeyboard() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.value = resumeTick.value + 1
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val extra = intent.getStringExtra(EXTRA_QUERY)
        if (!extra.isNullOrBlank()) {
            initialQuery.value = extra
        }
    }

    private fun showKeyboard() {
        try {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.ime())
        } catch (t: Throwable) {
            // 키보드를 강제로 띄우지 못하는 기기에서는 무시
        }
    }

    companion object {
        const val EXTRA_QUERY = "com.ksk.quicksearch.extra.QUERY"
    }
}
