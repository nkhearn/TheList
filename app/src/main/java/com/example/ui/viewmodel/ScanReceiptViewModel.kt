package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DraftReceiptItemInput
import com.example.data.repository.ReceiptRepository
import com.example.data.util.Formatters
import com.example.data.util.Normalization
import com.example.ocr.ExtractionEngine
import com.example.ocr.GeminiNanoReceiptExtractor
import com.example.ocr.NanoAvailability
import com.google.mlkit.genai.common.DownloadStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DraftReceiptItem(
    val localId: Long,
    val rawText: String,
    val friendlyName: String,
    val priceInput: String,
    val isAutoMatched: Boolean = false,
    val isAiSuggested: Boolean = false,
    val manuallyRenamed: Boolean = false
)

data class ReceiptDraft(
    val storeName: String = "",
    val purchaseDateMillis: Long = System.currentTimeMillis(),
    val totalAmountInput: String = "0.00",
    val items: List<DraftReceiptItem> = emptyList(),
    val rawOcrText: String = "",
    val engineUsed: ExtractionEngine = ExtractionEngine.ON_DEVICE_OCR,
    val isSaving: Boolean = false,
    val validationError: String? = null
) {
    val computedItemsSumCents: Long
        get() = items.sumOf { Formatters.parsePriceToCents(it.priceInput) ?: 0L }
}

