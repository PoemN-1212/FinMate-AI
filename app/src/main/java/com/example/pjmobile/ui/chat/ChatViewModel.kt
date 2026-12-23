package com.example.pjmobile.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.pjmobile.ai.nlp.EdgeNlpStatus
import com.example.pjmobile.ai.nlp.HybridNlpEngine
import com.example.pjmobile.data.repository.FinanceRepository
import com.example.pjmobile.di.AppContainer
import com.example.pjmobile.domain.model.ChatMessage
import com.example.pjmobile.domain.usecase.ProcessChatInputUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val userIdFlow: StateFlow<String?>,
    private val financeRepository: FinanceRepository,
    private val processChatInputUseCase: ProcessChatInputUseCase,
    private val hybridNlpEngine: HybridNlpEngine,
) : ViewModel() {

    val messages: StateFlow<List<ChatMessage>> = userIdFlow
        .flatMapLatest { uid ->
            if (uid == null) flowOf(emptyList()) else financeRepository.observeChatMessages(uid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    val nlpStatus: EdgeNlpStatus
        get() = hybridNlpEngine.status()

    fun sendMessage(rawText: String) {
        val uid = userIdFlow.value ?: return
        val text = rawText.trim()
        if (text.isEmpty() || _isProcessing.value) return
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                withContext(Dispatchers.Default) {
                    processChatInputUseCase(userId = uid, rawText = text)
                }
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun requestAdvice() {
        sendMessage("Tháng này tôi tiêu hoang mục nào? Lập kế hoạch tiết kiệm")
    }

    fun clearHistory(fullName: String, onDone: () -> Unit) {
        val uid = userIdFlow.value ?: return
        viewModelScope.launch {
            financeRepository.clearChat(uid, fullName)
            onDone()
        }
    }

    companion object {
        val quickPrompts = listOf(
            "Sáng ăn bún bò 45k",
            "Cho Minh Khôi vay 200k tiền lẩu",
            "Đặt ngân sách ăn uống 2tr",
            "Tạo mục tiêu mua iPad 15tr trong 6 tháng",
            "Chuyển 1tr từ ngân hàng sang tiền mặt",
            "Ai đang nợ mình?",
            "Tháng này ăn uống hết bao nhiêu?",
            "Bạn làm được gì?",
        )

        fun factory(
            container: AppContainer,
            userIdFlow: StateFlow<String?>,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ChatViewModel(
                    userIdFlow = userIdFlow,
                    financeRepository = container.financeRepository,
                    processChatInputUseCase = container.processChatInputUseCase,
                    hybridNlpEngine = container.hybridNlpEngine,
                )
            }
        }
    }
}
