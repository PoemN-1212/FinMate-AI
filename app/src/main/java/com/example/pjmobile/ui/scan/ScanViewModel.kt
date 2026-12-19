package com.example.pjmobile.ui.scan

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.pjmobile.ai.nlp.NlpIntent
import com.example.pjmobile.ai.nlp.PersonalNlpMemoryStore
import com.example.pjmobile.ai.ocr.ReceiptImageStore
import com.example.pjmobile.data.repository.FinanceRepository
import com.example.pjmobile.di.AppContainer
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionSource
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.newUuid
import com.example.pjmobile.domain.usecase.ReceiptScanResult
import com.example.pjmobile.domain.usecase.ScanReceiptUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class SplitReceiptItemDraft(
    val name: String,
    val quantity: Int,
    val amount: Long,
    val category: Category,
    val originalSuggestedCategory: Category,
)

data class ScanUiState(
    val isScanning: Boolean = false,
    val isSaving: Boolean = false,
    val pendingResult: ReceiptScanResult? = null,
    val errorMessage: String? = null,
)

class ScanViewModel(
    private val userIdFlow: StateFlow<String?>,
    private val scanReceiptUseCase: ScanReceiptUseCase,
    private val receiptImageStore: ReceiptImageStore,
    private val financeRepository: FinanceRepository,
    private val personalNlpMemory: PersonalNlpMemoryStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    fun createCameraCaptureFile(): File = receiptImageStore.createCameraTempFile()

    fun onGalleryImagePicked(uri: Uri) {
        if (_uiState.value.isScanning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, errorMessage = null) }
            try {
                val result = scanReceiptUseCase.scanFromGalleryUri(uri)
                _uiState.update { it.copy(isScanning = false, pendingResult = result) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        errorMessage = e.message ?: "Không thể nhận diện văn bản từ ảnh đã chọn.",
                    )
                }
            }
        }
    }

    fun onCameraPhotoCaptured(rawFile: File) {
        if (_uiState.value.isScanning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, errorMessage = null) }
            try {
                val result = scanReceiptUseCase.scanFromCapturedFile(rawFile)
                _uiState.update { it.copy(isScanning = false, pendingResult = result) }
            } catch (e: Exception) {
                runCatching { rawFile.delete() }
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        errorMessage = e.message ?: "Không thể phân tích hóa đơn vừa chụp.",
                    )
                }
            }
        }
    }

    fun onRunSampleDemoReceipt() {
        val result = scanReceiptUseCase.analyzeSampleReceiptText(SAMPLE_RECEIPT_TEXT)
        _uiState.update { it.copy(pendingResult = result, errorMessage = null) }
    }

    fun dismissPendingResult() {
        _uiState.value.pendingResult?.tempImageFile?.let { runCatching { it.delete() } }
        _uiState.update { it.copy(pendingResult = null, errorMessage = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun confirmAndSave(
        amount: Long,
        category: Category,
        walletId: String?,
        note: String,
        timestampMs: Long,
        onSaved: (Transaction) -> Unit,
    ) {
        val uid = userIdFlow.value ?: return
        val pending = _uiState.value.pendingResult ?: return
        if (amount <= 0L || _uiState.value.isSaving) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                val txId = newUuid()
                val receiptUrl = pending.tempImageFile?.takeIf { it.exists() }?.let { tempFile ->
                    receiptImageStore.promoteTempToTransaction(tempFile, txId)
                }
                val saved = financeRepository.saveTransaction(
                    userId = uid,
                    tx = Transaction(
                        id = txId,
                        amount = amount,
                        type = TransactionType.EXPENSE,
                        category = category,
                        note = note.trim().ifBlank { "Hóa đơn OCR" },
                        timestamp = timestampMs,
                        source = TransactionSource.OCR,
                        walletId = walletId,
                        receiptUrl = receiptUrl,
                    ),
                )
                // On-Device Personalization: learn if user adjusted the AI-predicted category
                if (category != pending.suggestedCategory && note.trim().length >= 3) {
                    personalNlpMemory.learnCorrection(
                        userId = uid,
                        phraseText = note.trim(),
                        intent = NlpIntent.LOG_EXPENSE,
                        category = category,
                    )
                }
                _uiState.update { it.copy(isSaving = false, pendingResult = null, errorMessage = null) }
                onSaved(saved)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = e.message ?: "Lỗi lưu giao dịch hóa đơn.",
                    )
                }
            }
        }
    }

    fun confirmAndSaveSplitItems(
        items: List<SplitReceiptItemDraft>,
        merchantNote: String,
        walletId: String?,
        timestampMs: Long,
        onSaved: (List<Transaction>) -> Unit,
    ) {
        val uid = userIdFlow.value ?: return
        val pending = _uiState.value.pendingResult ?: return
        val validItems = items.filter { it.amount > 0L && it.name.isNotBlank() }
        if (validItems.isEmpty() || _uiState.value.isSaving) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                val firstTxId = newUuid()
                val receiptUrl = pending.tempImageFile?.takeIf { it.exists() }?.let { tempFile ->
                    receiptImageStore.promoteTempToTransaction(tempFile, firstTxId)
                }
                val merchantPrefix = merchantNote.trim().take(28)
                val savedList = mutableListOf<Transaction>()
                validItems.forEachIndexed { idx, item ->
                    val qtyPrefix = if (item.quantity > 1) "${item.quantity}x " else ""
                    val fullNote = if (merchantPrefix.isNotBlank()) {
                        "$qtyPrefix${item.name.trim()} ($merchantPrefix)"
                    } else {
                        "$qtyPrefix${item.name.trim()}"
                    }
                    val saved = financeRepository.saveTransaction(
                        userId = uid,
                        tx = Transaction(
                            id = if (idx == 0) firstTxId else newUuid(),
                            amount = item.amount,
                            type = TransactionType.EXPENSE,
                            category = item.category,
                            note = fullNote.take(90),
                            timestamp = timestampMs + idx,
                            source = TransactionSource.OCR,
                            walletId = walletId,
                            receiptUrl = receiptUrl,
                        ),
                    )
                    savedList.add(saved)
                    if (item.category != item.originalSuggestedCategory && item.name.trim().length >= 3) {
                        personalNlpMemory.learnCorrection(
                            userId = uid,
                            phraseText = item.name.trim(),
                            intent = NlpIntent.LOG_EXPENSE,
                            category = item.category,
                        )
                    }
                }
                _uiState.update { it.copy(isSaving = false, pendingResult = null, errorMessage = null) }
                onSaved(savedList)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = e.message ?: "Lỗi tách lưu món hàng từ hóa đơn.",
                    )
                }
            }
        }
    }

    companion object {
        private val SAMPLE_RECEIPT_TEXT = """
            HÓA ĐƠN BÁN LẺ
            BÁCH HÓA XANH - CHI NHÁNH Q.3
            Số 123 Cách Mạng Tháng 8, Q.3, TP.HCM
            MST: 0310471746  Hotline: 1900 1908
            Ngày: 19/12/2026 16:45
            Thịt heo ba rọi           95.000
            Rau cải ngọt 500g         22.000
            2 x Sữa tươi Vinamilk     38.000
            Nước rửa chén Sunlight    30.000
            TỔNG CỘNG                185.000
            TIỀN KHÁCH ĐƯA           500.000
            TIỀN THỪA                315.000
            Cảm ơn quý khách hẹn gặp lại!
        """.trimIndent()

        fun factory(
            container: AppContainer,
            userIdFlow: StateFlow<String?>,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ScanViewModel(
                    userIdFlow = userIdFlow,
                    scanReceiptUseCase = container.scanReceiptUseCase,
                    receiptImageStore = container.receiptImageStore,
                    financeRepository = container.financeRepository,
                    personalNlpMemory = container.personalNlpMemoryStore,
                )
            }
        }
    }
}
