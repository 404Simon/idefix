package dev.idefix.app

import android.content.Context
import dev.idefix.app.data.database.IdefixDatabase

object TestDatabase {
    private const val NAME = "idefix-instrumentation-test.db"

    fun create(context: Context): IdefixDatabase {
        cleanup(context)
        return IdefixDatabase.build(context, NAME)
    }

    fun cleanup(context: Context) {
        context.deleteDatabase(NAME)
    }
}
