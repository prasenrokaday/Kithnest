package com.kithnest.app.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.kithnest.app.db.DiaryDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/** Opens the SQLCipher-encrypted database (AES-256). Without the key the file is unreadable. */
object AndroidDatabase {
    private const val FILE = "kithnest.db"

    fun open(context: Context): DiaryDatabase {
        System.loadLibrary("sqlcipher")
        val app = context.applicationContext
        val factory = SupportOpenHelperFactory(DatabaseKey.getOrCreate(app))
        val driver = AndroidSqliteDriver(
            schema = DiaryDatabase.Schema,
            context = app,
            name = FILE,
            factory = factory,
            callback = object : AndroidSqliteDriver.Callback(DiaryDatabase.Schema) {
                override fun onConfigure(db: SupportSQLiteDatabase) {
                    db.setForeignKeyConstraintsEnabled(true)
                }
            },
        )
        return DiaryDatabase(driver)
    }
}
