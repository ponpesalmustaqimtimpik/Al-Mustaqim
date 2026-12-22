package com.example

import com.example.data.local.dao.SantriDao
import com.example.data.local.entity.SantriClassEntity
import com.example.data.local.entity.SantriEntity
import com.example.data.local.repository.SantriLocalRepository
import com.example.data.repository.SimpRepository
import com.example.ui.SantriLocalViewModel
import com.example.ui.components.LazyPaginationState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StartupLifecycleResilienceTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun santriLocalViewModel_recoversGracefullyWhenRoomFlowFails() = runTest(testDispatcher) {
        val failingDao = object : SantriDao {
            override fun getAllSantri(): Flow<List<SantriEntity>> = flow {
                throw IllegalStateException("Simulated Room schema mismatch")
            }

            override fun getSantriByClass(classId: String, className: String, groupName: String): Flow<List<SantriEntity>> =
                flowOf(emptyList())

            override fun getAllClasses(): Flow<List<SantriClassEntity>> = flowOf(emptyList())
            override suspend fun insertClass(santriClass: SantriClassEntity) {}
            override suspend fun insertAllClasses(classList: List<SantriClassEntity>) {}
            override suspend fun deleteClass(santriClass: SantriClassEntity) {}
            override fun getSantriById(id: String): Flow<SantriEntity?> = flowOf(null)
            override fun getSantriByStudentId(studentId: String): Flow<SantriEntity?> = flowOf(null)
            override suspend fun findSantriByStudentId(studentId: String): SantriEntity? = null
            override fun searchSantriByName(query: String): Flow<List<SantriEntity>> = flowOf(emptyList())
            override fun getSantriByStatus(status: String): Flow<List<SantriEntity>> = flowOf(emptyList())
            override fun getSantriCount(): Flow<Int> = flow {
                throw IllegalStateException("Simulated Room count error")
            }

            override suspend fun insertSantri(santri: SantriEntity) {
                throw IllegalStateException("Simulated Room write failure")
            }

            override suspend fun insertAll(santriList: List<SantriEntity>) {}
            override suspend fun updateSantri(santri: SantriEntity) {}
            override suspend fun deleteSantri(santri: SantriEntity) {}
            override suspend fun deleteSantriById(id: String) {}
            override suspend fun deleteSantriByStudentId(studentId: String) {}
            override suspend fun deleteAllSantri() {}
            override suspend fun getAllSantriSync(): List<SantriEntity> = emptyList()
            override suspend fun getUnsyncedSantri(): List<SantriEntity> = emptyList()
            override fun observeUnsyncedCount(): Flow<Int> = flowOf(0)
            override suspend fun markAsSynced(ids: List<String>) {}
        }

        val vm = SantriLocalViewModel(SantriLocalRepository(failingDao))
        assertEquals(emptyList<SantriEntity>(), vm.allSantri.first())
        assertEquals(0, vm.santriCount.first())

        vm.onNameChange("Ahmad Fauzan")
        vm.onStudentIdChange("2026.01.555")
        vm.onRegistrationDateChange("2026-11-21")
        vm.saveNewSantri()
        advanceUntilIdle()

        val status = vm.formState.value.statusMessage.orEmpty()
        assertTrue("Error message should be reported safely instead of crashing", status.contains("Gagal menyimpan"))
    }

    @Test
    fun repositoryStartupAndSyncMethods_handleMissingContextWithoutThrowing() {
        val repo = SimpRepository()
        repo.startAutoSync(null)
        repo.performFullSync("Test offline startup", null)
        val overdueCount = repo.checkAndAutoFillOverdueAttendance(
            forceAllToday = false,
            triggerSource = "UnitTest"
        )
        assertTrue(overdueCount >= 0)
    }

    @Test
    fun lazyPaginationState_syncsAndClampsWithoutOutOfBounds() {
        val state = LazyPaginationState(initialPageSize = 20, pageStep = 20, totalCount = 5)
        assertEquals(5, state.visibleCount)
        assertEquals(false, state.hasMore)

        state.syncTotal(newTotal = 50, initialPageSize = 20)
        assertEquals(5, state.visibleCount)
        assertEquals(true, state.hasMore)

        state.loadMore()
        assertEquals(25, state.visibleCount)

        state.syncTotal(newTotal = 10, initialPageSize = 20)
        assertEquals(10, state.visibleCount)
        assertEquals(false, state.hasMore)
    }
}
