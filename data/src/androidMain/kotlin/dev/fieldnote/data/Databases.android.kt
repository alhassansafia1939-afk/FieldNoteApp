package dev.fieldnote.data

import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dev.fieldnote.data.enumerator.db.EnumeratorDatabase

/** Creates the enumerator database on Android. */
public object AndroidDatabases {
    /** Opens (and creates or migrates) the enumerator database in the app's private storage. */
    public fun enumerator(context: Context): EnumeratorDatabase =
        EnumeratorDatabase(AndroidSqliteDriver(EnumeratorDatabase.Schema, context, "fieldnote.db"))
}
