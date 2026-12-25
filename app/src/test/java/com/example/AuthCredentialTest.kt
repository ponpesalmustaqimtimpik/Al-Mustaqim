package com.example

import com.example.data.model.Gender
import com.example.data.model.Student
import com.example.data.model.UserRole
import com.example.data.repository.SimpRepository
import com.example.util.PasswordHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

/**
 * Unit test untuk memverifikasi hashing PBKDF2 kredensial santri, wali santri, dan staf pengurus
 * serta memastikan tidak terjadi bug double-hashing saat proses [SimpRepository.loginWithCredentials].
 */
class AuthCredentialTest {

    private lateinit var repository: SimpRepository

    private fun isPbkdf2Hash(value: String): Boolean =
        PasswordHasher.isPbkdf2Hash(value)

    @Before
    fun setUp() {
        repository = SimpRepository()
    }

    @Test
    fun addStudent_generatesPbkdf2HashAndAllowsImmediateStudentAndGuardianLogin() {
        val newStudent = Student(
            id = "san_auth_test_01",
            nis = "2026.07.777",
            nisn = "0077889900",
            fullName = "Ahmad Rayyan Hakiki",
            nickName = "Rayyan",
            gender = Gender.PUTRA,
            birthPlaceDate = "Semarang, 12 Maret 2012",
            address = "Susukan, Kab. Semarang",
            className = "Kelas 1 Ula",
            roomName = "Kamar Abu Bakar",
            halaqahGroup = "Halaqah Tahfidz 1",
            guardianId = "grd_auth_test_01",
            guardianName = "H. Ridwan Kamil",
            guardianPhone = "081299887766",
            guardianRelation = "Ayah",
            entryYear = "2026",
            studentUsername = "rayyan.777",
            studentPassword = "",
            guardianUsername = "wali.rayyan.777",
            guardianPassword = ""
        )

        val reveal = repository.addStudent(newStudent)
        val studentEntry = reveal.entries.find { it.roleLabel == "Santri" }
        val guardianEntry = reveal.entries.find { it.roleLabel == "Wali Santri" }

        assertNotNull("Kredensial sementara Santri harus dikembalikan satu kali", studentEntry)
        assertNotNull("Kredensial sementara Wali Santri harus dikembalikan satu kali", guardianEntry)

        val stPlain = studentEntry!!.temporaryPassword
        val grdPlain = guardianEntry!!.temporaryPassword

        val storedStudent = repository.students.value.find { it.id == newStudent.id }
        assertNotNull(storedStudent)
        assertTrue(
            "Password Santri tersimpan wajib berupa hash PBKDF2",
            isPbkdf2Hash(storedStudent!!.studentPassword)
        )
        assertTrue(
            "Password Wali Santri tersimpan wajib berupa hash PBKDF2",
            isPbkdf2Hash(storedStudent.guardianPassword)
        )
        assertNotEquals(stPlain, storedStudent.studentPassword)
        assertNotEquals(grdPlain, storedStudent.guardianPassword)
        assertTrue(PasswordHasher.verifyPassword(stPlain, storedStudent.studentPassword))
        assertTrue(PasswordHasher.verifyPassword(grdPlain, storedStudent.guardianPassword))

        // Verifikasi login langsung dengan password plaintext sementara harus berhasil tanpa double-hashing
        val loggedStudent = repository.loginWithCredentials(studentEntry.username, stPlain)
        assertNotNull("Login santri baru wajib berhasil", loggedStudent)
        assertEquals(UserRole.STUDENT, loggedStudent?.role)
        assertEquals(newStudent.id, loggedStudent?.linkedStudentId)

        val loggedGuardian = repository.loginWithCredentials(guardianEntry.username, grdPlain)
        assertNotNull("Login wali santri baru wajib berhasil", loggedGuardian)
        assertEquals(UserRole.GUARDIAN, loggedGuardian?.role)
        assertEquals(newStudent.id, loggedGuardian?.linkedStudentId)

        // Verifikasi password salah ditolak
        assertNull(repository.loginWithCredentials(studentEntry.username, "SalahPassword123"))
        assertNull(repository.loginWithCredentials(guardianEntry.username, "SalahPassword123"))
    }