sealed interface ScanUiState {
    data object Capture : ScanUiState
    data object Processing : ScanUiState
    data class Review(val draft: ReceiptDraft) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

class ScanReceiptViewModel(
    private val repository: ReceiptRepository,
    private val scanner: GeminiNanoReceiptExtractor
) : ViewModel() {

    private var nextLocalId = 1L

    private val _uiState = MutableStateFlow<ScanUiState>(ScanUiState.Capture)
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    private val _nanoAvailability = MutableStateFlow(NanoAvailability.UNAVAILABLE)
    val nanoAvailability: StateFlow<NanoAvailability> = _nanoAvailability.asStateFlow()

    private val _nanoDownloadBytes = MutableStateFlow<Long?>(null)
    val nanoDownloadBytes: StateFlow<Long?> = _nanoDownloadBytes.asStateFlow()

    init {
        refreshNanoAvailability()
    }

    fun refreshNanoAvailability() {
        viewModelScope.launch {
            _nanoAvailability.value = scanner.checkAvailability()
        }
    }

    fun downloadNanoModel() {
        viewModelScope.launch {
            try {
                _nanoAvailability.value = NanoAvailability.DOWNLOADING
                scanner.downloadModel().collect { status ->
                    when (status) {
                        is DownloadStatus.DownloadStarted -> _nanoDownloadBytes.value = 0L
                        is DownloadStatus.DownloadProgress -> _nanoDownloadBytes.value = status.totalBytesDownloaded
                        is DownloadStatus.DownloadCompleted -> {
                            _nanoDownloadBytes.value = null
                            _nanoAvailability.value = NanoAvailability.AVAILABLE
                        }
                        is DownloadStatus.DownloadFailed -> {
                            _nanoDownloadBytes.value = null
                            _nanoAvailability.value = scanner.checkAvailability()
                        }
                    }
                }
            } catch (_: Throwable) {
                _nanoDownloadBytes.value = null
                _nanoAvailability.value = scanner.checkAvailability()
            }
        }
    }

    fun processImageUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = ScanUiState.Processing
            try {
                val parsed = scanner.scanReceiptUri(uri)
                val aliases = repository.getAliasesForStore(parsed.storeName)
                val draftItems = parsed.items.map { line ->
                    val normalizedRaw = Normalization.normalizeRawItemText(line.rawText)
                    val savedAlias = aliases[normalizedRaw]
                    val aiSuggested = line.inferredFriendlyName
                        ?.takeIf { it.isNotBlank() && !it.equals(line.rawText, ignoreCase = true) }

                    val resolvedFriendly = savedAlias ?: aiSuggested ?: line.rawText
                    DraftReceiptItem(
                        localId = nextLocalId++,
                        rawText = line.rawText,
                        friendlyName = resolvedFriendly,
                        priceInput = Formatters.formatDecimalCents(line.priceCents),
                        isAutoMatched = savedAlias != null,
                        isAiSuggested = savedAlias == null && aiSuggested != null,
                        manuallyRenamed = savedAlias != null
                    )
                }
                _uiState.value = ScanUiState.Review(
                    ReceiptDraft(
                        storeName = parsed.storeName,
                        purchaseDateMillis = parsed.purchaseDateMillis,
                        totalAmountInput = Formatters.formatDecimalCents(parsed.totalAmountCents),
                        items = draftItems,
                        rawOcrText = parsed.rawOcrText,
                        engineUsed = parsed.engineUsed
                    )
                )
            } catch (e: Exception) {
                _uiState.value = ScanUiState.Error(
                    e.localizedMessage ?: "Could not extract text from that receipt image."
                )
            }
        }
    }

    fun startManualEntry() {
        _uiState.value = ScanUiState.Review(
            ReceiptDraft(
                storeName = "",
                purchaseDateMillis = System.currentTimeMillis(),
                totalAmountInput = "0.00",
                engineUsed = ExtractionEngine.MANUAL,
                items = listOf(
                    DraftReceiptItem(
                        localId = nextLocalId++,
                        rawText = "",
                        friendlyName = "",
                        priceInput = ""
                    )
                )
            )
        )
    }

    fun returnToCapture() {
        _uiState.value = ScanUiState.Capture
    }

    fun updateStoreName(newStoreName: String) {
        val current = (_uiState.value as? ScanUiState.Review)?.draft ?: return
        _uiState.value = ScanUiState.Review(
            current.copy(storeName = newStoreName, validationError = null)
        )
        viewModelScope.launch {
            val aliases = repository.getAliasesForStore(newStoreName)
            val latestState = (_uiState.value as? ScanUiState.Review)?.draft ?: return@launch
            if (latestState.storeName != newStoreName) return@launch
            val updatedItems = latestState.items.map { item ->
                if (!item.manuallyRenamed && item.rawText.isNotBlank()) {
                    val matched = aliases[Normalization.normalizeRawItemText(item.rawText)]
                    if (matched != null) {
                        item.copy(
                            friendlyName = matched,
                            isAutoMatched = true,
                            isAiSuggested = false
                        )
                    } else {
                        item
                    }
                } else {
                    item
                }
            }
            _uiState.value = ScanUiState.Review(latestState.copy(items = updatedItems))
        }
    }

    fun updatePurchaseDate(millis: Long) {
        val current = (_uiState.value as? ScanUiState.Review)?.draft ?: return
        _uiState.value = ScanUiState.Review(
            current.copy(purchaseDateMillis = millis, validationError = null)
        )
    }

    fun updateTotalAmountInput(input: String) {
        val current = (_uiState.value as? ScanUiState.Review)?.draft ?: return
        _uiState.value = ScanUiState.Review(
            current.copy(totalAmountInput = input, validationError = null)
        )
    }

    fun syncTotalWithItemsSum() {
        val current = (_uiState.value as? ScanUiState.Review)?.draft ?: return
        val sum = current.computedItemsSumCents
        _uiState.value = ScanUiState.Review(
            current.copy(
                totalAmountInput = Formatters.formatDecimalCents(sum),
                validationError = null
            )
        )
    }

    fun updateItemFriendlyName(localId: Long, friendlyName: String) {
        val current = (_uiState.value as? ScanUiState.Review)?.draft ?: return
        val updated = current.items.map { item ->
            if (item.localId == localId) {
                item.copy(
                    friendlyName = friendlyName,
                    manuallyRenamed = true,
                    isAutoMatched = false,
                    isAiSuggested = false
                )
            } else {
                item
            }
        }
        _uiState.value = ScanUiState.Review(current.copy(items = updated, validationError = null))
    }

    fun updateItemRawText(localId: Long, rawText: String) {
        val current = (_uiState.value as? ScanUiState.Review)?.draft ?: return
        val updated = current.items.map { item ->
            if (item.localId == localId) {
                item.copy(rawText = rawText)
            } else {
                item
            }
        }
        _uiState.value = ScanUiState.Review(current.copy(items = updated, validationError = null))
    }

    fun updateItemPriceInput(localId: Long, priceInput: String) {
        val current = (_uiState.value as? ScanUiState.Review)?.draft ?: return
        val updated = current.items.map { item ->
            if (item.localId == localId) {
                item.copy(priceInput = priceInput)
            } else {
                item
            }
        }
        _uiState.value = ScanUiState.Review(current.copy(items = updated, validationError = null))
    }

    fun addEmptyItem() {
        val current = (_uiState.value as? ScanUiState.Review)?.draft ?: return
        val newItem = DraftReceiptItem(
            localId = nextLocalId++,
            rawText = "",
            friendlyName = "",
            priceInput = ""
        )
        _uiState.value = ScanUiState.Review(
            current.copy(items = current.items + newItem, validationError = null)
        )
    }

    fun removeItem(localId: Long) {
        val current = (_uiState.value as? ScanUiState.Review)?.draft ?: return
        _uiState.value = ScanUiState.Review(
            current.copy(items = current.items.filterNot { it.localId == localId })
        )
    }

    fun saveReceipt(onSaved: (Long) -> Unit) {
        val current = (_uiState.value as? ScanUiState.Review)?.draft ?: return
        if (current.storeName.isBlank()) {
            _uiState.value = ScanUiState.Review(
                current.copy(validationError = "Please enter a store name.")
            )
            return
        }
        val parsedTotal = Formatters.parsePriceToCents(current.totalAmountInput)
        if (parsedTotal == null) {
            _uiState.value = ScanUiState.Review(
                current.copy(validationError = "Please enter a valid total amount.")
            )
            return
        }

        val validItems = current.items.mapNotNull { item ->
            val name = item.friendlyName.ifBlank { item.rawText }.trim()
            if (name.isBlank()) return@mapNotNull null
            val price = Formatters.parsePriceToCents(item.priceInput) ?: 0L
            DraftReceiptItemInput(
                rawText = item.rawText.ifBlank { name },
                friendlyName = name,
                priceCents = price
            )
        }

        if (validItems.isEmpty()) {
            _uiState.value = ScanUiState.Review(
                current.copy(validationError = "Add at least one item with a name.")
            )
            return
        }

        viewModelScope.launch {
            _uiState.value = ScanUiState.Review(current.copy(isSaving = true, validationError = null))
            val receiptId = repository.saveReceipt(
                storeName = current.storeName,
                purchaseDateMillis = current.purchaseDateMillis,
                totalAmountCents = parsedTotal,
                items = validItems
            )
            _uiState.value = ScanUiState.Capture
            onSaved(receiptId)
        }
    }

    override fun onCleared() {
        super.onCleared()
        scanner.close()
    }
}
