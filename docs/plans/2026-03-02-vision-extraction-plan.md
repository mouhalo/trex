# Vision Extraction Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Replace regex-based transaction extraction with GPT-4o Vision batch processing on Wave modal screenshots, achieving ~95-98% accuracy with smart dedup via capture history tables.

**Architecture:** Hybrid approach - Phase 1 scans list via AccessibilityService (free) to identify new transactions, Phase 2 captures modal screenshots and sends them in batches of 5-10 to GPT-4o Vision API for structured JSON extraction. New Room tables track capture history for bulletproof dedup.

**Tech Stack:** Room 2.6.1 (migration v2→v3), Retrofit/OkHttp (GPT-4o Vision API), MediaProjection (screenshots), Kotlin Coroutines, Hilt DI

---

## Task 1: Room entities for capture history

**Files:**
- Create: `app/src/main/java/com/rex/transactions/data/local/database/entities/CaptureHistoryEntity.kt`
- Create: `app/src/main/java/com/rex/transactions/data/local/database/entities/CaptureSessionEntity.kt`
- Test: `app/src/test/java/com/rex/transactions/data/local/database/entities/CaptureHistoryEntityTest.kt`

**Step 1: Create CaptureHistoryEntity**

```kotlin
package com.rex.transactions.data.local.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "capture_history",
    indices = [
        Index(value = ["amount", "transaction_date"], name = "idx_capture_quick_match"),
        Index(value = ["capture_session_id"], name = "idx_capture_session"),
        Index(value = ["transaction_date"], name = "idx_capture_date_range"),
        Index(value = ["transaction_reference"], unique = true)
    ]
)
data class CaptureHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "transaction_reference")
    val transactionReference: String,
    @ColumnInfo(name = "amount")
    val amount: Double,
    @ColumnInfo(name = "transaction_date")
    val transactionDate: String,
    @ColumnInfo(name = "direction")
    val direction: String,
    @ColumnInfo(name = "recipient")
    val recipient: String? = null,
    @ColumnInfo(name = "capture_session_id")
    val captureSessionId: String,
    @ColumnInfo(name = "captured_at")
    val capturedAt: String,
    @ColumnInfo(name = "page_index")
    val pageIndex: Int
)
```

**Step 2: Create CaptureSessionEntity**

```kotlin
package com.rex.transactions.data.local.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "capture_sessions")
data class CaptureSessionEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "started_at")
    val startedAt: String,
    @ColumnInfo(name = "ended_at")
    val endedAt: String? = null,
    @ColumnInfo(name = "first_transaction_date")
    val firstTransactionDate: String? = null,
    @ColumnInfo(name = "last_transaction_date")
    val lastTransactionDate: String? = null,
    @ColumnInfo(name = "transactions_found")
    val transactionsFound: Int = 0,
    @ColumnInfo(name = "transactions_new")
    val transactionsNew: Int = 0,
    @ColumnInfo(name = "transactions_skipped")
    val transactionsSkipped: Int = 0,
    @ColumnInfo(name = "pages_scrolled")
    val pagesScrolled: Int = 0,
    @ColumnInfo(name = "status")
    val status: String = "IN_PROGRESS"
)
```

**Step 3: Write unit test verifying entity structure**

```kotlin
package com.rex.transactions.data.local.database.entities

import org.junit.Assert.*
import org.junit.Test

class CaptureHistoryEntityTest {
    @Test
    fun `create capture history entity with all fields`() {
        val entity = CaptureHistoryEntity(
            transactionReference = "T_FKGLKLX2ELTRZPCH",
            amount = 10100.0,
            transactionDate = "2026-02-28 17:01",
            direction = "ENVOI_P2P",
            recipient = "Adja M F",
            captureSessionId = "session-001",
            capturedAt = "2026-03-02T10:00:00",
            pageIndex = 0
        )
        assertEquals("T_FKGLKLX2ELTRZPCH", entity.transactionReference)
        assertEquals(10100.0, entity.amount, 0.01)
        assertEquals(0, entity.pageIndex)
    }

    @Test
    fun `create capture session entity with defaults`() {
        val entity = CaptureSessionEntity(
            id = "session-001",
            startedAt = "2026-03-02T10:00:00"
        )
        assertEquals("IN_PROGRESS", entity.status)
        assertEquals(0, entity.transactionsFound)
        assertNull(entity.endedAt)
    }
}
```

**Step 4: Run test**

Run: `./gradlew test --tests "com.rex.transactions.data.local.database.entities.CaptureHistoryEntityTest" -q`
Expected: PASS

**Step 5: Commit**

```bash
git add app/src/main/java/com/rex/transactions/data/local/database/entities/CaptureHistoryEntity.kt
git add app/src/main/java/com/rex/transactions/data/local/database/entities/CaptureSessionEntity.kt
git add app/src/test/java/com/rex/transactions/data/local/database/entities/CaptureHistoryEntityTest.kt
git commit -m "feat: add Room entities for capture history and sessions"
```

---

## Task 2: DAOs for capture history

**Files:**
- Create: `app/src/main/java/com/rex/transactions/data/local/database/dao/CaptureHistoryDao.kt`
- Create: `app/src/main/java/com/rex/transactions/data/local/database/dao/CaptureSessionDao.kt`

**Step 1: Create CaptureHistoryDao**

```kotlin
package com.rex.transactions.data.local.database.dao

import androidx.room.*
import com.rex.transactions.data.local.database.entities.CaptureHistoryEntity

@Dao
interface CaptureHistoryDao {
    @Query("""
        SELECT COUNT(*) FROM capture_history
        WHERE amount = :amount
        AND transaction_date LIKE :datePrefix || '%'
    """)
    suspend fun countByAmountAndDate(amount: Double, datePrefix: String): Int

    @Query("SELECT * FROM capture_history WHERE transaction_reference = :reference LIMIT 1")
    suspend fun getByReference(reference: String): CaptureHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: CaptureHistoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(entities: List<CaptureHistoryEntity>)

    @Query("SELECT * FROM capture_history ORDER BY transaction_date DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 500): List<CaptureHistoryEntity>

    @Query("DELETE FROM capture_history WHERE captured_at < :beforeDate")
    suspend fun deleteOlderThan(beforeDate: String): Int
}
```

