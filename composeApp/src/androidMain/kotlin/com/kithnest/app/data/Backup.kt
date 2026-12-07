package com.kithnest.app.data

import app.cash.sqldelight.db.QueryResult
import java.io.File

/**
 * Backup files are SQLCipher databases encrypted with a password the user chooses
 * (instead of this phone's Keystore key), so they can be opened on a new phone.
 */
object Backup {
    // Parents first, so foreign keys are satisfied when copying in.
    private val tables = listOf("Person", "Tag", "PersonTag", "ImportantDate", "Meeting", "CustomField", "GiftIdea", "Relation")

    /** Writes the whole diary into [target], encrypted with [password]. */
    fun export(open: OpenDiary, target: File, password: String) {
        target.delete()
        val d = open.driver
        attach(open, target, password)
        try {
            d.executeQuery(null, "SELECT sqlcipher_export('backup')", { c -> c.next(); QueryResult.Unit }, 0)
        } finally {
            d.execute(null, "DETACH DATABASE backup", 0)
        }
    }

    /**
     * Replaces everything in the diary with the contents of [source].
     * Throws if the password is wrong or the file isn't a Kithnest backup.
     */
    fun import(open: OpenDiary, source: File, password: String) {
        val d = open.driver
        attach(open, source, password)
        try {
            // Fails here when the password is wrong.
            d.executeQuery(null, "SELECT count(*) FROM backup.sqlite_master", { c -> c.next(); QueryResult.Unit }, 0)
            open.db.transaction {
                tables.reversed().forEach { d.execute(null, "DELETE FROM main.$it", 0) }
                tables.forEach { d.execute(null, "INSERT INTO main.$it SELECT * FROM backup.$it", 0) }
            }
        } finally {
            d.execute(null, "DETACH DATABASE backup", 0)
        }
        d.notifyListeners(*tables.toTypedArray())
    }

    private fun attach(open: OpenDiary, file: File, password: String) {
        open.driver.execute(null, "ATTACH DATABASE ? AS backup KEY ?", 2) {
            bindString(0, file.absolutePath)
            bindString(1, password)
        }
    }
}
