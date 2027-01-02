package com.oyoplast.myoyobusinessapp.ui

import android.content.Context
import android.content.pm.PackageManager
import com.oyoplast.myoyobusinessapp.data.DeviceBooks
import com.oyoplast.myoyobusinessapp.data.DocOutbox
import com.oyoplast.myoyobusinessapp.data.SqliteBusinessStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Drains `docs.outbox` from the scheduled Android job (network constraint is set by the job).
 * Every queued doc keeps its original UUID, so a retry after a dropped connection is idempotent
 * on the server. Called only when no activity owns a live repository.
 *
 * @return how many queued docs the server accepted in this pass.
 */
suspend fun runAndroidBackgroundOutbox(context: Context): Int {
    val app = context.applicationContext
    val origin = app.packageManager.getApplicationInfo(app.packageName, PackageManager.GET_META_DATA)
        .metaData?.getString("oyo.connect.origin").orEmpty()
    if (!Regex("https://[A-Za-z0-9.-]+(:[0-9]+)?").matches(origin)) return 0
    val opened = mutableMapOf<String, SqliteBusinessStore>()
    val books = DeviceBooks { slot -> opened.getOrPut(slot) { SqliteBusinessStore(app, privateKey = slot) } }
    try {
        val outbox = DocOutbox(books)
        // Only items that are still worth a try: permanently failed ones wait for the user.
        if (outbox.list().none { it.status == "PENDING_SEND" }) return 0
        val call: suspend (String) -> String = { code ->
            withContext(Dispatchers.IO) {
                if (code.startsWith("api|")) connectJson(origin, code.substringAfter('|')) else "0\n"
            }
        }
        return outbox.flush(call).sent
    } finally {
        opened.values.forEach { runCatching { it.close() } }
    }
}
