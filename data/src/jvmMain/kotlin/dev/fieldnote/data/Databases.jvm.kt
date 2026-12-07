package dev.fieldnote.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.fieldnote.data.enumerator.db.EnumeratorDatabase
import dev.fieldnote.data.hub.db.HubDatabase
import java.io.File
import java.util.Properties

/** Creates SQLite-backed databases on the JVM (the desktop hub and tests). */
public object JvmDatabases {
    /** Opens (and creates or migrates) the hub database stored in [file]. */
    public fun hub(file: File): HubDatabase {
        file.parentFile?.mkdirs()
        return HubDatabase(JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}", Properties(), HubDatabase.Schema))
    }

    /** An in-memory hub database, for tests and previews. */
    public fun inMemoryHub(): HubDatabase =
        HubDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), HubDatabase.Schema))

    /** An in-memory enumerator database, for tests and the desktop preview. */
    public fun inMemoryEnumerator(): EnumeratorDatabase =
        EnumeratorDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), EnumeratorDatabase.Schema))
}
