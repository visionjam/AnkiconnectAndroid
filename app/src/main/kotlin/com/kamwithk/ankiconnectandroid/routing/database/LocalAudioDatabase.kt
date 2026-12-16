package com.kamwithk.ankiconnectandroid.routing.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import java.io.File
import java.util.concurrent.locks.ReentrantReadWriteLock

/**
 * Resolves the local-audio `android.db` location and owns the process-wide SQLite handle for it.
 *
 * <p>Databases live in the app-specific external files directory, which needs no storage
 * permission, and are brought in through the in-app import (Storage Access Framework). The old
 * build built a new Room database for every HTTP request and never closed it, leaking native
 * SQLite connections and file descriptors until the local audio server started refusing requests.
 * This object keeps a single handle and only reopens it when the resolved file changes.
 */
object LocalAudioDatabase {
    const val DB_NAME = "android.db"
    private const val TAG = "AnkiconnectAndroid"

    private val lock = ReentrantReadWriteLock()
    private var instance: SQLiteDatabase? = null
    private var instancePath: String? = null

    /**
     * The only supported database location: `getExternalFilesDir(null)` (falling back to internal
     * storage when external storage is unavailable).
     */
    fun resolveDatabaseFile(context: Context): File {
        val externalFilesDir = context.getExternalFilesDir(null)
        return if (externalFilesDir != null) {
            File(externalFilesDir, DB_NAME)
        } else {
            File(context.filesDir, DB_NAME)
        }
    }

    /**
     * Returns the shared [SQLiteDatabase] for the given path, opening it on first use or when the
     * path changes. The database is opened read-only when it already exists, so the imported file
     * is never modified; a missing file is created empty (matching the previous Room behaviour).
     */
    fun get(
        context: Context,
        path: String,
    ): SQLiteDatabase {
        lock.readLock().lock()
        try {
            val current = instance
            if (current != null && path == instancePath) {
                return current
            }
        } finally {
            lock.readLock().unlock()
        }

        lock.writeLock().lock()
        try {
            val current = instance
            if (current == null || path != instancePath) {
                closeLocked()
                val databaseFile = File(path)
                if (databaseFile.isFile) {
                    Log.i(TAG, "Opening local audio database $path (${databaseFile.length()} bytes)")
                } else {
                    Log.w(TAG, "Local audio database not found at $path")
                }
                val flags =
                    if (databaseFile.isFile) {
                        SQLiteDatabase.OPEN_READONLY
                    } else {
                        SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY
                    }
                instance = SQLiteDatabase.openDatabase(path, null, flags)
                instancePath = path
            }
            return instance!!
        } finally {
            lock.writeLock().unlock()
        }
    }

    /** Closes the shared instance so the next [get] call reopens it. */
    fun invalidate() {
        lock.writeLock().lock()
        try {
            closeLocked()
        } finally {
            lock.writeLock().unlock()
        }
    }

    private fun closeLocked() {
        instance?.let { database ->
            try {
                database.close()
            } catch (_: Exception) {
                // Closing a database that failed to open must not mask the caller's work.
            }
        }
        instance = null
        instancePath = null
    }
}
