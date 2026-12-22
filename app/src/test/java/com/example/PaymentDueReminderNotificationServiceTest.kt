package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.service.PaymentDueReminderNotificationService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PaymentDueReminderNotificationServiceTest {

    private lateinit var reminderService: PaymentDueReminderNotificationService

    @Before
    fun setUp() {
        reminderService = PaymentDueReminderNotificationService()
        reminderService.clearNotificationDebounceCache()
    }

    @Test
    fun evaluateAndNotifyDueInvoices_triggersNotification_forApproachingInvoice() {
        val dueInvoice = Invoice(
            id = "inv_due_001",
            invoiceNumber = "INV-202610-001",
            studentId = "san_001",
            studentName = "Ahmad Zaki",
            guardianName = "H. Hendro",
            title = "Syahriah Bulan Oktober 2026",
            category = "Syahriah Bulanan",
            amount = 350_000L,
            paidAmount = 0L,
            dueDate = "Hari ini",
            createdAt = "01 Okt 2026",
            status = InvoiceStatus.BELUM_LUNAS
        )

        val events = reminderService.evaluateAndNotifyDueInvoices(
            context = null,
            invoices = listOf(dueInvoice),
            forceNotify = false
        )

        assertEquals(1, events.size)
        val event = events.first()
        assertEquals("inv_due_001", event.invoiceId)
        assertEquals("Ahmad Zaki", event.studentName)
        assertEquals(350_000L, event.remainingAmount)
        assertNotNull(reminderService.lastReminderEvent.value)
    }

    @Test
    fun evaluateAndNotifyDueInvoices_skipsPaidInvoices() {
        val paidInvoice = Invoice(
            id = "inv_paid_001",
            invoiceNumber = "INV-202610-002",
            studentId = "san_002",
            studentName = "Fathimah Zahra",
            guardianName = "H. Mansyur",
            title = "Syahriah Bulan Oktober 2026",
            category = "Syahriah Bulanan",
            amount = 350_000L,
            paidAmount = 350_000L,
            dueDate = "Hari ini",
            createdAt = "01 Okt 2026",
            status = InvoiceStatus.LUNAS
        )

        val events = reminderService.evaluateAndNotifyDueInvoices(
            context = null,
            invoices = listOf(paidInvoice),
            forceNotify = false
        )

        assertEquals(0, events.size)
    }

    @Test
    fun evaluateAndNotifyDueInvoices_debouncesDuplicateNotificationForSameBalance() {
        val dueInvoice = Invoice(
            id = "inv_due_003",
            invoiceNumber = "INV-202610-003",
            studentId = "san_003",
            studentName = "Muhammad Bilal",
            guardianName = "Ust. Umar",
            title = "Uang Asrama & Dapur",
            category = "Asrama",
            amount = 250_000L,
            paidAmount = 0L,
            dueDate = "Besok",
            createdAt = "01 Okt 2026",
            status = InvoiceStatus.BELUM_LUNAS
        )

        // First notification should be dispatched
        val firstRun = reminderService.evaluateAndNotifyDueInvoices(
            context = null,
            invoices = listOf(dueInvoice),
            forceNotify = false
        )
        assertEquals(1, firstRun.size)

        // Second notification with identical remaining balance should be debounced
        val secondRun = reminderService.evaluateAndNotifyDueInvoices(
            context = null,
            invoices = listOf(dueInvoice),
            forceNotify = false
        )
        assertEquals(0, secondRun.size)

        // Third notification with forceNotify = true should bypass debounce
        val forcedRun = reminderService.evaluateAndNotifyDueInvoices(
            context = null,
            invoices = listOf(dueInvoice),
            forceNotify = true
        )
        assertEquals(1, forcedRun.size)
    }
}