**Step 2: Create CaptureSessionDao**

```kotlin
package com.rex.transactions.data.local.database.dao

import androidx.room.*
import com.rex.transactions.data.local.database.entities.CaptureSessionEntity

@Dao
interface CaptureSessionDao {
    @Insert
    suspend fun insert(session: CaptureSessionEntity)

    @Update
    suspend fun update(session: CaptureSessionEntity)

    @Query("""
        SELECT * FROM capture_sessions
        WHERE status = 'COMPLETED'
        ORDER BY ended_at DESC LIMIT 1
    """)
    suspend fun getLastCompleted(): CaptureSessionEntity?

    @Query("SELECT * FROM capture_sessions WHERE id = :id")
    suspend fun getById(id: String): CaptureSessionEntity?
}
```

**Step 3: Commit**

```bash
git add app/src/main/java/com/rex/transactions/data/local/database/dao/CaptureHistoryDao.kt
git add app/src/main/java/com/rex/transactions/data/local/database/dao/CaptureSessionDao.kt
git commit -m "feat: add DAOs for capture history and session tracking"
```

---

## Task 3: Room migration v2 to v3

**Files:**
- Modify: `app/src/main/java/com/rex/transactions/data/local/database/RexDatabase.kt`

**Step 1: Update RexDatabase - add entities, DAOs, migration**

In `RexDatabase.kt`:
- Change `version = 2` to `version = 3`
- Add `CaptureHistoryEntity::class` and `CaptureSessionEntity::class` to `entities`
- Add `abstract fun captureHistoryDao(): CaptureHistoryDao`
- Add `abstract fun captureSessionDao(): CaptureSessionDao`
- Add `MIGRATION_2_3`

Migration SQL:

```kotlin
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS capture_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                transaction_reference TEXT NOT NULL,
                amount REAL NOT NULL,
                transaction_date TEXT NOT NULL,
                direction TEXT NOT NULL,
                recipient TEXT,
                capture_session_id TEXT NOT NULL,
                captured_at TEXT NOT NULL,
                page_index INTEGER NOT NULL
            )
        """)
        database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_capture_history_transaction_reference ON capture_history(transaction_reference)")
        database.execSQL("CREATE INDEX IF NOT EXISTS idx_capture_quick_match ON capture_history(amount, transaction_date)")
        database.execSQL("CREATE INDEX IF NOT EXISTS idx_capture_session ON capture_history(capture_session_id)")
        database.execSQL("CREATE INDEX IF NOT EXISTS idx_capture_date_range ON capture_history(transaction_date)")

        database.execSQL("""
            CREATE TABLE IF NOT EXISTS capture_sessions (
                id TEXT PRIMARY KEY NOT NULL,
                started_at TEXT NOT NULL,
                ended_at TEXT,
                first_transaction_date TEXT,
                last_transaction_date TEXT,
                transactions_found INTEGER NOT NULL DEFAULT 0,
                transactions_new INTEGER NOT NULL DEFAULT 0,
                transactions_skipped INTEGER NOT NULL DEFAULT 0,
                pages_scrolled INTEGER NOT NULL DEFAULT 0,
                status TEXT NOT NULL DEFAULT 'IN_PROGRESS'
            )
        """)
    }
}
```

Add migration to builder in `DatabaseModule.kt`:

```kotlin
.addMigrations(RexDatabase.MIGRATION_1_2, RexDatabase.MIGRATION_2_3)
```

**Step 2: Run build to verify migration compiles**

Run: `./gradlew assembleDebug -q`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add app/src/main/java/com/rex/transactions/data/local/database/RexDatabase.kt
git add app/src/main/java/com/rex/transactions/di/DatabaseModule.kt
git commit -m "feat: add Room migration v2->v3 for capture history tables"
```

---

## Task 4: Vision API DTOs

**Files:**
- Create: `app/src/main/java/com/rex/transactions/data/remote/dto/VisionModels.kt`
- Test: `app/src/test/java/com/rex/transactions/data/remote/dto/VisionModelsTest.kt`

**Step 1: Create Vision request/response models**

```kotlin
package com.rex.transactions.data.remote.dto

import com.google.gson.annotations.SerializedName

// --- Request models for GPT-4o Vision ---

data class VisionRequest(
    val model: String = "gpt-4o",
    val messages: List<VisionMessage>,
    @SerializedName("max_tokens")
    val maxTokens: Int = 2000,
    val temperature: Double = 0.1
)

data class VisionMessage(
    val role: String,
    val content: List<VisionContentPart>
)

data class VisionContentPart(
    val type: String,
    val text: String? = null,
    @SerializedName("image_url")
    val imageUrl: ImageUrlContent? = null
) {
    companion object {
        fun text(value: String) = VisionContentPart(type = "text", text = value)
        fun image(base64Data: String, detail: String = "low") = VisionContentPart(
            type = "image_url",
            imageUrl = ImageUrlContent(
                url = "data:image/jpeg;base64,$base64Data",
                detail = detail
            )
        )
    }
}

data class ImageUrlContent(
    val url: String,
    val detail: String = "low"
)

// --- Response model from Vision extraction ---

