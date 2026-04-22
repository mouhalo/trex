package com.rex.transactions.capture

import com.rex.transactions.automation.engine.AutomationEngine
import com.rex.transactions.automation.extractors.BaseExtractor
import com.rex.transactions.automation.models.CaptureState
import com.rex.transactions.automation.validation.TransactionConformityChecker
import kotlinx.coroutines.flow.firstOrNull
import com.rex.transactions.automation.models.ExtractedData
import com.rex.transactions.automation.utils.RetryUtils
import com.rex.transactions.data.local.database.dao.CaptureHistoryDao
import com.rex.transactions.data.local.database.dao.CaptureSessionDao
import com.rex.transactions.data.local.database.entities.CaptureHistoryEntity
import com.rex.transactions.data.local.database.entities.CaptureSessionEntity
import com.rex.transactions.data.local.database.entities.TransactionEntity
import com.rex.transactions.data.local.database.entities.toDomain
import com.rex.transactions.capture.local.LocalExtractionService
import com.rex.transactions.data.remote.services.VisionExtractionService
import com.rex.transactions.domain.entities.Settings
import com.rex.transactions.domain.entities.TransactionDirection
import com.rex.transactions.domain.entities.TransactionSource
import com.rex.transactions.domain.entities.WalletConfig
import com.rex.transactions.domain.repository.SettingsRepository
import com.rex.transactions.domain.repository.TransactionRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import timber.log.Timber
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

data class TransactionInfo(val amount: String, val date: String)

/**
 * Manager class for capture operations
 * Note: This class is provided by CaptureModule, not constructor injection
 */
