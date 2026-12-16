package com.aeropad.console.data.history

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * AEROPAD v1.0 #41 — connection history log (real sessions only).
 *
 * Entries are appended from REAL Bluetooth connection state transitions.
 * File-based JSON (same zero-migration pattern as gamepad versioning);
 * corrupt file = empty history, never a crash. Cap 50.
 */
@Serializable
data class ConnectionSession(
    val transport: String,          // always "BLUETOOTH" (field kept for storage compatibility)
    val hostName: String,
    val startedAt: Long,
    val endedAt: Long = 0L,         // 0 = still open when written
    val disconnectReason: String = ""
)

object HistoryCodec {
    const val MAX = 50
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(list: List<ConnectionSession>): String =
        json.encodeToString(ListSerializer(ConnectionSession.serializer()), list)

    fun decode(raw: String?): List<ConnectionSession> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(ConnectionSession.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    /** Newest first, capped. */
    fun push(list: List<ConnectionSession>, s: ConnectionSession): List<ConnectionSession> =
        (listOf(s) + list).take(MAX)

    /** Close the most recent open session for [transport]. */
    fun closeOpen(list: List<ConnectionSession>, transport: String, endedAt: Long, reason: String):
        List<ConnectionSession> {
        val idx = list.indexOfFirst { it.transport == transport && it.endedAt == 0L }
        if (idx < 0) return list
        return list.toMutableList().also {
            it[idx] = it[idx].copy(endedAt = endedAt, disconnectReason = reason)
        }
    }
}


class ConnectionHistoryStore constructor(
    private val context: Context
) {
    private fun file() = java.io.File(context.filesDir, "connection_history.json")

    private val journal by lazy { android.util.AtomicFile(file()) }
    @Synchronized
    fun all(): List<ConnectionSession> = runCatching {
        journal.openRead().bufferedReader(Charsets.UTF_8).use { HistoryCodec.decode(it.readText()) }.take(HistoryCodec.MAX)
    }.getOrDefault(emptyList())

    private fun write(entries:List<ConnectionSession>) {
        val stream=journal.startWrite()
        try {stream.write(HistoryCodec.encode(entries).toByteArray(Charsets.UTF_8));journal.finishWrite(stream)}
        catch(t:Throwable){journal.failWrite(stream);throw t}
    }

    @Synchronized
    fun onConnected(transport: String, hostName: String) {
        runCatching {
            write(HistoryCodec.push(all(),ConnectionSession(transport,hostName,System.currentTimeMillis())))
        }
    }

    @Synchronized
    fun onDisconnected(transport: String, reason: String) {
        runCatching {
            write(HistoryCodec.closeOpen(all(),transport,System.currentTimeMillis(),reason))
        }
    }
}
