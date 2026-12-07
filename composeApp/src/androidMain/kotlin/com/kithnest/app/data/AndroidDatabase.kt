package com.kithnest.app.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.kithnest.app.db.DiaryDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/** Which diary to open. The decoy diary is a completely separate file with its own key. */
enum class Diary(val file: String, val keyName: String) {
    Real("kithnest.db", "main"),
    Decoy("kithnest_cache.db", "cache"), // neutral names so the decoy doesn't reveal itself
}

class OpenDiary(val driver: SqlDriver, val db: DiaryDatabase, val diary: Diary) {
    val repo = DiaryRepository(db)
    fun close() = driver.close()
}

/** Opens a SQLCipher-encrypted database (AES-256). Without the key the file is unreadable. */
object AndroidDatabase {
    init {
        System.loadLibrary("sqlcipher")
    }

    fun open(context: Context, diary: Diary = Diary.Real): OpenDiary {
        val app = context.applicationContext
        val factory = SupportOpenHelperFactory(DatabaseKey.getOrCreate(app, diary.keyName))
        val driver = AndroidSqliteDriver(
            schema = DiaryDatabase.Schema,
            context = app,
            name = diary.file,
            factory = factory,
            callback = object : AndroidSqliteDriver.Callback(DiaryDatabase.Schema) {
                override fun onConfigure(db: SupportSQLiteDatabase) {
                    db.setForeignKeyConstraintsEnabled(true)
                }
            },
        )
        return OpenDiary(driver, DiaryDatabase(driver), diary)
    }
}
