package com.rex.transactions.automation.extractors

import android.graphics.Bitmap
import android.view.accessibility.AccessibilityNodeInfo
import com.rex.transactions.automation.engine.AutomationEngine
import com.rex.transactions.automation.engine.ScrollDirection
import com.rex.transactions.automation.engine.SelectorStrategy
import com.rex.transactions.automation.models.ExtractedData
import com.rex.transactions.automation.models.TransactionType
import com.rex.transactions.automation.selectors.WaveSelectors
import com.rex.transactions.automation.selectors.WaveSelectorUtils
import com.rex.transactions.automation.validation.TransactionValidator
import com.rex.transactions.capture.ScreenshotCapture
import com.rex.transactions.capture.local.LocalExtractionService
import com.rex.transactions.data.local.database.dao.CaptureHistoryDao
import kotlinx.coroutines.delay
import timber.log.Timber
import javax.inject.Inject

/**
 * Transaction extractor for Wave app using AccessibilityService
 */
class WaveExtractor @Inject constructor(
    private val automationEngine: AutomationEngine,
    private val validator: TransactionValidator
) : BaseExtractor {
    
    private val processedTransactions = mutableSetOf<String>()
    
    // Conditions de capture (période optionnelle)
    private var captureConditions: com.rex.transactions.domain.entities.CaptureConditions? = null

    // Limites configurables depuis Settings (fallback aux valeurs par défaut).
    private var captureMaxPages: Int = 1000
    private var captureMaxConsecutiveEmpty: Int = 10

    fun setCaptureConditions(conditions: com.rex.transactions.domain.entities.CaptureConditions?) {
        this.captureConditions = conditions
    }

    fun setCaptureLimits(maxPages: Int, maxConsecutiveEmpty: Int) {
        this.captureMaxPages = maxPages.coerceAtLeast(1)
        this.captureMaxConsecutiveEmpty = maxConsecutiveEmpty.coerceAtLeast(1)
    }
    
    override suspend fun extractTransactions(
        onTransactionScanned: suspend (amount: String, date: String) -> Unit,
        isTransactionAlreadySaved: (Double, String, String, String) -> Boolean
    ): List<ExtractedData> {
        val transactions = mutableListOf<ExtractedData>()
        
        try {
            // Ensure we're in the app
            if (!isAppRunning()) {
                if (!launchApp()) {
                    Timber.e("Failed to launch Wave app")
                    return transactions
                }
            }
            
            // Navigate to transactions
            if (!navigateToTransactions()) {
                Timber.e("Failed to navigate to transactions")
                return transactions
            }
            
            // Wait for content to load
            delay(2000)
            // Extract visible transactions ONLY ONCE per call and DO NOT SCROLL.
            // Scrolling is now left entirely to the USER.
            val pageTransactions = extractVisibleTransactions(onTransactionScanned, isTransactionAlreadySaved)
            
            // Add new transactions
            pageTransactions.forEach { transaction ->
                val transactionKey = generateTransactionKey(transaction)
                if (transactions.none { generateTransactionKey(it) == transactionKey }) {
                    transactions.add(transaction)
                }
            }
            
            Timber.d("Extracted ${transactions.size} transactions on current screen")
            
        } catch (e: Exception) {
            Timber.e(e, "Error extracting transactions")
        }
        
        return transactions
    }

    override suspend fun extractTransactionsVision(
        onTransactionScanned: suspend (amount: String, date: String) -> Unit,
        captureHistoryDao: CaptureHistoryDao?,
        screenshotCapture: ScreenshotCapture?,
        batchSize: Int,
        onBatchReady: suspend (List<Pair<Bitmap, Int>>) -> Unit
    ): Int {
        var totalCaptured = 0
        val currentBatch = mutableListOf<Pair<Bitmap, Int>>()
        // Track which element keys we've already handled in this Vision session,
        // so we never revisit a row even if the user scrolls back up.
        val visitedKeys = mutableSetOf<String>()

        try {
            Timber.d("=== WaveExtractor Vision mode starting (batchSize=$batchSize) ===")
            if (!isAppRunning()) {
                if (!launchApp()) {
                    Timber.e("Failed to launch Wave app for Vision extraction")
                    return 0
                }
            }

            if (!navigateToTransactions()) {
                Timber.e("Failed to navigate to transactions for Vision extraction")
                return 0
            }

            delay(2000)

            var pageIndex = 0
            val maxPages = captureMaxPages
            var consecutiveEmptyPages = 0
            val maxConsecutiveEmpty = captureMaxConsecutiveEmpty
            var reachedTargetPeriod = false // true once we've seen a date within the target range

            while (pageIndex < maxPages && consecutiveEmptyPages < maxConsecutiveEmpty) {
                val elements = findTransactionElements()
                if (elements.isEmpty()) {
                    Timber.d("No elements found on page $pageIndex, stopping")
                    break
                }

                // Build a snapshot of keys for the current visible elements
                // so we know BEFORE opening modals whether this page has anything new.
                val pageKeys = elements.mapNotNull { el ->
                    extractTransactionData(el)?.let { generateTransactionKey(it) }
                }

                val newKeysOnPage = pageKeys.filter { it !in visitedKeys }
                if (newKeysOnPage.isEmpty()) {
                    // Only count as "empty" if we've already reached the target period.
                    // During fast-scroll (dates still too recent), overlapping pages are expected.
                    if (reachedTargetPeriod) {
                        consecutiveEmptyPages++
                        Timber.d("Page $pageIndex: all ${elements.size} rows already visited ($consecutiveEmptyPages/$maxConsecutiveEmpty)")
                    } else {
                        Timber.d("Page $pageIndex: all rows visited but still scrolling to target period")
                    }
                    automationEngine.scroll(ScrollDirection.DOWN)
                    delay(1500)
                    pageIndex++
                    continue
                }

                consecutiveEmptyPages = 0
                var newOnThisPage = 0

                for (i in elements.indices) {
                    val freshElements = findTransactionElements()
                    if (i >= freshElements.size) break

                    // Extract pre-modal data to get the display date
                    val rowDataForInfo = extractTransactionData(freshElements[i])
                    val rowKey = rowDataForInfo?.let { generateTransactionKey(it) } ?: continue

                    // Phase 0 : Filtrer par Période (CaptureConditions)
                    if (captureConditions != null && captureConditions!!.hasConditions) {
                        val displayDateText = rowDataForInfo.date
                        val parsedDate = parseWaveDisplayDate(displayDateText)

                        if (parsedDate != null) {
                            // Transaction TROP ANCIENNE : dépassée la borne inférieure => TOUT ARRÊTE
                            if (captureConditions!!.startDate != null && parsedDate.isBefore(captureConditions!!.startDate)) {
                                Timber.d("Date ($parsedDate) < startDate (${captureConditions!!.startDate}). ARRET de la capture ciblée.")
                                if (currentBatch.isNotEmpty()) {
                                    onBatchReady(currentBatch.toList())
                                    currentBatch.forEach { it.first.recycle() }
                                    currentBatch.clear()
                                }
                                return totalCaptured
                            }
                            // Transaction TROP RÉCENTE : encore avant la fenêtre cible (ex: Mars alors qu'on veut Février)
                            // => On marque comme visitée SANS ouvrir le modal, on scrolle silencieusement vers le bas
                            if (captureConditions!!.endDate != null && parsedDate.isAfter(captureConditions!!.endDate)) {
                                Timber.d("Date ($parsedDate) > endDate (${captureConditions!!.endDate}), scroll sans capture (pas de modal).")
                                visitedKeys.add(rowKey)
                                continue // Pas de modal, pas de screenshot ! On passe à la suite.
                            }
                            // Sinon : date dans la période, on continue vers l'ouverture du modal
                            reachedTargetPeriod = true
                            Timber.d("Date ($parsedDate) dans la période => capture du modal.")
                        } else {
                            Timber.w("Impossible de parser la date '${rowDataForInfo.date}', traité quand même.")
                        }
                    }

                    // Skip if already handled in a previous page visit
                    if (rowKey in visitedKeys) {
                        Timber.d("Row $i already visited ($rowKey), skipping")
                        continue
                    }

                    onTransactionScanned(
                        rowDataForInfo.amount,
                        rowDataForInfo.date
                    )

                    // Phase 1: Quick dedup from DB
                    if (captureHistoryDao != null) {
                        val amount = rowDataForInfo.amount.replace(Regex("[^\\d]"), "").toDoubleOrNull() ?: 0.0
                        val datePrefix = extractDatePrefix(rowDataForInfo.date)
                        if (amount > 0 && datePrefix.isNotEmpty()) {
                            val count = captureHistoryDao.countByAmountAndDate(amount, datePrefix)
                            if (count > 0) {
                                Timber.d("Skip dedup (DB): $amount on $datePrefix")
                                visitedKeys.add(rowKey)
                                continue
                            }
                        }
                    }

                    // Mark visited BEFORE opening modal
                    visitedKeys.add(rowKey)

                    // Phase 2: Open modal, screenshot
                    if (automationEngine.clickElement(freshElements[i])) {
                        delay(1200)
                        val bitmap = screenshotCapture?.capture()
                        if (bitmap != null) {
                            currentBatch.add(bitmap to pageIndex)
                            newOnThisPage++
                            totalCaptured++
                            Timber.d("Screenshot #$totalCaptured (batch ${currentBatch.size}/$batchSize)")

                            // Flush batch when full
                            if (currentBatch.size >= batchSize) {
                                Timber.d(">>> Batch full ($batchSize), sending to Vision API...")
                                automationEngine.pressBack()
                                delay(800)
                                onBatchReady(currentBatch.toList())
                                currentBatch.forEach { it.first.recycle() }
                                currentBatch.clear()
                                Timber.d(">>> Batch processed, resuming capture")
                                continue
                            }
                        } else {
                            Timber.w("Screenshot FAILED for element $i")
                        }
                        automationEngine.pressBack()
                        delay(1500)
                    }
                }

                Timber.d("Page $pageIndex: $newOnThisPage new screenshots")

                // Scroll down to discover older transactions
                automationEngine.scroll(ScrollDirection.DOWN)
                delay(1500)
                pageIndex++
            }

            // Flush remaining batch
            if (currentBatch.isNotEmpty()) {
                Timber.d(">>> Final batch (${currentBatch.size}), sending to Vision API...")
                onBatchReady(currentBatch.toList())
                currentBatch.forEach { it.first.recycle() }
                currentBatch.clear()
            }

            Timber.d("=== Vision extraction complete: $totalCaptured screenshots ===")
        } catch (e: Exception) {
            Timber.e(e, "Error during Vision extraction")
            // Flush whatever we have
            if (currentBatch.isNotEmpty()) {
                try {
                    onBatchReady(currentBatch.toList())
                } catch (_: Exception) {}
                currentBatch.forEach { it.first.recycle() }
                currentBatch.clear()
            }
        }

        return totalCaptured
    }

    override suspend fun extractTransactionsLocal(
        localExtractionService: LocalExtractionService,
        onTransactionScanned: suspend (amount: String, date: String) -> Unit,
        captureHistoryDao: CaptureHistoryDao?,
        onTransactionExtracted: suspend (ExtractedData) -> Unit
    ): Int {
        var totalCaptured = 0
        val visitedKeys = mutableSetOf<String>()

        try {
            Timber.d("=== WaveExtractor Local mode starting ===")
            if (!isAppRunning()) {
                if (!launchApp()) {
                    Timber.e("Failed to launch Wave app for Local extraction")
                    return 0
                }
            }

            if (!navigateToTransactions()) {
                Timber.e("Failed to navigate to transactions for Local extraction")
                return 0
            }

            delay(2000)

            var pageIndex = 0
            val maxPages = captureMaxPages
            var consecutiveEmptyPages = 0
            val maxConsecutiveEmpty = captureMaxConsecutiveEmpty
            var reachedTargetPeriod = false

            while (pageIndex < maxPages && consecutiveEmptyPages < maxConsecutiveEmpty) {
                val elements = findTransactionElements()
                if (elements.isEmpty()) {
                    Timber.d("No elements found on page $pageIndex, stopping")
                    break
                }

                val pageKeys = elements.mapNotNull { el ->
                    extractTransactionData(el)?.let { generateTransactionKey(it) }
                }

                val newKeysOnPage = pageKeys.filter { it !in visitedKeys }
                if (newKeysOnPage.isEmpty()) {
                    if (reachedTargetPeriod) {
                        consecutiveEmptyPages++
                        Timber.d("Page $pageIndex: all ${elements.size} rows already visited ($consecutiveEmptyPages/$maxConsecutiveEmpty)")
                    } else {
                        Timber.d("Page $pageIndex: all rows visited but still scrolling to target period")
                    }
                    automationEngine.scroll(ScrollDirection.DOWN)
                    delay(1500)
                    pageIndex++
                    continue
                }

                consecutiveEmptyPages = 0
                var newOnThisPage = 0

                for (i in elements.indices) {
                    val freshElements = findTransactionElements()
                    if (i >= freshElements.size) break

                    val rowDataForInfo = extractTransactionData(freshElements[i])
                    val rowKey = rowDataForInfo?.let { generateTransactionKey(it) } ?: continue

                    // Phase 0 : Filtrer par Periode (CaptureConditions)
                    if (captureConditions != null && captureConditions!!.hasConditions) {
                        val displayDateText = rowDataForInfo.date
                        val parsedDate = parseWaveDisplayDate(displayDateText)

                        if (parsedDate != null) {
                            if (captureConditions!!.startDate != null && parsedDate.isBefore(captureConditions!!.startDate)) {
                                Timber.d("Local: Date ($parsedDate) < startDate. ARRET.")
                                return totalCaptured
                            }
                            if (captureConditions!!.endDate != null && parsedDate.isAfter(captureConditions!!.endDate)) {
                                Timber.d("Local: Date ($parsedDate) > endDate, scroll sans capture.")
                                visitedKeys.add(rowKey)
                                continue
                            }
                            reachedTargetPeriod = true
                        }
                    }

                    Timber.d("Local: processing row $i/${elements.size} rowKey=$rowKey")

                    if (rowKey in visitedKeys) {
                        Timber.d("Local: row $i rowKey already in visitedKeys, skipping silently")
                        continue
                    }
                    visitedKeys.add(rowKey)

                    onTransactionScanned(rowDataForInfo.amount, rowDataForInfo.date)

                    // Dedup from DB
                    if (captureHistoryDao != null) {
                        val amount = rowDataForInfo.amount.replace(Regex("[^\\d]"), "").toDoubleOrNull() ?: 0.0
                        val datePrefix = extractDatePrefix(rowDataForInfo.date)
                        Timber.d("Local: row $i dedup check amount=$amount datePrefix='$datePrefix'")
                        if (amount > 0 && datePrefix.isNotEmpty()) {
                            val count = captureHistoryDao.countByAmountAndDate(amount, datePrefix)
                            if (count > 0) {
                                Timber.d("Local skip dedup (DB): $amount on $datePrefix")
                                continue
                            }
                        }
                    }

                    // Open modal and extract locally
                    val clickable = freshElements[i].isClickable
                    Timber.d("Local: row $i attempting click (isClickable=$clickable)")
                    val clicked = automationEngine.clickElement(freshElements[i])
                    if (clicked) {
                        delay(1200)

                        val parsed = localExtractionService.extractFromCurrentModal()
                        if (parsed != null
                            && !parsed.isInternal
                            && parsed.status != "ANNULE"
                            && parsed.transactionId != null
                        ) {
                            val extracted = localExtractionService.toExtractedData(parsed)
                            onTransactionExtracted(extracted)
                            newOnThisPage++
                            totalCaptured++
                            Timber.d("Local extracted #$totalCaptured: ${parsed.type} ${parsed.amount}")
                        } else {
                            Timber.d("Local: modal skipped (internal=${parsed?.isInternal}, status=${parsed?.status}, id=${parsed?.transactionId})")
                        }

                        automationEngine.pressBack()
                        delay(1500)
                    } else {
                        Timber.w("Local: clickElement returned false for row $i (rowKey=$rowKey, isClickable=$clickable)")
                    }
                }

                Timber.d("Page $pageIndex: $newOnThisPage new local extractions")
                automationEngine.scroll(ScrollDirection.DOWN)
                delay(1500)
                pageIndex++
            }

            Timber.d("=== Local extraction complete: $totalCaptured transactions ===")
        } catch (e: Exception) {
            Timber.e(e, "Error during Local extraction")
        }

        return totalCaptured
    }

    private fun extractDatePrefix(dateStr: String): String {
        val monthMap = mapOf(
            "janv" to "01", "fevr" to "02", "fev" to "02", "mars" to "03",
            "avr" to "04", "mai" to "05", "juin" to "06", "juil" to "07",
            "aout" to "08", "sept" to "09", "oct" to "10", "nov" to "11", "dec" to "12"
        )
        val dayMonth = Regex("""(\d{1,2})\s+(janv|fevr|fev|mars|avr|mai|juin|juil|aout|sept|oct|nov|dec)""", RegexOption.IGNORE_CASE)
        val match = dayMonth.find(dateStr)
        if (match != null) {
            val day = match.groupValues[1].padStart(2, '0')
            val monthKey = match.groupValues[2].lowercase()
            val month = monthMap.entries.find { monthKey.startsWith(it.key) }?.value ?: return ""
            return "2026-$month-$day"
        }
        // Try ISO format
        val isoMatch = Regex("""(\d{4}-\d{2}-\d{2})""").find(dateStr)
        if (isoMatch != null) return isoMatch.groupValues[1]
        return ""
    }

    /**
     * Normalize accented/french text to ASCII for easier regex matching
     */
    private fun normalizeAccents(text: String): String {
        return text
            .replace("é", "e").replace("E", "E")
            .replace("è", "e").replace("ê", "e").replace("ë", "e")
            .replace("à", "a").replace("â", "a").replace("ä", "a")
            .replace("ù", "u").replace("û", "u").replace("ü", "u")
            .replace("î", "i").replace("ï", "i")
            .replace("ô", "o").replace("ö", "o")
            .replace("ç", "c")
    }

    /**
     * Parse text like "Aujourd'hui, 09:24", "Hier, 15:30", "15 févr., 12:00" into a LocalDate
     */
    private fun parseWaveDisplayDate(text: String): java.time.LocalDate? {
        if (text.isBlank()) return null
        
        val lowerText = text.lowercase()
        val normalizedText = normalizeAccents(lowerText)
        val today = java.time.LocalDate.now()
        
        if (normalizedText.contains("aujourd'hui") || normalizedText.contains("aujourd\'hui") || normalizedText.contains("auj")) {
            return today
        }
        if (normalizedText.contains("hier")) {
            return today.minusDays(1)
        }
        
        // Match on normalized text (accents stripped) -- ex: "15 fevr.", "3 mars", "28 aout"
        val dayMonthRegex = Regex("""(\d{1,2})\s+(janv|fevr|fev|mars|avr|mai|juin|juil|aout|sept|oct|nov|dec)""", RegexOption.IGNORE_CASE)
        val match = dayMonthRegex.find(normalizedText)
        if (match != null) {
            try {
                val day = match.groupValues[1].toInt()
                val monthStr = match.groupValues[2].lowercase()
                
                val monthMap = mapOf(
                    "janv" to 1, "fevr" to 2, "fev" to 2, "mars" to 3,
                    "avr" to 4, "mai" to 5, "juin" to 6, "juil" to 7,
                    "aout" to 8, "sept" to 9, "oct" to 10, "nov" to 11, "dec" to 12
                )
                val month = monthMap.entries.firstOrNull { monthStr.startsWith(it.key) }?.value ?: return null
                
                var parsedDate = java.time.LocalDate.of(today.year, month, day)
                if (parsedDate.isAfter(today)) {
                    parsedDate = parsedDate.minusYears(1)
                }
                Timber.d("parseWaveDisplayDate: '$text' -> $parsedDate")
                return parsedDate
            } catch (e: Exception) {
                Timber.e("Erreur parsing date list Wave : $text")
            }
        }
        Timber.w("parseWaveDisplayDate: impossible de parser '$text'")
        return null
    }

    override suspend fun isAppRunning(): Boolean {
        return automationEngine.isAppRunning(WaveSelectors.PACKAGE_NAME)
    }
    
    override suspend fun launchApp(): Boolean {
        return automationEngine.launchApp(WaveSelectors.PACKAGE_NAME)
    }
    
    override suspend fun navigateToTransactions(): Boolean {
        try {
            Timber.d("Navigating to transactions in Wave")
            // Wait for app to be ready
            delay(3000)

            // Try to find the search button/text ("Recherche", "Rechercher", "Historique")
            var searchElement = automationEngine.findElement(SelectorStrategy.TEXT_CONTAINS, "Recherch")
                ?: automationEngine.findElement(SelectorStrategy.TEXT_CONTAINS, "Historique")

            if (searchElement == null) {
                // Check if we are already seeing the transaction list
                if (findTransactionElements().isNotEmpty()) {
                    Timber.d("Transactions are already visible. Assuming we are on the transaction list page.")
                    return applySearchFilterIfNeeded()
                }

                // Scroll down to reveal history/search if not on screen
                automationEngine.scroll(ScrollDirection.DOWN)
                delay(1500)

                searchElement = automationEngine.findElement(SelectorStrategy.TEXT_CONTAINS, "Recherch")
                    ?: automationEngine.findElement(SelectorStrategy.TEXT_CONTAINS, "Historique")
            }

            if (searchElement != null) {
                Timber.d("Found search/history element, clicking it")
                automationEngine.clickElement(searchElement)
                // Wait for the full transactions page to load
                delay(2000)
                return applySearchFilterIfNeeded()
            }

            // Fallback to older Wave layouts (bottom nav)
            val historyTab = automationEngine.findElement(
                SelectorStrategy.RESOURCE_ID,
                WaveSelectors.BOTTOM_NAV_HISTORY
            )
            if (historyTab != null) {
                Timber.d("Found bottom nav history, clicking it")
                automationEngine.clickElement(historyTab)
                delay(2000)
                return applySearchFilterIfNeeded()
            }

            Timber.w("Could not find specific navigation elements. Assuming transactions are visible on current screen.")
            return applySearchFilterIfNeeded()

        } catch (e: Exception) {
            Timber.e(e, "Failed to navigate to transactions")
            return false
        }
    }

    private suspend fun searchInWave(query: String): Boolean {
        try {
            Timber.d("searchInWave: recherche '$query' dans Wave")
            val editTexts = automationEngine.findElements(SelectorStrategy.CLASS_NAME, WaveSelectors.SEARCH_EDITTEXT_CLASS)

            val searchField = editTexts.firstOrNull { node ->
                node.packageName?.toString() == WaveSelectors.PACKAGE_NAME
            }

            if (searchField == null) {
                Timber.w("searchInWave: aucun EditText trouve dans Wave")
                return false
            }

            automationEngine.clickElement(searchField)
            delay(500)

            val success = automationEngine.setElementText(searchField, query)
            if (!success) {
                Timber.e("searchInWave: echec de la saisie du texte")
                return false
            }

            Timber.d("searchInWave: texte '$query' saisi, attente du filtrage Wave...")
            delay(2000)
            return true
        } catch (e: Exception) {
            Timber.e(e, "searchInWave: erreur")
            return false
        }
    }

    private suspend fun applySearchFilterIfNeeded(): Boolean {
        val query = captureConditions?.searchQuery ?: return true
        if (query.isBlank()) return true
        Timber.d("applySearchFilterIfNeeded: application du filtre '$query'")
        delay(1000)
        return searchInWave(query)
    }
    
    override fun getPackageName(): String = WaveSelectors.PACKAGE_NAME
    
    override fun cleanup() {
        processedTransactions.clear()
    }
    
    private fun findTransactionElements(): List<AccessibilityNodeInfo> {
        var transactionElements = automationEngine.findElements(
            SelectorStrategy.RESOURCE_ID,
            WaveSelectors.TRANSACTION_ITEM
        )
        
        if (transactionElements.isEmpty()) {
            val moneyElements = mutableListOf<AccessibilityNodeInfo>()
            val rootNode = automationEngine.getRootNode()
            if (rootNode != null) {
                findMoneyNodes(rootNode, moneyElements)
            }
            
            val parentNodes = moneyElements.mapNotNull { it.parent }
                .filter { it.childCount > 1 }
                .distinct()
            transactionElements = parentNodes
        }
        return transactionElements
    }

    private fun findMoneyNodes(node: AccessibilityNodeInfo, result: MutableList<AccessibilityNodeInfo>) {
        val text = node.text?.toString()
        if (text != null) {
            // Wave transaction amounts look like: "13.000F", "-10.000F", "+5.000F", "1500 FCFA"
            val isMoney = text.matches(Regex(".*[+\\-]?[\\d]+(?:[.,\\s][\\d]+)*\\s*(F|FCFA|CFA).*"))
            if (isMoney) {
                result.add(node)
            }
        }
        
        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            if (child != null) {
                findMoneyNodes(child, result)
            }
        }
    }

    /**
     * Extract visible transactions on current screen by explicitly opening their details modal
     */
    private suspend fun extractVisibleTransactions(
        onTransactionScanned: suspend (amount: String, date: String) -> Unit,
        isTransactionAlreadySaved: (Double, String, String, String) -> Boolean
    ): List<ExtractedData> {
        val transactions = mutableListOf<ExtractedData>()
        
        try {
            val count = findTransactionElements().size
            for (i in 0 until count) {
                // Re-query the elements on each iteration to get fresh nodes (UI invalidates after back navigation)
                val elements = findTransactionElements()
                if (i >= elements.size) break
                
                val rowElement = elements[i]

                // Extract row data for callback info
                val rowData = extractTransactionData(rowElement)

                // We are about to process a new transaction line
                onTransactionScanned(
                    rowData?.amount ?: "",
                    rowData?.date ?: ""
                )
                if (rowData != null) {
                    val key = generateTransactionKey(rowData)
                    if (processedTransactions.contains(key)) {
                        continue
                    }
                    val parsedAmount = rowData.amount.replace(Regex("[^\\d]"), "").toDoubleOrNull() ?: 0.0
                    if (isTransactionAlreadySaved(parsedAmount, rowData.type.name, rowData.recipient ?: "", rowData.date)) {
                        Timber.d("Skipping already saved transaction from DB check: $key")
                        processedTransactions.add(key)
                        continue
                    }
                    // Register the row key IMMEDIATELY so we skip this exact row next time
                    processedTransactions.add(key)
                }
                
                Timber.d("Opening transaction modal for element $i")
                if (automationEngine.clickElement(rowElement)) {                    delay(800) // Wait for modal to open completely
                    
                    val rootNode = automationEngine.getRootNode()
                    if (rootNode != null) {
                        try {
                            val modalData = extractTransactionData(rootNode)
                            if (modalData != null) {
                                // Ignore internal transactions (coffre) or missing transaction IDs
                                val isInternal = modalData.rawData.contains("Transfert vers coffre", ignoreCase = true) ||
                                                 modalData.rawData.contains("Transfert depuis coffre", ignoreCase = true) ||
                                                 !modalData.rawData.contains("ID de transaction", ignoreCase = true)
                                
                                if (isInternal) {
                                    Timber.d("Ignoring internal/untracked transaction")
                                    val transactionKey = generateTransactionKey(modalData)
                                    processedTransactions.add(transactionKey)
                                } else {
                                    val validationResult = validator.validate(modalData)
                                    if (validationResult.isValid) {
                                        val dataToAdd = validationResult.cleanedData ?: modalData
                                        val transactionKey = generateTransactionKey(dataToAdd)
                                        
                                        if (!processedTransactions.contains(transactionKey)) {
                                            transactions.add(dataToAdd)
                                            // Extractor loop also re-adds this, but local add helps row-skipping within the same screen
                                            processedTransactions.add(transactionKey)
                                            Timber.d("Successfully extracted transaction from modal: $transactionKey")
                                        }
                                    } else {
                                        Timber.w("Modal transaction validation failed: ${validationResult.errors.joinToString()}")
                                    }
                                }
                            }
                        } finally {
                            rootNode.recycle()
                        }
                    }
                    
                    // Close the modal
                    automationEngine.pressBack()
                    delay(800) // Wait for list to reload
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Error extracting visible transactions via modal clicking")
        }
        
        return transactions
    }
    
    /**
     * Extract data from a single transaction element
     */
    private fun extractTransactionData(element: AccessibilityNodeInfo): ExtractedData? {
        return try {
            // Extract text from element and its children
            val elementTexts = extractAllTexts(element)
            
            // Parse the texts to extract transaction data
            val amountText = findAmountText(elementTexts)
            val recipientText = findRecipientText(elementTexts)
            val dateText = findDateText(elementTexts)
            val referenceText = findReferenceText(elementTexts)
            
            // Determine transaction type
            val transactionType = determineTransactionType(elementTexts)
            
            // Extract amount
            val amount = WaveSelectorUtils.extractAmount(amountText)
            
            // Build raw text
            val rawText = elementTexts.joinToString(", ")
            
            ExtractedData(
                amount = amount,
                recipient = recipientText,
                date = dateText,
                reference = referenceText,
                type = transactionType,
                rawData = rawText
            )
            
        } catch (e: Exception) {
            Timber.e(e, "Failed to extract transaction data")
            null
        }
    }
    
    /**
     * Extract all text from a node and its children
     */
    private fun extractAllTexts(node: AccessibilityNodeInfo): List<String> {
        val texts = mutableListOf<String>()
        
        // Add node's own text
        node.text?.let { texts.add(it.toString()) }
        
        // Add children's texts
        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            if (child != null) {
                texts.addAll(extractAllTexts(child))
                child.recycle()
            }
        }
        
        return texts
    }
    
    /**
     * Find amount text from extracted texts
     */
    private fun findAmountText(texts: List<String>): String {
        // Try to find amount using validator's improved logic
        for (text in texts) {
            val extractedAmount = validator.extractAmount(text)
            if (extractedAmount != null) {
                return extractedAmount
            }
        }
        
        // Fallback to old logic
        return texts.find { text ->
            text.contains(WaveSelectors.AMOUNT_PATTERN) ||
            text.matches(Regex(".*\\d+.*"))
        } ?: ""
    }
    
    /**
     * Find recipient text
     */
    private fun findRecipientText(texts: List<String>): String {
        // Logic to identify recipient - could be improved with patterns
        return texts.find { text ->
            val isAmount = text.matches(Regex(".*[+\\-]?[\\d]+(?:[.,\\s][\\d]+)*\\s*(F|FCFA|CFA).*")) || text.contains(WaveSelectors.AMOUNT_PATTERN)
            !isAmount &&
            text.length > 3 &&
            !text.matches(Regex(".*\\d{2}/\\d{2}/\\d{4}.*")) &&
            validator.extractDate(text) == null
        } ?: "Unknown"
    }
    
    /**
     * Find date text
     */
    private fun findDateText(texts: List<String>): String {
        // Try to find date using validator's improved logic
        for (text in texts) {
            val extractedDate = validator.extractDate(text)
            if (extractedDate != null) {
                return extractedDate
            }
        }
        
        // Also try to find explicit Wave relative or short dates ("15 févr.", "Hier", "Aujourd'hui")
        // normalizeAccents() est utilisé pour "févr." -> "fevr." etc.
        val waveDateRegex = Regex("""(\d{1,2})\s+(janv|fevr|fev|mars|avr|mai|juin|juil|aout|sept|oct|nov|dec)""", RegexOption.IGNORE_CASE)
        val waveDateText = texts.find { text -> 
            val normalized = normalizeAccents(text.lowercase())
            normalized.contains("aujourd'hui") || normalized.contains("hier") || waveDateRegex.containsMatchIn(normalized)
        }
        if (waveDateText != null) {
            return waveDateText
        }
        
        // Fallback to old logic
        return texts.find { text ->
            text.matches(Regex("\\d{2}/\\d{2}/\\d{4}")) ||
            text.matches(Regex("\\d{2}-\\d{2}-\\d{4}")) ||
            text.contains(":")
        } ?: ""
    }
    
    /**
     * Find reference text
     */
    private fun findReferenceText(texts: List<String>): String {
        return texts.find { text ->
            text.matches(Regex("[A-Z0-9]{6,}"))
        } ?: ""
    }
    
    /**
     * Determine transaction type from texts
     */
    private fun determineTransactionType(texts: List<String>): TransactionType {
        val fullText = texts.joinToString(" ")
        
        return when {
            WaveSelectorUtils.isSentTransaction(fullText) -> TransactionType.SENT
            WaveSelectorUtils.isReceivedTransaction(fullText) -> TransactionType.RECEIVED
            else -> {
                // Check for negative/positive amount
                val amountText = findAmountText(texts)
                when {
                    amountText.startsWith("-") -> TransactionType.SENT
                    amountText.startsWith("+") -> TransactionType.RECEIVED
                    else -> TransactionType.UNKNOWN
                }
            }
        }
    }
    
    /**
     * Check if there are more transactions to load
     */
    private fun hasMoreTransactions(): Boolean {
        // Check if we can scroll down
        return automationEngine.hasScrollableContent(ScrollDirection.DOWN)
    }
    
    /**
     * Generate unique key for transaction
     */
    private fun generateTransactionKey(transaction: ExtractedData): String {
        return "${transaction.amount}_${transaction.date}_${transaction.recipient}"
    }
}
