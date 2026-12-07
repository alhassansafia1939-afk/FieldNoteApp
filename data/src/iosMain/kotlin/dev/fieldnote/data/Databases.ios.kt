package dev.fieldnote.data

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import dev.fieldnote.data.enumerator.db.EnumeratorDatabase

/** Creates the enumerator database on iOS. */
public object IosDatabases {
    /** Opens (and creates or migrates) the enumerator database in the app's documents. */
    public fun enumerator(): EnumeratorDatabase =
        EnumeratorDatabase(NativeSqliteDriver(EnumeratorDatabase.Schema, "fieldnote.db"))
}
