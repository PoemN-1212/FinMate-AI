package com.example.pjmobile.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.pjmobile.data.repository.FinanceRepository
import com.example.pjmobile.di.AppContainer
import com.example.pjmobile.domain.model.ChatMessage
import com.example.pjmobile.domain.model.ChatSender
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val userIdFlow: StateFlow<String?>,
    private val financeRepository: FinanceRepository,
) : ViewModel() {

    val messages: StateFlow<List<ChatMessage>> = userIdFlow
        .flatMapLatest { uid ->
            if (uid == null) flowOf(emptyList()) else financeRepository.observeChatMessages(uid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun sendMessage(rawText: String) {
        val uid = userIdFlow.value ?: return
        val text = rawText.trim()
        if (text.isEmpty()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            financeRepository.appendChatMessage(
                userId = uid,
                sender = ChatSender.USER,
                text = text,
                timestamp = now,
            )
            financeRepository.appendChatMessage(
                userId = uid,
                sender = ChatSender.BOT,
                text = "Đã lưu tin nhắn ngay trên Room SQLite (sẽ tự đồng bộ Supabase). " +
                    "Sang Phase 2, bộ bóc số tiền Regex + mô hình TextCNN (.tflite) + nhập giọng nói sẽ tự động ghi giao dịch & truy vấn thống kê 100% offline!",
                metadata = "Room Offline · Phase 2 NLP",
                timestamp = now + 1L,
            )
        }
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
            "Đổ xăng 60k",
            "Hôm nay tiêu bao nhiêu?",
            "Tháng này ăn uống hết bao nhiêu?",
            "Tư vấn tiết kiệm",
        )

        fun factory(
            container: AppContainer,
            userIdFlow: StateFlow<String?>,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ChatViewModel(
                    userIdFlow = userIdFlow,
                    financeRepository = container.financeRepository,
                )
            }
        }
    }
}