data class VisionTransaction(
    @SerializedName("image_index")
    val imageIndex: Int,
    @SerializedName("transaction_id")
    val transactionId: String?,
    val amount: Double,
    val fee: Double? = null,
    val date: String?,
    val counterpart: String?,
    val phone: String? = null,
    val type: String,
    val status: String = "EFFECTUE",
    @SerializedName("is_internal")
    val isInternal: Boolean = false,
    @SerializedName("balance_after")
    val balanceAfter: Double? = null,
    val description: String? = null
)
```

**Step 2: Write test for DTO serialization**

```kotlin
package com.rex.transactions.data.remote.dto

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class VisionModelsTest {
    private val gson = Gson()

    @Test
    fun `VisionContentPart text factory creates correct structure`() {
        val part = VisionContentPart.text("Hello")
        assertEquals("text", part.type)
        assertEquals("Hello", part.text)
        assertNull(part.imageUrl)
    }

    @Test
    fun `VisionContentPart image factory creates correct structure`() {
        val part = VisionContentPart.image("abc123base64")
        assertEquals("image_url", part.type)
        assertNull(part.text)
        assertNotNull(part.imageUrl)
        assertTrue(part.imageUrl!!.url.startsWith("data:image/jpeg;base64,"))
    }

    @Test
    fun `VisionRequest serializes correctly for API`() {
        val request = VisionRequest(
            messages = listOf(
                VisionMessage(
                    role = "user",
                    content = listOf(
                        VisionContentPart.text("Extract transactions"),
                        VisionContentPart.image("base64data")
                    )
                )
            )
        )
        val json = gson.toJson(request)
        assertTrue(json.contains("\"model\":\"gpt-4o\""))
        assertTrue(json.contains("\"type\":\"text\""))
        assertTrue(json.contains("\"type\":\"image_url\""))
        assertTrue(json.contains("\"max_tokens\":2000"))
    }

    @Test
    fun `VisionTransaction deserializes from API response`() {
        val json = """
            {"image_index":1,"transaction_id":"T_FKGLKLX2ELTRZPCH","amount":10100,
             "fee":100,"date":"2026-02-28 17:01","counterpart":"Adja M F",
             "phone":"77 547 54 02","type":"ENVOI_P2P","status":"EFFECTUE",
             "is_internal":false,"balance_after":6583,"description":"A Adja M F 77 547 54 02"}
        """.trimIndent()
        val tx = gson.fromJson(json, VisionTransaction::class.java)
        assertEquals(1, tx.imageIndex)
        assertEquals("T_FKGLKLX2ELTRZPCH", tx.transactionId)
        assertEquals(10100.0, tx.amount, 0.01)
        assertEquals(100.0, tx.fee!!, 0.01)
        assertEquals("ENVOI_P2P", tx.type)
        assertFalse(tx.isInternal)
    }

    @Test
    fun `VisionTransaction handles coffre transaction`() {
        val json = """
            {"image_index":1,"transaction_id":null,"amount":300000,
             "date":"2026-02-08 16:13","counterpart":null,
             "type":"COFFRE_DEPOT","status":"EFFECTUE",
             "is_internal":true,"balance_after":2649,
             "description":"Transfert vers coffre"}
        """.trimIndent()
        val tx = gson.fromJson(json, VisionTransaction::class.java)
        assertNull(tx.transactionId)
        assertTrue(tx.isInternal)
        assertEquals("COFFRE_DEPOT", tx.type)
    }
}
```

**Step 3: Run test**

Run: `./gradlew test --tests "com.rex.transactions.data.remote.dto.VisionModelsTest" -q`
Expected: PASS

**Step 4: Commit**

```bash
git add app/src/main/java/com/rex/transactions/data/remote/dto/VisionModels.kt
git add app/src/test/java/com/rex/transactions/data/remote/dto/VisionModelsTest.kt
git commit -m "feat: add Vision API DTOs for GPT-4o multi-image requests"
```

---

## Task 5: VisionExtractionService

**Files:**
- Create: `app/src/main/java/com/rex/transactions/data/remote/services/VisionExtractionService.kt`
- Test: `app/src/test/java/com/rex/transactions/data/remote/services/VisionExtractionServiceTest.kt`

**Step 1: Write test for prompt building and response parsing**

```kotlin
package com.rex.transactions.data.remote.services

import com.google.gson.Gson
import com.rex.transactions.data.remote.dto.VisionTransaction
import org.junit.Assert.*
import org.junit.Test

class VisionExtractionServiceTest {
    private val gson = Gson()

    @Test
    fun `buildVisionPrompt includes correct number of images`() {
        val prompt = VisionExtractionService.buildVisionPrompt(5)
        assertTrue(prompt.contains("5 captures"))
        assertTrue(prompt.contains("ENVOI_P2P"))
        assertTrue(prompt.contains("COFFRE_DEPOT"))
        assertTrue(prompt.contains("exactement 5 elements"))
    }

    @Test
    fun `parseVisionResponse extracts valid transactions`() {
        val json = """[
            {"image_index":1,"transaction_id":"T_ABC","amount":5000,"date":"2026-02-19 18:19","counterpart":"Jean","type":"ENVOI_P2P","status":"EFFECTUE","is_internal":false},
            {"image_index":2,"transaction_id":null,"amount":300000,"date":"2026-02-08 16:13","counterpart":null,"type":"COFFRE_DEPOT","status":"EFFECTUE","is_internal":true}
        ]""".trimIndent()
        val transactions = VisionExtractionService.parseVisionResponse(json, gson)
        assertEquals(2, transactions.size)
        assertEquals("T_ABC", transactions[0].transactionId)
        assertTrue(transactions[1].isInternal)
    }

