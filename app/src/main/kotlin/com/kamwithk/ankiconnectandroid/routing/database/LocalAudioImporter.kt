package com.kamwithk.ankiconnectandroid.routing.database

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.kamwithk.ankiconnectandroid.R
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Imports a user-selected `android.db` into app storage, removing the need to use adb or a file
 * manager (Android 11+ hides `Android/data/<pkg>/files` from file managers).
 *
 * <p>The file is streamed to `android.db.part`, validated, and then atomically swapped in. The
 * server keeps serving the previous database until the swap succeeds.
 */
object LocalAudioImporter {
    private const val TAG = "AnkiconnectAndroid"
    private val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray()
    private const val MIN_FREE_MARGIN = 64L * 1024 * 1024
    private const val BUFFER_SIZE = 1024 * 1024

    /** Reports copy progress; `totalBytes` is -1 when unknown. */
    fun interface ProgressListener {
        fun onProgress(
            copiedBytes: Long,
            totalBytes: Long,
        )
    }

    data class Result(
        val success: Boolean,
        val message: String,
        val databaseFile: File,
    )

    /** The file that would currently be served. */
    fun getDatabaseFile(context: Context): File = LocalAudioDatabase.resolveDatabaseFile(context)

    /**
     * Streams `uri` into the resolved database location. On success the previous database (and its
     * sidecars) are replaced.
     */
    fun importFromUri(
        context: Context,
        uri: Uri,
        listener: ProgressListener?,
        cancelled: AtomicBoolean?,
    ): Result {
        val target = getDatabaseFile(context)
        val parent = target.parentFile
        if (parent == null || (!parent.exists() && !parent.mkdirs())) {
            return Result(false, context.getString(R.string.import_error_destination), target)
        }

        val part = File(parent, LocalAudioDatabase.DB_NAME + ".part")
        deleteQuietly(part)

        val total = querySize(context.contentResolver, uri)
        val available = parent.usableSpace
        if (total > 0 && available < total + MIN_FREE_MARGIN) {
            return Result(
                false,
                context.getString(
                    R.string.import_error_no_space,
                    (total + MIN_FREE_MARGIN) / (1024 * 1024),
                    available / (1024 * 1024),
                ),
                target,
            )
        }

        try {
            copy(context, uri, part, total, listener, cancelled)
        } catch (e: IOException) {
            Log.w(TAG, "Local audio import failed", e)
            deleteQuietly(part)
            return Result(false, context.getString(R.string.import_error_failed, e.message), target)
        }

        if (cancelled != null && cancelled.get()) {
            deleteQuietly(part)
            return Result(false, context.getString(R.string.import_error_cancelled), target)
        }

        val validationError = validate(context, part)
        if (validationError != null) {
            deleteQuietly(part)
            return Result(false, validationError, target)
        }

        try {
            swapIn(target, part)
        } catch (e: IOException) {
            Log.w(TAG, "Could not replace local audio database", e)
            deleteQuietly(part)
            return Result(false, context.getString(R.string.import_error_replace, e.message), target)
        }

        return Result(true, context.getString(R.string.import_success), target)
    }

    /** Deletes the served database and its sidecars. */
    fun deleteDatabase(context: Context): Boolean {
        val target = getDatabaseFile(context)
        LocalAudioDatabase.invalidate()
        deleteSidecars(target)
        return deleteQuietly(target)
    }

    private fun copy(
        context: Context,
        uri: Uri,
        part: File,
        total: Long,
        listener: ProgressListener?,
        cancelled: AtomicBoolean?,
    ) {
        var copied = 0L
        val buffer = ByteArray(BUFFER_SIZE)

        val rawInput: InputStream =
            context.contentResolver.openInputStream(uri)
                ?: throw IOException(context.getString(R.string.import_error_open))

        try {
            BufferedInputStream(rawInput).use { input ->
                FileOutputStream(part).use { fileOut ->
                    // Do not wrap this in `use`: closing the buffered stream would close the file
                    // descriptor before it is synced (FileOutputStream.use closes it afterwards).
                    val out = BufferedOutputStream(fileOut)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) {
                            break
                        }
                        if (cancelled != null && cancelled.get()) {
                            break
                        }
                        out.write(buffer, 0, read)
                        copied += read
                        listener?.onProgress(copied, total)
                    }
                    out.flush()
                    // Make sure the bytes hit disk before we replace the live database.
                    fileOut.fd.sync()
                }
            }
        } catch (e: IOException) {
            deleteQuietly(part)
            throw e
        }
    }

    /** Returns null when valid, otherwise a user-facing error message. */
    private fun validate(
        context: Context,
        part: File,
    ): String? {
        if (!part.isFile || part.length() == 0L) {
            return context.getString(R.string.import_error_empty)
        }

        val header = ByteArray(SQLITE_MAGIC.size)
        try {
            FileInputStream(part).use { input ->
                val read = input.read(header)
                if (read < SQLITE_MAGIC.size || !header.contentEquals(SQLITE_MAGIC)) {
                    return context.getString(R.string.import_error_not_sqlite)
                }
            }
        } catch (e: IOException) {
            return context.getString(R.string.import_error_read, e.message)
        }

        var db: SQLiteDatabase? = null
        try {
            db = SQLiteDatabase.openDatabase(part.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            if (!tableExists(db, "entries") || !tableExists(db, "android")) {
                return context.getString(R.string.import_error_tables)
            }
        } catch (e: Exception) {
            return context.getString(R.string.import_error_db_open, e.message)
        } finally {
            db?.close()
        }
        return null
    }

    private fun tableExists(
        db: SQLiteDatabase,
        name: String,
    ): Boolean {
        val cursor = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(name))
        cursor.use { return it.moveToFirst() }
    }

    private fun swapIn(
        target: File,
        part: File,
    ) {
        // Close the live database before touching the file.
        LocalAudioDatabase.invalidate()
        deleteSidecars(target)
        try {
            Files.move(
                part.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: Exception) {
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun deleteSidecars(databaseFile: File) {
        deleteQuietly(File(databaseFile.path + "-wal"))
        deleteQuietly(File(databaseFile.path + "-shm"))
        deleteQuietly(File(databaseFile.path + "-journal"))
    }

    private fun querySize(
        resolver: ContentResolver,
        uri: Uri,
    ): Long {
        try {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (index >= 0 && !cursor.isNull(index)) {
                        return cursor.getLong(index)
                    }
                }
            }
        } catch (_: Exception) {
            // Size is only used for the free-space check and progress; unknown is fine.
        }
        return -1
    }

    private fun deleteQuietly(file: File?): Boolean {
        if (file != null && file.exists()) {
            return file.delete()
        }
        return false
    }
}
