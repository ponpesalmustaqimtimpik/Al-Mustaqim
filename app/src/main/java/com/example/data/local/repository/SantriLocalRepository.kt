package com.example.data.local.repository

import com.example.data.local.dao.SantriDao
import com.example.data.local.entity.SantriClassEntity
import com.example.data.local.entity.SantriEntity
import kotlinx.coroutines.flow.Flow

/**
 * Repository for managing Santri data in the local Room database.
 * Abstracts DAO operations and provides a clean API for ViewModels and domain interactors.
 */
class SantriLocalRepository(private val santriDao: SantriDao) {

    /**
     * Flow emitting the complete list of Santri ordered by registration date.
     */
    val allSantri: Flow<List<SantriEntity>> = santriDao.getAllSantri()

    /**
     * Flow emitting the list of all registered Madin Classes.
     */
    val allClasses: Flow<List<SantriClassEntity>> = santriDao.getAllClasses()

    /**
     * Total number of Santri registered locally.
     */
    val santriCount: Flow<Int> = santriDao.getSantriCount()

    fun getSantriByClass(classId: String, className: String, groupName: String): Flow<List<SantriEntity>> =
        santriDao.getSantriByClass(classId, className, groupName)

    suspend fun insertClass(santriClass: SantriClassEntity) {
        santriDao.insertClass(santriClass)
    }

    suspend fun insertAllClasses(classList: List<SantriClassEntity>) {
        santriDao.insertAllClasses(classList)
    }

    suspend fun deleteClass(santriClass: SantriClassEntity) {
        santriDao.deleteClass(santriClass)
    }

    fun getSantriById(id: String): Flow<SantriEntity?> =
        santriDao.getSantriById(id)

    fun getSantriByStudentId(studentId: String): Flow<SantriEntity?> =
        santriDao.getSantriByStudentId(studentId)

    suspend fun findByStudentId(studentId: String): SantriEntity? =
        santriDao.findSantriByStudentId(studentId)

    fun searchSantri(query: String): Flow<List<SantriEntity>> =
        santriDao.searchSantriByName(query)

    fun getSantriByStatus(status: String): Flow<List<SantriEntity>> =
        santriDao.getSantriByStatus(status)

    suspend fun insertSantri(santri: SantriEntity) {
        santriDao.insertSantri(santri)
    }

    suspend fun insertAll(santriList: List<SantriEntity>) {
        santriDao.insertAll(santriList)
    }

    suspend fun updateSantri(santri: SantriEntity) {
        santriDao.updateSantri(santri)
    }

    suspend fun deleteSantri(santri: SantriEntity) {
        santriDao.deleteSantri(santri)
    }

    suspend fun deleteSantriById(id: String) {
        santriDao.deleteSantriById(id)
    }

    suspend fun deleteSantriByStudentId(studentId: String) {
        santriDao.deleteSantriByStudentId(studentId)
    }

    suspend fun deleteAll() {
        santriDao.deleteAllSantri()
    }
}
