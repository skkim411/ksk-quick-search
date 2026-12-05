package com.ksk.quicksearch

import android.app.Application
import com.ksk.quicksearch.data.SearchDatabase
import com.ksk.quicksearch.sync.SyncScheduler

class QuickSearchApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // 첫 실행 직후 검색이 바로 되도록 DB를 미리 열어 둡니다.
        SearchDatabase.get(this)
        SyncScheduler.schedulePeriodic(this)
    }
}
