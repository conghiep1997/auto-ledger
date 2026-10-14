package com.hipeteam.autoledger

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hipeteam.autoledger.data.db.AutoLedgerDatabase
import com.hipeteam.autoledger.data.repository.ManualEntry
import com.hipeteam.autoledger.data.repository.NotificationRepository
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.source.TransactionSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestAutoLedgerApplication::class)
class CaptureProgressReviewProbeTest {
    private fun input(text: String) = NotificationInput("test.vib", "review-health", 1,
        Instant.parse("2026-10-13T00:15:00Z"), TransactionSource.VIB, text = text)

    @Test fun successfullyParsedBankNotificationUpdatesCaptureSuccess() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AutoLedgerDatabase::class.java).build()
        try {
            val repo = NotificationRepository(db)
            val notification = input("Thẻ tín dụng •••• 5443, phát sinh -81,031 ₫ vào lúc 07:12 13/10/2026.")
            repo.ingest(notification)
            assertEquals(1, repo.transactions.first().size)
            assertEquals("PARSED", repo.raw.first().single().parseStatus)
            assertEquals(notification.receivedAt.toEpochMilli(), db.ledgerDao().lastConfirmedCapture().first())
        } finally { db.close() }
    }

    @Test fun manuallyConfirmedBankNotificationUpdatesCaptureSuccess() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AutoLedgerDatabase::class.java).build()
        try {
            val repo = NotificationRepository(db)
            val notification = input("Thanh toán 81.031 VND")
            repo.ingest(notification)
            repo.confirmNotification(repo.raw.first().single().id, ManualEntry("EXPENSE", "DEBIT", 81031, null, "Review fixture"))
            assertEquals(1, repo.transactions.first().size)
            assertEquals("CONFIRMED", repo.raw.first().single().reviewState)
            assertEquals(notification.receivedAt.toEpochMilli(), db.ledgerDao().lastConfirmedCapture().first())
        } finally { db.close() }
    }
}
