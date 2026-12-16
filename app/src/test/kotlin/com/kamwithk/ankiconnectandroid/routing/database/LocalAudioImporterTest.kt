package com.kamwithk.ankiconnectandroid.routing.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Exercises the in-app import path: the database is streamed to `android.db.part`, validated, and
 * only then swapped in. Validation failures must leave the previous database untouched.
 */
@RunWith(RobolectricTestRunner::class)
class LocalAudioImporterTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        LocalAudioDatabase.invalidate()
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        LocalAudioDatabase.invalidate()
    }

    private fun sourceDatabase(withLocalAudioTables: Boolean): File {
        val databaseFile = File.createTempFile("local-audio-source", ".db", context.cacheDir)
        val database = SQLiteDatabase.openOrCreateDatabase(databaseFile, null)
        if (withLocalAudioTables) {
            database.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY, expression TEXT)")
            database.execSQL("CREATE TABLE android (id INTEGER PRIMARY KEY, file TEXT, source TEXT, data BLOB)")
        } else {
            database.execSQL("CREATE TABLE unrelated (id INTEGER)")
        }
        database.close()
        return databaseFile
    }

    private fun nonDatabaseFile(contents: String): File {
        val file = File.createTempFile("local-audio-bad", ".db", context.cacheDir)
        FileOutputStream(file).use { out -> out.write(contents.toByteArray(StandardCharsets.UTF_8)) }
        return file
    }

    private fun importFile(file: File): LocalAudioImporter.Result =
        LocalAudioImporter.importFromUri(context, Uri.fromFile(file), null, AtomicBoolean(false))

    @Test
    fun importsAValidDatabase() {
        val result = importFile(sourceDatabase(true))

        assertTrue(result.message, result.success)
        val target = LocalAudioDatabase.resolveDatabaseFile(context)
        assertTrue(target.isFile)
        assertTrue(target.length() > 0)
    }

    @Test
    fun reportsProgressWhileCopying() {
        val copied = AtomicLong(-1)
        LocalAudioImporter.importFromUri(
            context,
            Uri.fromFile(sourceDatabase(true)),
            { bytes, _ -> copied.set(bytes) },
            AtomicBoolean(false),
        )

        assertTrue("progress was not reported", copied.get() > 0)
    }

    @Test
    fun rejectsFilesThatAreNotSqlite() {
        val result = importFile(nonDatabaseFile("definitely not a database"))

        assertFalse(result.success)
        assertTrue(result.message, result.message.contains("not a SQLite database"))
    }

    @Test
    fun rejectsEmptyFiles() {
        val empty = File.createTempFile("local-audio-empty", ".db", context.cacheDir)

        val result = importFile(empty)

        assertFalse(result.success)
        assertTrue(result.message, result.message.contains("empty"))
    }

    @Test
    fun rejectsDatabasesWithoutLocalAudioTables() {
        val result = importFile(sourceDatabase(false))

        assertFalse(result.success)
        assertTrue(result.message, result.message.contains("missing the local audio tables"))
    }

    @Test
    fun respectsCancellation() {
        val cancelled = AtomicBoolean(true)
        val result =
            LocalAudioImporter.importFromUri(
                context,
                Uri.fromFile(sourceDatabase(true)),
                null,
                cancelled,
            )

        assertFalse(result.success)
        assertTrue(result.message, result.message.contains("cancel"))
    }

    @Test
    fun keepsTheExistingDatabaseWhenImportFails() {
        val first = importFile(sourceDatabase(true))
        assertTrue(first.message, first.success)

        val target = LocalAudioDatabase.resolveDatabaseFile(context)
        val sizeBefore = target.length()

        val second = importFile(nonDatabaseFile("broken"))

        assertFalse(second.success)
        assertTrue("previous database was removed", target.isFile)
        assertEquals(sizeBefore, target.length())
        assertFalse("temporary .part file was left behind", File(target.path + ".part").exists())
    }

    @Test
    fun deletesTheDatabaseAndSidecars() {
        assertTrue(importFile(sourceDatabase(true)).success)
        val target = LocalAudioDatabase.resolveDatabaseFile(context)
        val sidecar = File(target.path + "-wal")
        assertTrue(sidecar.createNewFile())

        assertTrue(LocalAudioImporter.deleteDatabase(context))

        assertFalse(target.exists())
        assertFalse(sidecar.exists())
    }

    @Test
    fun validatesRequiredTablesAreReadable() {
        assertTrue(importFile(sourceDatabase(true)).success)

        val target = LocalAudioDatabase.resolveDatabaseFile(context)
        val database = SQLiteDatabase.openDatabase(target.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        database
            .rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='entries'", null)
            .use { cursor -> assertTrue(cursor.moveToFirst()) }
        database.close()
    }

    @Suppress("unused")
    private fun unusedIOException(): IOException = IOException("test")
}
