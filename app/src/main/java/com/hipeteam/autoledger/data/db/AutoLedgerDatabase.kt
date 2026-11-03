package com.hipeteam.autoledger.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import com.hipeteam.autoledger.transaction.model.TransactionSummary
import com.hipeteam.autoledger.transaction.model.TypeTotal

@Dao
interface LedgerDao {
    @Query("SELECT * FROM account_checkpoints WHERE id=:key") fun checkpoint(key: String): Flow<AccountCheckpoint?>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveCheckpoint(value: AccountCheckpoint)
    @Query("DELETE FROM account_checkpoints") suspend fun clearCheckpoints()
    @Query("DELETE FROM account_checkpoints WHERE id=:key") suspend fun removeCheckpoint(key: String)
    @Query("""SELECT COALESCE(SUM(CASE WHEN t.direction='CREDIT' THEN t.amount ELSE -t.amount END),0)
        FROM transactions t LEFT JOIN transfer_links l ON l.transactionId=t.id
        WHERE t.status='ACTIVE' AND t.bookingState='CONFIRMED'
        AND COALESCE(l.kind,'')!='DUPLICATE_EVIDENCE'
        AND t.transactionTime>=:start AND t.transactionTime<:end
        AND (t.source || '|' || COALESCE(t.accountIdentifier,'')=:key OR 'APP|' || t.sourcePackage=:key
            OR (t.sourcePackage IS NULL AND t.source!='UNKNOWN' AND t.source || '|@app:' || CASE WHEN t.source='GENERIC' THEN
                CASE WHEN instr(COALESCE(t.accountIdentifier,''),'#card:')>0 THEN substr(t.accountIdentifier,1,instr(t.accountIdentifier,'#card:')-1)
                ELSE COALESCE(t.accountIdentifier,'') END ELSE '' END=:key))""")
    fun accountMovement(key: String,start: Long,end: Long): Flow<Long>
    @Query("SELECT COUNT(*) FROM transactions WHERE status='ACTIVE' AND bookingState='PROVISIONAL'") fun provisionalCount(): Flow<Int>
    @Query("SELECT COUNT(*) FROM transactions WHERE status='ACTIVE' AND bookingState='CONFIRMED' AND COALESCE(categoryOverride,category,'')='' AND COALESCE(typeOverride,parsedType) IN ('INCOME','EXPENSE','REFUND') AND NOT EXISTS(SELECT 1 FROM transfer_links l WHERE l.transactionId=transactions.id)")
    fun uncategorizedCount(): Flow<Int>
    @Query("SELECT * FROM recurring_payments WHERE recurringId=:id AND dueDate=:date") suspend fun recurringPayment(id: String,date: String): RecurringPayment?
    @Query("SELECT * FROM recurring_payments WHERE transactionId=:id") suspend fun paymentOccurrence(id: Long): RecurringPayment?
    @Query("DELETE FROM recurring_payments WHERE recurringId=:id") suspend fun removeRecurringPayments(id: String)
    @Insert suspend fun saveRecurringPayment(value: RecurringPayment)
    @Query("""SELECT t.* FROM transactions t WHERE t.status='ACTIVE' AND t.bookingState='CONFIRMED'
        AND t.entryOrigin='PARSER' AND t.amount=:amount AND COALESCE(t.typeOverride,t.parsedType)=:type
        AND t.transactionTime>=:start AND t.transactionTime<:end
        AND NOT EXISTS(SELECT 1 FROM transfer_links l WHERE l.transactionId=t.id)
        AND NOT EXISTS(SELECT 1 FROM recurring_payments p WHERE p.transactionId=t.id)
        ORDER BY t.transactionTime DESC,t.id DESC LIMIT 50""")
    fun recurringCandidates(amount: Long,type: String,start: Long,end: Long): Flow<List<TransactionEntity>>
    @Query("""SELECT COUNT(*) FROM transactions t WHERE t.status='ACTIVE' AND t.bookingState='CONFIRMED'
        AND t.entryOrigin='PARSER' AND t.amount=:amount AND COALESCE(t.typeOverride,t.parsedType)=:type
        AND t.transactionTime>=:start AND t.transactionTime<:end
        AND NOT EXISTS(SELECT 1 FROM transfer_links l WHERE l.transactionId=t.id)
        AND NOT EXISTS(SELECT 1 FROM recurring_payments p WHERE p.transactionId=t.id)""")
    suspend fun recurringCandidateCount(amount: Long,type: String,start: Long,end: Long): Int
    @RawQuery(observedEntities = [TransactionEntity::class,TransferLink::class])
    fun reportSeries(query: androidx.sqlite.db.SupportSQLiteQuery): Flow<List<com.hipeteam.autoledger.data.repository.BucketTotal>>
    @Query("SELECT source,NULLIF(accountIdentifier,'') AS accountIdentifier,COUNT(*) AS count FROM transactions GROUP BY source,NULLIF(accountIdentifier,'') ORDER BY source,accountIdentifier LIMIT 200")
    fun observeAccounts(): Flow<List<AccountOverview>>
    @Query("""SELECT source, accountIdentifier, COUNT(*) AS count FROM (
        SELECT CASE WHEN NOT :separateCards AND sourcePackage IS NOT NULL THEN 'APP' ELSE source END AS source, CASE
            WHEN NOT :separateCards AND sourcePackage IS NOT NULL THEN sourcePackage
            WHEN :separateCards OR source='UNKNOWN' THEN NULLIF(accountIdentifier,'')
            WHEN source='GENERIC' THEN '@app:' || CASE WHEN instr(COALESCE(accountIdentifier,''),'#card:')>0
                THEN substr(accountIdentifier,1,instr(accountIdentifier,'#card:')-1) ELSE COALESCE(accountIdentifier,'') END
            ELSE '@app:' END AS accountIdentifier FROM transactions
        ) GROUP BY source,accountIdentifier ORDER BY source,accountIdentifier LIMIT 200""")
    fun observeAccountGroups(separateCards: Boolean): Flow<List<AccountOverview>>
    @Query("SELECT DISTINCT sourcePackage FROM transactions WHERE source=:source AND sourcePackage IS NOT NULL LIMIT 2")
    suspend fun packagesForSource(source: String): List<String>
    @Query("""SELECT EXISTS(SELECT 1 FROM transactions WHERE sourcePackage IS NULL AND source != 'UNKNOWN'
        AND source || '|@app:' || CASE WHEN source='GENERIC' THEN
            CASE WHEN instr(COALESCE(accountIdentifier,''),'#card:')>0 THEN substr(accountIdentifier,1,instr(accountIdentifier,'#card:')-1)
            ELSE COALESCE(accountIdentifier,'') END ELSE '' END = :key)""")
    suspend fun hasLegacyAccountGroup(key: String): Boolean
    @Query("""SELECT COUNT(*) AS `stored`,
        COALESCE(SUM(CASE WHEN reviewState='OPEN' AND parseStatus IN ('PENDING','RETRYABLE_ERROR') AND attempts<3 THEN 1 ELSE 0 END),0) AS pending,
        COALESCE(SUM(CASE WHEN reviewState='OPEN' AND parseStatus='RETRYABLE_ERROR' THEN 1 ELSE 0 END),0) AS failed,
        COALESCE(SUM(CASE WHEN reviewState='OPEN' AND parseStatus!='PARSED' THEN 1 ELSE 0 END),0) AS review,
        MAX(receivedAt) AS lastReceivedAt FROM raw_notifications""")
    fun captureHealth(): Flow<CaptureHealth>
    @Query("""SELECT MAX(r.receivedAt) FROM raw_notifications r JOIN transaction_raw_links l ON l.rawId=r.id
        JOIN transactions t ON t.id=l.transactionId WHERE t.status='ACTIVE' AND t.bookingState='CONFIRMED'
        AND (r.parseStatus='PARSED' OR r.reviewState='CONFIRMED')""")
    fun lastConfirmedCapture(): Flow<Long?>
    @Query("""SELECT r.packageName,MAX(r.receivedAt) AS receivedAt,
        MAX(CASE WHEN t.status='ACTIVE' AND t.bookingState='CONFIRMED' AND (r.parseStatus='PARSED' OR r.reviewState='CONFIRMED') THEN r.receivedAt ELSE NULL END) AS confirmedAt,
        SUM(CASE WHEN r.reviewState='OPEN' AND r.parseStatus NOT IN ('PARSED','PENDING') THEN 1 ELSE 0 END) AS unresolved
        FROM raw_notifications r LEFT JOIN transaction_raw_links l ON l.rawId=r.id LEFT JOIN transactions t ON t.id=l.transactionId
        GROUP BY r.packageName ORDER BY r.packageName""")
    fun sourceCaptureProgress(): Flow<List<SourceCaptureProgress>>
    @Query("""SELECT id,packageName,source,postTime,substr(title,1,200) AS title,
        substr(COALESCE(NULLIF(text,''),NULLIF(bigText,''),rawText),1,500) AS preview,
        parseStatus,substr(reason,1,200) AS reason,groupSummary FROM raw_notifications
        WHERE (:state IS NULL OR (reviewState = :state AND parseStatus NOT IN ('PARSED','PENDING')))
        AND (:packageName IS NULL OR (source = 'MOMO' AND packageName = :packageName))
        ORDER BY receivedAt DESC,id DESC LIMIT :limit OFFSET :offset""")
    fun rawPreviews(state: String?,packageName: String?,limit: Int,offset: Int): Flow<List<RawNotificationPreview>>
    @Query("""SELECT r.* FROM raw_notifications r
        WHERE r.reviewState = :state AND r.parseStatus NOT IN ('PARSED','PENDING')
        ORDER BY r.receivedAt DESC,r.id DESC LIMIT 50 OFFSET :offset""")
    fun reviewNotifications(state: String, offset: Int): Flow<List<RawNotificationEntity>>
    @Query("""SELECT COUNT(*) FROM raw_notifications r WHERE r.reviewState = 'OPEN'
        AND r.parseStatus NOT IN ('PARSED','PENDING')""")
    fun reviewCount(): Flow<Int>
    @Query("""SELECT * FROM raw_notifications WHERE reviewState='OPEN' AND parseStatus IN ('UNSUPPORTED','INVALID','AMBIGUOUS')
        AND COALESCE(reason,'') NOT LIKE 'USER_REOPENED_REVIEW:%'
        AND id > :after AND id <= :through ORDER BY id LIMIT 50""")
    suspend fun openReviewBatch(after: Long,through: Long): List<RawNotificationEntity>
    @Query("SELECT * FROM transactions WHERE entryOrigin = 'MANUAL' AND manualEventIdentity = :identity LIMIT 1")
    suspend fun manualEvent(identity: String): TransactionEntity?
    suspend fun manualLineage(packageName: String, notificationKey: String, postTime: Long): TransactionEntity? =
        manualEvent(com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.hash(packageName,notificationKey,postTime.toString()))
    @Query("SELECT * FROM raw_notifications WHERE packageName = :packageName AND length(rawText) <= 4096 ORDER BY id DESC LIMIT 50")
    suspend fun templateSamples(packageName: String): List<RawNotificationEntity>
    @Query("SELECT * FROM budgets ORDER BY categoryId") fun budgets(): Flow<List<BudgetEntity>>
    @Query("SELECT COUNT(*) FROM budgets") suspend fun budgetCount(): Int
    @Query("SELECT * FROM budgets WHERE categoryId=:id") suspend fun budget(id: String): BudgetEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveBudget(value: BudgetEntity)
    @Query("DELETE FROM budgets WHERE categoryId=:id") suspend fun removeBudget(id: String)
    @Query("SELECT * FROM recurring_entries ORDER BY nextDate,id") fun recurringEntries(): Flow<List<RecurringEntryEntity>>
    @Query("SELECT COUNT(*) FROM recurring_entries") suspend fun recurringCount(): Int
    @Query("SELECT * FROM recurring_entries WHERE id=:id") suspend fun recurringEntry(id: String): RecurringEntryEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveRecurring(value: RecurringEntryEntity)
    @Query("DELETE FROM recurring_entries WHERE id=:id") suspend fun removeRecurring(id: String)
    @Query("DELETE FROM budgets") suspend fun clearBudgets()
    @Query("DELETE FROM recurring_entries") suspend fun clearRecurring()
    @Insert suspend fun addPendingLearn(value: PendingLearnEntity)
    @Query("SELECT * FROM pending_learn ORDER BY id LIMIT 20") suspend fun pendingLearn(): List<PendingLearnEntity>
    @Query("DELETE FROM pending_learn WHERE id=:id") suspend fun finishLearn(id: Long)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun seedCategories(values: List<CategoryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveCategory(value: CategoryEntity)
    @Query("SELECT * FROM categories ORDER BY isDefault DESC, name") fun observeCategories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM categories WHERE id = :id") suspend fun category(id: String): CategoryEntity?
    @Query("SELECT id FROM categories WHERE enabled = 1") suspend fun enabledCategoryIds(): List<String>
    @Query("SELECT id FROM categories WHERE enabled = 0") suspend fun hiddenCategoryIds(): List<String>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveRule(value: CategoryRuleEntity): Long
    @Query("SELECT * FROM category_rules ORDER BY priority DESC, id ASC") fun observeRules(): Flow<List<CategoryRuleEntity>>
    @Query("SELECT category_rules.* FROM category_rules INNER JOIN categories ON categories.id = category_rules.categoryId WHERE category_rules.enabled = 1 AND categories.enabled = 1 ORDER BY priority DESC, category_rules.id ASC") suspend fun enabledRules(): List<CategoryRuleEntity>
    @Query("DELETE FROM category_rules WHERE id = :id") suspend fun deleteRule(id: Long)
    @Query("SELECT * FROM transaction_raw_links WHERE transactionId = :id LIMIT 100") suspend fun evidence(id: Long): List<TransactionRawLink>
    @Query("SELECT r.* FROM raw_notifications r JOIN transaction_raw_links l ON l.rawId = r.id WHERE l.transactionId = :id ORDER BY r.id DESC LIMIT 100")
    suspend fun evidenceRecords(id: Long): List<RawNotificationEntity>
    @Query("SELECT MAX(id) FROM transactions") suspend fun maxTransactionId(): Long?
    @Query("SELECT id,source,description,parsedCategory,category,COALESCE(typeOverride,parsedType) AS type FROM transactions WHERE id > :after AND id <= :through ORDER BY id LIMIT 500")
    suspend fun ruleBatch(after: Long, through: Long): List<RuleTarget>
    @Query("UPDATE transactions SET category = :category, updatedAt = :now WHERE id = :id AND category IS NOT :category") suspend fun updateDerivedCategory(id: Long, category: String?, now: Long)
    @Query("""
        SELECT t.id,t.source,t.accountType,t.accountIdentifier,t.transactionTime,t.direction,t.amount,t.currency,
        COALESCE(t.descriptionOverride,t.description) AS description,t.transactionId,NULLIF(COALESCE(t.categoryOverride,t.category),'') AS category,t.status,t.bookingState,l.kind AS relationKind,
        CASE WHEN l.kind = 'INTERNAL_TRANSFER' THEN 'TRANSFER' ELSE COALESCE(t.typeOverride,t.parsedType) END AS type
        FROM transactions t LEFT JOIN transfer_links l ON l.transactionId = t.id
        WHERE t.id > :after AND t.id <= :through AND t.transactionTime >= :start AND t.transactionTime < :end ORDER BY t.id LIMIT 500
    """) suspend fun exportBatch(after: Long, through: Long, start: Long, end: Long): List<TransactionSummary>
    @Query("DELETE FROM transactions") suspend fun clearTransactions()
    @Query("DELETE FROM raw_notifications") suspend fun clearRaw()
    @Query("DELETE FROM category_rules") suspend fun clearRules()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("SELECT id FROM raw_notifications WHERE receivedAt < :before AND id <= :through ORDER BY id LIMIT 100")
    suspend fun expiredRawBatch(before: Long, through: Long): List<Long>
    @Query("SELECT DISTINCT transactionId FROM transaction_raw_links WHERE rawId IN (:ids)")
    suspend fun transactionsWithEvidence(ids: List<Long>): List<Long>
    @Query("DELETE FROM raw_notifications WHERE id IN (:ids)") suspend fun deleteRawBatch(ids: List<Long>)
    @Query("""UPDATE transactions SET rawText = COALESCE((SELECT r.rawText FROM raw_notifications r
        INNER JOIN transaction_raw_links l ON l.rawId = r.id
        WHERE l.transactionId = transactions.id ORDER BY r.id DESC LIMIT 1),'')
        WHERE id IN (:ids)""") suspend fun refreshEvidenceText(ids: List<Long>)
    @Query("""UPDATE transactions SET status = 'IGNORED', updatedAt = :now
        WHERE direction = 'CREDIT' AND status = 'ACTIVE'
        AND (LOWER(description) LIKE '%chuyen luong%' OR LOWER(description) LIKE '%chuyển lương%'
             OR LOWER(description) LIKE '%nhan luong%' OR LOWER(description) LIKE '%nhận lương%'
             OR LOWER(description) LIKE '%tra luong%' OR LOWER(description) LIKE '%trả lương%'
             OR LOWER(description) LIKE '%thanh toan luong%' OR LOWER(description) LIKE '%thanh toán lương%'
             OR LOWER(description) LIKE '%tien luong%' OR LOWER(description) LIKE '%tiền lương%'
             OR LOWER(description) LIKE '%tam ung luong%' OR LOWER(description) LIKE '%tạm ứng lương%')""")
    suspend fun hideSalaryIncome(now: Long)
    @Query("""
        SELECT CASE WHEN l.kind = 'INTERNAL_TRANSFER' THEN 'TRANSFER' ELSE COALESCE(t.typeOverride, t.parsedType) END AS type, SUM(t.amount) AS total
        FROM transactions t LEFT JOIN transfer_links l ON l.transactionId = t.id
        WHERE t.status = 'ACTIVE' AND t.bookingState = 'CONFIRMED' AND t.transactionTime >= :start AND t.transactionTime < :end
        AND CASE WHEN l.kind = 'INTERNAL_TRANSFER' THEN 'TRANSFER' ELSE COALESCE(t.typeOverride,t.parsedType) END IN ('INCOME','EXPENSE','REFUND') GROUP BY type
    """) fun monthTotals(start: Long, end: Long): Flow<List<TypeTotal>>
    @Query("""
        SELECT NULLIF(COALESCE(t.categoryOverride,t.category),'') AS category,
        CASE WHEN l.kind = 'INTERNAL_TRANSFER' THEN 'TRANSFER' ELSE COALESCE(t.typeOverride,t.parsedType) END AS type, SUM(t.amount) AS total
        FROM transactions t LEFT JOIN transfer_links l ON l.transactionId = t.id
        WHERE t.status = 'ACTIVE' AND t.bookingState = 'CONFIRMED' AND t.transactionTime >= :start AND t.transactionTime < :end
        AND CASE WHEN l.kind = 'INTERNAL_TRANSFER' THEN 'TRANSFER' ELSE COALESCE(t.typeOverride,t.parsedType) END IN ('INCOME','EXPENSE','REFUND')
        GROUP BY category,type
    """) fun monthlyBreakdown(start: Long,end: Long): Flow<List<CategoryTotal>>
    @Query("""
        SELECT NULLIF(COALESCE(t.categoryOverride, t.category), '') AS category,
        CASE WHEN l.kind = 'INTERNAL_TRANSFER' THEN 'TRANSFER' ELSE COALESCE(t.typeOverride, t.parsedType) END AS type, SUM(t.amount) AS total
        FROM transactions t LEFT JOIN transfer_links l ON l.transactionId = t.id
        WHERE t.status = 'ACTIVE' AND t.bookingState = 'CONFIRMED' AND t.transactionTime >= :start AND t.transactionTime < :end
        AND CASE WHEN l.kind = 'INTERNAL_TRANSFER' THEN 'TRANSFER' ELSE COALESCE(t.typeOverride, t.parsedType) END IN ('EXPENSE','REFUND')
        GROUP BY category, type
    """) fun monthCategories(start: Long, end: Long): Flow<List<CategoryTotal>>
    @Query("""
        SELECT t.id, t.source, t.accountType, t.accountIdentifier, t.transactionTime, t.direction, t.amount, t.currency,
        COALESCE(t.descriptionOverride,t.description) AS description, t.transactionId,
        NULLIF(COALESCE(t.categoryOverride,t.category),'') AS category, t.status, t.bookingState, l.kind AS relationKind,
        CASE WHEN l.kind = 'INTERNAL_TRANSFER' THEN 'TRANSFER' ELSE COALESCE(t.typeOverride,t.parsedType) END AS type
        FROM transactions t LEFT JOIN transfer_links l ON l.transactionId = t.id
        WHERE (:source = '' OR t.source = :source)
        AND (:account = '' OR t.source || '|' || COALESCE(t.accountIdentifier,'') = :account
            OR 'APP|' || t.sourcePackage = :account
            OR (t.sourcePackage IS NULL AND t.source != 'UNKNOWN' AND t.source || '|@app:' || CASE WHEN t.source='GENERIC' THEN
                CASE WHEN instr(COALESCE(t.accountIdentifier,''),'#card:')>0 THEN substr(t.accountIdentifier,1,instr(t.accountIdentifier,'#card:')-1)
                ELSE COALESCE(t.accountIdentifier,'') END ELSE '' END = :account))
        AND (:type = '' OR CASE WHEN l.kind = 'INTERNAL_TRANSFER' THEN 'TRANSFER' ELSE COALESCE(t.typeOverride,t.parsedType) END = :type)
        AND (:category = '' OR (:category = '__UNCATEGORIZED__' AND COALESCE(t.categoryOverride,t.category,'') = '') OR COALESCE(t.categoryOverride,t.category,'') = :category)
        AND (:status = '' OR (:status='ACTIVE' AND t.status='ACTIVE' AND t.bookingState='CONFIRMED')
            OR (:status='IGNORED' AND t.status='IGNORED') OR (:status='PROVISIONAL' AND t.status='ACTIVE' AND t.bookingState='PROVISIONAL'))
        AND t.transactionTime >= :start AND t.transactionTime < :end
        AND (:search = '' OR instr(lower(COALESCE(t.descriptionOverride,t.description,'')),lower(:search)) > 0)
        AND (:minAmount = 0 OR t.amount >= :minAmount)
        AND (:maxAmount = 0 OR t.amount <= :maxAmount)
        ORDER BY t.transactionTime DESC, t.id DESC LIMIT :limit OFFSET :offset
    """) fun history(source: String, type: String, category: String, status: String, start: Long, end: Long,
        search: String, limit: Int, offset: Int, account: String = "", minAmount: Long = 0, maxAmount: Long = 0): Flow<List<TransactionSummary>>
    @Query("""SELECT t.id,t.source,t.amount,t.transactionTime,
        COALESCE(t.descriptionOverride,t.description) AS description,t.accountIdentifier FROM transactions t
        WHERE t.status = 'ACTIVE' AND t.bookingState = 'CONFIRMED' AND NOT EXISTS (SELECT 1 FROM transfer_links l WHERE l.transactionId = t.id)
        AND ((:first = 0 AND t.direction = 'DEBIT') OR (:first != 0 AND t.direction = 'CREDIT'
            AND t.amount = (SELECT amount FROM transactions WHERE id = :first)
            AND t.currency = (SELECT currency FROM transactions WHERE id = :first)
            AND EXISTS (SELECT 1 FROM transactions outgoing WHERE outgoing.id = :first
                AND outgoing.status = 'ACTIVE' AND outgoing.bookingState='CONFIRMED' AND outgoing.direction = 'DEBIT'
                AND NOT EXISTS (SELECT 1 FROM transfer_links linked WHERE linked.transactionId = outgoing.id))))
        ORDER BY t.transactionTime DESC,t.id DESC LIMIT 30 OFFSET :offset""")
    fun transferChoices(first: Long,offset: Int): Flow<List<TransferChoice>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertRaw(raw: RawNotificationEntity): Long
    @Query("SELECT * FROM raw_notifications WHERE deliveryIdentity = :identity") suspend fun rawByIdentity(identity: String): RawNotificationEntity?
    @Query("SELECT id FROM raw_notifications WHERE deliveryIdentity = :identity") suspend fun rawIdByIdentity(identity: String): Long?
    @Query("SELECT * FROM raw_notifications WHERE id = :id") suspend fun raw(id: Long): RawNotificationEntity?
    @Update suspend fun updateRaw(raw: RawNotificationEntity)
    @Query("SELECT * FROM raw_notifications WHERE reviewState = 'OPEN' AND parseStatus IN ('PENDING','RETRYABLE_ERROR') AND attempts < 3 ORDER BY id LIMIT 50") suspend fun pending(): List<RawNotificationEntity>
    @Query("SELECT * FROM raw_notifications ORDER BY receivedAt DESC, id DESC LIMIT 100") fun observeRaw(): Flow<List<RawNotificationEntity>>
    @Query("SELECT * FROM raw_notifications WHERE source = 'MOMO' AND packageName = :packageName ORDER BY postTime DESC, id DESC LIMIT 100")
    fun observeMoMoSamples(packageName: String): Flow<List<RawNotificationEntity>>
    @Insert suspend fun insertTransaction(t: TransactionEntity): Long
    @Update suspend fun updateTransaction(t: TransactionEntity)
    @Delete suspend fun deleteTransaction(t: TransactionEntity)
    @Query("SELECT * FROM transactions WHERE identity = :identity") suspend fun byIdentity(identity: String): TransactionEntity?
    @Query("SELECT * FROM transactions WHERE id = :id") suspend fun transaction(id: Long): TransactionEntity?
    @Query("""SELECT t.* FROM transactions t
        WHERE t.status='ACTIVE' AND t.bookingState='CONFIRMED' AND t.entryOrigin='PARSER' AND t.amount=:amount AND t.currency=:currency AND t.direction=:direction
        AND t.transactionTime BETWEEN :start AND :end
        AND (t.source IN ('TPBANK','VIB','MOMO') OR t.source='GENERIC')
        AND NOT EXISTS (SELECT 1 FROM transfer_links x WHERE x.transactionId=t.id)
        AND NOT EXISTS (SELECT 1 FROM transaction_raw_links l JOIN raw_notifications r ON r.id=l.rawId
            WHERE l.transactionId=t.id AND r.reason IN ('ORDER_MATCHED_BANK','ORDER_MATCHED_LATE_BANK'))
        ORDER BY t.id""")
    suspend fun orderPaymentTransactions(amount: Long,currency: String,direction: String,start: Long,end: Long): List<TransactionEntity>
    @Query("""SELECT DISTINCT t.* FROM transactions t
        JOIN transaction_raw_links l ON l.transactionId=t.id
        JOIN raw_notifications r ON r.id=l.rawId
        WHERE r.reviewState='CONFIRMED' AND r.reason='ORDER_AUTO_RECORDED'
        AND t.status='ACTIVE' AND t.entryOrigin='PARSER' AND t.amount=:amount AND t.currency=:currency
        AND t.direction=:direction AND t.transactionTime BETWEEN :start AND :end
        AND NOT EXISTS (SELECT 1 FROM transfer_links x WHERE x.transactionId=t.id)
        ORDER BY t.id""")
    suspend fun autoRecordedOrderTransactions(amount: Long,currency: String,direction: String,start: Long,end: Long): List<TransactionEntity>
    @Query("""SELECT * FROM raw_notifications WHERE reviewState='OPEN' AND source='GENERIC'
        AND receivedAt BETWEEN :start AND :end ORDER BY id""")
    suspend fun nearbyOpenNotifications(start: Long,end: Long): List<RawNotificationEntity>
    @Query("SELECT * FROM raw_notifications WHERE reviewState='OPEN' AND reason='ORDER_REQUIRES_REVIEW' ORDER BY id")
    suspend fun openOrderNotifications(): List<RawNotificationEntity>
    @Query("""
        SELECT t.id, t.source, t.accountType, t.accountIdentifier, t.transactionTime,
               t.direction, t.amount, t.currency, COALESCE(t.descriptionOverride, t.description) AS description,
               t.transactionId, COALESCE(t.categoryOverride, t.category) AS category, t.status, t.bookingState, l.kind AS relationKind,
               CASE WHEN l.kind = 'INTERNAL_TRANSFER' THEN 'TRANSFER'
                    ELSE COALESCE(t.typeOverride, t.parsedType) END AS type
        FROM transactions t LEFT JOIN transfer_links l ON l.transactionId = t.id
        ORDER BY t.transactionTime DESC, t.id DESC LIMIT :limit
    """) fun observeTransactions(limit: Int): Flow<List<TransactionSummary>>
    @Query("""
        SELECT CASE WHEN l.kind = 'INTERNAL_TRANSFER' THEN 'TRANSFER'
                    ELSE COALESCE(t.typeOverride, t.parsedType) END AS type, SUM(t.amount) AS total
        FROM transactions t LEFT JOIN transfer_links l ON l.transactionId = t.id
        WHERE t.status = 'ACTIVE' AND t.bookingState = 'CONFIRMED' AND CASE WHEN l.kind = 'INTERNAL_TRANSFER' THEN 'TRANSFER' ELSE COALESCE(t.typeOverride,t.parsedType) END IN ('INCOME','EXPENSE','REFUND') GROUP BY type
    """) fun observeTotals(): Flow<List<TypeTotal>>
    @Query("SELECT MAX(id) FROM raw_notifications") suspend fun maxRawId(): Long?
    @Query("""SELECT * FROM raw_notifications WHERE id > :after AND id <= :through
        AND reviewState = 'OPEN' AND (:source IS NULL OR source = :source) AND (:status IS NULL OR parseStatus = :status)
        AND (:version IS NULL OR COALESCE(parserVersion,0) < :version) ORDER BY id LIMIT 50""")
    suspend fun reprocessBatch(after: Long, through: Long, source: String?, status: String?, version: Int?): List<RawNotificationEntity>
    @Query("""SELECT COUNT(*) FROM raw_notifications WHERE id <= :through
        AND reviewState = 'OPEN' AND (:source IS NULL OR source = :source) AND (:status IS NULL OR parseStatus = :status)
        AND (:version IS NULL OR COALESCE(parserVersion,0) < :version)""")
    suspend fun reprocessCount(through: Long, source: String?, status: String?, version: Int?): Int
    @Query("""SELECT raw_notifications.rawText FROM raw_notifications
        INNER JOIN transaction_raw_links ON raw_notifications.id = transaction_raw_links.rawId
        WHERE transaction_raw_links.transactionId = :transactionId ORDER BY raw_notifications.id DESC LIMIT 1""")
    suspend fun latestRawText(transactionId: Long): String?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun linkRaw(link: TransactionRawLink)
    @Query("SELECT transactions.* FROM transactions INNER JOIN transaction_raw_links ON transactions.id = transaction_raw_links.transactionId WHERE rawId = :rawId") suspend fun linkedTransaction(rawId: Long): TransactionEntity?
    @Insert suspend fun linkTransfer(link: TransferLink)
    @Query("SELECT * FROM transfer_links") fun observeLinks(): Flow<List<TransferLink>>
    @Query("SELECT * FROM transfer_links WHERE transactionId = :id") suspend fun membership(id: Long): TransferLink?
    @Query("SELECT * FROM transfer_links WHERE pairId = :pair") suspend fun pair(pair: String): List<TransferLink>
    @Query("DELETE FROM transfer_links WHERE pairId = :pair") suspend fun unlink(pair: String)
    @Query("DELETE FROM raw_notifications WHERE id = :id") suspend fun deleteRaw(id: Long)
}

@Database(entities = [RawNotificationEntity::class, TransactionEntity::class, TransactionRawLink::class, TransferLink::class, CategoryEntity::class, CategoryRuleEntity::class, BudgetEntity::class, RecurringEntryEntity::class, PendingLearnEntity::class, AccountCheckpoint::class, RecurringPayment::class], version = 7, exportSchema = true)
abstract class AutoLedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao
    companion object {
        fun recoverSourcePackages(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("""UPDATE transactions SET sourcePackage=(
                SELECT CASE WHEN COUNT(DISTINCT r.packageName)=1 THEN MIN(r.packageName) ELSE NULL END
                FROM transaction_raw_links l JOIN raw_notifications r ON r.id=l.rawId WHERE l.transactionId=transactions.id)
                WHERE sourcePackage IS NULL""")
            db.query("SELECT id,accountIdentifier FROM transactions WHERE sourcePackage IS NULL AND source='GENERIC' AND accountIdentifier IS NOT NULL").use { cursor ->
                while(cursor.moveToNext()) {
                    val pkg = cursor.getString(1).substringBefore("#card:")
                    if(Regex("[a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z][a-zA-Z0-9_]*)+").matches(pkg))
                        db.execSQL("UPDATE transactions SET sourcePackage=? WHERE id=?",arrayOf<Any>(pkg,cursor.getLong(0)))
                }
            }
        }
        val MIGRATION_6_7 = object : androidx.room.migration.Migration(6,7) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN bookingState TEXT NOT NULL DEFAULT 'CONFIRMED'")
                recoverSourcePackages(db)
                recoverOrderBookingStates(db)
                db.execSQL("CREATE TABLE account_checkpoints (id TEXT NOT NULL PRIMARY KEY, balance INTEGER NOT NULL, asOf INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE recurring_payments (recurringId TEXT NOT NULL, dueDate TEXT NOT NULL, transactionId INTEGER NOT NULL, PRIMARY KEY(recurringId,dueDate), FOREIGN KEY(transactionId) REFERENCES transactions(id) ON DELETE CASCADE)")
                db.execSQL("CREATE UNIQUE INDEX index_recurring_payments_transactionId ON recurring_payments(transactionId)")
            }
        }
        fun recoverOrderBookingStates(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("""UPDATE transactions SET bookingState='PROVISIONAL' WHERE entryOrigin='PARSER'
                AND EXISTS(SELECT 1 FROM transaction_raw_links l JOIN raw_notifications r ON r.id=l.rawId
                    WHERE l.transactionId=transactions.id AND r.reason='ORDER_AUTO_RECORDED')
                AND NOT EXISTS(SELECT 1 FROM transfer_links x WHERE x.transactionId=transactions.id)""")
        }
        val MIGRATION_5_6 = object : androidx.room.migration.Migration(5,6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN sourcePackage TEXT")
                db.execSQL("CREATE INDEX index_transactions_sourcePackage ON transactions(sourcePackage)")
                recoverSourcePackages(db)
            }
        }
        val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS budgets (categoryId TEXT NOT NULL PRIMARY KEY, amount INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS recurring_entries (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, type TEXT NOT NULL, amount INTEGER NOT NULL, categoryId TEXT NOT NULL, accountName TEXT NOT NULL, nextDate TEXT NOT NULL, period TEXT NOT NULL, anchorDay INTEGER NOT NULL, anchorMonth INTEGER NOT NULL, enabled INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS pending_learn (id INTEGER NOT NULL PRIMARY KEY, sourceJson TEXT NOT NULL, FOREIGN KEY(id) REFERENCES transactions(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_raw_notifications_packageName_id ON raw_notifications(packageName,id)")
            }
        }
        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN manualEventIdentity TEXT")
                db.query("""SELECT t.id,r.packageName,r.notificationKey,r.postTime FROM transactions t
                    JOIN transaction_raw_links l ON l.transactionId=t.id JOIN raw_notifications r ON r.id=l.rawId
                    WHERE t.entryOrigin='MANUAL' ORDER BY t.id,r.id""").use { cursor ->
                    val assigned = mutableSetOf<Long>()
                    val identities = mutableSetOf<String>()
                    while(cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        val identity = com.hipeteam.autoledger.transaction.dedupe.TransactionFingerprint.hash(cursor.getString(1),cursor.getString(2),cursor.getLong(3).toString())
                        if(id !in assigned && identities.add(identity)) {
                            db.execSQL("UPDATE transactions SET manualEventIdentity=? WHERE id=?",arrayOf<Any>(identity,id))
                            assigned.add(id)
                        }
                    }
                }
                db.execSQL("CREATE UNIQUE INDEX index_transactions_manualEventIdentity ON transactions(manualEventIdentity)")
            }
        }
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE raw_notifications ADD COLUMN reviewState TEXT NOT NULL DEFAULT 'OPEN'")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_raw_notifications_reviewState_parseStatus ON raw_notifications(reviewState,parseStatus)")
                db.execSQL("ALTER TABLE transactions ADD COLUMN entryOrigin TEXT NOT NULL DEFAULT 'PARSER'")
            }
        }
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN parsedCategory TEXT")
                db.execSQL("UPDATE transactions SET parsedCategory = category")
                db.execSQL("CREATE TABLE IF NOT EXISTS categories (id TEXT NOT NULL, name TEXT NOT NULL, isDefault INTEGER NOT NULL, enabled INTEGER NOT NULL, PRIMARY KEY(id))")
                db.execSQL("CREATE TABLE IF NOT EXISTS category_rules (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoryId TEXT NOT NULL, pattern TEXT NOT NULL, operator TEXT NOT NULL, source TEXT, priority INTEGER NOT NULL, enabled INTEGER NOT NULL)")
                DefaultCategories.values.forEach { db.execSQL("INSERT OR IGNORE INTO categories (id,name,isDefault,enabled) VALUES (?,?,1,1)", arrayOf(it.id,it.name)) }
            }
        }
    }
}
