package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType

/**
 * Room Entity for persistent offline backup of student pocket money transactions.
 */
@Entity(
    tableName = "pocket_money_transactions",
    indices = [Index(value = ["student_id"])]
)
data class PocketMoneyTransactionEntity(
    @PrimaryKey
    val id: String,

    @ColumnInfo(name = "student_id")
    val studentId: String,

    @ColumnInfo(name = "student_name")
    val studentName: String,

    @ColumnInfo(name = "type")
    val type: String,

    @ColumnInfo(name = "amount")
    val amount: Long,

    @ColumnInfo(name = "category_purpose")
    val categoryPurpose: String,

    @ColumnInfo(name = "date")
    val date: String,

    @ColumnInfo(name = "reference_no")
    val referenceNo: String,

    @ColumnInfo(name = "recorded_by")
    val recordedBy: String,

    @ColumnInfo(name = "notes")
    val notes: String = "",

    @ColumnInfo(name = "cycle_number")
    val cycleNumber: Int = 1,

    @ColumnInfo(name = "is_archived_depleted")
    val isArchivedDepleted: Boolean = false,

    @ColumnInfo(name = "status")
    val status: String = PocketMoneyTransaction.STATUS_COMPLETED,

    @ColumnInfo(name = "debt_amount")
    val debtAmount: Long = 0L,

    @ColumnInfo(name = "repaid_amount")
    val repaidAmount: Long = 0L,

    @ColumnInfo(name = "repaid_at")
    val repaidAt: String = "",

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false
) {
    fun toDomain(): PocketMoneyTransaction {
        val resolvedType = runCatching { PocketMoneyType.valueOf(type) }.getOrDefault(PocketMoneyType.OUT)
        return PocketMoneyTransaction(
            id = id,
            studentId = studentId,
            studentName = studentName,
            type = resolvedType,
            amount = amount,
            categoryPurpose = categoryPurpose,
            date = date,
            referenceNo = referenceNo,
            recordedBy = recordedBy,
            notes = notes,
            cycleNumber = cycleNumber,
            isArchivedDepleted = isArchivedDepleted,
            status = status,
            debtAmount = debtAmount,
            repaidAmount = repaidAmount,
            repaidAt = repaidAt
        )
    }

    companion object {
        fun fromDomain(
            tx: PocketMoneyTransaction,
            isSynced: Boolean = false,
            updatedAt: Long = System.currentTimeMillis()
        ): PocketMoneyTransactionEntity {
            return PocketMoneyTransactionEntity(
                id = tx.id,
                studentId = tx.studentId,
                studentName = tx.studentName,
                type = tx.type.name,
                amount = tx.amount,
                categoryPurpose = tx.categoryPurpose,
                date = tx.date,
                referenceNo = tx.referenceNo,
                recordedBy = tx.recordedBy,
                notes = tx.notes,
                cycleNumber = tx.cycleNumber,
                isArchivedDepleted = tx.isArchivedDepleted,
                status = tx.status,
                debtAmount = tx.debtAmount,
                repaidAmount = tx.repaidAmount,
                repaidAt = tx.repaidAt,
                updatedAt = updatedAt,
                isSynced = isSynced
            )
        }
    }
}
