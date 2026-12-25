package com.example

import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.CloudHistoryCleaner
import com.example.data.repository.FirestoreDatabaseExporter
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.GeoPoint
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Date

class FirestoreDatabaseExporterTest {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    @Test
    fun collectionInventory_coversEveryCloudHistoryAndMasterCollection() {
        val rootSet = FirestoreDatabaseExporter.ALL_ROOT_COLLECTIONS.toSet()
        val subSet = FirestoreDatabaseExporter.ALL_PESANTREN_SUBCOLLECTIONS.toSet()

        // Pastikan tidak ada duplikat
        assertEquals(FirestoreDatabaseExporter.ALL_ROOT_COLLECTIONS.size, rootSet.size)
        assertEquals(FirestoreDatabaseExporter.ALL_PESANTREN_SUBCOLLECTIONS.size, subSet.size)

        // Semua koleksi history & master santri di CloudHistoryCleaner wajib tercakup
        CloudHistoryCleaner.resolveTargetTopLevelCollections(includeStudents = true).forEach { col ->
            assertTrue("Root collection '$col' missing from FirestoreDatabaseExporter", col in rootSet)
        }
        CloudHistoryCleaner.resolveTargetPesantrenSubcollections(includeStudents = true).forEach { sub ->
            assertTrue("Subcollection '$sub' missing from FirestoreDatabaseExporter", sub in subSet)
        }

        // Koleksi master & konfigurasi penting juga wajib ikut diekspor
        listOf(
            "users",
            "teachers",
            "kitab_list",
            "madin_classes",
            "dorm_rooms",
            "institution_settings",
            "wa_message_templates",
            "consulate_regions",
            "mudik_fleets",
            "sync_devices"
        ).forEach { col ->
            assertTrue("Master/system collection '$col' missing from FirestoreDatabaseExporter", col in rootSet)
        }
        assertTrue("wa_message_templates" in subSet)
        assertTrue("pocket_money_policies" in subSet)
    }

    @Test
    fun canExportDatabase_allowsOnlySuperAdminAndAdmin() {
        UserRole.entries.forEach { role ->
            val user = UserProfile(
                id = "u_${role.name}",
                name = role.title,
                role = role,
                email = "${role.name.lowercase()}@almustaqim.id",
                phone = "08123456789"
            )
            val expected = role == UserRole.SUPER_ADMIN || role == UserRole.ADMIN
            assertEquals(
                "Unexpected export permission for role ${role.name}",
                expected,
                FirestoreDatabaseExporter.canExportDatabase(user)
            )
        }
    }

    @Test
    fun sanitizeDocumentMap_redactsSensitiveCredentialsRecursively() {
        val rawDoc = mapOf(
            "username" to "admin_pesantren",
            "password" to "Rahasia123!",
            "studentPassword" to "santri_pass",
            "guardianPassword" to "wali_pass",
            "pin" to "135790",
            "pinHash" to "9f86d081884c7d659a2feaa0c55ad015",
            "salt" to "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4",
            "pinSalt" to "00112233445566778899aabbccddeeff",
            "fcmToken" to "fcm-token-xyz",
            "nested" to mapOf(
                "apiKey" to "secret-api-key",
                "fullName" to "Ahmad Zaky"
            ),
            "pinjam" to "Kitab Fiqih",
            "saltValueNote" to "konstanta non-kredensial"
        )

        val redacted = FirestoreDatabaseExporter.sanitizeDocumentMap(
            raw = rawDoc,
            redactSensitiveCredentials = true
        )

        assertEquals("admin_pesantren", redacted["username"])
        assertEquals(FirestoreDatabaseExporter.REDACTED_PLACEHOLDER, redacted["password"])
        assertEquals(FirestoreDatabaseExporter.REDACTED_PLACEHOLDER, redacted["studentPassword"])
        assertEquals(FirestoreDatabaseExporter.REDACTED_PLACEHOLDER, redacted["guardianPassword"])
        assertEquals(FirestoreDatabaseExporter.REDACTED_PLACEHOLDER, redacted["pin"])
        assertEquals(FirestoreDatabaseExporter.REDACTED_PLACEHOLDER, redacted["pinHash"])
        assertEquals(FirestoreDatabaseExporter.REDACTED_PLACEHOLDER, redacted["salt"])
        assertEquals(FirestoreDatabaseExporter.REDACTED_PLACEHOLDER, redacted["pinSalt"])
        assertEquals(FirestoreDatabaseExporter.REDACTED_PLACEHOLDER, redacted["fcmToken"])
        @Suppress("UNCHECKED_CAST")
        val nested = redacted["nested"] as Map<String, Any?>
        assertEquals(FirestoreDatabaseExporter.REDACTED_PLACEHOLDER, nested["apiKey"])
        assertEquals("Ahmad Zaky", nested["fullName"])
        // Pastikan kata non-sensitif seperti "pinjam" tidak ikut tersamarkan
        assertEquals("Kitab Fiqih", redacted["pinjam"])
        // Field yang diawali "salt" tetapi bukan material kredensial tetap diredaksi secara
        // konservatif (fail-closed) karena tidak dapat dibedakan dari salt PIN sungguhan.
        assertEquals(FirestoreDatabaseExporter.REDACTED_PLACEHOLDER, redacted["saltValueNote"])
    }

