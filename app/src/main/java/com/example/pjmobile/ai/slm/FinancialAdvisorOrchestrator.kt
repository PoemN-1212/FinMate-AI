package com.example.pjmobile.ai.slm

import com.example.pjmobile.domain.model.AiPersona
import com.example.pjmobile.domain.usecase.BuildRagContextUseCase
import java.util.Locale

data class AdvisorReply(
    val text: String,
    val usedLocalSlm: Boolean,
    val latencyMs: Long,
    val engineBadge: String,
    val fallbackNote: String? = null,
)

class FinancialAdvisorOrchestrator(
    private val buildRagContextUseCase: BuildRagContextUseCase,
    private val localSlmEngine: LocalSlmEngine?,
    private val personaProvider: () -> AiPersona = { AiPersona.EXPERT },
) {
    fun isLocalSlmReady(): Boolean = localSlmEngine?.status()?.isFilePresent == true

    suspend fun advise(
        userId: String,
        userQuestion: String,
        userMentionedBudgetVnd: Long? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): AdvisorReply {
        val persona = personaProvider()
        val ctx = buildRagContextUseCase(
            userId = userId,
            userMentionedBudgetVnd = userMentionedBudgetVnd,
            nowMs = nowMs,
        )

        val slm = localSlmEngine
        if (slm != null && slm.status().isFilePresent) {
            val prompt = ctx.buildSlmPrompt(userQuestion, persona)
            val slmResult = slm.generateResponse(prompt)
            if (slmResult.isSuccess) {
                val (replyText, elapsedMs) = slmResult.getOrThrow()
                val secStr = String.format(Locale.US, "%.1fs", elapsedMs / 1000.0)
                return AdvisorReply(
                    text = replyText,
                    usedLocalSlm = true,
                    latencyMs = elapsedMs,
                    engineBadge = "Local SLM · $secStr · ${persona.displayName}",
                )
            } else {
                val errNote = slmResult.exceptionOrNull()?.message
                val t0 = System.nanoTime()
                val fallbackText = RuleBasedAdvisorFallback.generateAdvice(ctx, userQuestion, persona)
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                return AdvisorReply(
                    text = fallbackText,
                    usedLocalSlm = false,
                    latencyMs = ms,
                    engineBadge = "On-Device RAG · ${ms} ms · ${persona.displayName}",
                    fallbackNote = errNote,
                )
            }
        }

        val t0 = System.nanoTime()
        val fallbackText = RuleBasedAdvisorFallback.generateAdvice(ctx, userQuestion, persona)
        val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
        return AdvisorReply(
            text = fallbackText,
            usedLocalSlm = false,
            latencyMs = ms,
            engineBadge = "On-Device RAG · ${ms} ms · ${persona.displayName}",
        )
    }
}
