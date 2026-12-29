package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private const val IMPORT_TAG = "StatementImportParser"
private const val IMPORT_MAX_BYTES = 18 * 1024 * 1024 // Safely under 20MB inline limit
private const val IMPORT_MAX_SINGLE_IMAGE_BYTES = 10 * 1024 * 1024
private const val IMPORT_MAX_IMAGES = 10
private const val IMAGE_MAX_DIMENSION_PX = 1800
private const val IMPORT_PRIMARY_TIMEOUT_MS = 38_000L
private const val IMPORT_FALLBACK_TIMEOUT_MS = 38_000L

data class SuggestedNewAccount(
    val id: String = UUID.randomUUID().toString(),
    val originalLabel: String,
    val name: String,
    val type: AccountType,
    val shouldCreate: Boolean = true,
    val mapToExistingAccountId: String? = null,
    val transactionCount: Int = 0
)

data class PendingImportTransaction(
    val id: String = UUID.randomUUID().toString(),
    val type: TransactionType,
    val amount: Double,
    val category: String,
    val note: String,
    val detectedAccountLabel: String,
    val resolvedAccountId: String? = null,
    val resolvedAccountName: String,
    val detectedToAccountLabel: String? = null,
    val resolvedToAccountId: String? = null,
    val resolvedToAccountName: String? = null,
    val paymentMode: String? = null,
    val timestampEpochMs: Long,
    val isDuplicate: Boolean = false,
    val duplicateReason: String? = null,
    val selected: Boolean = true
)

data class PaytmImportPreview(
    val statementTitle: String,
    val suggestedAccounts: List<SuggestedNewAccount>,
    val transactions: List<PendingImportTransaction>,
    val warningMessage: String? = null
)

private data class PreparedMedia(
    val bytes: ByteArray,
    val mimeType: String,
    val isPdf: Boolean,
    val seemsEncrypted: Boolean
)

class PaytmPdfParser {

