package com.example.data.model

/**
 * Model data Asrama & Kamar Santri di Pondok Pesantren Al-Mustaqim.
 */
data class DormRoom(
    val id: String,
    val namaKamar: String,
    val namaGedung: String, // e.g., "Komplek Al-Falah (Putra)", "Komplek Khadijah (Putri)"
    val kapasitasMaksimal: Int = 30,
    val idKetuaKamar: String = "",
    val namaKetuaKamar: String = "",
    val gender: Gender = Gender.PUTRA,
    val description: String = ""
) {
    /**
     * Menghitung persentase keterisian kamar (0.0f - 1.0f)
     */
    fun calculateOccupancyPercentage(currentOccupants: Int): Float {
        if (kapasitasMaksimal <= 0) return 0f
        return (currentOccupants.toFloat() / kapasitasMaksimal.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Memeriksa apakah kamar sudah penuh
     */
    fun isFull(currentOccupants: Int): Boolean = currentOccupants >= kapasitasMaksimal
}

/**
 * Model permintaan mutasi/pindah kamar santri
 */
data class MoveStudentRoomRequest(
    val studentId: String,
    val studentName: String,
    val originRoomId: String,
    val originRoomName: String,
    val targetRoomId: String,
    val targetRoomName: String,
    val reason: String = "Pemerataan kapasitas asrama",
    val movedBy: String = "Musyrif Asrama"
)

/**
 * Mengembalikan daftar santri yang benar-benar ditempatkan pada [room].
 * Mencocokkan berdasarkan [Student.roomId] terlebih dahulu agar akurat.
 * Fallback ke kecocokan persis nama kamar hanya bila [Student.roomId] kosong.
 */
fun findOccupantsForRoom(room: DormRoom, students: List<Student>): List<Student> {
    val targetId = room.id.trim()
    val targetName = room.namaKamar.trim()
    return students
        .distinctBy { it.id }
        .filter { student ->
            val stRoomId = student.roomId.trim()
            if (stRoomId.isNotEmpty() && targetId.isNotEmpty()) {
                stRoomId == targetId
            } else {
                val stRoomName = student.roomName.trim()
                stRoomName.isNotEmpty() && targetName.isNotEmpty() && stRoomName.equals(targetName, ignoreCase = true)
            }
        }
}

/**
 * Menghitung total santri unik yang menempati kamar-kamar pada daftar [rooms] tanpa hitung ganda.
 */
fun countTotalAssignedOccupants(rooms: List<DormRoom>, students: List<Student>): Int {
    val assignedIds = mutableSetOf<String>()
    for (room in rooms) {
        findOccupantsForRoom(room, students).forEach { assignedIds.add(it.id) }
    }
    return assignedIds.size
}

