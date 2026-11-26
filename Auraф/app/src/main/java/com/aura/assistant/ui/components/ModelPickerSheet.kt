package com.aura.assistant.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aura.assistant.data.AppSettings
import com.aura.assistant.data.ContextPlan
import com.aura.assistant.data.OllamaModel
import com.aura.assistant.data.RunningModel
import com.aura.assistant.data.formatContext

@Composable
fun ModelPickerSheet(
    models: List<OllamaModel>,
    running: List<RunningModel>,
    selectedModel: String,
    plan: ContextPlan?,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onAutoContextChange: (Boolean) -> Unit,
    onCeilingChange: (Int) -> Unit,
    onManualContextChange: (Int) -> Unit,
    onWarmUp: () -> Unit,
    warming: Boolean,
    warmUpText: String?,
    onManageModels: () -> Unit,
    onRefresh: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val filtered = remember(models, query) {
        if (query.isBlank()) models
        else models.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.family?.contains(query, ignoreCase = true) == true
        }
    }
    val current = models.firstOrNull { it.name == selectedModel }
    val loadedNames = running.map { it.name }.toSet()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant, CircleShape)
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Модель", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Локальный интеллект на вашем сервере",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onRefresh, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", modifier = Modifier.size(19.dp))
                }
            }
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Поиск модели", style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(19.dp))
                },
                shape = RoundedCornerShape(15.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            )
            Spacer(Modifier.height(12.dp))

            if (filtered.isEmpty()) {
                EmptyHint(
                    title = "Модели не найдены",
                    body = "Проверьте подключение к Ollama или скачайте модель в разделе «Модели».",
                    icon = Icons.Rounded.Memory,
                )
            } else {
                Column {
                    filtered.forEach { model ->
                        ModelRow(
                            model = model,
                            selected = model.name == selectedModel,
                            loaded = loadedNames.contains(model.name),
                            onClick = { onSelect(model.name) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            AuraCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
                if (current == null) {
                    Text(
                        "Выберите модель, чтобы увидеть расчёт контекста.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            current.shortName,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (loadedNames.contains(current.name)) {
                            Badge("в памяти", MaterialTheme.colorScheme.secondary)
                        }
                    }
                    Text(
                        current.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    if (plan != null) {
                        ContextGauge(plan = plan)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Считаю KV-кэш и свободную память…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    AuraSwitchRow(
                        title = "Авто-контекст",
                        subtitle = "Aura подбирает окно под RAM сервера и архитектуру модели",
                        checked = settings.autoContext,
                        onCheckedChange = onAutoContextChange,
                        icon = Icons.Rounded.Bolt,
                    )
                    if (settings.autoContext) {
                        Text(
                            "Потолок авто-контекста",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppSettings.CONTEXT_CEILINGS.forEach { ceiling ->
                                AuraChip(
                                    text = formatContext(ceiling),
                                    selected = settings.autoContextCeiling == ceiling,
                                    onClick = { onCeilingChange(ceiling) },
                                )
                            }
                        }
                    } else {
                        val maxManual = (plan?.maxContext ?: 65536).coerceAtLeast(2048)
                        val value = settings.manualContext.coerceIn(2048, maxManual)
                        Row {
                            Text(
                                "Окно контекста",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                formatContext(value),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = value.toFloat(),
                            onValueChange = { onManualContextChange(it.toInt()) },
                            valueRange = 2048f..maxManual.toFloat(),
                            steps = 24,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GradientButton(
                            text = if (warming) "Загружаю…" else "Загрузить в память",
                            icon = Icons.Rounded.Memory,
                            enabled = !warming,
                            onClick = onWarmUp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (warmUpText != null) {
                        Spacer(Modifier.height(7.dp))
                        Text(
                            warmUpText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AuraChip(
                    text = "Все модели",
                    icon = Icons.Rounded.Memory,
                    onClick = onManageModels,
                    modifier = Modifier.weight(1f),
                )
                GradientButton(
                    text = "Использовать",
                    icon = Icons.Rounded.Check,
                    enabled = current != null,
                    onClick = {
                        if (current != null) {
                            onSelect(current.name)
                            onDismiss()
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun ModelRow(
    model: OllamaModel,
    selected: Boolean,
    loaded: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) scheme.primary.copy(alpha = 0.11f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(scheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Memory,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    model.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (loaded) {
                    Spacer(Modifier.width(6.dp))
                    StatusDot(scheme.secondary)
                }
            }
            Text(
                "${model.sizeLabel} · ${model.contextLabel} · ${model.parameterSize ?: "?"} ${model.quantization ?: ""}",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
        }
    }
}
