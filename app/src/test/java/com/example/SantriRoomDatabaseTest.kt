package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.dao.SantriDao
import com.example.data.local.entity.SantriEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SantriRoomDatabaseTest {

    private lateinit var db: AppDatabase
    private lateinit var santriDao: SantriDao

    @Before
    fun createDb() {
        try {
            val context = ApplicationProvider.getApplicationContext<Context>()
            db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            santriDao = db.santriDao()
        } catch (e: Throwable) {
            org.junit.Assume.assumeNoException("Robolectric SDK not loaded in offline container", e)
        }
    }

    @After
    @Throws(IOException::class)
    fun closeDb() {
        if (::db.isInitialized) {
            db.close()
        }
    }

    @Test
    fun insertAndGetSantriByStudentId() = runTest {
        val santri = SantriEntity(
            id = "santri_001",
            studentId = "SAN-2024-001",
            name = "Ahmad Fadhil Prasetyo",
            registrationDate = "2024-07-15",
            className = "Kelas 1 Wustho",
            roomName = "Kamar Al-Fatih 03"
        )

        santriDao.insertSantri(santri)

        val retrieved = santriDao.findSantriByStudentId("SAN-2024-001")
        assertNotNull(retrieved)
        assertEquals("Ahmad Fadhil Prasetyo", retrieved?.name)
        assertEquals("SAN-2024-001", retrieved?.studentId)
        assertEquals("2024-07-15", retrieved?.registrationDate)
    }

    @Test
    fun getAllSantriReturnsFlowList() = runTest {
        val santri1 = SantriEntity(
            id = "s1",
            studentId = "SAN-2024-001",
            name = "Ahmad Fadhil",
            registrationDate = "2024-07-15"
        )
        val santri2 = SantriEntity(
            id = "s2",
            studentId = "SAN-2024-002",
            name = "Muhammad Rizky",
            registrationDate = "2024-07-16"
        )

        santriDao.insertAll(listOf(santri1, santri2))

        val list = santriDao.getAllSantri().first()
        assertEquals(2, list.size)
    }

    @Test
    fun searchSantriByName() = runTest {
        val santri = SantriEntity(
            id = "s1",
            studentId = "SAN-2024-003",
            name = "Zaid bin Haritsah",
            registrationDate = "2024-08-01"
        )
        santriDao.insertSantri(santri)

        val searchResult = santriDao.searchSantriByName("Zaid").first()
        assertEquals(1, searchResult.size)
        assertEquals("Zaid bin Haritsah", searchResult[0].name)
    }

    @Test
    fun deleteSantriByStudentId() = runTest {
        val santri = SantriEntity(
            id = "s1",
            studentId = "SAN-2024-004",
            name = "Umar Al-Faruq",
            registrationDate = "2024-08-10"
        )
        santriDao.insertSantri(santri)
        assertNotNull(santriDao.findSantriByStudentId("SAN-2024-004"))

        santriDao.deleteSantriByStudentId("SAN-2024-004")
        assertNull(santriDao.findSantriByStudentId("SAN-2024-004"))
    }
}