    @Test
    fun addStudent_withExplicitPlainPasswordsHashesAndLogsInCorrectly() {
        val explicitStudentPass = "SantriHebat2026!"
        val explicitGuardianPass = "WaliAmanah2026!"

        val student = Student(
            id = "san_auth_test_02",
            nis = "2026.08.888",
            nisn = "0088990011",
            fullName = "Siti Aisyah Az-Zahra",
            nickName = "Aisyah",
            gender = Gender.PUTRI,
            birthPlaceDate = "Salatiga, 04 Juli 2012",
            address = "Tingkir, Salatiga",
            className = "Kelas 2 Wustho",
            roomName = "Kamar Khadijah",
            halaqahGroup = "Halaqah Putri 1",
            guardianId = "grd_auth_test_02",
            guardianName = "Hj. Siti Aminah",
            guardianPhone = "081355667788",
            guardianRelation = "Ibu",
            entryYear = "2026",
            studentUsername = "aisyah.888",
            studentPassword = explicitStudentPass,
            guardianUsername = "wali.aisyah.888",
            guardianPassword = explicitGuardianPass
        )

        repository.addStudent(student)

        val stored = repository.students.value.find { it.id == student.id }!!
        assertTrue(isPbkdf2Hash(stored.studentPassword))
        assertTrue(isPbkdf2Hash(stored.guardianPassword))
        assertTrue(PasswordHasher.verifyPassword(explicitStudentPass, stored.studentPassword))
        assertTrue(PasswordHasher.verifyPassword(explicitGuardianPass, stored.guardianPassword))

        val stLogin = repository.loginWithCredentials("aisyah.888", explicitStudentPass)
        assertNotNull(stLogin)
        assertEquals(UserRole.STUDENT, stLogin?.role)

        val grdLogin = repository.loginWithCredentials("wali.aisyah.888", explicitGuardianPass)
        assertNotNull(grdLogin)
        assertEquals(UserRole.GUARDIAN, grdLogin?.role)
    }

    @Test
    fun updateManagedUserRoleAndCredentials_storesPbkdf2HashAndAllowsImmediateLogin() {
        // Akun default Super Admin ter-hash PBKDF2 harus bisa login langsung
        val superAdminLogin = repository.loginWithCredentials("widodo", "135790")
        assertNotNull("Login Super Admin default harus berhasil", superAdminLogin)
        assertEquals(UserRole.SUPER_ADMIN, superAdminLogin?.role)

        val newPass = "BendaharaAman2026!"
        val newUsername = "bendahara.baru"
        val reveal = repository.updateManagedUserRoleAndCredentials(
            userId = "usr_treasurer",
            newRole = UserRole.TREASURER,
            newTitle = "Bendahara Keuangan Utama",
            newUsername = newUsername,
            newPassword = newPass,
            isActive = true
        )

        assertNotNull("Super Admin wajib menerima hasil pembaruan kredensial", reveal)
        assertEquals(1, reveal!!.entries.size)
        assertEquals(newPass, reveal.entries.first().temporaryPassword)

        val updatedUser = repository.managedUsers.value.find { it.id == "usr_treasurer" }
        assertNotNull(updatedUser)
        assertTrue(
            "Password staf di managedUsers wajib berupa hash PBKDF2",
            isPbkdf2Hash(updatedUser!!.password)
        )
        assertNotEquals(newPass, updatedUser.password)
        assertTrue(PasswordHasher.verifyPassword(newPass, updatedUser.password))

        // Login dengan kredensial baru wajib langsung berhasil tanpa double-hashing
        val treasurerLogin = repository.loginWithCredentials(newUsername, newPass)
        assertNotNull("Login staf setelah pembaruan kredensial wajib berhasil", treasurerLogin)
        assertEquals("usr_treasurer", treasurerLogin?.id)
        assertEquals(UserRole.TREASURER, treasurerLogin?.role)

        // Kredensial lama / sandi salah harus ditolak
        assertNull(repository.loginWithCredentials("bendahara", "admin123"))
        assertNull(repository.loginWithCredentials(newUsername, "PasswordSalah"))
    }

    @Test
    fun freshRepository_currentUserIsGuestWithoutPrivileges() {
        val fresh = SimpRepository()
        val guest = fresh.currentUser.value
        assertTrue(guest.id.isBlank())
        assertFalse(guest.isActive)
        assertEquals(UserRole.STUDENT, guest.role)
        assertFalse(guest.role.canManageUserCredentials)
        assertFalse(guest.role.canManageSystem)
        assertFalse(guest.role.canManageFinance)
        assertFalse(guest.role.canManageStudents)
        assertFalse(guest.role.canAccessBackup)
    }

    @Test
    fun logout_resetsCurrentUserToGuestWithoutPrivileges() {
        val fresh = SimpRepository()
        val loggedIn = fresh.loginWithCredentials("widodo", "135790")
        assertNotNull(loggedIn)
        fresh.onUserSessionSignedOut()
        val afterLogout = fresh.currentUser.value
        assertTrue(afterLogout.id.isBlank())
        assertFalse(afterLogout.isActive)
        assertFalse(afterLogout.role.canManageUserCredentials)
    }
}