    @Test
    fun `parseVisionResponse handles truncated JSON gracefully`() {
        val truncatedJson = """[
            {"image_index":1,"transaction_id":"T_ABC","amount":5000,"date":"2026-02-19 18:19","counterpart":"Jean","type":"ENVOI_P2P","status":"EFFECTUE","is_internal":false},
            {"image_index":2,"transaction_id":"T_DEF","amount":2900,"date":"2026-02-
        """.trimIndent()
        val transactions = VisionExtractionService.parseVisionResponse(truncatedJson, gson)
        assertTrue(transactions.isNotEmpty())
        assertEquals("T_ABC", transactions[0].transactionId)
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.rex.transactions.data.remote.services.VisionExtractionServiceTest" -q`
Expected: FAIL - class not found

**Step 3: Implement VisionExtractionService**

```kotlin
package com.rex.transactions.data.remote.services

import android.graphics.Bitmap
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.rex.transactions.data.remote.api.OpenAIApi
import com.rex.transactions.data.remote.dto.*
import timber.log.Timber
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VisionExtractionService @Inject constructor(
    private val openAIApi: OpenAIApi,
    private val gson: Gson
) {
    companion object {
        private const val OPENAI_API_KEY = "" // Will be loaded from settings
        private const val BATCH_SIZE = 5
        private const val MODEL = "gpt-4o"

        fun buildVisionPrompt(imageCount: Int): String = """
Tu es un extracteur de donnees de transactions financieres Wave (Senegal).
Je t'envoie $imageCount captures d'ecran de modals de detail de l'application Wave.
Chaque image correspond a UNE transaction.

REGLES D'EXTRACTION :
1. Le "." dans les montants est un separateur de MILLIERS, pas de decimales (5.000F = 5000 FCFA, 300.000F = 300000 FCFA)
2. Si le montant en header est partiellement masque, utilise le champ "Montant recu" ou deduis-le des details visibles
3. Les transactions "Transfert vers coffre" ou "Transfert depuis coffre" sont INTERNES : is_internal = true
4. Le statut peut etre "Effectue" ou "Annule"

TYPES DE TRANSACTIONS :
- ENVOI_P2P : "A [nom] [telephone]"
- RECEPTION_P2P : "De [nom] [telephone]"
- PAIEMENT_MARCHAND : "Paiement [nom marchand]"
- PAIEMENT_FACTURE : "Paye SEN'EAU/Senelec/Rapido [ref]"
- ACHAT_CREDIT : "Achat credit pour le [telephone]"
- ACHAT_CARTE : "Achat chez [marchand]"
- VIREMENT_BANCAIRE : "Virement bancaire vers/du ••[4 chiffres]"
- CODE_WOYOFAL : "Code Woyofal: [numeros]"
- COFFRE_DEPOT : "Transfert vers coffre"
- COFFRE_RETRAIT : "Transfert depuis coffre"

FORMAT JSON STRICT - retourne exactement $imageCount elements :
[{"image_index":1,"transaction_id":"T_XXX ou pct-XXX (null si coffre)","amount":5000,"fee":100,"date":"YYYY-MM-DD HH:mm","counterpart":"Nom","phone":"77 XXX XX XX ou null","type":"ENVOI_P2P","status":"EFFECTUE","is_internal":false,"balance_after":13611,"description":"texte descriptif"}]

CHAMPS :
- transaction_id : champ "ID de transaction" du modal. null pour coffre
- amount : montant ABSOLU en FCFA sans signe ni "F". 5.000F = 5000
- fee : champ "Frais". 0 si "0F", null si absent
- date : format "YYYY-MM-DD HH:mm". Convertir "19 fevr. 2026 6:19 PM" en "2026-02-19 18:19"
- counterpart : destinataire/expediteur/marchand
- phone : numero telephone si visible, sinon null
- type : un des types ci-dessus
- status : "EFFECTUE" ou "ANNULE"
- is_internal : true si coffre uniquement
- balance_after : "Nouveau solde" en FCFA
- description : texte sous le montant principal
""".trimIndent()

        fun parseVisionResponse(content: String, gson: Gson): List<VisionTransaction> {
            var cleaned = content.trim()
            if (cleaned.startsWith("```json")) cleaned = cleaned.removePrefix("```json").trim()
            if (cleaned.startsWith("```")) cleaned = cleaned.removePrefix("```").trim()
            if (cleaned.endsWith("```")) cleaned = cleaned.removeSuffix("```").trim()

            if (!cleaned.startsWith("[")) {
                val idx = cleaned.indexOf("[")
                if (idx > 0) cleaned = cleaned.substring(idx)
            }

            // Handle truncated JSON
            if (!cleaned.endsWith("]")) {
                val lastObj = cleaned.lastIndexOf("}")
                if (lastObj > 0) cleaned = cleaned.substring(0, lastObj + 1) + "]"
            }

            return try {
                val type = object : TypeToken<List<VisionTransaction>>() {}.type
                gson.fromJson(cleaned, type)
            } catch (e: Exception) {
                Timber.w(e, "Full parse failed, attempting object-by-object recovery")
                recoverPartialJson(cleaned, gson)
            }
        }

        private fun recoverPartialJson(content: String, gson: Gson): List<VisionTransaction> {
            val results = mutableListOf<VisionTransaction>()
            val pattern = Regex("""\{[^}]*"image_index"\s*:\s*\d+[^}]*\}""")
            pattern.findAll(content).forEach { match ->
                try {
                    results.add(gson.fromJson(match.value, VisionTransaction::class.java))
                } catch (_: Exception) {}
            }
            return results
        }
    }

    suspend fun extractFromScreenshots(
        screenshots: List<Bitmap>,
        apiKey: String
    ): List<VisionTransaction> {
        if (screenshots.isEmpty()) return emptyList()

        val batches = screenshots.chunked(BATCH_SIZE)
        val allTransactions = mutableListOf<VisionTransaction>()

        batches.forEachIndexed { batchIdx, batch ->
            Timber.d("Vision batch ${batchIdx + 1}/${batches.size}: ${batch.size} images")
            try {
                val result = sendBatch(batch, apiKey)
                allTransactions.addAll(result)
            } catch (e: Exception) {
                Timber.e(e, "Vision batch ${batchIdx + 1} failed")
            }
        }

        return allTransactions
    }

    private suspend fun sendBatch(
        screenshots: List<Bitmap>,
        apiKey: String
    ): List<VisionTransaction> {
        val contentParts = mutableListOf<VisionContentPart>()
        contentParts.add(VisionContentPart.text(buildVisionPrompt(screenshots.size)))

        screenshots.forEach { bitmap ->
            val base64 = bitmapToBase64(bitmap)
            contentParts.add(VisionContentPart.image(base64))
        }

        val request = VisionRequest(
            model = MODEL,
            messages = listOf(VisionMessage(role = "user", content = contentParts)),
            maxTokens = 300 * screenshots.size,
            temperature = 0.1
        )

        val response = openAIApi.createVisionCompletion(
            authorization = "Bearer $apiKey",
            request = request
        )

        if (!response.isSuccessful) {
            throw RuntimeException("Vision API error: ${response.code()} - ${response.message()}")
        }

        val content = response.body()?.choices?.firstOrNull()?.message?.content
            ?: throw RuntimeException("Empty Vision API response")

        Timber.d("Vision response received (${content.length} chars)")
        return parseVisionResponse(content, gson)
    }

    private fun bitmapToBase64(bitmap: Bitmap): String {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }
}
```

**Step 4: Add Vision endpoint to OpenAIApi**

In `app/src/main/java/com/rex/transactions/data/remote/api/OpenAIApi.kt`, add:

```kotlin
@POST("chat/completions")
suspend fun createVisionCompletion(
    @Header("Authorization") authorization: String,
    @Header("Content-Type") contentType: String = "application/json",
    @Body request: VisionRequest
): Response<OpenAIResponse>
```

**Step 5: Run test**

Run: `./gradlew test --tests "com.rex.transactions.data.remote.services.VisionExtractionServiceTest" -q`
Expected: PASS

**Step 6: Commit**

```bash
git add app/src/main/java/com/rex/transactions/data/remote/services/VisionExtractionService.kt
git add app/src/main/java/com/rex/transactions/data/remote/api/OpenAIApi.kt
git add app/src/test/java/com/rex/transactions/data/remote/services/VisionExtractionServiceTest.kt
git commit -m "feat: add VisionExtractionService with batch multi-image support"
```

---

## Task 6: TransactionConformityChecker

**Files:**
- Create: `app/src/main/java/com/rex/transactions/automation/validation/TransactionConformityChecker.kt`
- Test: `app/src/test/java/com/rex/transactions/automation/validation/TransactionConformityCheckerTest.kt`

**Step 1: Write tests**

```kotlin
package com.rex.transactions.automation.validation

import com.rex.transactions.data.remote.dto.VisionTransaction
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class TransactionConformityCheckerTest {
    private lateinit var checker: TransactionConformityChecker

    @Before
    fun setup() {
        checker = TransactionConformityChecker()
    }

    @Test
    fun `valid P2P transaction passes conformity`() {
        val tx = VisionTransaction(
            imageIndex = 1, transactionId = "T_ABC", amount = 10000.0,
            date = "2026-02-28 17:01", counterpart = "Jean Dupont",
            type = "ENVOI_P2P", status = "EFFECTUE", isInternal = false
        )
        val result = checker.check(listOf(tx), emptySet())
        assertEquals(1, result.conforme.size)
        assertEquals(0, result.rejected.size)
    }

    @Test
    fun `coffre transaction is rejected`() {
        val tx = VisionTransaction(
            imageIndex = 1, transactionId = null, amount = 300000.0,
            date = "2026-02-08 16:13", counterpart = null,
            type = "COFFRE_DEPOT", status = "EFFECTUE", isInternal = true
        )
        val result = checker.check(listOf(tx), emptySet())
        assertEquals(0, result.conforme.size)
        assertEquals(1, result.rejected.size)
        assertTrue(result.rejected[0].reason.contains("interne"))
    }

    @Test
    fun `cancelled transaction is rejected`() {
        val tx = VisionTransaction(
            imageIndex = 1, transactionId = "pct-22t8e4x801s04", amount = 2300.0,
            date = "2026-02-04 16:15", counterpart = "GOOGLE",
            type = "ACHAT_CARTE", status = "ANNULE", isInternal = false
        )
        val result = checker.check(listOf(tx), emptySet())
        assertEquals(0, result.conforme.size)
        assertTrue(result.rejected[0].reason.contains("annul"))
    }

    @Test
    fun `transaction with missing ID is rejected`() {
        val tx = VisionTransaction(
            imageIndex = 1, transactionId = null, amount = 5000.0,
            date = "2026-02-19 18:19", counterpart = "Jean",
            type = "ENVOI_P2P", status = "EFFECTUE", isInternal = false
        )
        val result = checker.check(listOf(tx), emptySet())
        assertEquals(0, result.conforme.size)
    }

    @Test
    fun `already captured transaction is rejected`() {
        val tx = VisionTransaction(
            imageIndex = 1, transactionId = "T_ABC", amount = 5000.0,
            date = "2026-02-19 18:19", counterpart = "Jean",
            type = "ENVOI_P2P", status = "EFFECTUE", isInternal = false
        )
        val result = checker.check(listOf(tx), setOf("T_ABC"))
        assertEquals(0, result.conforme.size)
        assertTrue(result.rejected[0].reason.contains("deja"))
    }

    @Test
    fun `transaction with zero amount is rejected`() {
        val tx = VisionTransaction(
            imageIndex = 1, transactionId = "T_ABC", amount = 0.0,
            date = "2026-02-19 18:19", counterpart = "Jean",
            type = "ENVOI_P2P", status = "EFFECTUE", isInternal = false
        )
        val result = checker.check(listOf(tx), emptySet())
        assertEquals(0, result.conforme.size)
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.rex.transactions.automation.validation.TransactionConformityCheckerTest" -q`
Expected: FAIL

**Step 3: Implement TransactionConformityChecker**

```kotlin
package com.rex.transactions.automation.validation

import com.rex.transactions.automation.models.ExtractedData
import com.rex.transactions.automation.models.TransactionType
import com.rex.transactions.data.remote.dto.VisionTransaction
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class RejectedTransaction(
    val visionTransaction: VisionTransaction,
    val reason: String
)

data class ConformityResult(
    val conforme: List<VisionTransaction>,
    val rejected: List<RejectedTransaction>
)

@Singleton
class TransactionConformityChecker @Inject constructor() {

    private val validTypes = setOf(
        "ENVOI_P2P", "RECEPTION_P2P", "PAIEMENT_MARCHAND", "PAIEMENT_FACTURE",
        "ACHAT_CREDIT", "ACHAT_CARTE", "VIREMENT_BANCAIRE", "CODE_WOYOFAL",
        "COFFRE_DEPOT", "COFFRE_RETRAIT"
    )

    fun check(
        transactions: List<VisionTransaction>,
        alreadyCapturedIds: Set<String>
    ): ConformityResult {
        val conforme = mutableListOf<VisionTransaction>()
        val rejected = mutableListOf<RejectedTransaction>()

        transactions.forEach { tx ->
            val rejection = validate(tx, alreadyCapturedIds)
            if (rejection != null) {
                rejected.add(RejectedTransaction(tx, rejection))
                Timber.d("Rejected tx #${tx.imageIndex}: $rejection")
            } else {
                conforme.add(tx)
            }
        }

        return ConformityResult(conforme, rejected)
    }

    private fun validate(tx: VisionTransaction, alreadyCapturedIds: Set<String>): String? {
        if (tx.isInternal || tx.type.startsWith("COFFRE")) {
            return "Transaction interne (coffre) - ignoree"
        }
        if (tx.status.equals("ANNULE", ignoreCase = true)) {
            return "Transaction annulee - ignoree"
        }
        if (tx.transactionId.isNullOrBlank()) {
            return "ID de transaction manquant"
        }
        if (alreadyCapturedIds.contains(tx.transactionId)) {
            return "Transaction deja capturee (${tx.transactionId})"
        }
        if (tx.amount <= 0) {
            return "Montant invalide: ${tx.amount}"
        }
        if (tx.date.isNullOrBlank()) {
            return "Date manquante"
        }
        if (tx.type !in validTypes) {
            return "Type inconnu: ${tx.type}"
        }
        return null
    }

    fun toExtractedData(tx: VisionTransaction): ExtractedData {
        val direction = when (tx.type) {
            "RECEPTION_P2P" -> TransactionType.RECEIVED
            "ENVOI_P2P", "PAIEMENT_MARCHAND", "PAIEMENT_FACTURE",
            "ACHAT_CREDIT", "ACHAT_CARTE", "VIREMENT_BANCAIRE",
            "CODE_WOYOFAL" -> TransactionType.SENT
            else -> TransactionType.UNKNOWN
        }
        return ExtractedData(
            amount = tx.amount.toLong().toString(),
            recipient = tx.counterpart ?: tx.phone,
            date = tx.date ?: "",
            reference = tx.transactionId,
            type = direction,
            rawData = tx.description ?: "",
            confidence = 0.97
        )
    }
}
```

**Step 4: Run test**

Run: `./gradlew test --tests "com.rex.transactions.automation.validation.TransactionConformityCheckerTest" -q`
Expected: PASS

**Step 5: Commit**

```bash
git add app/src/main/java/com/rex/transactions/automation/validation/TransactionConformityChecker.kt
git add app/src/test/java/com/rex/transactions/automation/validation/TransactionConformityCheckerTest.kt
git commit -m "feat: add TransactionConformityChecker for Vision response validation"
```

---

## Task 7: ScreenshotCapture utility

**Files:**
- Create: `app/src/main/java/com/rex/transactions/capture/ScreenshotCapture.kt`

**Step 1: Implement ScreenshotCapture using AccessibilityService.takeScreenshot (API 30+)**

```kotlin
package com.rex.transactions.capture

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import com.rex.transactions.automation.service.AutomationAccessibilityService
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import timber.log.Timber
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class ScreenshotCapture @Inject constructor() {

    private val executor: Executor = Executors.newSingleThreadExecutor()

    suspend fun capture(): Bitmap? {
        val service = AutomationAccessibilityService.getInstance()
        if (service == null) {
            Timber.e("AccessibilityService not available for screenshot")
            return null
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Timber.e("takeScreenshot requires API 30+, current: ${Build.VERSION.SDK_INT}")
            return null
        }

        return try {
            withTimeout(5000L) {
                suspendCancellableCoroutine { continuation ->
                    service.takeScreenshot(
                        0,
                        executor,
                        object : AccessibilityService.TakeScreenshotCallback() {
                            override fun onSuccess(result: ScreenshotResult) {
                                val bitmap = Bitmap.wrapHardwareBuffer(
                                    result.hardwareBuffer,
                                    result.colorSpace
                                )
                                result.hardwareBuffer.close()
                                if (bitmap != null) {
                                    // Convert to software bitmap for JPEG compression
                                    val softBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false)
                                    bitmap.recycle()
                                    continuation.resume(softBitmap)
                                } else {
                                    continuation.resume(null)
                                }
                            }

                            override fun onFailure(errorCode: Int) {
                                Timber.e("Screenshot failed with error code: $errorCode")
                                continuation.resume(null)
                            }
                        }
                    )
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Screenshot capture failed")
            null
        }
    }
}
```

**Step 2: Verify build compiles**

Run: `./gradlew assembleDebug -q`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add app/src/main/java/com/rex/transactions/capture/ScreenshotCapture.kt
git commit -m "feat: add ScreenshotCapture using AccessibilityService.takeScreenshot"
```

---

## Task 8: Move overlay to bottom of screen

**Files:**
- Modify: `app/src/main/java/com/rex/transactions/overlay/OverlayService.kt` (line 198)

**Step 1: Change overlay position from top-left to bottom-center**

Change lines 197-201 from:
```kotlin
gravity = Gravity.TOP or Gravity.START
x = 100
y = 100
```
To:
```kotlin
gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
x = 0
y = 100
```

**Step 2: Verify build**

Run: `./gradlew assembleDebug -q`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add app/src/main/java/com/rex/transactions/overlay/OverlayService.kt
git commit -m "fix: move overlay widget to bottom of screen to avoid obscuring modal content"
```

---

## Task 9: Refactor WaveExtractor for Vision flow

**Files:**
- Modify: `app/src/main/java/com/rex/transactions/automation/extractors/WaveExtractor.kt`
- Modify: `app/src/main/java/com/rex/transactions/automation/extractors/BaseExtractor.kt`

**Step 1: Update BaseExtractor to support Vision mode**

Add to `BaseExtractor`:
```kotlin
suspend fun extractTransactionsVision(
    onTransactionScanned: suspend () -> Unit = {},
    captureHistoryDao: CaptureHistoryDao? = null,
    screenshotCapture: ScreenshotCapture? = null
): List<Pair<Bitmap, Int>> = emptyList()
```

**Step 2: Refactor WaveExtractor - add Vision-based extraction**

Add new dependencies and methods to WaveExtractor:

```kotlin
class WaveExtractor @Inject constructor(
    private val automationEngine: AutomationEngine,
    private val validator: TransactionValidator
) : BaseExtractor {

    // Keep existing extractTransactions() for backward compatibility

    /**
     * Vision mode: navigate, scan list, open new modals, take screenshots.
     * Returns list of (screenshot, pageIndex) pairs ready for Vision API.
     */
    override suspend fun extractTransactionsVision(
        onTransactionScanned: suspend () -> Unit,
        captureHistoryDao: CaptureHistoryDao?,
        screenshotCapture: ScreenshotCapture?
    ): List<Pair<Bitmap, Int>> {
        val screenshots = mutableListOf<Pair<Bitmap, Int>>()

        if (!isAppRunning()) {
            if (!launchApp()) return screenshots
        }
        if (!navigateToTransactions()) return screenshots
        delay(2000)

        var pageIndex = 0
        var allKnown = false

        while (!allKnown && pageIndex < 10) {
            val elements = findTransactionElements()
            if (elements.isEmpty()) break

            var newOnThisPage = 0
            for (i in elements.indices) {
                val freshElements = findTransactionElements()
                if (i >= freshElements.size) break

                onTransactionScanned()

                // Phase 1: Quick check date+amount from list
                val rowData = extractTransactionData(freshElements[i])
                if (rowData != null && captureHistoryDao != null) {
                    val amount = rowData.amount.replace(Regex("[^\\d.]"), "").toDoubleOrNull() ?: 0.0
                    val datePrefix = extractDatePrefix(rowData.date)
                    if (datePrefix.isNotEmpty()) {
                        val count = captureHistoryDao.countByAmountAndDate(amount, datePrefix)
                        if (count > 0) {
                            Timber.d("Skip already captured: $amount on $datePrefix")
                            continue
                        }
                    }
                }

                // Phase 2: Open modal, take screenshot
                if (automationEngine.clickElement(freshElements[i])) {
                    delay(800)
                    val bitmap = screenshotCapture?.capture()
                    if (bitmap != null) {
                        screenshots.add(bitmap to pageIndex)
                        newOnThisPage++
                    }
                    automationEngine.pressBack()
                    delay(800)
                }
            }

            if (newOnThisPage == 0) {
                allKnown = true
            } else {
                // Scroll for next page
                automationEngine.scroll(ScrollDirection.DOWN)
                delay(1500)
                pageIndex++
            }
        }

        return screenshots
    }

    private fun extractDatePrefix(dateStr: String): String {
        // Extract YYYY-MM-DD from various French date formats
        // "19 fevr." -> needs current year context, return "02-19" for matching
        val monthMap = mapOf(
            "janv" to "01", "fevr" to "02", "mars" to "03", "avr" to "04",
            "mai" to "05", "juin" to "06", "juil" to "07", "aout" to "08",
            "sept" to "09", "oct" to "10", "nov" to "11", "dec" to "12"
        )
        val dayMonth = Regex("""(\d{1,2})\s+(janv|fevr|mars|avr|mai|juin|juil|aout|sept|oct|nov|dec)""", RegexOption.IGNORE_CASE)
        val match = dayMonth.find(dateStr)
        if (match != null) {
            val day = match.groupValues[1].padStart(2, '0')
            val monthKey = match.groupValues[2].lowercase().take(4)
            val month = monthMap.entries.find { monthKey.startsWith(it.key) }?.value ?: return ""
            return "2026-$month-$day"  // Use current year
        }
        return ""
    }

    // ... keep all existing methods unchanged
}
```

**Step 3: Verify build**

Run: `./gradlew assembleDebug -q`
Expected: BUILD SUCCESSFUL

**Step 4: Commit**

```bash
git add app/src/main/java/com/rex/transactions/automation/extractors/BaseExtractor.kt
git add app/src/main/java/com/rex/transactions/automation/extractors/WaveExtractor.kt
git commit -m "feat: add Vision extraction mode to WaveExtractor"
```

---

## Task 10: Update CaptureManager for Vision flow

**Files:**
- Modify: `app/src/main/java/com/rex/transactions/capture/CaptureManager.kt`

**Step 1: Add Vision dependencies and new capture flow**

Add to CaptureManager constructor:
- `visionExtractionService: VisionExtractionService`
- `conformityChecker: TransactionConformityChecker`
- `captureHistoryDao: CaptureHistoryDao`
- `captureSessionDao: CaptureSessionDao`
- `screenshotCapture: ScreenshotCapture`

Add new method `captureFromWalletVision()`:

```kotlin
private suspend fun captureFromWalletVision(wallet: WalletConfig) {
    val extractor = extractors[wallet.name] ?: return
    val apiKey = settingsRepository.getSettings().firstOrNull()?.openaiApiKey ?: return

    // Start session
    val sessionId = UUID.randomUUID().toString()
    val session = CaptureSessionEntity(
        id = sessionId,
        startedAt = LocalDateTime.now().toString()
    )
    captureSessionDao.insert(session)

    try {
        // Get existing capture IDs for conformity check
        val existingIds = captureHistoryDao.getRecent(500)
            .map { it.transactionReference }
            .toSet()

        // Phase 1+2a: Scan list + collect screenshots
        val screenshots = extractor.extractTransactionsVision(
            onTransactionScanned = { _linesReadCount.value++ },
            captureHistoryDao = captureHistoryDao,
            screenshotCapture = screenshotCapture
        )

        if (screenshots.isEmpty()) {
            Timber.d("No new transactions found for ${wallet.name}")
            captureSessionDao.update(session.copy(
                endedAt = LocalDateTime.now().toString(),
                status = "COMPLETED",
                transactionsSkipped = _linesReadCount.value
            ))
            return
        }

        // Phase 2b: Send to Vision API
        val bitmaps = screenshots.map { it.first }
        val visionResults = visionExtractionService.extractFromScreenshots(bitmaps, apiKey)

        // Free bitmaps
        bitmaps.forEach { it.recycle() }

        // Phase 2c: Conformity check
        val conformity = conformityChecker.check(visionResults, existingIds)

        Timber.d("Vision: ${conformity.conforme.size} conforme, ${conformity.rejected.size} rejected")

        // Phase 3: Save conforme transactions
        var newCount = 0
        conformity.conforme.forEach { visionTx ->
            val extracted = conformityChecker.toExtractedData(visionTx)
            val entity = mapToTransaction(extracted, wallet.name)
            try {
                transactionRepository.addTransaction(entity.toDomain())
                // Historize in capture_history
                captureHistoryDao.insert(CaptureHistoryEntity(
                    transactionReference = visionTx.transactionId!!,
                    amount = visionTx.amount,
                    transactionDate = visionTx.date ?: "",
                    direction = visionTx.type,
                    recipient = visionTx.counterpart,
                    captureSessionId = sessionId,
                    capturedAt = LocalDateTime.now().toString(),
                    pageIndex = screenshots.firstOrNull { it.first == bitmaps.getOrNull(visionTx.imageIndex - 1) }?.second ?: 0
                ))
                newCount++
                _transactionCount.value++
            } catch (e: Exception) {
                Timber.e(e, "Failed to save transaction ${visionTx.transactionId}")
            }
        }

        // Update session
        val dates = conformity.conforme.mapNotNull { it.date }.sorted()
        captureSessionDao.update(session.copy(
            endedAt = LocalDateTime.now().toString(),
            firstTransactionDate = dates.firstOrNull(),
            lastTransactionDate = dates.lastOrNull(),
            transactionsFound = visionResults.size,
            transactionsNew = newCount,
            transactionsSkipped = conformity.rejected.size,
            pagesScrolled = screenshots.map { it.second }.maxOrNull()?.plus(1) ?: 0,
            status = "COMPLETED"
        ))

    } catch (e: Exception) {
        Timber.e(e, "Vision capture failed for ${wallet.name}")
        captureSessionDao.update(session.copy(
            endedAt = LocalDateTime.now().toString(),
            status = "ERROR"
        ))
    }
}
```

In `captureLoop`, replace `captureFromWallet()` call with `captureFromWalletVision()`.

**Step 2: Verify build**

Run: `./gradlew assembleDebug -q`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add app/src/main/java/com/rex/transactions/capture/CaptureManager.kt
git commit -m "feat: integrate Vision capture flow into CaptureManager"
```

---

## Task 11: Update DI modules

**Files:**
- Modify: `app/src/main/java/com/rex/transactions/di/CaptureModule.kt`
- Modify: `app/src/main/java/com/rex/transactions/di/AutomationModule.kt`
- Modify: `app/src/main/java/com/rex/transactions/di/DatabaseModule.kt`

**Step 1: Update DatabaseModule - expose new DAOs**

Add to `DatabaseModule.kt`:
```kotlin
@Provides
fun provideCaptureHistoryDao(database: RexDatabase): CaptureHistoryDao =
    database.captureHistoryDao()

@Provides
fun provideCaptureSessionDao(database: RexDatabase): CaptureSessionDao =
    database.captureSessionDao()
```

**Step 2: Update AutomationModule - provide ConformityChecker**

Add to `AutomationModule.kt`:
```kotlin
@Provides
@Singleton
fun provideTransactionConformityChecker(): TransactionConformityChecker =
    TransactionConformityChecker()
```

**Step 3: Update CaptureModule - wire new dependencies to CaptureManager**

Update `provideCaptureManager()` to include:
```kotlin
@Provides
@Singleton
fun provideCaptureManager(
    automationEngine: AutomationEngine,
    transactionRepository: TransactionRepository,
    settingsRepository: SettingsRepository,
    extractors: Map<String, @JvmSuppressWildcards BaseExtractor>,
    idGenerator: TransactionIdGenerator,
    visionExtractionService: VisionExtractionService,
    conformityChecker: TransactionConformityChecker,
    captureHistoryDao: CaptureHistoryDao,
    captureSessionDao: CaptureSessionDao,
    screenshotCapture: ScreenshotCapture
): CaptureManager = CaptureManager(
    automationEngine, transactionRepository, settingsRepository,
    extractors, idGenerator, visionExtractionService,
    conformityChecker, captureHistoryDao, captureSessionDao,
    screenshotCapture
)
```

**Step 4: Add VisionExtractionService to OpenAIModule or CaptureModule**

In `OpenAIModule.kt`:
```kotlin
@Provides
@Singleton
fun provideVisionExtractionService(
    @Named("openai_api") openAIApi: OpenAIApi,
    gson: Gson
): VisionExtractionService = VisionExtractionService(openAIApi, gson)
```

**Step 5: Provide ScreenshotCapture**

In `CaptureModule.kt`:
```kotlin
@Provides
@Singleton
fun provideScreenshotCapture(): ScreenshotCapture = ScreenshotCapture()
```

**Step 6: Verify full build**

Run: `./gradlew assembleDebug -q`
Expected: BUILD SUCCESSFUL

**Step 7: Commit**

```bash
git add app/src/main/java/com/rex/transactions/di/DatabaseModule.kt
git add app/src/main/java/com/rex/transactions/di/AutomationModule.kt
git add app/src/main/java/com/rex/transactions/di/CaptureModule.kt
git add app/src/main/java/com/rex/transactions/di/OpenAIModule.kt
git commit -m "feat: wire Vision extraction dependencies in Hilt DI modules"
```

---

## Task 12: Run all tests and verify

**Step 1: Run all unit tests**

Run: `./gradlew test -q`
Expected: All tests PASS

**Step 2: Build release APK**

Run: `./gradlew assembleDebug -q`
Expected: BUILD SUCCESSFUL

**Step 3: Final commit if any fixes needed**

```bash
git commit -m "chore: fix any test/build issues from Vision integration"
```
