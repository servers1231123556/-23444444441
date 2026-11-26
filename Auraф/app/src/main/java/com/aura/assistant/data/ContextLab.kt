package com.aura.assistant.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min

/**
 * Real-world context measurement.
 *
 * The autopilot can estimate the KV-cache from the architecture, but Ollama's actual
 * memory usage depends on the backend, mmproj, graph buffers and the runtime. This lab
 * loads the selected model twice (2K and a probe window), reads /api/ps before and after,
 * and derives the empirical bytes-per-token. The measurement is then used to build a
 * fit table for every popular context size.
 */
class ContextLab(
    private val client: OllamaClient,
    private val server: ServerRepository,
) {

    suspend fun measure(
        model: OllamaModel,
        settings: AppSettings,
        onStep: suspend (String) -> Unit,
    ): ContextMeasurement {
        val serverRamBytes = settings.serverRamGb.toLong() * 1024L * 1024L * 1024L
        val mib = 1_048_576.0
        val overheadMb = when {
            settings.serverRamGb <= 6 -> 768.0
            settings.serverRamGb <= 12 -> 1280.0
            else -> 1536.0
        }
        val details = server.details(model.name) ?: server.cachedDetails(model.name)
        val maxModelContext = (details?.contextLength ?: model.contextLength ?: 8192)
            .coerceAtLeast(2048)

        try {
            onStep("Читаю архитектуру ${model.shortName}…")
            delay(250)

            onStep("Выгружаю конфликтующие модели…")
            // Free memory of other resident models only if the user asked for an accurate
            // measurement. Keeping them is safer, but a big neighbour can distort the delta.
            val otherBefore = client.running().filter { it.name != model.name }
            val otherLoadedBytes = otherBefore.sumOf { it.sizeBytes }
            val availableForModel = serverRamBytes - overheadMb.toLong() * 1024L * 1024L - otherLoadedBytes
            if (availableForModel <= 0) {
                return failed(
                    model = model.name,
                    serverRamBytes = serverRamBytes,
                    details = details,
                    error = "На сервере уже занято слишком много памяти. Выгрузите другие модели и повторите измерение.",
                )
            }

            onStep("Загружаю модель с ctx 2K…")
            val baseline = 2048
            val baselineResult = client.warmUp(model.name, baseline)
            if (!baselineResult.success) {
                return failed(
                    model = model.name,
                    serverRamBytes = serverRamBytes,
                    details = details,
                    error = baselineResult.error ?: "Не удалось загрузить модель с ctx 2K",
                )
            }
            delay(450)
            val baselineRunning = client.running().firstOrNull { it.name == model.name }
            val baselineBytes = baselineRunning?.sizeBytes?.takeIf { it > 0 }
                ?: (model.sizeBytes + baseline * (details?.kvBytesPerToken ?: 0L))
            onStep("2K загружено: ${formatBytes(baselineBytes)}")

            val ceiling = settings.autoContextCeiling.coerceIn(2048, maxModelContext)
            val probe = min(
                listOf(maxModelContext, ceiling, 16_384).min(),
                max(baseline * 2, 8_192),
            ).coerceAtLeast(4096).coerceAtMost(maxModelContext)
            var probeContext = probe
            var probeBytes = baselineBytes
            if (probeContext > baseline) {
                onStep("Загружаю модель с ctx ${formatContext(probeContext)}…")
                val probeResult = client.warmUp(model.name, probeContext)
                if (!probeResult.success) {
                    return failed(
                        model = model.name,
                        serverRamBytes = serverRamBytes,
                        details = details,
                        error = probeResult.error ?: "Не удалось загрузить модель с ctx ${formatContext(probeContext)}",
                    )
                }
                delay(450)
                val probeRunning = client.running().firstOrNull { it.name == model.name }
                probeBytes = probeRunning?.sizeBytes?.takeIf { it > 0 } ?: baselineBytes
                if (probeRunning?.contextLength != null && probeRunning.contextLength > 0) {
                    probeContext = probeRunning.contextLength
                }
                onStep("${formatContext(probeContext)} загружено: ${formatBytes(probeBytes)}")
            }

            val measured = if (probeContext > baseline && probeBytes > baselineBytes) {
                (probeBytes - baselineBytes) / (probeContext - baseline)
            } else null
            val theoretical = details?.kvBytesPerToken
            val effective = measured
                ?.takeIf { it in 512..1_048_576 }
                ?: theoretical
                ?: (model.sizeBytes / 40_000L).coerceIn(4_096L, 1_048_576L)

            val baseBytes = (baselineBytes - baseline * effective)
                .coerceAtLeast((model.sizeBytes * 0.82).toLong())
            val otherLoaded = client.running()
                .filter { it.name != model.name }
                .sumOf { it.sizeBytes }
            val usable = serverRamBytes - overheadMb.toLong() * 1024L * 1024L - otherLoaded - baseBytes
            val maxByRam = if (usable > 0 && effective > 0) {
                (usable / effective).toInt().coerceAtLeast(0)
            } else 0
            val ceilingContext = settings.autoContextCeiling.coerceIn(2048, maxModelContext)
            val maxContext = min(
                maxModelContext,
                min(ceilingContext, maxByRam.takeIf { it > 0 } ?: 2048),
            ).coerceAtLeast(2048)
            val recommended = roundDown((maxContext * 0.9).toInt(), 512)
                .coerceIn(2048, maxContext)

            onStep("Считаю таблицу контекстов…")
            val fits = buildFitTable(
                maxModelContext = maxModelContext,
                baseBytes = baseBytes,
                otherLoadedBytes = otherLoaded,
                overheadBytes = overheadMb.toLong() * 1024L * 1024L,
                perToken = effective,
                serverRamBytes = serverRamBytes,
            )

            var finalContext = probeContext
            var finalBytes = probeBytes
            // Verify the recommendation only when it is bigger than the probe and clearly
            // inside the safe zone. This keeps the lab from OOM-ing the server.
            if (recommended > probeContext + 1024 && recommended <= 32_768) {
                val predicted = baseBytes + recommended * effective + otherLoaded +
                    overheadMb.toLong() * 1024L * 1024L
                if (predicted < serverRamBytes * 0.82) {
                    onStep("Проверяю рекомендованный ctx ${formatContext(recommended)}…")
                    val verify = client.warmUp(model.name, recommended)
                    if (verify.success) {
                        delay(450)
                        val running = client.running().firstOrNull { it.name == model.name }
                        if (running != null && running.sizeBytes > 0) {
                            finalContext = running.contextLength.takeIf { it > 0 } ?: recommended
                            finalBytes = running.sizeBytes
                            onStep("Готово: ${formatContext(finalContext)} · ${formatBytes(finalBytes)}")
                        }
                    }
                }
            }

            return ContextMeasurement(
                model = model.name,
                serverRamBytes = serverRamBytes,
                modelBytes = baseBytes,
                overheadBytes = overheadMb.toLong() * 1024L * 1024L,
                otherLoadedBytes = otherLoaded,
                baselineContext = baseline,
                baselineBytes = baselineBytes,
                probeContext = probeContext,
                probeBytes = probeBytes,
                measuredBytesPerToken = measured?.takeIf { it in 512..1_048_576 },
                theoreticalBytesPerToken = theoretical,
                effectiveBytesPerToken = effective,
                maxContext = maxModelContext,
                recommendedContext = recommended,
                fits = fits,
                finalContext = finalContext,
                finalBytes = finalBytes,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return failed(
                model = model.name,
                serverRamBytes = serverRamBytes,
                details = details,
                error = e.message ?: "Не удалось измерить контекст",
            )
        }
    }

    private fun buildFitTable(
        maxModelContext: Int,
        baseBytes: Long,
        otherLoadedBytes: Long,
        overheadBytes: Long,
        perToken: Long,
        serverRamBytes: Long,
    ): List<ContextFit> {
        val contexts = (listOf(2048, 4096, 8192, 16_384, 32_768, 65_536, 131_072, 262_144) +
            maxModelContext)
            .filter { it in 2048..maxModelContext }
            .distinct()
            .sorted()
        return contexts.map { context ->
            val kv = context * perToken
            val total = baseBytes + kv + otherLoadedBytes + overheadBytes
            ContextFit(
                context = context,
                kvBytes = kv,
                totalBytes = total,
                fits = total <= serverRamBytes,
                safe = total <= (serverRamBytes * 0.85).toLong(),
            )
        }
    }

    private fun failed(
        model: String,
        serverRamBytes: Long,
        details: ModelDetails?,
        error: String,
    ): ContextMeasurement {
        val perToken = details?.kvBytesPerToken ?: 32_768L
        return ContextMeasurement(
            model = model,
            serverRamBytes = serverRamBytes,
            modelBytes = 0,
            overheadBytes = 0,
            otherLoadedBytes = 0,
            baselineContext = 0,
            baselineBytes = 0,
            probeContext = 0,
            probeBytes = 0,
            measuredBytesPerToken = null,
            theoreticalBytesPerToken = details?.kvBytesPerToken,
            effectiveBytesPerToken = perToken,
            maxContext = details?.contextLength ?: 8192,
            recommendedContext = 2048,
            fits = emptyList(),
            error = error,
        )
    }

    private fun roundDown(value: Int, step: Int): Int = (value / step) * step
}