    @Test
    fun isSensitiveFieldKey_redactsSaltVariantsButNotOrdinaryFields() {
        assertTrue(FirestoreDatabaseExporter.isSensitiveFieldKey("salt"))
        assertTrue(FirestoreDatabaseExporter.isSensitiveFieldKey("Salt"))
        assertTrue(FirestoreDatabaseExporter.isSensitiveFieldKey("pin_salt"))
        assertTrue(FirestoreDatabaseExporter.isSensitiveFieldKey("passwordSalt"))
        assertTrue(FirestoreDatabaseExporter.isSensitiveFieldKey("salt_hash"))
        assertFalse(FirestoreDatabaseExporter.isSensitiveFieldKey("name"))
        assertFalse(FirestoreDatabaseExporter.isSensitiveFieldKey("pinjam"))
        assertFalse(FirestoreDatabaseExporter.isSensitiveFieldKey("studentId"))
    }

    @Test
    fun serializeExportEnvelopeToJson_producesDeterministicValidJsonAndSha256() {
        val admin = UserProfile(
            id = "usr_admin",
            name = "Admin Utama",
            role = UserRole.ADMIN,
            email = "admin@almustaqim.id",
            phone = "08123456789"
        )
        val rootCollections = mapOf(
            "students" to mapOf(
                "st_01" to mapOf(
                    "fullName" to "Muhammad Fadhil",
                    "pocketMoney" to 50_000L,
                    "createdAt" to Timestamp(Date(1_765_000_000_000L)),
                    "homeLocation" to GeoPoint(-7.35, 110.52),
                    "signatureBlob" to Blob.fromBytes(byteArrayOf(0x0A, 0x1B, 0x2C))
                )
            ),
            "users" to mapOf(
                "usr_01" to mapOf(
                    "username" to "ustadz_ali",
                    "password" to "topsecret"
                )
            )
        )
        val subcollections = mapOf(
            "discipline_notifications" to mapOf(
                "notif_1" to mapOf("title" to "Catatan Kedisiplinan", "read" to false)
            )
        )

        val json1 = FirestoreDatabaseExporter.serializeExportEnvelopeToJson(
            actor = admin,
            databaseId = "al-mustaqim-db",
            rootCollectionsData = rootCollections,
            pesantrenRootDocData = mapOf("institution" to "Al-Mustaqim"),
            pesantrenSubcollectionsData = subcollections,
            failedCollections = emptyList(),
            redactSensitiveCredentials = true,
            exportedAtEpochMs = 1_765_000_000_000L
        )
        val json2 = FirestoreDatabaseExporter.serializeExportEnvelopeToJson(
            actor = admin,
            databaseId = "al-mustaqim-db",
            rootCollectionsData = rootCollections,
            pesantrenRootDocData = mapOf("institution" to "Al-Mustaqim"),
            pesantrenSubcollectionsData = subcollections,
            failedCollections = emptyList(),
            redactSensitiveCredentials = true,
            exportedAtEpochMs = 1_765_000_000_000L
        )

        assertEquals(json1, json2)
        assertEquals(
            FirestoreDatabaseExporter.computeSha256Hex(json1),
            FirestoreDatabaseExporter.computeSha256Hex(json2)
        )
        assertNotEquals(
            FirestoreDatabaseExporter.computeSha256Hex(json1),
            FirestoreDatabaseExporter.computeSha256Hex("$json1 ")
        )

        val parsed = mapAdapter.fromJson(json1)!!
        @Suppress("UNCHECKED_CAST")
        val metadata = parsed["metadata"] as Map<String, Any?>
        assertEquals(FirestoreDatabaseExporter.EXPORT_FORMAT_VERSION, metadata["format"])
        assertEquals(true, metadata["credentialsRedacted"])
        assertEquals(4.0, (metadata["totalDocuments"] as Number).toDouble(), 0.001)

        assertFalse("Raw secret must not appear in redacted JSON export", json1.contains("topsecret"))
        assertTrue(json1.contains(FirestoreDatabaseExporter.REDACTED_PLACEHOLDER))
        assertTrue(json1.contains("0a1b2c"))
    }

