package com.aura.assistant.data

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Aura's Context Autopilot.
 *
 * Ollama exposes the real model architecture through /api/show. We use block count,
 * KV head count and key/value dimensions to estimate the KV-cache cost per token,
 * then subtract the model weights, other resident models and a safety overhead from
 * the user-declared server RAM. The result is a conservative context window that is
 * actually likely to fit, instead of blindly requesting the model's maximum.
 *
 * Hybrid models are handled specially: Qwen3.5 / Nemotron only keep a KV-cache on
 * full-attention layers, so counting all blocks would overestimate memory 3–4×.
 */
class ContextAutopilot {

    fun plan(
        model: OllamaModel,
        details: ModelDetails?,
        settings: AppSettings,
        running: List<RunningModel>,
        device: DeviceSnapshot,
    ): ContextPlan {
        val mib = 1_048_576.0
        val maxContext = (details?.contextLength ?: model.contextLength ?: 8192).coerceAtLeast(2048)
        val ceiling = settings.autoContextCeiling.coerceIn(2048, maxContext)
        val serverRamMb = settings.serverRamGb * 1024.0
        val overheadMb = when {
            settings.serverRamGb <= 6 -> 768.0
            settings.serverRamGb <= 12 -> 1280.0
            else -> 1536.0
        }

        val kvMbPerToken = details?.kvBytesPerToken?.div(mib)
            ?: heuristicKvMbPerToken(model)
        val kvSource = when {
            details?.kvBytesPerToken == null -> "консервативная оценка"
            details.fullAttentionLayers != null -> "расчёт по KV-слоям"
            else -> "расчёт по архитектуре"
        }

        val runningSelf = running.firstOrNull { it.name == model.name }
        val otherLoadedMb = running
            .filter { it.name != model.name }
            .sumOf { it.sizeBytes.toDouble() / mib }

        // If the model is already resident, /api/ps reports weights + current KV-cache.
        // Subtract the already allocated KV part so we don't count it twice.
        val modelMb = if (runningSelf != null && runningSelf.sizeBytes > 0) {
            val allocatedKv = runningSelf.contextLength * kvMbPerToken
            (runningSelf.sizeBytes / mib - allocatedKv)
                .coerceAtLeast(model.sizeBytes / mib * 0.85)
        } else {
            model.sizeBytes / mib
        }

        val availableMb = serverRamMb - overheadMb - modelMb - otherLoadedMb
        val safety = 1.2
        val rawSafe = if (availableMb > 384) {
            floor(availableMb / (kvMbPerToken * safety)).toInt()
        } else {
            0
        }
        val safeByRam = rawSafe.coerceIn(2048, maxContext)
        val recommended = roundDown(
            min(safeByRam, ceiling).coerceAtLeast(2048),
            512,
        )

        val reason = when {
            availableMb <= 384 ->
                "Свободной RAM почти нет — выбран безопасный минимум 2K. Выгрузите другие модели или добавьте память."
            ceiling < safeByRam ->
                "Ограничено потолком авто-контекста ${formatContext(ceiling)}."
            otherLoadedMb > 0 ->
                "Учтены другие загруженные модели: −${otherLoadedMb.toInt()} МБ."
            details == null ->
                "Архитектура модели недоступна — использована консервативная оценка KV-кэша."
            else ->
                "Контекст подобран с запасом 20% под KV-кэш и служебные нужды Ollama."
        }

        return ContextPlan(
            model = model.name,
            recommendedContext = recommended,
            maxContext = maxContext,
            ceiling = ceiling,
            modelMb = modelMb,
            overheadMb = overheadMb,
            otherLoadedMb = otherLoadedMb,
            availableMb = availableMb,
            kvMbPerToken = kvMbPerToken,
            estimatedKvMb = recommended * kvMbPerToken,
            serverRamGb = settings.serverRamGb,
            deviceRamMb = device.totalRamMb,
            deviceAvailableMb = device.availableRamMb,
            safeByRam = safeByRam,
            reason = reason,
            reliable = details?.kvBytesPerToken != null,
            kvSource = kvSource,
        )
    }

    fun manualPlan(
        model: OllamaModel,
        details: ModelDetails?,
        settings: AppSettings,
        running: List<RunningModel>,
        device: DeviceSnapshot,
        context: Int,
    ): ContextPlan {
        val base = plan(model, details, settings, running, device)
        val maxContext = base.maxContext
        val chosen = context.coerceIn(2048, maxContext)
        val estimatedKv = chosen * base.kvMbPerToken
        return base.copy(
            recommendedContext = chosen,
            estimatedKvMb = estimatedKv,
            reason = "Ручной режим: ${formatContext(chosen)}. Авто-контекст выключен.",
        )
    }

    fun estimateTokens(text: String): Int = max(1, (text.length / 2.4).toInt())

    fun contextUsage(messages: List<Message>, plan: ContextPlan?, extraChars: Int = 0): Float {
        if (plan == null || plan.recommendedContext <= 0) return 0f
        val chars = messages.sumOf { it.content.length + (it.thinking?.length ?: 0) } + extraChars
        val tokens = max(1, (chars / 2.4).toInt())
        return (tokens.toFloat() / plan.recommendedContext).coerceIn(0f, 1f)
    }

    private fun heuristicKvMbPerToken(model: OllamaModel): Double {
        // Rough fallback: quantized weights correlate with the architecture size.
        // A 4B Q4 model is usually around 0.03-0.15 MB/token at f16 KV cache.
        val modelMb = model.sizeBytes / 1_048_576.0
        return (modelMb / 40_000.0).coerceIn(0.02, 0.9)
    }

    private fun roundDown(value: Int, step: Int): Int = (value / step) * step
}
