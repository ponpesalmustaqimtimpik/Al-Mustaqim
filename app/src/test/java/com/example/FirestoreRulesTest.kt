package com.example

import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class FirestoreRulesTest : FirestoreEmulatorTestBase() {

  @Test
  fun `unauthenticated access to users collection is denied`() = runTest {
    auth.signOut()
    try {
      firestore.collection("users").get().await()
      fail("Expected unauthenticated query to be denied by security rules")
    } catch (e: Exception) {
      val firestoreEx = e.unwrapFirestoreException()
      assertNotNull("Expected FirebaseFirestoreException", firestoreEx)
      assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreEx?.code)
    }
  }

  @Test
  fun `authenticated user can write own user document and read it`() = runTest {
    val uid = signInTestUser("wali_bambang@test.com")
    val userDoc = firestore.collection("users").document(uid)

    val profile = mapOf(
      "id" to uid,
      "name" to "Bpk. Bambang Santoso",
      "email" to "wali_bambang@test.com",
      "role" to "Wali Santri"
    )

    userDoc.set(profile).await()

    val snapshot = userDoc.get().await()
    assertTrue(snapshot.exists())
    assertEquals("Bpk. Bambang Santoso", snapshot.getString("name"))
  }

  @Test
  fun `authenticated user can create and read student records`() = runTest {
    signInTestUser("ustaz_ahmad@test.com")
    val studentDoc = firestore.collection("students").document("san_test_001")

    val student = mapOf(
      "id" to "san_test_001",
      "nis" to "2024.01.001",
      "fullName" to "Muhammad Farhan",
      "className" to "Kelas 2 Wustho A",
      "roomName" to "Kamar Al-Fatih 03",
      "status" to "Aktif"
    )

    studentDoc.set(student).await()

    val snapshot = studentDoc.get().await()
    assertTrue(snapshot.exists())
    assertEquals("Muhammad Farhan", snapshot.getString("fullName"))
  }
}
