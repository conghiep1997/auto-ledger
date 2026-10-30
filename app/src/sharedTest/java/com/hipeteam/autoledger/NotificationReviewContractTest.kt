package com.hipeteam.autoledger

import android.content.Context
import androidx.room.Room
import com.hipeteam.autoledger.data.db.*
import com.hipeteam.autoledger.data.repository.*
import com.hipeteam.autoledger.notification.NotificationInput
import com.hipeteam.autoledger.parser.*
import com.hipeteam.autoledger.source.TransactionSource
import com.hipeteam.autoledger.transaction.model.*
import com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import java.time.Instant

abstract class NotificationReviewContractTest {
    protected abstract fun context(): Context
    @Test fun reopenedNonMonetaryReviewSurvivesRecoveryRecreationAndReprocessing() = runBlocking {
        repo.ingest(sample("reopened-noise").copy(text = "Payment successful"))
        val raw = repo.raw.first().single()
        assertEquals("DISMISSED",raw.reviewState)
        repo.dismissNotification(raw.id,false)
        val recreated = NotificationRepository(db)
        recreated.resumePending()
        recreated.reprocess()
        recreated.resumePending()
        val reopened = requireNotNull(db.ledgerDao().raw(raw.id))
        assertEquals("OPEN",reopened.reviewState)
        assertEquals("USER_REOPENED_REVIEW:" + raw.reason,reopened.reason)
        assertEquals(1,recreated.reviewCount.first())
        assertTrue(recreated.transactions.first().isEmpty())
    }
    @Test fun historicalCleanupExcludesPendingAndRetryableRows() = runBlocking {
        val dao = db.ledgerDao()
        val ids = listOf("PENDING","RETRYABLE_ERROR","UNSUPPORTED","INVALID","AMBIGUOUS").mapIndexed { index,status ->
            val id = requireNotNull(repo.capture(sample("state-$index").copy(text = "Payment successful")))
            dao.updateRaw(requireNotNull(dao.raw(id)).copy(parseStatus = status, reviewState = "OPEN"))
            id
        }
        assertEquals(ids.drop(2),dao.openReviewBatch(0,ids.last()).map { it.id })
    }
    @Test fun learnedWalletDebitIsCapturedAndBookedWithoutCurrencyOrSign() = runBlocking {
        val source = com.hipeteam.autoledger.source.ExtendedSource("test.wallet","Wallet",accountType = AccountType.WALLET,
            rules = listOf(GenericNotificationParser.learn("Paid 50000","50000",TransactionType.EXPENSE)))
        val configured = NotificationRepository(db,extendedSources = { listOf(source) })
        configured.ingest(sample("learned-wallet").copy(packageName = source.packageName,source = TransactionSource.GENERIC,title = null,text = "Paid 60000"))
        assertEquals("PARSED",configured.raw.first().single().parseStatus)
        assertEquals(60000L,configured.transactions.first().single().amount)
        assertEquals(0,configured.reviewCount.first())
    }
    @Test fun historicalNoiseCleanupCrossesPagesAndPreservesDecisions() = runBlocking {
        val dao = db.ledgerDao()
        for(index in 0..54) {
            val id = requireNotNull(repo.capture(sample("old-noise-$index").copy(text = "Payment successful")))
            val raw = requireNotNull(dao.raw(id))
            dao.updateRaw(raw.copy(parseStatus = "UNSUPPORTED"))
        }
        repo.ingest(sample("already-confirmed"))
        val confirmed = repo.reviewNotifications(false,0).first().first { it.notificationKey == "already-confirmed" }
        repo.confirmNotification(confirmed.id,entry())
        repo.resumePending()
        assertEquals(0,repo.reviewCount.first())
        assertEquals(55,repo.raw.first().count { it.reviewState == "DISMISSED" })
        assertEquals("CONFIRMED",dao.raw(confirmed.id)?.reviewState)
        assertEquals(1,repo.transactions.first().size)
    }
    @Test fun nonMonetaryMessagesLeaveReviewButSignedAndUnclearAmountsRemain() = runBlocking {
        val ids = listOf("Payment successful", "Reference 123456", "Giao dich +50.000", "Giao dich 50.000 VND").mapIndexed { index,text ->
            requireNotNull(repo.capture(sample("money-evidence-$index").copy(text = text)))
        }
        // Includes historical failures, which recovery must remove from the open queue.
        val historical = requireNotNull(db.ledgerDao().raw(ids.first()))
        db.ledgerDao().updateRaw(historical.copy(parseStatus = "UNSUPPORTED"))
        repo.resumePending()
        assertEquals("DISMISSED",db.ledgerDao().raw(ids[0])?.reviewState)
        assertEquals("DISMISSED",db.ledgerDao().raw(ids[1])?.reviewState)
        assertEquals("OPEN",db.ledgerDao().raw(ids[2])?.reviewState)
        assertEquals("OPEN",db.ledgerDao().raw(ids[3])?.reviewState)
        assertEquals(2,repo.reviewCount.first())
        assertEquals(ids.drop(2).toSet(),repo.reviewPreviews(false,0).first().map { it.id }.toSet())
        assertEquals(ids.drop(2).toSet(),repo.reviewNotifications(false,0).first().map { it.id }.toSet())
        repo.resumePending()
        assertEquals(2,repo.reviewCount.first())
        assertEquals(4,repo.raw.first().size)
    }
    @Test fun nonTransactionNoticesAreDismissedAndExcludedFromReview() = runBlocking {
        val notices = listOf(
            "Báo cáo Chiến lược đầu tư tuần 26/10/2026 - 30/10/2026",
            "[LIVESTREAM] KÉO TRỤ HAY KÉO BẪY? | GIỮA PHIÊN CÙNG VPBANKS - 23.10.2026 - VPBankS",
            "Thông báo nâng cấp hệ thống Thẻ VIB Một số dịch vụ Thẻ sẽ tạm thời bị gián đoạn từ 20h00 - 20h10 và 23h00 - 23h20 ngày 22/10/2026.",
            "Ngày cuối nhận ưu đãi +3% lãi suất Nhập mã TANGBANG khi mở tiền gửi trực tuyến trên MyVIB ngay",
        )
        val ids = notices.mapIndexed { index, text ->
            requireNotNull(repo.capture(sample("noise-$index").copy(text = text)))
        }
        for(id in ids) {
            assertEquals("DISMISSED", db.ledgerDao().raw(id)?.reviewState)
        }
        assertEquals(0, repo.reviewCount.first())
    }
    @Test fun recoveryRecognizesOldMyVibDebitsWithoutChangingUnclearCreditsOrUserDecisions() = runBlocking {
        val source = com.hipeteam.autoledger.source.ExtendedSource("test.myvib","MyVIB")
        val configured = NotificationRepository(db,extendedSources = { listOf(source) })
        val originals = mutableListOf<Long>()
        for(route in listOf(TransactionSource.VIB,TransactionSource.GENERIC)) {
            for(amount in listOf("35,500","124,170","44,843","366,000")) {
                val event = sample("$route-$amount").copy(packageName = source.packageName,source = route,
                    text = "Thẻ tín dụng •••• 5443, phát sinh -$amount đ vào lúc 18:15 08/10/2026. Hạn mức khả dụng: 10,000,000 đ")
                val id = requireNotNull(configured.capture(event))
                val raw = requireNotNull(db.ledgerDao().raw(id))
                db.ledgerDao().updateRaw(raw.copy(parseStatus = "UNSUPPORTED",reason = "UNKNOWN_VIB_FORMAT",parserVersion = 1))
                originals.add(id)
            }
        }
        for((key,text,state) in listOf(
            Triple("credit","Thẻ tín dụng •••• 5443, phát sinh +35,500 đ vào lúc 18:15 08/10/2026.","OPEN"),
            Triple("unclear","Giao dịch 35,500 đ", "OPEN"),
            Triple("invalid-date","Thẻ tín dụng •••• 5443, phát sinh -35,500 đ vào lúc 18:15 31/02/2026.","OPEN"),
            Triple("dismissed","Thẻ tín dụng •••• 5443, phát sinh -35,500 đ vào lúc 18:15 08/10/2026.","DISMISSED"))) {
            val id = requireNotNull(configured.capture(sample(key).copy(source = TransactionSource.VIB,text = text)))
            db.ledgerDao().raw(id)?.let { db.ledgerDao().updateRaw(it.copy(parseStatus = "UNSUPPORTED",parserVersion = 1,reviewState = state)) }
        }
        configured.resumePending()
        assertEquals(8,configured.transactions.first().size)
        for(id in originals) {
            val raw = requireNotNull(db.ledgerDao().raw(id))
            val transaction = requireNotNull(db.ledgerDao().linkedTransaction(id))
            assertEquals("PARSED",raw.parseStatus)
            assertEquals("EXPENSE",transaction.parsedType)
            assertEquals(Instant.parse("2026-10-08T11:15:00Z").toEpochMilli(),transaction.transactionTime)
            assertTrue(transaction.amount in listOf(35_500L,124_170L,44_843L,366_000L))
        }
        configured.resumePending()
        assertEquals(8,configured.transactions.first().size)
        for(raw in configured.raw.first().filter { it.notificationKey in listOf("credit","unclear","dismissed","invalid-date") }) {
            assertNull(db.ledgerDao().linkedTransaction(raw.id))
            assertEquals("UNSUPPORTED",raw.parseStatus)
        }
    }
    @Test fun orderIntakeDropsNoiseBeforeSavingButKeepsFinancialEvidence() = runBlocking {
        val order = com.hipeteam.autoledger.source.ExtendedSource("com.grabtaxi.passenger","Grab",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val configured = NotificationRepository(db,extendedSources = { listOf(order) },orderDecisionWindowMs = 60_000L)
        for(text in listOf("Tài xế đã đến", "Ưu đãi giảm 50.000đ", "Đơn hàng đang giao")) {
            val event = sample(text).copy(packageName = order.packageName,source = TransactionSource.GENERIC,text = text)
            assertNull(configured.capture(event))
        }
        assertTrue(configured.raw.first().isEmpty())
        assertTrue(configured.transactions.first().isEmpty())
        val noise = sample("legacy-noise").copy(packageName = order.packageName,source = TransactionSource.GENERIC,text = "Tài xế đã đến")
        val noiseId = db.ledgerDao().insertRaw(RawNotificationEntity(deliveryIdentity = TransactionFingerprint.raw(noise),
            packageName = noise.packageName,notificationKey = noise.notificationKey,postTime = noise.postTime,
            receivedAt = noise.receivedAt.toEpochMilli(),source = noise.source.name,title = noise.title,text = noise.text,
            bigText = null,subText = null,textLines = "",groupKey = null,groupSummary = false,rawText = noise.rawText,
            parseStatus = "AMBIGUOUS",reason = "ORDER_REQUIRES_REVIEW"))
        val price = sample("price").copy(packageName = order.packageName,source = TransactionSource.GENERIC,text = "Cước chuyến đi 42.000đ")
        val id = ingestOrderEvent(configured,price)
        assertEquals("OPEN",db.ledgerDao().raw(id)?.reviewState)
        assertEquals("ORDER_REQUIRES_REVIEW",db.ledgerDao().raw(id)?.reason)
        assertNull(db.ledgerDao().linkedTransaction(id))
        configured.resumePending()
        assertEquals("DISMISSED",db.ledgerDao().raw(noiseId)?.reviewState)
        assertEquals("OPEN",db.ledgerDao().raw(id)?.reviewState)
        // A bank's unknown format remains available for confirmation; this filter is order-only.
        assertNotNull(configured.capture(sample("bank-unknown").copy(text = "Unknown bank notification")))
        configured.clearAll()
    }
    @Test fun competingOrdersUseTheirOwnAccountConfiguration() = runBlocking {
        val card = com.hipeteam.autoledger.source.ExtendedSource("test.card.orders","Card orders",
            accountType = AccountType.CREDIT_CARD,purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val ride = card.copy(packageName = "test.ride.orders",accountType = AccountType.BANK_ACCOUNT)
        val bank = ride.copy(packageName = "test.bank",purpose = com.hipeteam.autoledger.source.SourcePurpose.FINANCIAL)
        val configured = NotificationRepository(db,extendedSources = { listOf(card,ride,bank) },orderDecisionWindowMs = 60_000L)
        val timestamp = Instant.now()
        fun event(pkg: String,key: String,text: String) = sample(key).copy(packageName = pkg,
            source = TransactionSource.GENERIC,postTime = timestamp.toEpochMilli(),receivedAt = timestamp,text = text)
        // Paid alone is valid for the bank-account source, but not for a credit-card source.
        val rideId = ingestOrderEvent(configured,event(ride.packageName,"ride","Paid 50000 VND"))
        val cardId = ingestOrderEvent(configured,event(card.packageName,"card","Purchase 50000 VND"))
        configured.ingest(event(bank.packageName,"bank","Paid 50000 VND"))
        for(id in listOf(rideId,cardId)) {
            assertEquals("OPEN",db.ledgerDao().raw(id)?.reviewState)
            assertNull(db.ledgerDao().linkedTransaction(id))
        }
        assertEquals(1,configured.transactions.first().size)
        configured.clearAll()
    }

    @Test fun replacementCancelsOldTimerAndRecoverySchedulesReusedId() = runBlocking {
        val order = com.hipeteam.autoledger.source.ExtendedSource("test.rides","Ride",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val configured = NotificationRepository(db,extendedSources = { listOf(order) },orderDecisionWindowMs = 800L)
        val timestamp = Instant.now()
        val event = sample("before-restore").copy(packageName = order.packageName,source = TransactionSource.GENERIC,
            postTime = timestamp.toEpochMilli(),receivedAt = timestamp,text = "Paid 50000 VND")
        val id = ingestOrderEvent(configured,event)
        val original = requireNotNull(db.ledgerDao().raw(id))
        configured.replaceHistory {
            db.ledgerDao().clearRaw()
            db.ledgerDao().insertRaw(original.copy(deliveryIdentity = "restored-order",notificationKey = "restored-order",
                receivedAt = timestamp.plusMillis(1_200).toEpochMilli(),rawText = "Paid 70000 VND",text = "Paid 70000 VND"))
        }
        // An old job must not act on the replacement even when its raw ID is identical.
        kotlinx.coroutines.delay(1_000L)
        assertEquals("OPEN",db.ledgerDao().raw(id)?.reviewState)
        assertNull(db.ledgerDao().linkedTransaction(id))
        configured.resumePending()
        awaitOrderDecision(id)
        assertEquals(70000L,db.ledgerDao().linkedTransaction(id)?.amount)
        configured.resumePending()
        assertEquals(1,configured.transactions.first().size)
    }

    @Test fun failedHistoryReplacementKeepsOrderRecoverable() = runBlocking {
        val order = com.hipeteam.autoledger.source.ExtendedSource("test.rides","Ride",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val configured = NotificationRepository(db,extendedSources = { listOf(order) },orderDecisionWindowMs = 200L)
        val event = sample("rollback-order").copy(packageName = order.packageName,source = TransactionSource.GENERIC,
            postTime = System.currentTimeMillis(),receivedAt = Instant.now(),text = "Paid 50000 VND")
        val id = ingestOrderEvent(configured,event)
        assertTrue(runCatching {
            configured.replaceHistory {
                db.ledgerDao().clearRaw()
                error("synthetic restore failure")
            }
        }.isFailure)
        assertEquals("OPEN",db.ledgerDao().raw(id)?.reviewState)
        configured.resumePending()
        awaitOrderDecision(id)
        assertEquals(50000L,db.ledgerDao().linkedTransaction(id)?.amount)
        configured.resumePending()
        assertEquals(1,configured.transactions.first().size)
    }

    @Test fun failedOrderBookingRetainsEvidenceAndRecoveryRetriesWithoutDuplicating() = runBlocking {
        val order = com.hipeteam.autoledger.source.ExtendedSource("test.rides","Ride",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val reported = kotlinx.coroutines.CompletableDeferred<Exception>()
        val configured = NotificationRepository(db,extendedSources = { listOf(order) },orderDecisionWindowMs = 80L,
            onOrderFailure = { reported.complete(it) })
        db.openHelper.writableDatabase.execSQL("""CREATE TRIGGER fail_order_booking BEFORE INSERT ON transactions
            BEGIN SELECT RAISE(ABORT,'synthetic order write failure'); END""")
        val event = sample("failed-order").copy(packageName = order.packageName,source = TransactionSource.GENERIC,
            postTime = System.currentTimeMillis() - 1_000,receivedAt = Instant.now().minusSeconds(1),text = "Paid 50000 VND")
        val id = ingestOrderEvent(configured,event)
        kotlinx.coroutines.withTimeout(5_000) { reported.await() }
        assertTrue(configured.orderDecisionFailed.value)
        assertEquals("OPEN",db.ledgerDao().raw(id)?.reviewState)
        assertNull(db.ledgerDao().linkedTransaction(id))

        db.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_order_booking")
        configured.resumePending()
        awaitOrderDecision(id)
        assertFalse(configured.orderDecisionFailed.value)
        assertEquals("ORDER_AUTO_RECORDED",db.ledgerDao().raw(id)?.reason)
        configured.resumePending()
        assertEquals(1,configured.transactions.first().size)
    }

    @Test fun recoveryResumesAlreadyParsedOrderDecisionWithoutPendingRecords() = runBlocking {
        val order = com.hipeteam.autoledger.source.ExtendedSource("test.rides","Ride",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val event = sample("restart-order").copy(packageName = order.packageName,source = TransactionSource.GENERIC,
            postTime = System.currentTimeMillis() - 1_000,receivedAt = Instant.now().minusSeconds(1),text = "Paid 50000 VND")
        val id = requireNotNull(repo.capture(event))
        val raw = requireNotNull(db.ledgerDao().raw(id))
        // Persist the state left by parsing before process death, with no in-memory decision job.
        db.ledgerDao().updateRaw(raw.copy(parseStatus = "AMBIGUOUS",reason = "ORDER_REQUIRES_REVIEW"))
        assertTrue(db.ledgerDao().pending().isEmpty())
        val restarted = NotificationRepository(db,extendedSources = { listOf(order) },orderDecisionWindowMs = 80L)

        restarted.resumePending()
        awaitOrderDecision(id)

        assertEquals("ORDER_AUTO_RECORDED",db.ledgerDao().raw(id)?.reason)
        assertEquals(50000L,db.ledgerDao().linkedTransaction(id)?.amount)
        restarted.resumePending()
        assertEquals(1,restarted.transactions.first().size)
    }

    @Test fun lateBankKeepsProvisionalOrderWhenAnOpenOrderAlsoMatches() = runBlocking {
        verifyLateBankWithOpenOrder(50000,expectReplacement = false)
    }

    @Test fun lateBankStillReplacesProvisionalOrderWhenOpenOrderAmountDiffers() = runBlocking {
        verifyLateBankWithOpenOrder(50001,expectReplacement = true)
    }

    private suspend fun verifyLateBankWithOpenOrder(openAmount: Int,expectReplacement: Boolean) {
        val order = com.hipeteam.autoledger.source.ExtendedSource("test.rides","Ride",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val bank = com.hipeteam.autoledger.source.ExtendedSource("test.bank","Bank")
        val configured = NotificationRepository(db,extendedSources = { listOf(order,bank) },orderDecisionWindowMs = 80L)
        val timestamp = System.currentTimeMillis()
        fun event(pkg: String,key: String,offset: Long,amount: Int) = sample(key).copy(packageName = pkg,
            source = TransactionSource.GENERIC,postTime = timestamp + offset,
            receivedAt = Instant.ofEpochMilli(timestamp + offset),text = "Paid $amount VND")
        val provisionalId = ingestOrderEvent(configured,event(order.packageName,"provisional",0,50000))
        awaitOrderDecision(provisionalId)
        val provisionalTransaction = requireNotNull(db.ledgerDao().linkedTransaction(provisionalId))
        // The newer order is outside immediate matching but inside the late matching window.
        val openId = ingestOrderEvent(configured,event(order.packageName,"open-order",60_000,openAmount))
        configured.ingest(event(bank.packageName,"late-bank",90_000,50000))

        assertEquals("OPEN",db.ledgerDao().raw(openId)?.reviewState)
        assertNull(db.ledgerDao().linkedTransaction(openId))
        assertEquals(if(expectReplacement) "ORDER_MATCHED_LATE_BANK" else "ORDER_AUTO_RECORDED",
            db.ledgerDao().raw(provisionalId)?.reason)
        if(expectReplacement) {
            assertNull(db.ledgerDao().transaction(provisionalTransaction.id))
            assertEquals(bank.packageName,db.ledgerDao().linkedTransaction(provisionalId)?.sourcePackage)
        } else {
            assertNotNull(db.ledgerDao().transaction(provisionalTransaction.id))
            assertEquals(provisionalTransaction.id,db.ledgerDao().linkedTransaction(provisionalId)?.id)
        }
        assertEquals(if(expectReplacement) 1 else 2,configured.transactions.first().size)
    }

    private suspend fun ingestOrderEvent(repository: NotificationRepository,input: NotificationInput): Long {
        repository.ingest(input)
        return requireNotNull(db.ledgerDao().rawByIdentity(TransactionFingerprint.raw(input))).id
    }
    private suspend fun awaitOrderDecision(id: Long) {
        kotlinx.coroutines.withTimeout(5_000L) {
            while(db.ledgerDao().raw(id)?.reviewState == "OPEN") kotlinx.coroutines.delay(10L)
        }
    }

    @Test fun bankMatchedToNewOrderCannotAlsoDeleteAnOlderOrder() = runBlocking {
        val order = com.hipeteam.autoledger.source.ExtendedSource("test.rides","Ride",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val bank = com.hipeteam.autoledger.source.ExtendedSource("test.bank","Bank")
        val configured = NotificationRepository(db,extendedSources = { listOf(order,bank) },orderDecisionWindowMs = 80L)
        val timestamp = System.currentTimeMillis()
        fun event(pkg: String,key: String,offset: Long) = sample(key).copy(packageName = pkg,
            source = TransactionSource.GENERIC,postTime = timestamp + offset,
            receivedAt = Instant.ofEpochMilli(timestamp + offset),text = "Paid 50000 VND")
        val olderId = ingestOrderEvent(configured,event(order.packageName,"older",0))
        awaitOrderDecision(olderId)
        val olderTransaction = db.ledgerDao().linkedTransaction(olderId)!!
        val newerId = ingestOrderEvent(configured,event(order.packageName,"newer",60_000))
        configured.ingest(event(bank.packageName,"bank",65_000))
        assertEquals("ORDER_MATCHED_BANK",db.ledgerDao().raw(newerId)?.reason)
        assertEquals("ORDER_AUTO_RECORDED",db.ledgerDao().raw(olderId)?.reason)
        assertNotNull(db.ledgerDao().transaction(olderTransaction.id))
        assertEquals(2,configured.transactions.first().size)
    }

    @Test fun revisedOrderPreservesUserOverridesAndIgnoredStatus() = runBlocking {
        val order = com.hipeteam.autoledger.source.ExtendedSource("test.rides","Ride",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val configured = NotificationRepository(db,extendedSources = { listOf(order) },orderDecisionWindowMs = 80L)
        val event = sample("revised").copy(packageName = order.packageName,source = TransactionSource.GENERIC,
            postTime = System.currentTimeMillis(),receivedAt = Instant.now(),text = "Paid 50000 VND")
        val originalId = ingestOrderEvent(configured,event)
        awaitOrderDecision(originalId)
        val original = db.ledgerDao().linkedTransaction(originalId)!!
        LedgerRepository(db).edit(original.id,"EXPENSE",null,"My note",ignored = true)
        val revisedId = ingestOrderEvent(configured,event.copy(text = "Paid 50000 VND; receipt updated"))
        awaitOrderDecision(revisedId)
        val updated = db.ledgerDao().linkedTransaction(revisedId)!!
        assertEquals(original.id,updated.id)
        assertEquals("EXPENSE",updated.typeOverride)
        assertEquals("",updated.categoryOverride)
        assertEquals("My note",updated.descriptionOverride)
        assertEquals("IGNORED",updated.status)
    }

    @Test fun delayedDecisionKeepsTwoMatchingOrdersInReview() = runBlocking {
        val order = com.hipeteam.autoledger.source.ExtendedSource("test.rides","Ride",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val configured = NotificationRepository(db,extendedSources = { listOf(order) },orderDecisionWindowMs = 200L)
        val timestamp = System.currentTimeMillis()
        fun event(key: String) = sample(key).copy(packageName = order.packageName,source = TransactionSource.GENERIC,
            postTime = timestamp,receivedAt = Instant.ofEpochMilli(timestamp),text = "Paid 50000 VND")
        val firstId = ingestOrderEvent(configured,event("first"))
        val secondId = ingestOrderEvent(configured,event("second"))
        kotlinx.coroutines.delay(500L)
        assertEquals("OPEN",db.ledgerDao().raw(firstId)?.reviewState)
        assertEquals("OPEN",db.ledgerDao().raw(secondId)?.reviewState)
        assertEquals(0,configured.transactions.first().size)
    }

    @Test fun orderPaymentMatchesUniqueBankTransactionWithinFifteenSecondsInEitherArrivalOrder() = runBlocking {
        val bank = com.hipeteam.autoledger.source.ExtendedSource("test.bank","Bank")
        val ride = com.hipeteam.autoledger.source.ExtendedSource("test.ride","Ride app",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val configured = NotificationRepository(db,extendedSources = { listOf(bank,ride) },orderDecisionWindowMs = 60_000L)
        val timestamp = now.toEpochMilli()
        fun bankEvent(key: String,amount: Int = 50000) = sample(key).copy(packageName = bank.packageName,
            source = TransactionSource.GENERIC,postTime = timestamp,receivedAt = now,
            text = "Payment successful $amount VND")
        fun rideEvent(key: String,seconds: Long = 0,amount: Int = 50000) = sample(key).copy(packageName = ride.packageName,
            source = TransactionSource.GENERIC,postTime = timestamp + seconds * 1000,receivedAt = now.plusSeconds(seconds),
            text = "Paid $amount VND")

        configured.ingest(bankEvent("bank-first"))
        configured.ingest(rideEvent("ride-second",10))
        val firstRide = db.ledgerDao().rawByIdentity(TransactionFingerprint.raw(rideEvent("ride-second",10)))!!
        assertEquals("CONFIRMED",firstRide.reviewState)
        assertEquals("ORDER_MATCHED_BANK",firstRide.reason)
        assertNotNull(db.ledgerDao().linkedTransaction(firstRide.id))
        assertEquals(1,configured.transactions.first().size)

        configured.clearAll()
        configured.ingest(rideEvent("ride-first",20))
        configured.ingest(bankEvent("bank-second").copy(postTime = timestamp + 25_000,receivedAt = now.plusSeconds(25)))
        val secondRide = db.ledgerDao().rawByIdentity(TransactionFingerprint.raw(rideEvent("ride-first",20)))!!
        assertEquals("CONFIRMED",secondRide.reviewState)
        assertEquals("ORDER_MATCHED_BANK",secondRide.reason)
        assertEquals(1,configured.transactions.first().size)
    }
    @Test fun orderMatchRequiresExactAmountUniquePairAndAtMostFifteenSeconds() = runBlocking {
        val bank = com.hipeteam.autoledger.source.ExtendedSource("test.bank","Bank")
        val ride = com.hipeteam.autoledger.source.ExtendedSource("test.ride","Ride app",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val configured = NotificationRepository(db,extendedSources = { listOf(bank,ride) },orderDecisionWindowMs = 60_000L)
        val timestamp = now.toEpochMilli()
        fun event(packageName: String,key: String,seconds: Long,body: String) = sample(key).copy(
            packageName = packageName,source = TransactionSource.GENERIC,
            postTime = timestamp + seconds * 1000,receivedAt = now.plusSeconds(seconds),text = body)
        configured.ingest(event(ride.packageName,"no-bank",0,"Paid 50000 VND"))
        configured.ingest(event(bank.packageName,"different-amount",16,"Payment successful 50001 VND"))
        configured.ingest(event(bank.packageName,"outside-window",16,"Payment successful 50000 VND"))
        val outside = db.ledgerDao().rawByIdentity(TransactionFingerprint.raw(event(ride.packageName,"no-bank",0,"Paid 50000 VND")))!!
        assertEquals("OPEN",outside.reviewState)
        assertEquals("ORDER_REQUIRES_REVIEW",outside.reason)
        assertEquals(2,configured.transactions.first().size)

        configured.clearAll()
        configured.ingest(event(bank.packageName,"ambiguous-bank-one",0,"Payment successful 50000 VND"))
        configured.ingest(event(bank.packageName,"ambiguous-bank-two",5,"Payment successful 50000 VND"))
        configured.ingest(event(ride.packageName,"ambiguous-ride",0,"Paid 50000 VND"))
        val ambiguous = db.ledgerDao().rawByIdentity(TransactionFingerprint.raw(event(ride.packageName,"ambiguous-ride",0,"Paid 50000 VND")))!!
        assertEquals("OPEN",ambiguous.reviewState)
        assertEquals(2,configured.transactions.first().size)
    }
    @Test fun orderNotificationAndBankPaymentDoNotAutomaticallyCountTwice() = runBlocking {
        val order = com.hipeteam.autoledger.source.ExtendedSource("test.rides","Ride app",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val bank = com.hipeteam.autoledger.source.ExtendedSource("test.bank","Bank")
        val configured = NotificationRepository(db,extendedSources = { listOf(order,bank) })
        configured.ingest(sample("bank-payment").copy(packageName = bank.packageName,source = TransactionSource.GENERIC,text = "Payment successful 50000 VND"))
        configured.ingest(sample("ride-payment").copy(packageName = order.packageName,source = TransactionSource.GENERIC,text = "Payment successful 50000 VND"))
        val orderRaw = db.ledgerDao().rawByIdentity(TransactionFingerprint.raw(
            sample("ride-payment").copy(packageName = order.packageName,source = TransactionSource.GENERIC,text = "Payment successful 50000 VND")))!!
        assertEquals("CONFIRMED",orderRaw.reviewState)
        assertEquals("ORDER_MATCHED_BANK",orderRaw.reason)
        assertEquals(1,configured.transactions.first().size)
        assertEquals(50000L,configured.transactions.first().single().amount)
        configured.reprocess()
        assertEquals(1,configured.transactions.first().size)
        assertTrue(runCatching { configured.confirmNotification(orderRaw.id,entry()) }.isFailure)
        assertTrue(runCatching { configured.dismissNotification(orderRaw.id,true) }.isFailure)
        assertEquals(0,configured.reviewCount.first())
        assertEquals(1,configured.transactions.first().size)
    }
    @Test fun unmatchedOrderIsAutomaticallyRecordedAfterDecisionWindow() = runBlocking {
        val order = com.hipeteam.autoledger.source.ExtendedSource("test.rides","Ride app",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val configured = NotificationRepository(db,extendedSources = { listOf(order) },orderDecisionWindowMs = 80L)
        val event = sample("auto-order").copy(packageName = order.packageName,source = TransactionSource.GENERIC,
            postTime = System.currentTimeMillis(),receivedAt = Instant.now(),text = "Paid 50000 VND")
        configured.ingest(event)
        kotlinx.coroutines.delay(250L)
        val raw = db.ledgerDao().rawByIdentity(TransactionFingerprint.raw(event))!!
        assertEquals("CONFIRMED",raw.reviewState)
        assertEquals("ORDER_AUTO_RECORDED",raw.reason)
        assertEquals("PROVISIONAL",db.ledgerDao().linkedTransaction(raw.id)?.bookingState)
        assertEquals(0L,AccountingTotals.fromTotals(db.ledgerDao().observeTotals().first()).expenses)
        assertEquals(1,configured.transactions.first().size)
        configured.reprocess()
        assertEquals(1,configured.transactions.first().size)
    }
    @Test fun lateBankNotificationReplacesAutoRecordedOrderRow() = runBlocking {
        val order = com.hipeteam.autoledger.source.ExtendedSource("test.rides","Ride app",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val bank = com.hipeteam.autoledger.source.ExtendedSource("test.bank","Bank")
        val configured = NotificationRepository(db,extendedSources = { listOf(order,bank) },orderDecisionWindowMs = 80L)
        val timestamp = System.currentTimeMillis()
        val orderEvent = sample("late-order").copy(packageName = order.packageName,source = TransactionSource.GENERIC,
            postTime = timestamp,receivedAt = Instant.ofEpochMilli(timestamp),text = "Paid 50000 VND")
        configured.ingest(orderEvent)
        kotlinx.coroutines.delay(250L)
        val orderRaw = db.ledgerDao().rawByIdentity(TransactionFingerprint.raw(orderEvent))!!
        assertEquals("ORDER_AUTO_RECORDED",orderRaw.reason)
        val provisional = db.ledgerDao().linkedTransaction(orderRaw.id)!!

        val bankEvent = sample("late-bank").copy(packageName = bank.packageName,source = TransactionSource.GENERIC,
            postTime = timestamp + 30_000,receivedAt = Instant.ofEpochMilli(timestamp + 30_000),
            text = "Payment successful 50000 VND")
        configured.ingest(bankEvent)
        val reconciled = db.ledgerDao().raw(orderRaw.id)!!
        assertEquals("ORDER_MATCHED_LATE_BANK",reconciled.reason)
        val bankTransaction = db.ledgerDao().linkedTransaction(orderRaw.id)!!
        assertNotEquals(provisional.id,bankTransaction.id)
        assertEquals(bank.packageName,bankTransaction.sourcePackage)
        assertEquals(1,configured.transactions.first().size)
    }
    @Test fun orderCanBeConfirmedAfterExplicitPaymentCheckEvenIfSourceWasRemoved() = runBlocking {
        val order = com.hipeteam.autoledger.source.ExtendedSource("test.rides","Ride app",
            purpose = com.hipeteam.autoledger.source.SourcePurpose.ORDERS)
        val configured = NotificationRepository(db,extendedSources = { listOf(order) },orderDecisionWindowMs = 60_000L)
        configured.ingest(sample("cash-ride").copy(packageName = order.packageName,source = TransactionSource.GENERIC,text = "Payment successful 50000 VND"))
        val raw = configured.reviewNotifications(false,0).first().single()
        assertTrue(runCatching { repo.confirmNotification(raw.id,entry()) }.isFailure)
        val id = repo.confirmNotification(raw.id,entry().copy(orderPaymentChecked = true))
        assertEquals(50000L,db.ledgerDao().transaction(id)?.amount)
        assertEquals(1,repo.transactions.first().size)
    }
    @Test fun manuallyConfirmedAppsRemainSeparateAfterLegacyRecoveryAndCleanup() = runBlocking {
        for(pkg in listOf("test.bank","other.bank")) {
            repo.ingest(sample(pkg).copy(packageName = pkg,source = TransactionSource.GENERIC))
            val raw = repo.raw.first().single { it.packageName == pkg }
            val id = repo.confirmNotification(raw.id,entry())
            val recorded = requireNotNull(db.ledgerDao().transaction(id))
            assertEquals(pkg,recorded.sourcePackage)
            assertEquals(pkg,recorded.accountIdentifier)
            // Simulate a pre-1.0.10 manual row, with evidence still retained.
            db.ledgerDao().updateTransaction(recorded.copy(sourcePackage = null,accountIdentifier = null))
        }
        AutoLedgerDatabase.recoverSourcePackages(db.openHelper.writableDatabase)
        repo.cleanupRaw(Long.MAX_VALUE)
        val ledger = LedgerRepository(db)
        assertEquals(setOf("APP|test.bank","APP|other.bank"),ledger.accountGroups(false).first().map { it.key }.toSet())
        for(pkg in listOf("test.bank","other.bank")) {
            val rows = ledger.history(HistoryFilter(account = "APP|$pkg")).first()
            assertEquals(1,rows.size)
            assertEquals(50000L,rows.single().amount)
        }
    }
    @Test fun appGroupingCombinesCardsAndLegacyAccountsWithoutMixingApps() = runBlocking {
        val sources = listOf(com.hipeteam.autoledger.source.ExtendedSource("test.bank","Bank A"),
            com.hipeteam.autoledger.source.ExtendedSource("other.bank","Bank B"))
        val groupedRepo = NotificationRepository(db,extendedSources = { sources })
        fun booking(card: String) = "Thẻ tín dụng •••• $card, phát sinh -35,500 đ vào lúc 18:15 08/10/2026."
        for((key,pkg,card) in listOf(Triple("a1","test.bank","5443"),Triple("a2","test.bank","1234"),Triple("b1","other.bank","5443"))) {
            groupedRepo.ingest(sample(key).copy(packageName = pkg,source = TransactionSource.GENERIC,text = booking(card)))
        }
        val originalId = db.ledgerDao().exportBatch(0,Long.MAX_VALUE,Long.MIN_VALUE,Long.MAX_VALUE).first { it.source == "GENERIC" }.id
        val original = requireNotNull(db.ledgerDao().transaction(originalId))
        db.ledgerDao().insertTransaction(original.copy(id = 0,identity = "legacy-account",accountIdentifier = "test.bank",sourcePackage = null))
        AutoLedgerDatabase.recoverSourcePackages(db.openHelper.writableDatabase)
        groupedRepo.ingest(sample("vib1").copy(source = TransactionSource.VIB,text = booking("5443")))
        groupedRepo.ingest(sample("vib2").copy(source = TransactionSource.VIB,text = booking("1234")))
        val ledger = LedgerRepository(db)
        val apps = ledger.accountGroups(false).first()
        assertEquals(2,apps.size)
        assertEquals(5L,apps.single { it.key == "APP|test.bank" }.count)
        assertEquals(1L,apps.single { it.key == "APP|other.bank" }.count)
        assertEquals(5,ledger.history(HistoryFilter(account = "APP|test.bank")).first().size)
        assertEquals(1,ledger.history(HistoryFilter(account = "GENERIC|test.bank#card:5443")).first().size)
        assertTrue(ledger.history(HistoryFilter(account = "VIB|@app:")).first().isEmpty())
        assertEquals(6,ledger.accountGroups(true).first().size)
        assertEquals(6,ledger.history(HistoryFilter()).first().size)
    }
    @Test fun legacyAccountHistoryExcludesPackageBackedGroups() = runBlocking {
        repo.ingest(sample())
        val raw = repo.raw.first().single()
        val id = repo.confirmNotification(raw.id,entry())
        val original = requireNotNull(db.ledgerDao().transaction(id))
        for(source in listOf("VIB","GENERIC")) {
            val account = if(source == "GENERIC") "test.bank#card:1234" else "1234"
            val legacyId = db.ledgerDao().insertTransaction(original.copy(id = 0,identity = "legacy-$source",
                source = source,accountIdentifier = account,sourcePackage = null,manualEventIdentity = null))
            db.ledgerDao().insertTransaction(original.copy(id = 0,identity = "packaged-$source",
                source = source,accountIdentifier = account,sourcePackage = "test.bank",manualEventIdentity = null))
            val ledger = LedgerRepository(db)
            val key = if(source == "GENERIC") "GENERIC|@app:test.bank" else "VIB|@app:"
            assertEquals(key,ledger.appAccountKey(key))
            assertEquals(1L,ledger.accountGroups(false).first().single { it.key == key }.count)
            assertEquals(listOf(legacyId),ledger.history(HistoryFilter(account = key)).first().map { it.id })
            assertEquals(2,ledger.history(HistoryFilter(account = "$source|$account")).first().size)
        }
    }
    @Test fun savedLegacyGroupsFollowRecoveredPackageIdentity() = runBlocking {
        repo.ingest(sample())
        val raw = repo.raw.first().single()
        val id = repo.confirmNotification(raw.id,entry())
        val original = requireNotNull(db.ledgerDao().transaction(id))
        db.ledgerDao().updateTransaction(original.copy(source = "VIB",accountIdentifier = "1234",sourcePackage = null))
        db.ledgerDao().insertTransaction(original.copy(id = 0,identity = "legacy-generic",
            source = "GENERIC",accountIdentifier = "test.bank#card:1234",sourcePackage = null,manualEventIdentity = null))
        val ledger = LedgerRepository(db)
        val keys = listOf("VIB|@app:","GENERIC|@app:test.bank")
        keys.forEach { assertEquals(it,ledger.appAccountKey(it)) }
        AutoLedgerDatabase.recoverSourcePackages(db.openHelper.writableDatabase)
        assertEquals(listOf("APP|test.bank"),ledger.accountGroups(false).first().map { it.key })
        for(key in keys) {
            assertTrue(ledger.history(HistoryFilter(account = key)).first().isEmpty())
            val restored = ledger.appAccountKey(key)
            assertEquals("APP|test.bank",restored)
            assertEquals(2,ledger.history(HistoryFilter(account = restored)).first().size)
        }
    }
    @Test fun fallbackParserVersionIsPersistedForSuccessAndFailure() = runBlocking {
        val configuration = com.hipeteam.autoledger.source.ExtendedSource("test.bank","Test bank")
        val fallbackRepo = NotificationRepository(db,extendedSources = { listOf(configuration) })
        fallbackRepo.ingest(sample("fallback-ok").copy(text = "Payment successful 42000 VND"))
        fallbackRepo.ingest(sample("fallback-fail").copy(text = "unknown content 50000 VND"))
        val rows = fallbackRepo.raw.first()
        assertEquals(2,rows.size)
        rows.forEach { assertEquals(GenericNotificationParser.VERSION,it.parserVersion) }
        assertEquals("PARSED",rows.single { it.notificationKey == "fallback-ok" }.parseStatus)
        assertEquals("UNSUPPORTED",rows.single { it.notificationKey == "fallback-fail" }.parseStatus)
    }
    private lateinit var db: AutoLedgerDatabase
    private lateinit var repo: NotificationRepository
    private val now = Instant.now()
    private fun sample(key: String = "unclear") = NotificationInput("test.bank",key,1L,now,TransactionSource.TPBANK,
        title = "Thông báo thử nghiệm",text = "Nội dung thử nghiệm chưa đủ thông tin để ghi nhận. +50.000 VND")
    private fun entry() = ManualEntry("EXPENSE","DEBIT",50000L,"FOOD","Ăn trưa")
    private fun futureParser() = ParserRegistry(listOf(object : TransactionParser {
        override val source = TransactionSource.TPBANK
        override val version = 99
        override fun parse(notification: NotificationInput) = ParseResult.Success(Transaction(source = source,
            accountType = AccountType.BANK_ACCOUNT,accountIdentifier = "masked",transactionTime = now,
            direction = Direction.CREDIT,amount = 999999L,description = "new interpretation",rawText = notification.rawText,
            parserVersion = version,createdAt = now))
    }))
    @Before fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context(),AutoLedgerDatabase::class.java).build()
        repo = NotificationRepository(db)
        db.ledgerDao().seedCategories(DefaultCategories.values)
    }
    @After fun close() { db.close() }
    @Test fun previewsAreBoundedButOpeningPreservesFullEvidence() = runBlocking {
        val input = sample().copy(title = "T".repeat(1000),text = "x".repeat(12000) + " 50.000 VND")
        val id = requireNotNull(repo.capture(input))
        db.ledgerDao().updateRaw(requireNotNull(db.ledgerDao().raw(id)).copy(parseStatus = "UNSUPPORTED"))
        val preview = repo.rawPreviews.first().single()
        assertEquals(200,preview.title?.length)
        assertEquals(500,preview.preview.length)
        val full = repo.rawDetail(preview.id)
        assertEquals(input.title,full.title)
        assertEquals(input.text,full.text)
        assertEquals(500,repo.reviewPreviews(false,0).first().single().preview.length)
    }

    @Test fun previewPagesKeepReviewAndOfficialMoMoFilters() = runBlocking {
        repo.capture(sample())
        val rawOriginal = repo.raw.first().single()
        db.ledgerDao().updateRaw(rawOriginal.copy(parseStatus = "UNSUPPORTED"))
        val original = requireNotNull(db.ledgerDao().raw(rawOriginal.id))
        val dao = db.ledgerDao()
        for (index in 1..51) dao.insertRaw(original.copy(id = 0, parseStatus = "UNSUPPORTED",
            deliveryIdentity = "preview-$index",receivedAt = original.receivedAt + index))
        val first = repo.reviewPreviews(false,0).first()
        val second = repo.reviewPreviews(false,1).first()
        assertEquals(50,first.size)
        assertEquals(2,second.size)
        assertTrue(first.map { it.id }.intersect(second.map { it.id }.toSet()).isEmpty())
        assertTrue(first.first().id > first.last().id)
        dao.updateRaw(original.copy(reviewState = "DISMISSED"))
        assertEquals(original.id,repo.reviewPreviews(true,0).first().single().id)
        dao.insertRaw(original.copy(id = 0,deliveryIdentity = "official-momo",source = "MOMO",
            packageName = com.hipeteam.autoledger.source.MoMoSource.PACKAGE_NAME))
        dao.insertRaw(original.copy(id = 0,deliveryIdentity = "wrong-momo",source = "MOMO"))
        dao.insertRaw(original.copy(id = 0,deliveryIdentity = "wrong-source",
            packageName = com.hipeteam.autoledger.source.MoMoSource.PACKAGE_NAME))
        assertEquals(com.hipeteam.autoledger.source.MoMoSource.PACKAGE_NAME,
            repo.momoPreviews.first().single().packageName)
        assertTrue(runCatching { repo.rawDetail(Long.MAX_VALUE) }.isFailure)
    }

    @Test fun explicitBookingKeepsEvidenceAndSurvivesNewParserReplay() = runBlocking {
        repo.ingest(sample())
        assertEquals(1,repo.reviewCount.first())
        assertTrue(repo.transactions.first().isEmpty())
        val raw = repo.reviewNotifications(false,0).first().single()
        val chosenTime = now.minusSeconds(86400).toEpochMilli()
        val id = repo.confirmNotification(raw.id,entry().copy(occurredAt = chosenTime))
        val ledger = LedgerRepository(db)
        val t = ledger.detail(id).transaction
        assertEquals("MANUAL",t.entryOrigin); assertEquals("USER_ENTERED",t.timestampOrigin)
        assertEquals(chosenTime,t.transactionTime); assertEquals("DEBIT",t.direction)
        assertEquals(50000L,t.amount); assertEquals("FOOD",t.categoryOverride)
        assertNull(t.transactionId); assertEquals(raw.packageName,t.accountIdentifier); assertNull(t.balance)
        assertEquals(raw.packageName,t.sourcePackage)
        assertEquals(raw.rawText,ledger.detail(id).raw.single().rawText)
        ledger.edit(id,"EXPENSE","SHOPPING","Edited",true,60000L)
        NotificationRepository(db,futureParser()).reprocess()
        repo.ingest(sample())
        assertEquals(1,repo.transactions.first().size)
        val edited = ledger.detail(id).transaction
        assertEquals(60000L,edited.amount); assertEquals("IGNORED",edited.status)
        assertEquals("Edited",edited.descriptionOverride); assertEquals("SHOPPING",edited.categoryOverride)
        assertEquals(0,repo.reviewCount.first())
        assertEquals("CONFIRMED",db.ledgerDao().raw(raw.id)?.reviewState)
        assertTrue(runCatching { repo.confirmNotification(raw.id,entry()) }.isFailure)
    }
    @Test fun manualCorrectionsRequireOwnershipAndProtectParserValues() = runBlocking {
        repo.ingest(sample())
        val raw = repo.reviewNotifications(false,0).first().single()
        val id = repo.confirmNotification(raw.id,entry())
        val ledger = LedgerRepository(db)
        assertTrue(runCatching { ledger.edit(id,"TRANSFER",null,"",false) }.isFailure)
        ledger.edit(id,"INCOME",null,"Correction",false,70000L,manualDirection = "CREDIT")
        assertEquals("CREDIT",ledger.detail(id).transaction.direction)
        assertEquals("INCOME",ledger.detail(id).transaction.effectiveType())
        assertTrue(runCatching { ledger.resetOverrides(id) }.isFailure)
        NotificationRepository(db,futureParser()).ingest(sample("parsed-values"))
        val parsed = repo.transactions.first().single { it.id != id }
        assertTrue(runCatching { ledger.edit(parsed.id,"INCOME",null,"",false,1L) }.isFailure)
        assertTrue(runCatching { ledger.edit(parsed.id,"EXPENSE",null,"",false,manualDirection = "DEBIT") }.isFailure)
        assertEquals(999999L,ledger.detail(parsed.id).transaction.amount)
    }
    @Test fun ignoredRawIsReversibleAndExcludedFromAutomaticReplay() = runBlocking {
        repo.ingest(sample())
        val raw = repo.reviewNotifications(false,0).first().single()
        repo.dismissNotification(raw.id,true)
        NotificationRepository(db,futureParser()).reprocess()
        assertTrue(repo.transactions.first().isEmpty()); assertEquals(0,repo.reviewCount.first())
        assertEquals(raw.id,repo.reviewNotifications(true,0).first().single().id)
        repo.dismissNotification(raw.id,false)
        assertEquals(1,repo.reviewCount.first())
        repo.confirmNotification(raw.id,entry())
        assertEquals("RECEIVED_FALLBACK",db.ledgerDao().linkedTransaction(raw.id)?.timestampOrigin)
        assertTrue(runCatching { repo.dismissNotification(raw.id,true) }.isFailure)
    }
    @Test fun concurrentConfirmationsBookOnlyOnce() = runBlocking {
        repo.ingest(sample())
        val id = repo.reviewNotifications(false,0).first().single().id
        val first = async { runCatching { repo.confirmNotification(id,entry()) }.isSuccess }
        val second = async { runCatching { repo.confirmNotification(id,entry()) }.isSuccess }
        assertEquals(1,listOf(first.await(),second.await()).count { it })
        assertEquals(1,repo.transactions.first().size)
    }
    @Test fun deletingAllRawKeepsBookedTransactionsAndScrubsEvidenceAcrossPages() = runBlocking {
        repo.ingest(sample())
        val raw = repo.reviewNotifications(false,0).first().single()
        val id = repo.confirmNotification(raw.id,entry())
        repeat(105) { repo.ingest(sample("noise-$it")) }
        repo.deleteAllRaw()
        assertTrue(repo.raw.first().isEmpty())
        assertEquals(1,repo.transactions.first().size)
        assertEquals("",LedgerRepository(db).detail(id).transaction.rawText)
        assertEquals(0,repo.reviewCount.first())
    }
    @Test fun exactRecaptureAfterRawDeletionRestoresEvidenceWithoutBookingAgain() = runBlocking {
        repo.ingest(sample())
        val raw = repo.reviewNotifications(false,0).first().single()
        val id = repo.confirmNotification(raw.id,entry())
        repo.deleteRaw(raw.id)
        assertEquals("",LedgerRepository(db).detail(id).transaction.rawText)
        repo.ingest(sample().copy(receivedAt = now.plusSeconds(1)))
        assertEquals(1,repo.transactions.first().size)
        assertEquals(id,repo.reviewDetail(repo.raw.first().single().id).relatedTransaction?.id)
        assertEquals(raw.rawText,LedgerRepository(db).detail(id).transaction.rawText)
        assertEquals(0,repo.reviewCount.first())
    }
    @Test fun changedRevisionDoesNotOverrideOrCreateDuplicateManualBooking() = runBlocking {
        repo.ingest(sample())
        val raw = repo.reviewNotifications(false,0).first().single()
        val id = repo.confirmNotification(raw.id,entry())
        NotificationRepository(db,futureParser()).ingest(sample().copy(text = "Updated synthetic notification"))
        val revision = repo.reviewNotifications(false,0).first().single()
        assertEquals("MANUAL_REVISION_REVIEW",revision.reason)
        assertEquals(id,repo.reviewDetail(revision.id).relatedTransaction?.id)
        assertEquals(1,repo.transactions.first().size)
        assertTrue(runCatching { repo.confirmNotification(revision.id,entry()) }.isFailure)
        assertEquals(50000L,db.ledgerDao().transaction(id)?.amount)
        repo.acknowledgeReview(revision.id)
        assertEquals(0,repo.reviewCount.first())
        assertEquals(id,db.ledgerDao().linkedTransaction(revision.id)?.id)
        assertEquals(2,db.ledgerDao().evidence(id).size)
    }
    @Test fun changedRevisionAfterEvidenceCleanupKeepsManualEventAssociation() = runBlocking {
        for(cleanup in listOf(false,true)) {
            val input = sample("retained-event-$cleanup")
            repo.ingest(input)
            val raw = repo.reviewNotifications(false,0).first().single()
            val id = repo.confirmNotification(raw.id,entry())
            if(cleanup) repo.cleanupRaw(now.plusSeconds(1).toEpochMilli()) else repo.deleteRaw(raw.id)
            NotificationRepository(db,futureParser()).ingest(input.copy(text = "Updated synthetic notification"))
            val revision = repo.reviewNotifications(false,0).first().single()
            assertEquals("MANUAL_REVISION_REVIEW",revision.reason)
            assertEquals(id,repo.reviewDetail(revision.id).relatedTransaction?.id)
            assertTrue(runCatching { repo.confirmNotification(revision.id,entry()) }.isFailure)
            repo.acknowledgeReview(revision.id)
            assertEquals(50000L,db.ledgerDao().transaction(id)?.amount)
        }
        assertEquals(2,repo.transactions.first().size)
        repo.clearAll()
        repo.ingest(sample("retained-event-false"))
        val raw = repo.reviewNotifications(false,0).first().single()
        repo.confirmNotification(raw.id,entry())
        assertEquals(1,repo.transactions.first().size)
    }
    @Test fun parsedHistoryThatBecomesUnsupportedRemainsVisibleForReview() = runBlocking {
        NotificationRepository(db,futureParser()).ingest(sample())
        val transaction = repo.transactions.first().single()
        repo.reprocess()
        val raw = repo.reviewNotifications(false,0).first().single()
        assertEquals(transaction.id,repo.reviewDetail(raw.id).relatedTransaction?.id)
        assertEquals(1,repo.reviewCount.first())
        assertTrue(runCatching { repo.confirmNotification(raw.id,entry()) }.isFailure)
        repo.acknowledgeReview(raw.id)
        assertEquals(0,repo.reviewCount.first())
        assertEquals(999999L,db.ledgerDao().transaction(transaction.id)?.amount)
        assertEquals(1,repo.transactions.first().size)
    }
    @Test fun validationAndOwnershipFailuresNeverWritePartialTransactions() = runBlocking {
        repo.ingest(sample())
        val raw = repo.reviewNotifications(false,0).first().single()
        listOf(entry().copy(amount = 0L),entry().copy(amount = -1L),entry().copy(direction = "CREDIT"),
            entry().copy(category = "missing"),entry().copy(type = "UNKNOWN"),entry().copy(type = "TRANSFER"),
            entry().copy(occurredAt = -1L)).forEach {
            assertTrue(runCatching { repo.confirmNotification(raw.id,it) }.isFailure)
        }
        assertTrue(repo.transactions.first().isEmpty()); assertEquals(1,repo.reviewCount.first())
        val id = repo.confirmNotification(raw.id,entry().copy(type = "TRANSFER",ownershipConfirmed = true))
        assertEquals("TRANSFER",db.ledgerDao().transaction(id)?.effectiveType())
        assertEquals(0L,AccountingTotals.fromTotals(db.ledgerDao().observeTotals().first()).net)
    }
    @Test fun summaryAlreadyParsedAndErasedInputsCannotBeBookedManually() = runBlocking {
        repo.ingest(sample().copy(groupSummary = true))
        val summary = repo.raw.first().single()
        assertTrue(runCatching { repo.confirmNotification(summary.id,entry()) }.isFailure)
        repo.dismissNotification(summary.id,true)
        NotificationRepository(db,futureParser()).ingest(sample("parsed"))
        val parsed = repo.raw.first().single { !it.groupSummary }
        assertTrue(runCatching { repo.confirmNotification(parsed.id,entry()) }.isFailure)
        repo.clearAll()
        assertTrue(runCatching { repo.confirmNotification(parsed.id,entry()) }.isFailure)
        assertTrue(repo.transactions.first().isEmpty()); assertEquals(0,repo.reviewCount.first())
    }
    @Test fun reviewPagesAreBoundedAndIndependentOfDebugInboxLimit() = runBlocking {
        repeat(105) { repo.ingest(sample("sample-$it")) }
        assertEquals(100,repo.raw.first().size)
        assertEquals(105,repo.reviewCount.first())
        val first = repo.reviewNotifications(false,0).first()
        val second = repo.reviewNotifications(false,1).first()
        assertEquals(50,first.size); assertEquals(50,second.size)
        assertEquals(5,repo.reviewNotifications(false,2).first().size)
        assertTrue(first.map { it.id }.toSet().intersect(second.map { it.id }.toSet()).isEmpty())
    }
}
