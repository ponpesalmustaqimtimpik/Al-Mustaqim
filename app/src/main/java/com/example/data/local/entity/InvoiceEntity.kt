package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus

/**
 * Room Entity for persistent offline backup of student monthly invoices (tagihan syahriah).
 */
@Entity(
    tableName = "invoices",
    indices = [Index(value = ["student_id"])]
)
data class InvoiceEntity(
    @PrimaryKey
    val id: String,

    @ColumnInfo(name = "invoice_number")
    val invoiceNumber: String,

    @ColumnInfo(name = "student_id")
    val studentId: String,

    @ColumnInfo(name = "student_name")
    val studentName: String,

    @ColumnInfo(name = "guardian_name")
    val guardianName: String,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "category")
    val category: String,

    @ColumnInfo(name = "amount")
    val amount: Long,

    @ColumnInfo(name = "paid_amount")
    val paidAmount: Long = 0L,

    @ColumnInfo(name = "due_date")
    val dueDate: String,

    @ColumnInfo(name = "created_at")
    val createdAt: String,

    @ColumnInfo(name = "status")
    val status: String = InvoiceStatus.BELUM_LUNAS.name,

    @ColumnInfo(name = "description")
    val description: String = "",

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false
) {
    fun toDomain(): Invoice {
        val resolvedStatus = runCatching { InvoiceStatus.valueOf(status) }.getOrDefault(InvoiceStatus.BELUM_LUNAS)
        return Invoice(
            id = id,
            invoiceNumber = invoiceNumber,
            studentId = studentId,
            studentName = studentName,
            guardianName = guardianName,
            title = title,
            category = category,
            amount = amount,
            paidAmount = paidAmount,
            dueDate = dueDate,
            createdAt = createdAt,
            status = resolvedStatus,
            description = description
        )
    }

    companion object {
        fun fromDomain(
            invoice: Invoice,
            isSynced: Boolean = false,
            updatedAt: Long = System.currentTimeMillis()
        ): InvoiceEntity {
            return InvoiceEntity(
                id = invoice.id,
                invoiceNumber = invoice.invoiceNumber,
                studentId = invoice.studentId,
                studentName = invoice.studentName,
                guardianName = invoice.guardianName,
                title = invoice.title,
                category = invoice.category,
                amount = invoice.amount,
                paidAmount = invoice.paidAmount,
                dueDate = invoice.dueDate,
                createdAt = invoice.createdAt,
                status = invoice.status.name,
                description = invoice.description,
                updatedAt = updatedAt,
                isSynced = isSynced
            )
        }
    }
}