    private val statementSchema = Schema.obj(
        properties = mapOf(
            "statementTitle" to Schema.string(
                description = "Short label describing the source and period, e.g. 'HDFC Statement Nov 2026', 'Paytm Passbook', 'GPay Screenshots', or 'Receipts'."
            ),
            "detectedAccounts" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(
                            description = "Clean account name with bank/issuer and last 4 digits when visible, e.g. 'HDFC Bank XX1234', 'SBI XX4321', 'Paytm Wallet', 'Axis Ace Credit Card', 'Slice Credit Line'."
                        ),
                        "type" to Schema.enumeration(
                            values = listOf(
                                "CASH",
                                "BANK_ACCOUNT",
                                "WALLET",
                                "CREDIT_CARD",
                                "CREDIT_LINE",
                                "LOAN",
                                "BORROWED",
                                "LENT"
                            ),
                            description = "Account type inferred accurately from the document."
                        )
                    )
                ),
                description = "Unique list of all source and destination accounts appearing across all files/pages."
            ),
            "transactions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "dateIso" to Schema.string(
                            description = "Transaction date strictly in YYYY-MM-DD format."
                        ),
                        "time24" to Schema.string(
                            description = "Transaction time in HH:mm 24-hour format (e.g. '19:45'). Use '12:00' only if no time is visible."
                        ),
                        "type" to Schema.enumeration(
                            values = listOf("EXPENSE", "INCOME", "TRANSFER"),
                            description = "EXPENSE=money spent/paid/debited/bill/EMI, INCOME=money received/salary/refund/reversal/cashback/interest/credited, TRANSFER=money moved between user's own accounts, wallet top-up, ATM cash withdrawal, credit card bill payment, or loan repayment between own accounts."
                        ),
                        "amount" to Schema.double(
                            description = "Strictly positive numeric transaction amount."
                        ),
                        "category" to Schema.string(
                            description = "Exact best matching category from the provided Expense/Income category list, or 'Transfer' / 'Credit Card Bill' / 'Wallet Top-up' / 'Self Transfer' for transfers."
                        ),
                        "note" to Schema.string(
                            description = "Clean merchant, payee, or description (max 60 chars). Strip noisy UPI IDs/ref hashes unless helpful for identification."
                        ),
                        "accountName" to Schema.string(
                            description = "Exact account name from detectedAccounts used for this transaction."
                        ),
                        "toAccountName" to Schema.string(
                            description = "Destination account name from detectedAccounts for TRANSFER entries.",
                            nullable = true
                        ),
                        "paymentMode" to Schema.string(
                            description = "UPI, Credit Card, Debit Card, Net Banking, Wallet, EMI, Autopay, or Cash.",
                            nullable = true
                        ),
                        "possibleDuplicateId" to Schema.string(
                            description = "If this entry clearly matches one of the Existing Transactions provided in the prompt (same amount, date, and merchant/purpose), return its exact short ID; otherwise omit.",
                            nullable = true
                        )
                    ),
                    optionalProperties = listOf("toAccountName", "paymentMode", "time24", "possibleDuplicateId")
                ),
                description = "Every single completed financial transaction visible across all pages and images."
            )
        )
    )

    private val sysInstruction = content {
        text(
            "You are FinLedger's expert universal financial document & screenshot parser. " +
                "You can read ANY financial source: bank statements (PDF/CSV screenshots), Paytm/PhonePe/GPay/BHIM UPI histories, " +
                "credit card or credit line statements, loan schedules, payment confirmation screenshots, SMS alert screenshots, and paper/digital receipts. " +
                "Extract EVERY SINGLE completed transaction across ALL pages and ALL attached images without skipping any row. " +
                "Rules: " +
                "1) Classification: " +
                "   - Payments, purchases, debits, merchant spends, fees, interest charged, subscriptions, EMIs -> EXPENSE. " +
                "   - Salary, credits, refunds, reversals, cashback, rewards, dividends, interest earned, money received from others -> INCOME. " +
                "   - Self-transfers between user's own accounts, bank -> wallet top-ups, ATM cash withdrawals (bank -> Cash), paying own credit card/credit line bill (bank -> card/line) -> TRANSFER with both accountName (source) and toAccountName (destination). " +
                "   - If a screenshot shows a single credit card bill payment from HDFC to Axis Card, mark it TRANSFER with accountName='HDFC...' and toAccountName='Axis Card...'. " +
                "2) Accounts: Reuse exact Existing FinLedger account names whenever the bank/card/wallet/line matches (check bank name, card name, issuer, or last 4 digits like XX1234 / *1234). Otherwise create a clean concise name with bank + last 4 digits when visible. " +
                "3) Date & Time: Extract exact date in YYYY-MM-DD and exact time in 24-hour HH:mm (convert AM/PM accurately, e.g., 2:30 PM -> 14:30, 12:15 AM -> 00:15). Never swap day and month — check statement header/locale (Indian DD/MM/YYYY vs US MM/DD/YYYY). " +
                "4) Categories: Pick the single most accurate category from the provided Expense/Income list based on the merchant/description (e.g., Swiggy/Zomato -> 'Food & Dining', Blinkit/Zepto/BigBasket/DMart -> 'Groceries', Uber/Ola/Rapido/Metro -> 'Transport', IndianOil/HPCL/BPCL -> 'Fuel', Apollo/1mg -> 'Pharmacy', Netflix/Spotify -> 'Subscriptions', Starbucks/tea/bakery -> 'Coffee & Snacks', Amazon/Flipkart/Myntra -> 'Shopping'). " +
                "5) Duplicates: Compare against the Existing Transactions list provided in the prompt. If an extracted row is clearly the same real-world transaction (same amount, same day, matching merchant/note/account), set possibleDuplicateId to its exact ID. " +
                "6) Ignore headers, footers, opening/closing balance lines, summary totals, page numbers, disclaimers, and FAILED / CANCELLED / DECLINED / PENDING entries. " +
                "7) Keep notes clean and concise (max 60 chars) so every row fits reliably. Amounts must be strictly positive numbers."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = statementSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val modelCache = mutableMapOf<String, GenerativeModel>()

    private fun getModel(spec: AiModelSpec): GenerativeModel =
        modelCache.getOrPut("${spec.modelName}:${spec.thinkingLevel}") {
            Firebase.ai.generativeModel(
                modelName = spec.modelName,
                generationConfig = buildConfig(spec.thinkingLevel),
                systemInstruction = sysInstruction
            )
        }

    private suspend fun streamStatement(
        model: GenerativeModel,
        prompt: com.google.firebase.ai.type.Content,
        onStatus: (String) -> Unit
    ): Triple<String, Boolean, Long> {
        val buffer = StringBuilder()
        var wasTruncated = false
        var lastReportLen = 0
        var totalTokens = 0L
        try {
            model.generateContentStream(prompt).collect { chunk ->
                chunk.usageMetadata?.totalTokenCount?.let { if (it > 0) totalTokens = it.toLong() }
                val text = chunk.text
                if (!text.isNullOrEmpty()) {
                    buffer.append(text)
                    if (buffer.length - lastReportLen >= 350) {
                        lastReportLen = buffer.length
                        val approxCount = countApproxObjects(buffer)
                        if (approxCount > 0) {
                            onStatus("Detected ~$approxCount transactions so far...")
                        } else {
                            onStatus("Reading documents, accounts & dates...")
                        }
                    }
                }
            }
        } catch (e: ResponseStoppedException) {
            Log.w(IMPORT_TAG, "Statement response hit token limit; salvaging ${buffer.length} chars", e)
            wasTruncated = true
        }
        return Triple(buffer.toString(), wasTruncated, totalTokens)
    }

    private fun countApproxObjects(sb: StringBuilder): Int {
        var count = 0
        var idx = sb.indexOf("\"dateIso\"")
        while (idx >= 0) {
            count++
            idx = sb.indexOf("\"dateIso\"", idx + 9)
        }
        return count
    }

    /**
     * Backwards-compatible single-URI entry point.
     */
    suspend fun parsePaytmPdf(
        context: Context,
        pdfUri: Uri,
        existingAccounts: List<Account>,
        existingTransactions: List<TransactionRecord>,
        onStatus: (String) -> Unit = {}
    ): Result<PaytmImportPreview> = parseSources(
        context = context,
        uris = listOf(pdfUri),
        existingAccounts = existingAccounts,
        existingTransactions = existingTransactions,
        onStatus = onStatus
    )

    /**
     * Universal entry point accepting 1 or more PDFs and/or images (screenshots, receipts, bank pages).
     */
    suspend fun parseSources(
        context: Context,
        uris: List<Uri>,
        existingAccounts: List<Account>,
        existingTransactions: List<TransactionRecord>,
        onStatus: (String) -> Unit = {}
    ): Result<PaytmImportPreview> {
        if (uris.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please choose a PDF or at least one image."))
        }
        if (uris.size > IMPORT_MAX_IMAGES) {
            return Result.failure(
                IllegalArgumentException("Please select up to $IMPORT_MAX_IMAGES files at a time for accurate extraction.")
            )
        }

        return try {
            onStatus(if (uris.size == 1) "Preparing file..." else "Preparing ${uris.size} files...")
            val prepared = withContext(Dispatchers.IO) {
                var totalBytes = 0L
                uris.map { uri ->
                    val item = prepareSingleUri(context, uri)
                    totalBytes += item.bytes.size
                    if (totalBytes > IMPORT_MAX_BYTES) {
                        throw IllegalArgumentException(
                            "Combined file size is too large (max 18 MB). Try importing fewer pages/images at once."
                        )
                    }
                    item
                }
            }

            val hasPdf = prepared.any { it.isPdf }
            val seemsEncrypted = prepared.any { it.seemsEncrypted }
            val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(System.currentTimeMillis())

            // Provide a compact recent-transactions reference so AI can detect duplicates even with slightly different note wording
            val existingRefSlice = existingTransactions
                .sortedByDescending { it.timestampEpochMs }
                .take(120)
            val existingRefMap = existingRefSlice.associateBy { it.id }

            val dateOnlyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val timeOnlyFmt = SimpleDateFormat("HH:mm", Locale.US)

            val prompt = content {
                prepared.forEach { item ->
                    inlineData(item.bytes, item.mimeType)
                }
                text(
                    buildString {
                        appendLine("Extract EVERY completed financial transaction from all attached ${if (hasPdf) "PDF(s)/document(s)" else "image(s)"} as JSON.")
                        appendLine("Current Local Date (for resolving relative dates like 'Today'/'Yesterday'): $todayIso")
                        appendLine()
                        appendLine("Existing FinLedger Accounts:")
                        if (existingAccounts.isEmpty()) {
                            appendLine("- Cash (Cash)")
                        } else {
                            existingAccounts.forEach { acc ->
                                appendLine("- ${acc.name} [${acc.accountType.label}]")
                            }
                        }
                        appendLine()
                        appendLine("Expense categories: ${EXPENSE_CATEGORIES.joinToString(", ")}")
                        appendLine("Income categories: ${INCOME_CATEGORIES.joinToString(", ")}")
                        appendLine("Transfer categories: Transfer, Credit Card Bill, Wallet Top-up, Self Transfer, Loan EMI, Repayment Received")
                        if (existingRefSlice.isNotEmpty()) {
                            appendLine()
                            appendLine("Existing Transactions (for duplicate detection — set possibleDuplicateId ONLY on confident match):")
                            existingRefSlice.forEach { tx ->
                                val d = dateOnlyFmt.format(tx.timestampEpochMs)
                                val t = timeOnlyFmt.format(tx.timestampEpochMs)
                                val notePart = tx.note?.replace("\n", " ")?.take(38).orEmpty()
                                appendLine("${tx.id}|$d $t|${tx.type}|${"%.2f".format(Locale.US, tx.amount)}|${tx.accountName}|$notePart")
                            }
                        }
                    }
                )
            }

            val chain = AiModelRuntime.resolveChain(isImport = true)
            val activeModel = chain.firstOrNull()
            onStatus("Scanning with ${activeModel?.displayName ?: "AI"} for transactions, accounts & duplicates...")
            var usedModelId = activeModel?.modelName ?: DEFAULT_AI_MODEL_ID
            val (rawJson, wasTruncated, tokensUsed) = runAcrossModels(
                specs = chain,
                onSwitchingModel = { next ->
                    onStatus("Limit reached • Switching to ${next.displayName}...")
                }
            ) { spec ->
                usedModelId = spec.modelName
                streamStatement(getModel(spec), prompt, onStatus)
            }
            AiModelRuntime.recordSuccess(usedModelId, tokensUsed)

            if (rawJson.isBlank()) {
                val msg = if (seemsEncrypted) {
                    "This PDF appears to be password-protected. Please unlock/save an unencrypted copy and try again."
                } else {
                    "AI returned an empty response while reading your file(s). Please try a clearer image or shorter PDF."
                }
                return Result.failure(IllegalStateException(msg))
            }

            onStatus("Matching accounts, categories & duplicates...")
            val parsedPair = parseOrSalvageJson(rawJson, wasTruncated)
            if (parsedPair == null) {
                val msg = if (seemsEncrypted) {
                    "This PDF appears to be password-protected. Please unlock it and upload an unprotected copy."
                } else {
                    "Could not cleanly read transactions from these file(s). Try clearer screenshots or a shorter statement range."
                }
                return Result.failure(IllegalStateException(msg))
            }

            val (root, salvagedFromTruncation) = parsedPair
            val preview = buildPreview(
                root = root,
                existingAccounts = existingAccounts,
                existingTransactions = existingTransactions,
                existingRefMap = existingRefMap,
                wasTruncated = wasTruncated || salvagedFromTruncation,
                seemsEncrypted = seemsEncrypted,
                fileCount = prepared.size
            )

            if (preview.transactions.isEmpty()) {
                val msg = if (seemsEncrypted) {
                    "No transactions could be extracted — this PDF looks password-protected. Please save an unlocked copy first."
                } else {
                    "No completed transactions were found. Make sure the image or PDF clearly shows transaction dates and amounts."
                }
                return Result.failure(IllegalStateException(msg))
            }

            Result.success(preview)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(IMPORT_TAG, "Statement import failed", e)
            Result.failure(IllegalStateException(friendlyAiErrorMessage(e, isPdf = true), e))
        }
    }

    private fun prepareSingleUri(context: Context, uri: Uri): PreparedMedia {
        val rawMime = context.contentResolver.getType(uri)?.lowercase(Locale.ROOT).orEmpty()
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            val buffer = ByteArray(8192)
            val out = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read == -1) break
                total += read
                if (total > IMPORT_MAX_BYTES) {
                    throw IllegalArgumentException(
                        "Selected file is too large (max 18 MB). Try exporting a shorter date range or smaller image."
                    )
                }
                out.write(buffer, 0, read)
            }
            val bytes = out.toByteArray()
            if (bytes.isEmpty()) throw IllegalArgumentException("One of the selected files is empty.")
            bytes
        } ?: throw IllegalArgumentException("Could not open one of the selected files.")

        val isPdf = hasPdfHeader(rawBytes) || rawMime == "application/pdf"
        if (isPdf) {
            if (!hasPdfHeader(rawBytes)) {
                throw IllegalArgumentException("One of the PDF files is invalid or corrupted.")
            }
            return PreparedMedia(
                bytes = rawBytes,
                mimeType = "application/pdf",
                isPdf = true,
                seemsEncrypted = containsEncryptMarker(rawBytes)
            )
        }

        // Handle images (JPEG, PNG, WEBP, HEIC) with EXIF rotation & safe downscaling for crisp OCR
        val isImageMime = rawMime.startsWith("image/") || looksLikeImage(rawBytes)
        if (!isImageMime) {
            throw IllegalArgumentException("Unsupported file type. Please choose a PDF or image (JPG, PNG, WEBP).")
        }

        val compressed = optimizeImageBytes(rawBytes)
        return PreparedMedia(
            bytes = compressed,
            mimeType = "image/jpeg",
            isPdf = false,
            seemsEncrypted = false
        )
    }

    private fun optimizeImageBytes(rawBytes: ByteArray): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) {
            if (rawBytes.size <= IMPORT_MAX_SINGLE_IMAGE_BYTES) return rawBytes
            throw IllegalArgumentException("Could not decode the selected image. Try converting it to JPG or PNG.")
        }

        var sampleSize = 1
        while (srcW / sampleSize > IMAGE_MAX_DIMENSION_PX * 2 || srcH / sampleSize > IMAGE_MAX_DIMENSION_PX * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: throw IllegalArgumentException("Could not read image pixels. Please try a JPG or PNG image.")

        val rotated = rotateByExifIfNeeded(rawBytes, decoded)
        val maxSide = maxOf(rotated.width, rotated.height)
        val scaled = if (maxSide > IMAGE_MAX_DIMENSION_PX) {
            val scale = IMAGE_MAX_DIMENSION_PX.toFloat() / maxSide.toFloat()
            val nw = (rotated.width * scale).toInt().coerceAtLeast(1)
            val nh = (rotated.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(rotated, nw, nh, true).also {
                if (it !== rotated) rotated.recycle()
            }
        } else rotated

        val out = ByteArrayOutputStream()
        // Keep high quality (88) so small transaction amounts & dates stay crystal clear for OCR
        scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
        val result = out.toByteArray()
        scaled.recycle()
        return result
    }

    private fun rotateByExifIfNeeded(rawBytes: ByteArray, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            val exif = ExifInterface(ByteArrayInputStream(rawBytes))
            exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return runCatching {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        }.getOrDefault(bitmap)
    }

    private fun looksLikeImage(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val isJpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        val isWebp = String(bytes, 0, 4, Charsets.ISO_8859_1) == "RIFF" &&
            String(bytes, 8, 4, Charsets.ISO_8859_1) == "WEBP"
        return isJpeg || isPng || isWebp
    }

    private fun hasPdfHeader(bytes: ByteArray): Boolean {
        val scanLen = minOf(bytes.size, 1024)
        val prefix = String(bytes, 0, scanLen, Charsets.ISO_8859_1)
        return prefix.contains("%PDF-")
    }

    private fun containsEncryptMarker(bytes: ByteArray): Boolean {
        val head = String(bytes, 0, minOf(bytes.size, 8192), Charsets.ISO_8859_1)
        if (head.contains("/Encrypt")) return true
        if (bytes.size > 8192) {
            val tailStart = (bytes.size - 16384).coerceAtLeast(0)
            val tail = String(bytes, tailStart, bytes.size - tailStart, Charsets.ISO_8859_1)
            if (tail.contains("/Encrypt")) return true
        }
        return false
    }

    private fun parseOrSalvageJson(raw: String, hintedTruncated: Boolean): Pair<JSONObject, Boolean>? {
        runCatching { JSONObject(raw) }.getOrNull()?.let { obj ->
            return obj to hintedTruncated
        }
        val salvaged = salvageTruncatedStatement(raw)
        if (salvaged != null) return salvaged to true
        return null
    }

    private fun salvageTruncatedStatement(raw: String): JSONObject? {
        val titleMatch = Regex("\"statementTitle\"\\s*:\\s*\"([^\"]{1,80})\"").find(raw)
        val title = titleMatch?.groupValues?.getOrNull(1)?.trim().orEmpty().ifBlank { "Imported Statement (Partial)" }

        val detectedAccounts = extractCompleteObjectsFromArray(raw, "\"detectedAccounts\"")
        val txObjects = extractCompleteObjectsFromArray(raw, "\"transactions\"")
        if (txObjects.isEmpty()) return null

        return JSONObject().apply {
            put("statementTitle", title)
            put("detectedAccounts", JSONArray(detectedAccounts))
            put("transactions", JSONArray(txObjects))
        }
    }

    private fun extractCompleteObjectsFromArray(raw: String, keyLiteral: String): List<JSONObject> {
        val keyIdx = raw.indexOf(keyLiteral)
        if (keyIdx < 0) return emptyList()
        val arrayStart = raw.indexOf('[', keyIdx)
        if (arrayStart < 0) return emptyList()

        val result = mutableListOf<JSONObject>()
        var i = arrayStart + 1
        val len = raw.length
        while (i < len) {
            val ch = raw[i]
            if (ch == ']') break
            if (ch == '{') {
                val objStart = i
                var depth = 0
                var inString = false
                var escaped = false
                var closedAt = -1
                var j = i
                while (j < len) {
                    val c = raw[j]
                    if (inString) {
                        if (escaped) escaped = false
                        else if (c == '\\') escaped = true
                        else if (c == '"') inString = false
                    } else {
                        when (c) {
                            '"' -> inString = true
                            '{' -> depth++
                            '}' -> {
                                depth--
                                if (depth == 0) {
                                    closedAt = j
                                    break
                                }
                            }
                        }
                    }
                    j++
                }
                if (closedAt > objStart) {
                    val slice = raw.substring(objStart, closedAt + 1)
                    runCatching { JSONObject(slice) }.getOrNull()?.let { result.add(it) }
                    i = closedAt + 1
                    continue
                } else {
                    break
                }
            }
            i++
        }
        return result
    }

    private fun buildPreview(
        root: JSONObject,
        existingAccounts: List<Account>,
        existingTransactions: List<TransactionRecord>,
        existingRefMap: Map<String, TransactionRecord>,
        wasTruncated: Boolean,
        seemsEncrypted: Boolean,
        fileCount: Int
    ): PaytmImportPreview {
        val defaultTitle = if (fileCount > 1) "$fileCount Imported Files" else "Imported Statement"
        val title = root.optString("statementTitle", defaultTitle).trim().ifBlank { defaultTitle }.take(80)

        val detectedArr = root.optJSONArray("detectedAccounts")
        val detectedMap = linkedMapOf<String, Pair<String, AccountType>>()
        if (detectedArr != null) {
            for (i in 0 until detectedArr.length()) {
                val obj = detectedArr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim().take(50)
                if (name.isEmpty()) continue
                val key = normalize(name)
                if (key.isEmpty()) continue
                val type = when (obj.optString("type", "BANK_ACCOUNT").uppercase(Locale.ROOT)) {
                    "CASH" -> AccountType.CASH
                    "WALLET" -> AccountType.WALLET
                    "CREDIT_CARD" -> AccountType.CREDIT_CARD
                    "CREDIT_LINE" -> AccountType.CREDIT_LINE
                    "LOAN" -> AccountType.LOAN
                    "BORROWED" -> AccountType.BORROWED
                    "LENT" -> AccountType.LENT
                    else -> AccountType.BANK_ACCOUNT
                }
                if (key !in detectedMap) detectedMap[key] = name to type
            }
        }

        val txArr = root.optJSONArray("transactions")
        val dateParsers = buildDateParsers()
        val parsedTxs = mutableListOf<PendingImportTransaction>()
        val seenInBatchKeys = mutableSetOf<String>()
        var invalidDateCount = 0
        var droppedSelfDupCount = 0

        if (txArr != null) {
            for (i in 0 until txArr.length()) {
                val obj = txArr.optJSONObject(i) ?: continue
                val amount = obj.optDouble("amount", Double.NaN)
                if (!amount.isFinite() || amount <= 0.0 || amount > 100_000_000.0) continue

                val dateIso = obj.optString("dateIso", "").trim()
                val time24 = obj.optString("time24", "12:00").trim().ifBlank { "12:00" }
                val parsedTs = parseTimestampOrNull(dateIso, time24, dateParsers)
                val epochMs = if (parsedTs != null) {
                    parsedTs
                } else {
                    invalidDateCount++
                    System.currentTimeMillis()
                }

                val type = when (obj.optString("type", "EXPENSE").uppercase(Locale.ROOT)) {
                    "INCOME" -> TransactionType.INCOME
                    "TRANSFER" -> TransactionType.TRANSFER
                    else -> TransactionType.EXPENSE
                }
                val rawCategory = obj.optString("category", "").trim()
                val category = normalizeCategory(rawCategory, type)
                val note = obj.optString("note", "").trim().ifBlank { category }.take(300)
                val rawAccountName = obj.optString("accountName", "Primary Account").trim().ifBlank { "Primary Account" }.take(50)
                val rawToAccountName = obj.optString("toAccountName", "").trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }?.take(50)
                val paymentMode = obj.optString("paymentMode", "").trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }?.take(40)
                val aiDupId = obj.optString("possibleDuplicateId", "").trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }

                val srcKey = normalize(rawAccountName)
                val canonicalSrcName = detectedMap[srcKey]?.first ?: rawAccountName
                if (srcKey.isNotEmpty() && srcKey !in detectedMap) {
                    detectedMap[srcKey] = rawAccountName to inferAccountType(rawAccountName)
                }
                val canonicalDstName = rawToAccountName?.let { dst ->
                    val dstKey = normalize(dst)
                    val existingLabel = detectedMap[dstKey]?.first
                    if (dstKey.isNotEmpty() && dstKey !in detectedMap) {
                        detectedMap[dstKey] = dst to inferAccountType(dst)
                    }
                    existingLabel ?: dst
                }

                // Deduplicate identical rows emitted across overlapping screenshots / pages
                val inBatchKey = "${epochMs / 60_000L}|${type.name}|${"%.2f".format(Locale.US, amount)}|${normalize(canonicalSrcName)}|${normalize(note)}"
                if (!seenInBatchKeys.add(inBatchKey)) {
                    droppedSelfDupCount++
                    continue
                }

                val matchedSrc = matchExistingAccount(canonicalSrcName, existingAccounts)
                val matchedDst = canonicalDstName?.let { matchExistingAccount(it, existingAccounts) }

                val dupReason = findDuplicateReason(
                    amount = amount,
                    type = type,
                    epochMs = epochMs,
                    note = note,
                    accountId = matchedSrc?.id,
                    aiDupId = aiDupId,
                    existingRefMap = existingRefMap,
                    existingTransactions = existingTransactions
                )
                val isDup = dupReason != null

                parsedTxs.add(
                    PendingImportTransaction(
                        type = type,
                        amount = amount,
                        category = category,
                        note = note,
                        detectedAccountLabel = canonicalSrcName,
                        resolvedAccountId = matchedSrc?.id,
                        resolvedAccountName = matchedSrc?.name ?: canonicalSrcName,
                        detectedToAccountLabel = canonicalDstName,
                        resolvedToAccountId = matchedDst?.id,
                        resolvedToAccountName = matchedDst?.name ?: canonicalDstName,
                        paymentMode = paymentMode,
                        timestampEpochMs = epochMs,
                        isDuplicate = isDup,
                        duplicateReason = dupReason,
                        selected = !isDup
                    )
                )
            }
        }

        val txCountByLabel = mutableMapOf<String, Int>()
        parsedTxs.forEach { tx ->
            txCountByLabel[tx.detectedAccountLabel] = (txCountByLabel[tx.detectedAccountLabel] ?: 0) + 1
            tx.detectedToAccountLabel?.let { toLabel ->
                txCountByLabel[toLabel] = (txCountByLabel[toLabel] ?: 0) + 1
            }
        }

        val suggested = detectedMap.values
            .filter { (label, _) -> matchExistingAccount(label, existingAccounts) == null }
            .filter { (label, _) -> (txCountByLabel[label] ?: 0) > 0 }
            .map { (label, accType) ->
                SuggestedNewAccount(
                    originalLabel = label,
                    name = label,
                    type = accType,
                    shouldCreate = true,
                    transactionCount = txCountByLabel[label] ?: 0
                )
            }

        val warnings = buildList {
            if (wasTruncated) {
                add("This statement was very long — we recovered ${parsedTxs.size} entries before the limit. Import fewer pages at a time to ensure nothing was missed.")
            }
            if (invalidDateCount > 0) {
                add("$invalidDateCount ${if (invalidDateCount == 1) "entry" else "entries"} had an unreadable date and defaulted to today — please verify before importing.")
            }
            if (droppedSelfDupCount > 0) {
                add("Merged $droppedSelfDupCount duplicate row${if (droppedSelfDupCount == 1) "" else "s"} appearing across pages/images.")
            }
            if (seemsEncrypted && wasTruncated) {
                add("Note: PDF contains encryption metadata; please double-check extracted entries.")
            }
        }

        return PaytmImportPreview(
            statementTitle = title,
            suggestedAccounts = suggested,
            transactions = parsedTxs.sortedByDescending { it.timestampEpochMs },
            warningMessage = warnings.takeIf { it.isNotEmpty() }?.joinToString(" ")
        )
    }

    private fun findDuplicateReason(
        amount: Double,
        type: TransactionType,
        epochMs: Long,
        note: String,
        accountId: String?,
        aiDupId: String?,
        existingRefMap: Map<String, TransactionRecord>,
        existingTransactions: List<TransactionRecord>
    ): String? {
        // 1. Validate AI-suggested duplicate ID conservatively (amount must still match)
        if (!aiDupId.isNullOrBlank()) {
            val aiTx = existingRefMap[aiDupId]
            if (aiTx != null && abs(aiTx.amount - amount) < 0.01 && aiTx.transactionType == type) {
                val daysApart = abs(aiTx.timestampEpochMs - epochMs) / 86_400_000L
                if (daysApart <= 2) return "Already added (matched by AI)"
            }
        }

        val normNote = normalize(note)
        for (ex in existingTransactions) {
            if (ex.transactionType != type) continue
            if (abs(ex.amount - amount) >= 0.01) continue
            val timeDiff = abs(ex.timestampEpochMs - epochMs)
            // Exact timestamp window (5 minutes)
            if (timeDiff <= 300_000L) {
                return "Matches existing entry at same time"
            }
            // Same calendar day: match on note/merchant OR same account when amount is non-trivial
            if (isSameDay(ex.timestampEpochMs, epochMs)) {
                val exNote = normalize(ex.note.orEmpty())
                if (normNote.isNotEmpty() && exNote.isNotEmpty() &&
                    (normNote == exNote || normNote.contains(exNote) || exNote.contains(normNote) || sharesKeyToken(note, ex.note.orEmpty()))
                ) {
                    return "Same amount, day & merchant"
                }
                if (accountId != null && ex.accountId == accountId && normNote == exNote) {
                    return "Already added on this account"
                }
            }
        }
        return null
    }

    private fun isSameDay(aMs: Long, bMs: Long): Boolean {
        val c1 = Calendar.getInstance().apply { timeInMillis = aMs }
        val c2 = Calendar.getInstance().apply { timeInMillis = bMs }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
            c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    private fun inferAccountType(name: String): AccountType = when {
        name.contains("credit line", ignoreCase = true) ||
            name.contains("postpaid", ignoreCase = true) ||
            name.contains("lazypay", ignoreCase = true) ||
            name.contains("simpl", ignoreCase = true) ||
            name.contains("slice", ignoreCase = true) -> AccountType.CREDIT_LINE
        name.contains("wallet", ignoreCase = true) || name.contains("paytm", ignoreCase = true) -> AccountType.WALLET
        name.contains("credit", ignoreCase = true) || name.contains("card", ignoreCase = true) -> AccountType.CREDIT_CARD
        name.contains("loan", ignoreCase = true) -> AccountType.LOAN
        name.contains("cash", ignoreCase = true) -> AccountType.CASH
        else -> AccountType.BANK_ACCOUNT
    }

    private fun normalizeCategory(raw: String, type: TransactionType): String {
        val cleaned = raw.trim()
        if (type == TransactionType.TRANSFER) return cleaned.ifBlank { "Transfer" }.take(40)
        val allowed = if (type == TransactionType.INCOME) INCOME_CATEGORIES else EXPENSE_CATEGORIES
        allowed.firstOrNull { it.equals(cleaned, ignoreCase = true) }?.let { return it }

        val low = cleaned.lowercase(Locale.ROOT)
        if (type == TransactionType.EXPENSE) {
            return when {
                "coffee" in low || "starbucks" in low || "cafe" in low || "snack" in low || "bakery" in low || "tea" in low -> "Coffee & Snacks"
                "food" in low || "dining" in low || "swiggy" in low || "zomato" in low || "restaurant" in low || "meal" in low -> "Food & Dining"
                "grocer" in low || "blinkit" in low || "zepto" in low || "instamart" in low || "bigbasket" in low || "dmart" in low || "supermarket" in low -> "Groceries"
                "fuel" in low || "petrol" in low || "diesel" in low || "hpcl" in low || "bpcl" in low || "iocl" in low -> "Fuel"
                "park" in low || "toll" in low || "fastag" in low -> "Parking & Tolls"
                "cab" in low || "uber" in low || "ola" in low || "rapido" in low || "metro" in low || "transport" in low || "auto" in low || "bus" in low -> "Transport"
                "cloth" in low || "apparel" in low || "fashion" in low || "myntra" in low || "ajio" in low || "zara" in low -> "Clothing"
                "electron" in low || "gadget" in low || "apple" in low || "croma" in low || "laptop" in low -> "Electronics"
                "shop" in low || "amazon" in low || "flipkart" in low || "meesho" in low -> "Shopping"
                "recharge" in low || "jio" in low || "airtel" in low || "vi " in low || "prepaid" in low -> "Recharge"
                "bill" in low || "electric" in low || "broadband" in low || "wifi" in low || "water" in low || "gas" in low || "utility" in low -> "Bills & Utilities"
                "rent" in low -> "Rent"
                "maintenance" in low || "plumber" in low || "repair" in low || "hardware" in low -> "Home Maintenance"
                "credit card emi" in low -> "Credit Card EMI"
                "emi" in low || "loan" in low -> "Loan EMI"
                "fee" in low || "interest" in low || "gst" in low || "charge" in low || "penalty" in low -> "Card Fees & Interest"
                "insur" in low || "lic" in low || "policy" in low -> "Insurance"
                "tax" in low || "itr" in low -> "Taxes"
                "pharma" in low || "medic" in low || "1mg" in low || "apollo" in low || "chemist" in low -> "Pharmacy"
                "gym" in low || "fitness" in low || "cult" in low || "yoga" in low -> "Fitness & Gym"
                "health" in low || "doctor" in low || "hospital" in low || "clinic" in low -> "Health & Medical"
                "salon" in low || "spa" in low || "beauty" in low || "groom" in low || "personal care" in low -> "Personal Care"
                "movie" in low || "bookmyshow" in low || "pvr" in low || "inox" in low || "event" in low -> "Movies & Events"
                "gam" in low || "steam" in low || "playstation" in low || "xbox" in low -> "Gaming"
                "entertain" in low -> "Entertainment"
                "subscri" in low || "netflix" in low || "spotify" in low || "prime" in low || "youtube" in low || "hotstar" in low -> "Subscriptions"
                "hotel" in low || "flight" in low || "indigo" in low || "air" in low || "oyo" in low || "makemytrip" in low -> "Hotels & Flights"
                "travel" in low || "train" in low || "irctc" in low -> "Travel"
                "book" in low || "stationery" in low -> "Books & Stationery"
                "educat" in low || "school" in low || "college" in low || "course" in low || "tuition" in low || "udemy" in low -> "Education"
                "kid" in low || "baby" in low || "family" in low -> "Kids & Family"
                "pet" in low || "vet" in low -> "Pets"
                "gift" in low || "charity" in low || "donat" in low -> "Gifts & Charity"
                "sip" in low || "invest" in low || "mutual fund" in low || "zerodha" in low || "groww" in low || "stock" in low -> "Investments & SIP"
                "business" in low -> "Business Expense"
                "legal" in low || "lawyer" in low || "consult" in low -> "Legal & Professional"
                "lend" in low || "lent" in low -> "Lending"
                else -> allowed.firstOrNull { low.contains(it.lowercase(Locale.ROOT)) } ?: "Other"
            }
        }
        return when {
            "salary" in low || "payroll" in low -> "Salary"
            "bonus" in low -> "Bonus"
            "freelance" in low || "upwork" in low || "fiverr" in low -> "Freelance"
            "dividend" in low -> "Dividends"
            "interest" in low -> "Interest"
            "capital gain" in low || "profit" in low -> "Capital Gains"
            "rent" in low -> "Rental Income"
            "pension" in low -> "Pension"
            "scholar" in low -> "Scholarship"
            "govt" in low || "government" in low || "subsidy" in low -> "Government Benefit"
            "commission" in low || "tip" in low -> "Commission & Tips"
            "refund" in low || "reversal" in low -> "Refund"
            "cashback" in low || "reward" in low -> "Cashback & Rewards"
            "insurance" in low || "claim" in low -> "Insurance Payout"
            "sale" in low || "sold" in low -> "Asset Sale"
            "repay" in low -> "Repayment Received"
            "loan" in low -> "Loan Received"
            "business" in low -> "Business Income"
            "gift" in low -> "Gift"
            else -> allowed.firstOrNull { low.contains(it.lowercase(Locale.ROOT)) } ?: "Other Income"
        }
    }

    private fun buildDateParsers(): List<SimpleDateFormat> = listOf(
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US),
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US),
        SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.US),
        SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.US),
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US),
        SimpleDateFormat("dd MMM yyyy HH:mm", Locale.US),
        SimpleDateFormat("dd MMM yyyy hh:mm a", Locale.US),
        SimpleDateFormat("yyyy-MM-dd", Locale.US),
        SimpleDateFormat("dd-MM-yyyy", Locale.US),
        SimpleDateFormat("dd/MM/yyyy", Locale.US),
        SimpleDateFormat("dd MMM yyyy", Locale.US),
        SimpleDateFormat("d MMM yyyy", Locale.US)
    ).onEach { it.isLenient = false }

    private fun parseTimestampOrNull(
        dateRaw: String,
        timeRaw: String,
        parsers: List<SimpleDateFormat>
    ): Long? {
        if (dateRaw.isBlank()) return null
        val cleanDate = dateRaw.replace(",", " ").replace(Regex("\\s+"), " ").trim()
        val cleanTime = timeRaw.replace(".", "").trim().uppercase(Locale.US)
        val candidates = listOf("$cleanDate $cleanTime", cleanDate)
        for (candidate in candidates) {
            for (parser in parsers) {
                val parsed = runCatching { parser.parse(candidate)?.time }.getOrNull()
                if (parsed != null && parsed > 0L) return parsed
            }
        }
        return null
    }

    private fun matchExistingAccount(label: String, accounts: List<Account>): Account? {
        val norm = normalize(label)
        if (norm.isEmpty()) return null

        accounts.firstOrNull { normalize(it.name) == norm }?.let { return it }

        val digits = Regex("\\d{4}").find(label)?.value
        if (digits != null) {
            accounts.firstOrNull { acc ->
                acc.name.contains(digits) && sharesKeyToken(label, acc.name)
            }?.let { return it }
            accounts.firstOrNull { acc -> acc.name.contains(digits) }?.let { return it }
        }

        accounts.firstOrNull { acc ->
            val an = normalize(acc.name)
            an.length >= 3 && (norm.contains(an) || an.contains(norm))
        }?.let { return it }

        return null
    }

    private fun normalize(s: String): String =
        s.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

    private fun sharesKeyToken(a: String, b: String): Boolean {
        val stop = setOf("bank", "account", "card", "credit", "debit", "saving", "savings", "pay", "ltd", "the", "paid", "from", "to", "upi", "payment", "line")
        val tokensA = a.lowercase(Locale.ROOT).split(Regex("[^a-z]+")).filter { it.length >= 3 && it !in stop }.toSet()
        val tokensB = b.lowercase(Locale.ROOT).split(Regex("[^a-z]+")).filter { it.length >= 3 && it !in stop }.toSet()
        return tokensA.intersect(tokensB).isNotEmpty()
    }
}