    @Test
    fun resolveSafeExportFile_preventsDirectoryTraversalOutsideExportDir() {
        val tempDir = Files.createTempDirectory("firestore_export_test").toFile()
        try {
            val canonicalRoot = tempDir.canonicalFile

            val traversal1 = FirestoreDatabaseExporter.resolveSafeExportFile(tempDir, "../../etc/passwd")
            assertTrue(traversal1.canonicalFile.path.startsWith(canonicalRoot.path + File.separator))
            assertTrue(traversal1.name.endsWith(".json"))
            assertFalse(traversal1.name.contains(".."))

            val traversal2 = FirestoreDatabaseExporter.resolveSafeExportFile(tempDir, "..\\..\\secret.exe")
            assertTrue(traversal2.canonicalFile.path.startsWith(canonicalRoot.path + File.separator))
            assertTrue(traversal2.name.endsWith(".json"))

            val blankFallback = FirestoreDatabaseExporter.resolveSafeExportFile(tempDir, "   ", epochMs = 1_765_000_000_000L)
            assertTrue(blankFallback.canonicalFile.path.startsWith(canonicalRoot.path + File.separator))
            assertTrue(blankFallback.name.startsWith("firestore_full_export_"))
            assertTrue(blankFallback.name.endsWith(".json"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun confinedPreviewAndDelete_refuseOutsideFilesAndTruncateLongJson() {
        val parentTemp = Files.createTempDirectory("firestore_confinement_root").toFile()
        val exportDir = File(parentTemp, "exports").apply { mkdirs() }
        val outsideFile = File(parentTemp, "outside_secret.json").apply {
            writeText("{\"secret\": \"must-not-read-or-delete\"}")
        }
        val insideJson = File(exportDir, "backup_1.json").apply {
            writeText("{\"data\": \"" + "A".repeat(250) + "\"}")
        }
        val insideNonJson = File(exportDir, "notes.txt").apply {
            writeText("keep-me")
        }

        try {
            assertEquals(null, FirestoreDatabaseExporter.resolveConfinedExistingFile(exportDir, outsideFile))
            assertEquals(null, FirestoreDatabaseExporter.readExportPreview(exportDir, outsideFile))
            assertFalse(FirestoreDatabaseExporter.deleteExportedJsonFile(exportDir, outsideFile))
            assertTrue("Outside file must never be deleted", outsideFile.exists())

            assertFalse("Non-JSON file must not be deleted", FirestoreDatabaseExporter.deleteExportedJsonFile(exportDir, insideNonJson))
            assertTrue(insideNonJson.exists())

            val truncatedPreview = FirestoreDatabaseExporter.readExportPreview(exportDir, insideJson, maxChars = 64)!!
            assertTrue(truncatedPreview.contains("pratinjau dibatasi hingga 64 karakter"))
            assertTrue(truncatedPreview.startsWith("{\"data\": \""))

            assertTrue(FirestoreDatabaseExporter.deleteExportedJsonFile(exportDir, insideJson))
            assertFalse(insideJson.exists())
        } finally {
            parentTemp.deleteRecursively()
        }
    }
}
