package com.oyoplast.myoyobusinessapp.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Private SQLite file. Each complete business snapshot commits in one database transaction. */
class SqliteBusinessStore(context: Context, personal: Boolean = false, privateKey: String? = null) : SQLiteOpenHelper(
    context.applicationContext, if (privateKey != null) "oyo-local-$privateKey.db" else if (personal) "oyo-personal.db" else "oyo-business.db", null, 1
), BusinessStore {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE business_snapshot (id INTEGER PRIMARY KEY CHECK (id = 1), payload TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("No database migration from $oldVersion to $newVersion")
    }

    private fun read(db: SQLiteDatabase): String? =
        db.rawQuery("SELECT payload FROM business_snapshot WHERE id = 1", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    override fun load(): String? = read(readableDatabase)

    override fun compareAndSet(expected: String?, next: String): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (read(db) != expected) return false
            val values = ContentValues().apply { put("id", 1); put("payload", next) }
            check(db.insertWithOnConflict("business_snapshot", null, values, SQLiteDatabase.CONFLICT_REPLACE) != -1L)
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }
}

actual fun platformBusinessStore(): BusinessStore? = null

actual fun platformPersonalStore(): BusinessStore? = null