class CaptureManager(
    private val automationEngine: AutomationEngine,
    private val transactionRepository: TransactionRepository,
    private val settingsRepository: SettingsRepository,
    private val extractors: Map<String, @JvmSuppressWildcards BaseExtractor>,
    private val idGenerator: TransactionIdGenerator,
    private val visionExtractionService: VisionExtractionService,
    private val conformityChecker: TransactionConformityChecker,
    private val captureHistoryDao: CaptureHistoryDao,
    private val captureSessionDao: CaptureSessionDao,
    private val screenshotCapture: ScreenshotCapture,
    private val localExtractionService: LocalExtractionService,
    private val settingsService: com.rex.transactions.services.SettingsService
) {
    
    private val _captureState = MutableStateFlow(CaptureState.IDLE)
    val captureState: StateFlow<CaptureState> = _captureState.asStateFlow()
    
    private val _transactionCount = MutableStateFlow(0)
    val transactionCount: StateFlow<Int> = _transactionCount.asStateFlow()
    
    private val _linesReadCount = MutableStateFlow(0)
    val linesReadCount: StateFlow<Int> = _linesReadCount.asStateFlow()

    private val _lastReadInfo = MutableStateFlow<TransactionInfo?>(null)
    val lastReadInfo: StateFlow<TransactionInfo?> = _lastReadInfo.asStateFlow()

    private val _lastSavedInfo = MutableStateFlow<TransactionInfo?>(null)
    val lastSavedInfo: StateFlow<TransactionInfo?> = _lastSavedInfo.asStateFlow()

    private var captureJob: Job? = null
    private val captureScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    
    private var isPaused = false
    
    // Conditions de capture spécifiques transmises avant le démarrage
    private var captureConditions: com.rex.transactions.domain.entities.CaptureConditions? = null
    
    /**
     * Définit les conditions de capture (ex: par période).
     */
    fun setCaptureConditions(conditions: com.rex.transactions.domain.entities.CaptureConditions?) {
        this.captureConditions = conditions
    }
    
    /**
     * Start the capture process
     */
    suspend fun startCapture(): Boolean {
        return try {
            _captureState.value = CaptureState.INITIALIZING
            _linesReadCount.value = 0
            
            // Initialize automation engine with retry
            val initResult = RetryUtils.retryWithBackoff(
                config = RetryUtils.Configs.FAST
            ) { attemptNumber ->
                Timber.d("Initializing automation engine, attempt $attemptNumber")
                automationEngine.initialize()
            }
            
            when (initResult) {
                is RetryUtils.RetryResult.Success -> {
                    if (!initResult.value) {
                        Timber.e("Automation engine initialization returned false")
                        _captureState.value = CaptureState.ERROR
                        return false
                    }
                    Timber.d("Automation engine initialized successfully on attempt ${initResult.attemptNumber}")
                }
                is RetryUtils.RetryResult.Failure -> {
                    Timber.e(initResult.lastException, "Failed to initialize automation engine after ${initResult.totalAttempts} attempts")
                    _captureState.value = CaptureState.ERROR
                    return false
                }
            }
            
            // Get settings
            val settings = settingsRepository.getSettingsSync()
            val enabledWallets = settings.walletConfigs.filter { it.enabled }
            
            if (enabledWallets.isEmpty()) {
                Timber.e("No wallets enabled for capture")
                _captureState.value = CaptureState.ERROR
                return false
            }
            
            // Start capture job
            captureJob = captureScope.launch {
                _captureState.value = CaptureState.CAPTURING
                captureLoop(enabledWallets)
            }
            
            true
        } catch (e: Exception) {
            Timber.e(e, "Error starting capture")
            _captureState.value = CaptureState.ERROR
            false
        }
    }
    
    /**
     * Main capture loop
     */
    private suspend fun captureLoop(wallets: List<WalletConfig>) {
        while (isActive && _captureState.value != CaptureState.STOPPING) {
            if (isPaused) {
                delay(500)
                continue
            }
            
            for (wallet in wallets) {
                if (!isActive || _captureState.value == CaptureState.STOPPING) break

                try {
                    captureFromWalletLocal(wallet)
                } catch (e: Exception) {
                    Timber.e(e, "Error capturing from ${wallet.name}")
                }
                
                // Delay between wallet captures
                delay(5000)
            }
            
            // Delay before next cycle
            delay(10000)
        }
        
        _captureState.value = CaptureState.IDLE
    }
    
    /**
     * Capture transactions from a specific wallet
     */
    private suspend fun captureFromWallet(wallet: WalletConfig) {
        val extractor = extractors[wallet.name] ?: run {
            Timber.w("No extractor found for ${wallet.name}")
            return
        }
        
        Timber.d("Starting capture from ${wallet.name}")
        
        // Pre-fetch recent transactions sequentially to omit redundant modal popup clicks
        val recentTransactions = try {
            transactionRepository.getAllTransactions().firstOrNull()
                ?.takeLast(500) // fetch 500 recent entries to test against
                ?: emptyList()
        } catch(e: Exception) {
            emptyList()
        }
        
        // Extract transactions with retry logic
        val retryResult = RetryUtils.retryWithBackoff<List<ExtractedData>>(
            config = RetryUtils.Configs.STANDARD.copy(
                shouldRetry = { e ->
                    // Don't retry if paused or stopped
                    if (isPaused || _captureState.value != CaptureState.CAPTURING) {
                        false
                    } else {
                        RetryUtils.isRetryableException(e)
                    }
                }
            )
        ) { attemptNumber ->
            Timber.d("Extraction attempt $attemptNumber for ${wallet.name}")
            extractor.extractTransactions(
                onTransactionScanned = { amount, date ->
                    _linesReadCount.value = _linesReadCount.value + 1
                    if (amount.isNotBlank()) {
                        _lastReadInfo.value = TransactionInfo(amount, date)
                    }
                },
                isTransactionAlreadySaved = { amount, direction, recipient, shortDate ->
                    recentTransactions.any { existing ->
                        kotlin.math.abs(amount - existing.amount) < 0.01 &&
                        direction == existing.direction.name &&
                        recipientsMatch(recipient.trim().lowercase(), existing.recipient.trim().lowercase()) &&
                        (shortDate.lowercase().contains(existing.date.dayOfMonth.toString()) ||
                         shortDate.lowercase().contains("aujourd'hui") ||
                         shortDate.lowercase().contains("hier"))
                    }
                }
            )
        }
        
        when (retryResult) {
            is RetryUtils.RetryResult.Success -> {
                val extractedData = retryResult.value
                if (extractedData.isNotEmpty()) {
                    Timber.d("Successfully extracted ${extractedData.size} transactions from ${wallet.name} on attempt ${retryResult.attemptNumber}")
                    
                    // Convert and save transactions with retry
                    val transactions = extractedData.map { data ->
                        mapToTransaction(data, wallet.name)
                    }
                    
                    // Save with retry
                    RetryUtils.retryOrThrow(
                        config = RetryUtils.Configs.FAST
                    ) { attemptNumber ->
                        Timber.d("Save attempt $attemptNumber for ${transactions.size} transactions")
                        saveTransactions(transactions)
                    }
                } else {
                    Timber.d("No transactions found in ${wallet.name}")
                }
            }
            is RetryUtils.RetryResult.Failure -> {
                Timber.e(retryResult.lastException, "Failed to extract transactions from ${wallet.name} after ${retryResult.totalAttempts} attempts")
                // Continue with next wallet instead of stopping
            }
        }
    }
    
    /**
     * Capture transactions from a wallet using local text parsing (no API)
     */
    private suspend fun captureFromWalletLocal(wallet: WalletConfig) {
        Timber.d("=== Local capture starting for wallet: ${wallet.name} ===")
        val extractor = extractors[wallet.name]
        if (extractor == null) {
            Timber.w("No extractor found for wallet: ${wallet.name}")
            return
        }

        if (extractor is com.rex.transactions.automation.extractors.WaveExtractor) {
            if (captureConditions != null) extractor.setCaptureConditions(captureConditions)
            val cfg = settingsService.loadParameters().configuration
            extractor.setCaptureLimits(cfg.captureMaxPages, cfg.captureMaxConsecutiveEmpty)
        }

        val sessionId = UUID.randomUUID().toString()
        val now = org.threeten.bp.LocalDateTime.now().toString()
        val session = CaptureSessionEntity(
            id = sessionId,
            startedAt = now
        )
        captureSessionDao.insert(session)

        try {
            val existingIds = captureHistoryDao.getRecent(500)
                .map { it.transactionReference }
                .toMutableSet()

            var totalNew = 0
            val allDates = mutableListOf<String>()

            val totalCaptured = extractor.extractTransactionsLocal(
                localExtractionService = localExtractionService,
                onTransactionScanned = { amount, date ->
                    _linesReadCount.value++
                    if (amount.isNotBlank()) {
                        _lastReadInfo.value = TransactionInfo(amount, date)
                    }
                },
                captureHistoryDao = captureHistoryDao,
                onTransactionExtracted = { extracted ->
                    try {
                        val entity = mapToTransaction(extracted, wallet.name)

                        // Double-check periode
                        if (captureConditions != null && captureConditions!!.hasConditions) {
                            try {
                                val txDateTime = java.time.LocalDateTime.parse(entity.date, java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                                val txLocalDate = txDateTime.toLocalDate()

                                if (captureConditions!!.startDate != null && txLocalDate.isBefore(captureConditions!!.startDate)) {
                                    Timber.d("Local: transaction hors periode (trop ancienne): $txLocalDate")
                                    return@extractTransactionsLocal
                                }
                                if (captureConditions!!.endDate != null && txLocalDate.isAfter(captureConditions!!.endDate)) {
                                    Timber.d("Local: transaction hors periode (trop recente): $txLocalDate")
                                    return@extractTransactionsLocal
                                }
                            } catch (e: Exception) {
                                Timber.e(e, "Impossible de verifier la periode pour: ${entity.date}")
                            }
                        }

                        transactionRepository.addTransaction(entity.toDomain())

                        val ref = extracted.reference ?: UUID.randomUUID().toString()
                        captureHistoryDao.insert(CaptureHistoryEntity(
                            transactionReference = ref,
                            amount = entity.amount,
                            transactionDate = extracted.date,
                            direction = extracted.type.name,
                            recipient = extracted.recipient,
                            captureSessionId = sessionId,
                            capturedAt = org.threeten.bp.LocalDateTime.now().toString(),
                            pageIndex = 0
                        ))

                        existingIds.add(ref)
                        totalNew++
                        _transactionCount.value++
                        _lastSavedInfo.value = TransactionInfo(
                            entity.amount.toLong().toString(),
                            entity.date.take(16)
                        )
                        if (extracted.date.isNotBlank()) allDates.add(extracted.date)
                    } catch (e: Exception) {
                        Timber.e(e, "Failed to save local extraction: ${extracted.reference}")
                    }
                }
            )

            val sortedDates = allDates.sorted()
            captureSessionDao.update(session.copy(
                endedAt = org.threeten.bp.LocalDateTime.now().toString(),
                firstTransactionDate = sortedDates.firstOrNull(),
                lastTransactionDate = sortedDates.lastOrNull(),
                transactionsFound = totalCaptured,
                transactionsNew = totalNew,
                transactionsSkipped = totalCaptured - totalNew,
                pagesScrolled = 0,
                status = "COMPLETED"
            ))

            Timber.d("=== Local capture complete: $totalNew new / $totalCaptured found ===")
        } catch (e: Exception) {
            Timber.e(e, "Local capture failed for ${wallet.name}")
            captureSessionDao.update(session.copy(
                endedAt = org.threeten.bp.LocalDateTime.now().toString(),
                status = "ERROR"
            ))
        }
    }

    /**
     * Capture transactions from a wallet using Vision API (screenshot + GPT-4o)
     */
    private suspend fun captureFromWalletVision(wallet: WalletConfig) {
        Timber.d("=== Vision capture starting for wallet: ${wallet.name} ===")
        val extractor = extractors[wallet.name]
        if (extractor == null) {
            Timber.w("No extractor found for wallet: ${wallet.name}")
            return
        }
        
        // Transmission des conditions et des limites configurables à WaveExtractor.
        if (extractor is com.rex.transactions.automation.extractors.WaveExtractor) {
            if (captureConditions != null) extractor.setCaptureConditions(captureConditions)
            val cfg = settingsService.loadParameters().configuration
            extractor.setCaptureLimits(cfg.captureMaxPages, cfg.captureMaxConsecutiveEmpty)
        }
        
        Timber.d("Extractor found for ${wallet.name}, proceeding with Vision capture")

        val settings = settingsRepository.getSettings().firstOrNull()
        val apiKey = settings?.openaiApiKey?.takeIf { it.isNotBlank() }
            ?: "YOUR_OPENAI_API_KEY_HERE"

        val sessionId = UUID.randomUUID().toString()
        val now = org.threeten.bp.LocalDateTime.now().toString()
        val session = CaptureSessionEntity(
            id = sessionId,
            startedAt = now
        )
        captureSessionDao.insert(session)

        try {
            val existingIds = captureHistoryDao.getRecent(500)
                .map { it.transactionReference }
                .toMutableSet()

            var totalFound = 0
            var totalNew = 0
            var totalSkipped = 0
            var maxPage = 0
            val allDates = mutableListOf<String>()

            // Capture + process in batches of 15
            val totalCaptured = extractor.extractTransactionsVision(
                onTransactionScanned = { amount, date ->
                    _linesReadCount.value++
                    if (amount.isNotBlank()) {
                        _lastReadInfo.value = TransactionInfo(amount, date)
                    }
                },
                captureHistoryDao = captureHistoryDao,
                screenshotCapture = screenshotCapture,
                batchSize = 15,
                onBatchReady = { batch ->
                    Timber.d("Processing batch of ${batch.size} screenshots...")

                    // Phase 2b: Send to Vision API
                    val bitmaps = batch.map { it.first }
                    val visionResults = visionExtractionService.extractFromScreenshots(bitmaps, apiKey)

                    Timber.d("Vision API returned ${visionResults.size} results")

                    // Phase 2c: Conformity check
                    val conformity = conformityChecker.check(visionResults, existingIds)
                    totalFound += visionResults.size
                    totalSkipped += conformity.rejected.size
                    maxPage = maxOf(maxPage, batch.maxOfOrNull { it.second } ?: 0)

                    Timber.d("Batch: ${conformity.conforme.size} conforme, ${conformity.rejected.size} rejected")

                    // Phase 3: Save
                    conformity.conforme.forEach { visionTx ->
                        try {
                            val extracted = conformityChecker.toExtractedData(visionTx)
                            val entity = mapToTransaction(extracted, wallet.name)
                            
                            // Double-check de sécurité avec la date finale de la transaction (après parsing du modal)
                            if (captureConditions != null && captureConditions!!.hasConditions) {
                                try {
                                    val txDateTime = java.time.LocalDateTime.parse(entity.date, java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                                    val txLocalDate = txDateTime.toLocalDate()
                                    
                                    if (captureConditions!!.startDate != null && txLocalDate.isBefore(captureConditions!!.startDate)) {
                                        Timber.d("Transaction hors période (trop ancienne), ignorée: $txLocalDate")
                                        return@forEach
                                    }
                                    if (captureConditions!!.endDate != null && txLocalDate.isAfter(captureConditions!!.endDate)) {
                                        Timber.d("Transaction hors période (trop récente), ignorée: $txLocalDate")
                                        return@forEach
                                    }
                                } catch (e: Exception) {
                                    Timber.e(e, "Impossible de vérifier la condition de période pour la date: ${entity.date}")
                                }
                            }

                            transactionRepository.addTransaction(entity.toDomain())

                            captureHistoryDao.insert(CaptureHistoryEntity(
                                transactionReference = visionTx.transactionId!!,
                                amount = visionTx.amount,
                                transactionDate = visionTx.date ?: "",
                                direction = visionTx.type,
                                recipient = visionTx.counterpart,
                                captureSessionId = sessionId,
                                capturedAt = org.threeten.bp.LocalDateTime.now().toString(),
                                pageIndex = batch.getOrNull(visionTx.imageIndex - 1)?.second ?: 0
                            ))

                            existingIds.add(visionTx.transactionId!!)
                            totalNew++
                            _transactionCount.value++
                            _lastSavedInfo.value = TransactionInfo(
                                visionTx.amount.toString(),
                                entity.date.take(16) // date corrigée (ISO tronqué à YYYY-MM-DDTHH:mm)
                            )
                            visionTx.date?.let { allDates.add(it) }
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to save ${visionTx.transactionId}")
                        }
                    }

                    Timber.d("Batch saved: $totalNew total new so far")
                }
            )

            // Update session
            val sortedDates = allDates.sorted()
            captureSessionDao.update(session.copy(
                endedAt = org.threeten.bp.LocalDateTime.now().toString(),
                firstTransactionDate = sortedDates.firstOrNull(),
                lastTransactionDate = sortedDates.lastOrNull(),
                transactionsFound = totalFound,
                transactionsNew = totalNew,
                transactionsSkipped = totalSkipped,
                pagesScrolled = maxPage + 1,
                status = "COMPLETED"
            ))

            Timber.d("=== Vision capture complete: $totalNew new / $totalFound found / $totalCaptured captured ===")
        } catch (e: Exception) {
            Timber.e(e, "Vision capture failed for ${wallet.name}")
            captureSessionDao.update(session.copy(
                endedAt = org.threeten.bp.LocalDateTime.now().toString(),
                status = "ERROR"
            ))
        }
    }

    /**
     * Map extracted data to transaction entity
     */
    private fun mapToTransaction(
        extracted: ExtractedData,
        source: String
    ): TransactionEntity {
        val amount = try {
            extracted.amount.toDoubleOrNull() ?: 0.0
        } catch (e: Exception) {
            0.0
        }
        
        val direction = when (extracted.type) {
            com.rex.transactions.automation.models.TransactionType.SENT -> TransactionDirection.OUTGOING
            com.rex.transactions.automation.models.TransactionType.RECEIVED -> TransactionDirection.INCOMING
            else -> TransactionDirection.OUTGOING
        }
        
        val now = java.time.LocalDateTime.now()
        
        val parsedDate = parseDate(extracted.date)
        if (extracted.date.isBlank()) {
            Timber.w("mapToTransaction: extracted.date BLANK for ref=${extracted.reference} amount=$amount -> using now()")
        } else {
            Timber.d("mapToTransaction: raw='${extracted.date}' -> parsed='$parsedDate'")
        }

        return TransactionEntity(
            id = idGenerator.generateUniqueId(extracted, source, now),
            serviceOrApp = source,
            amount = amount,
            date = parsedDate,
            recipient = extracted.recipient ?: "Unknown",
            reference = extracted.reference ?: "",
            direction = direction.name,
            rawText = extracted.rawData,
            confidence = extracted.confidence,
            source = TransactionSource.SCREEN_CAPTURE.name,
            category = null,
            description = null,
            createdAt = now.format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME),
            updatedAt = now.format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        )
    }
    
    
    /**
     * Parse date string to ISO date string
     */
    private fun parseDate(dateStr: String): String {
        try {
            // First try custom Wave app dates (e.g. "4 févr. 2026 10:09 PM")
            var normalized = dateStr.lowercase(java.util.Locale.ROOT)

            val frenchMonths = mapOf(
                "janv." to "01", "janvier" to "01",
                "févr." to "02", "février" to "02", "fevr." to "02", "fevrier" to "02",
                "mars" to "03",
                "avr." to "04", "avril" to "04",
                "mai" to "05",
                "juin" to "06",
                "juil." to "07", "juillet" to "07",
                "août" to "08", "aout" to "08",
                "sept." to "09", "septembre" to "09",
                "oct." to "10", "octobre" to "10",
                "nov." to "11", "novembre" to "11",
                "déc." to "12", "décembre" to "12", "dec." to "12", "decembre" to "12"
            )

            var matchedMonth = false
            for ((key, value) in frenchMonths) {
                if (normalized.contains(key)) {
                    normalized = normalized.replace(key, value)
                    matchedMonth = true
                    break
                }
            }

            if (matchedMonth) {
                normalized = normalized.replace("p.m.", "PM").replace("a.m.", "AM")
                                       .replace("pm", "PM").replace("am", "AM")

                normalized = normalized.replace(Regex("\\s+"), " ").trim()

                val customFormats = listOf(
                    "d MM yyyy h:mm a",
                    "dd MM yyyy h:mm a",
                    "d MM yyyy HH:mm",
                    "dd MM yyyy HH:mm"
                )

                for (format in customFormats) {
                    try {
                        val formatter = java.time.format.DateTimeFormatter.ofPattern(format, java.util.Locale.US)
                        val dateTime = java.time.LocalDateTime.parse(normalized, formatter)
                        return correctYear(dateTime).format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    } catch (e: Exception) {
                        // ignore and try next
                    }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Error parsing normalized French date from Wave")
        }

        // General formats fallback
        val formats = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "dd/MM/yyyy HH:mm",
            "dd-MM-yyyy HH:mm",
            "yyyy-MM-dd HH:mm",
            "dd MMM yyyy HH:mm",
            "d MMM yyyy h:mm a",
            "dd/MM/yyyy h:mm a"
        )

        val fallbackDateStr = dateStr.replace("p.m.", "PM").replace("a.m.", "AM")
                                     .replace("pm", "PM").replace("am", "AM")

        for (format in formats) {
            try {
                val formatter = java.time.format.DateTimeFormatter.ofPattern(format, java.util.Locale.US)
                val dateTime = java.time.LocalDateTime.parse(fallbackDateStr, formatter)
                return correctYear(dateTime).format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            } catch (e: Exception) {
                // Try next format
            }
        }

        Timber.w("Failed to parse date '$dateStr', falling back to current time")
        // If no format matches, return current time
        return java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME)
    }

    /**
     * Corrige l'année si GPT-4o Vision a halluciné une année aberrante.
     * Les transactions Wave ne peuvent pas être plus vieilles que 2 ans
     * ni dans le futur par rapport à l'année courante.
     */
    private fun correctYear(dateTime: java.time.LocalDateTime): java.time.LocalDateTime {
        val currentYear = java.time.Year.now().value
        val txYear = dateTime.year

        // Année acceptable : entre currentYear-2 et currentYear
        if (txYear in (currentYear - 2)..currentYear) {
            return dateTime
        }

        // Année aberrante : garder mois/jour/heure, remplacer l'année
        // Heuristique : si le mois/jour serait dans le futur avec currentYear, utiliser currentYear-1
        val correctedWithCurrentYear = dateTime.withYear(currentYear)
        val correctedYear = if (correctedWithCurrentYear.isAfter(java.time.LocalDateTime.now())) {
            currentYear - 1
        } else {
            currentYear
        }

        Timber.w("Date année aberrante corrigée: $txYear -> $correctedYear (date originale: $dateTime)")
        return dateTime.withYear(correctedYear)
    }
    
    /**
     * Save transactions to repository
     */
    private suspend fun saveTransactions(transactions: List<TransactionEntity>) {
        try {
            var newCount = 0
            var duplicateCount = 0
            
            // Get recent transactions for duplicate checking
            val recentTransactions = transactionRepository.getAllTransactions()
                .firstOrNull()
                ?.takeLast(100) // Check against last 100 transactions
                ?: emptyList()
            
            transactions.forEach { transactionEntity ->
                // First check by ID
                val existingById = transactionRepository.getTransactionById(transactionEntity.id)
                
                if (existingById != null) {
                    duplicateCount++
                    Timber.d("Transaction already exists by ID: ${transactionEntity.id}")
                } else {
                    // Check for potential duplicates by content
                    val potentialDuplicate = recentTransactions.find { existing ->
                        isPotentialDuplicate(transactionEntity, existing)
                    }
                    
                    if (potentialDuplicate != null) {
                        duplicateCount++
                        Timber.w("Potential duplicate detected: new=${transactionEntity.id}, existing=${potentialDuplicate.id}")
                    } else {
                        // Save new transaction
                        val transaction = transactionEntity.toDomain()
                        val result = transactionRepository.addTransaction(transaction)
                        if (result.isSuccess) {
                            newCount++
                        }
                    }
                }
            }
            
            if (newCount > 0) {
                _transactionCount.value += newCount
            }
            
            // Clear ID generator cache periodically
            if (idGenerator.getCacheSize() > 1000) {
                idGenerator.clearCache()
                Timber.d("Cleared transaction ID cache")
            }
            
            Timber.d("Processed ${transactions.size} transactions: $newCount new, $duplicateCount duplicates")
            
        } catch (e: Exception) {
            Timber.e(e, "Error saving transactions")
        }
    }
    
    /**
     * Check if two transactions are potential duplicates
     */
    private fun isPotentialDuplicate(
        new: TransactionEntity,
        existing: com.rex.transactions.domain.entities.Transaction
    ): Boolean {
        // Check if same amount
        if (kotlin.math.abs(new.amount - existing.amount) > 0.01) {
            return false
        }
        
        // Check if same direction
        if (new.direction != existing.direction.name) {
            return false
        }
        
        // Check if same recipient (with normalization)
        val newRecipient = new.recipient.trim().lowercase()
        val existingRecipient = existing.recipient.trim().lowercase()
        
        if (!recipientsMatch(newRecipient, existingRecipient)) {
            return false
        }
        
        // Check if dates are close (within 5 minutes)
        val existingDateStr = existing.date.format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        return datesAreClose(new.date, existingDateStr)
    }
    
    /**
     * Check if two recipients match (handles phone number variations)
     */
    private fun recipientsMatch(recipient1: String, recipient2: String): Boolean {
        if (recipient1 == recipient2) return true
        
        // Extract phone numbers and compare
        val phone1 = recipient1.replace(Regex("[^0-9]"), "").takeLast(9)
        val phone2 = recipient2.replace(Regex("[^0-9]"), "").takeLast(9)
        
        if (phone1.length >= 8 && phone1 == phone2) {
            return true
        }
        
        // Check if one contains the other (name variations)
        return recipient1.contains(recipient2) || recipient2.contains(recipient1)
    }
    
    /**
     * Check if two dates are within 5 minutes of each other
     */
    private fun datesAreClose(date1: String, date2: String, maxMinutesDiff: Int = 5): Boolean {
        return try {
            val formatter = java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME
            val dateTime1 = java.time.LocalDateTime.parse(date1, formatter)
            val dateTime2 = java.time.LocalDateTime.parse(date2, formatter)
            
            val minutesDiff = kotlin.math.abs(
                java.time.Duration.between(dateTime1, dateTime2).toMinutes()
            )
            
            minutesDiff <= maxMinutesDiff
        } catch (e: Exception) {
            // If parsing fails, consider them different
            false
        }
    }
    
    /**
     * Pause capture
     */
    fun pauseCapture() {
        if (_captureState.value == CaptureState.CAPTURING) {
            isPaused = true
            _captureState.value = CaptureState.PAUSED
            Timber.d("Capture paused")
        }
    }
    
    /**
     * Resume capture
     */
    fun resumeCapture() {
        if (_captureState.value == CaptureState.PAUSED) {
            isPaused = false
            _captureState.value = CaptureState.CAPTURING
            Timber.d("Capture resumed")
        }
    }
    
    /**
     * Stop capture
     */
    suspend fun stopCapture() {
        _captureState.value = CaptureState.STOPPING
        
        captureJob?.cancelAndJoin()
        
        // Cleanup extractors
        extractors.values.forEach { it.cleanup() }
        
        _captureState.value = CaptureState.IDLE
        _transactionCount.value = 0
        _lastReadInfo.value = null
        _lastSavedInfo.value = null
        isPaused = false
        
        Timber.d("Capture stopped")
    }
    
    /**
     * Check if capture is active
     */
    private val isActive: Boolean
        get() = captureJob?.isActive == true
}
