package com.ksk.quicksearch

import android.app.Application
import com.ksk.quicksearch.data.SearchDatabase
import com.ksk.quicksearch.sync.SyncScheduler
import com.ksk.quicksearch.ui.RailWarmup

class QuickSearchApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // 첫 실행 직후 검색이 바로 되도록 DB를 미리 열어 둡니다.
        SearchDatabase.get(this)
        SyncScheduler.schedulePeriodic(this)
        // v1.2.10: 켤 때 아이콘이 깜빡이지 않도록 설정·피클 앱·아이콘을 백그라운드에서 미리 읽어 둡니다.
        RailWarmup.warm(this)
    }
}
