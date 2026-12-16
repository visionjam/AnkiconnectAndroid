package com.kamwithk.ankiconnectandroid.routing.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * The local audio server used to build a new Room database for every request and never close it,
 * which leaked connections until it stopped responding. These tests pin the single-instance
 * behaviour that fixed it.
 */
@RunWith(RobolectricTestRunner::class)
class LocalAudioDatabaseTest {
    private lateinit var context: Context
    private lateinit var path: String

    @Before
    fun setUp() {
        LocalAudioDatabase.invalidate()
        context = ApplicationProvider.getApplicationContext()
        path = LocalAudioDatabase.resolveDatabaseFile(context).absolutePath
    }

    @After
    fun tearDown() {
        LocalAudioDatabase.invalidate()
    }

    @Test
    fun resolvesToTheAppSpecificExternalFilesDirectory() {
        val databaseFile = LocalAudioDatabase.resolveDatabaseFile(context)

        assertEquals(LocalAudioDatabase.DB_NAME, databaseFile.name)
        val externalFilesDir = context.getExternalFilesDir(null)
        if (externalFilesDir != null) {
            assertEquals(File(externalFilesDir, LocalAudioDatabase.DB_NAME), databaseFile)
        } else {
            assertEquals(File(context.filesDir, LocalAudioDatabase.DB_NAME), databaseFile)
        }
    }

    @Test
    fun reusesTheSameInstanceForTheSamePath() {
        val first: SQLiteDatabase = LocalAudioDatabase.get(context, path)
        val second: SQLiteDatabase = LocalAudioDatabase.get(context, path)

        assertSame(first, second)
    }

    @Test
    fun reopenAfterInvalidateReturnsANewInstance() {
        val first = LocalAudioDatabase.get(context, path)
        LocalAudioDatabase.invalidate()
        val second = LocalAudioDatabase.get(context, path)

        assertNotSame(first, second)
    }

    @Test
    fun usesDistinctInstancesForDistinctPaths() {
        val first = LocalAudioDatabase.get(context, path)
        val second = LocalAudioDatabase.get(context, path + ".other")

        assertNotSame(first, second)
    }
}
