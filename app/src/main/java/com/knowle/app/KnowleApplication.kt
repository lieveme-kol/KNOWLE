package com.knowle.app

import android.app.Application
import com.knowle.core.database.DatabaseProvider
import com.knowle.core.database.KnowlePreferences

class KnowleApplication : Application() {
    val database by lazy { DatabaseProvider.get(this) }
    val preferences by lazy { KnowlePreferences(this) }
}
