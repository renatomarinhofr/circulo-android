package br.com.circulo.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.UserManager
import androidx.core.database.sqlite.transaction
import br.com.circulo.app.domain.CallBlockReason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class BlockedCall(
    val id: Long,
    val number: String,
    val timestamp: Long,
    val reason: CallBlockReason = CallBlockReason.OUTSIDE_CONTACTS,
)

data class ScreeningEvent(
    val id: Long,
    val number: String,
    val timestamp: Long,
    val blocked: Boolean,
    val detail: String,
)

class BlockedCallStore(private val appContext: Context) :
    SQLiteOpenHelper(appContext, "blocked_calls.db", null, DB_VERSION) {

    private val mutableRevision = MutableStateFlow(0L)
    val revision = mutableRevision.asStateFlow()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE blocked_calls (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "number TEXT NOT NULL, " +
                "timestamp INTEGER NOT NULL, " +
                "reason TEXT NOT NULL DEFAULT 'OUTSIDE_CONTACTS'" +
                ")",
        )
        db.execSQL("CREATE INDEX blocked_calls_timestamp ON blocked_calls(timestamp DESC)")
        createEventsTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE blocked_calls ADD COLUMN reason TEXT NOT NULL DEFAULT 'OUTSIDE_CONTACTS'")
            createEventsTable(db)
        }
    }

    private fun createEventsTable(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS screening_events (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "number TEXT NOT NULL, " +
                "timestamp INTEGER NOT NULL, " +
                "blocked INTEGER NOT NULL, " +
                "detail TEXT NOT NULL" +
                ")",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS screening_events_timestamp ON screening_events(timestamp DESC)")
    }

    private fun isUserUnlocked(): Boolean =
        appContext.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true

    @Synchronized
    fun record(
        number: String,
        timestamp: Long,
        reason: CallBlockReason = CallBlockReason.OUTSIDE_CONTACTS,
    ) {
        if (!isUserUnlocked()) return
        val cleaned = number.take(128)
        // Deduplicate Layer 1 + Layer 2 within a 5-second window for the same number.
        val isDuplicate = readableDatabase.query(
            "blocked_calls",
            arrayOf("id"),
            "number = ? AND timestamp >= ?",
            arrayOf(cleaned, (timestamp - DEDUP_WINDOW_MILLIS).toString()),
            null,
            null,
            null,
            "1",
        ).use { it.moveToFirst() }
        if (isDuplicate) return

        writableDatabase.transaction {
            insertOrThrow("blocked_calls", null, ContentValues().apply {
                put("number", cleaned)
                put("timestamp", timestamp)
                put("reason", reason.name)
            })
            prune(timestamp)
        }
        mutableRevision.update { it + 1 }
    }

    @Synchronized
    fun recordEvent(number: String, timestamp: Long, blocked: Boolean, detail: String) {
        if (!isUserUnlocked()) return
        writableDatabase.transaction {
            insertOrThrow("screening_events", null, ContentValues().apply {
                put("number", number.take(128))
                put("timestamp", timestamp)
                put("blocked", if (blocked) 1 else 0)
                put("detail", detail.take(120))
            })
            execSQL(
                "DELETE FROM screening_events WHERE id NOT IN " +
                    "(SELECT id FROM screening_events ORDER BY timestamp DESC, id DESC LIMIT 30)",
            )
        }
        mutableRevision.update { it + 1 }
    }

    @Synchronized
    fun recent(nowMillis: Long): List<BlockedCall> {
        if (!isUserUnlocked()) return emptyList()
        prune(nowMillis)
        return readableDatabase.query(
            "blocked_calls",
            arrayOf("id", "number", "timestamp", "reason"),
            null,
            null,
            null,
            null,
            "timestamp DESC, id DESC",
            "200",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val reasonName = cursor.getString(3)
                    val reason = CallBlockReason.entries.firstOrNull { it.name == reasonName }
                        ?: CallBlockReason.OUTSIDE_CONTACTS
                    add(BlockedCall(cursor.getLong(0), cursor.getString(1), cursor.getLong(2), reason))
                }
            }
        }
    }

    @Synchronized
    fun recentEvents(): List<ScreeningEvent> {
        if (!isUserUnlocked()) return emptyList()
        return readableDatabase.query(
            "screening_events",
            arrayOf("id", "number", "timestamp", "blocked", "detail"),
            null,
            null,
            null,
            null,
            "timestamp DESC, id DESC",
            "30",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        ScreeningEvent(
                            id = cursor.getLong(0),
                            number = cursor.getString(1),
                            timestamp = cursor.getLong(2),
                            blocked = cursor.getInt(3) == 1,
                            detail = cursor.getString(4),
                        ),
                    )
                }
            }
        }
    }

    @Synchronized
    fun clear() {
        if (!isUserUnlocked()) return
        writableDatabase.transaction {
            delete("blocked_calls", null, null)
            delete("screening_events", null, null)
        }
        mutableRevision.update { it + 1 }
    }

    private fun prune(nowMillis: Long) {
        writableDatabase.delete("blocked_calls", "timestamp < ?", arrayOf((nowMillis - RETENTION_MILLIS).toString()))
        writableDatabase.execSQL(
            "DELETE FROM blocked_calls WHERE id NOT IN " +
                "(SELECT id FROM blocked_calls ORDER BY timestamp DESC, id DESC LIMIT 200)",
        )
    }

    private companion object {
        const val DB_VERSION = 2
        const val RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
        const val DEDUP_WINDOW_MILLIS = 5_000L
    }
}
