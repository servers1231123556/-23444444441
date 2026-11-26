package com.aura.assistant.ui.screens.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.assistant.data.Chat
import com.aura.assistant.data.PromptRepository
import com.aura.assistant.data.ServerStatus
import com.aura.assistant.data.relativeTime
import com.aura.assistant.ui.components.AnimatedDots
import com.aura.assistant.ui.components.AuraCard
import com.aura.assistant.ui.components.AuraChip
import com.aura.assistant.ui.components.AuraOrb
import com.aura.assistant.ui.components.AuraWordmark
import com.aura.assistant.ui.components.EmptyHint
import com.aura.assistant.ui.components.GradientButton
import com.aura.assistant.ui.components.SectionHeader
import com.aura.assistant.ui.components.StatusDot
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Composable
fun HomeScreen(
    state: HomeUiState,
    onQueryChange: (String) -> Unit,
    onFilterChange: (ChatFilter) -> Unit,
    onNewChat: (String?) -> Unit,
    onOpenChat: (Long, String?) -> Unit,
    onRefresh: () -> Unit,
    onRename: (Long, String) -> Unit,
    onTogglePin: (Chat) -> Unit,
    onToggleArchive: (Chat) -> Unit,
    onDelete: (Chat) -> Unit,
    onDismissError: () -> Unit,
    onConsumeCreatedChat: () -> Unit,
) {
    var renaming by remember { mutableStateOf<Chat?>(null) }
    var deleting by remember { mutableStateOf<Chat?>(null) }
    var menuFor by remember { mutableStateOf<Long?>(null) }
    var heroVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { heroVisible = true }
    LaunchedEffect(state.createdChat) {
        state.createdChat?.let {
            onOpenChat(it.id, it.prompt)
            onConsumeCreatedChat()
        }
    }

    val hour = remember { LocalTime.now().hour }
    val greeting = when (hour) {
        in 5..11 -> "Доброе утро"
        in 12..17 -> "Добрый день"
        in 18..22 -> "Добрый вечер"
        else -> "Доброй ночи"
    }
    val groups = remember(state.filteredChats) { groupChats(state.filteredChats) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AuraWordmark()
                    Spacer(Modifier.weight(1f))
                    ConnectionPill(state, onRefresh)
                }
            }

            item {
                AnimatedVisibility(
                    visible = heroVisible,
                    enter = fadeIn(tween(550)) + slideInVertically(tween(550)) { it / 8 },
                ) {
                    HeroCard(
                        greeting = greeting,
                        state = state,
                        onNewChat = { onNewChat(null) },
                    )
                }
            }

            if (state.error != null) {
                item {
                    ErrorBanner(state.error, onDismissError, onRefresh)
                }
            }

            item {
                SectionHeader(
                    title = "Быстрый старт",
                    subtitle = "Готовые сценарии — открой и продолжи",
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(PromptRepository.BUILT_INS.take(6), key = { it.id }) { prompt ->
                        PromptCard(prompt.emoji, prompt.title, prompt.body) {
                            onNewChat(prompt.body)
                        }
                    }
                }
            }

            if (state.chats.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("Поиск по диалогам", style = MaterialTheme.typography.bodyMedium) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(19.dp))
                        },
                        trailingIcon = {
                            if (state.query.isNotBlank()) {
                                IconButton(onClick = { onQueryChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Очистить", modifier = Modifier.size(17.dp))
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f),
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        AuraChip("Все", state.filter == ChatFilter.ALL, { onFilterChange(ChatFilter.ALL) })
                        AuraChip("Закреплённые", state.filter == ChatFilter.PINNED, { onFilterChange(ChatFilter.PINNED) })
                        AuraChip("Архив", state.filter == ChatFilter.ARCHIVED, { onFilterChange(ChatFilter.ARCHIVED) })
                    }
                }
            }

            if (state.filteredChats.isEmpty()) {
                item {
                    EmptyHint(
                        title = if (state.query.isBlank()) "Пока тихо" else "Ничего не найдено",
                        body = if (state.query.isBlank()) {
                            "Создайте первый диалог — Aura уже подключена к вашему Ollama."
                        } else {
                            "Попробуйте другой запрос или сбросьте фильтр."
                        },
                        icon = Icons.Rounded.ChatBubbleOutline,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            } else {
                groups.forEach { (label, chats) ->
                    item(key = "header_$label") {
                        SectionHeader(
                            title = label,
                            modifier = Modifier.padding(top = 4.dp),
                            action = {
                                Text(
                                    "${chats.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        )
                    }
                    items(chats, key = { it.id }) { chat ->
                        ChatRow(
                            chat = chat,
                            menuOpen = menuFor == chat.id,
                            onOpen = { onOpenChat(chat.id, null) },
                            onMenu = { menuFor = if (menuFor == chat.id) null else chat.id },
                            onDismissMenu = { menuFor = null },
                            onPin = { onTogglePin(chat); menuFor = null },
                            onArchive = { onToggleArchive(chat); menuFor = null },
                            onRename = { renaming = chat; menuFor = null },
                            onDelete = { deleting = chat; menuFor = null },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { onNewChat(null) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 86.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = Color.White,
            shape = CircleShape,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Новый диалог", modifier = Modifier.size(26.dp))
        }
    }

    renaming?.let { chat ->
        RenameDialog(
            initial = chat.title,
            onDismiss = { renaming = null },
            onConfirm = { title ->
                onRename(chat.id, title)
                renaming = null
            },
        )
    }
    deleting?.let { chat ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Удалить диалог?") },
            text = { Text("«${chat.title}» и все сообщения будут удалены безвозвратно.") },
            confirmButton = {
                TextButton(onClick = { onDelete(chat); deleting = null }) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Отмена") } },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
}

@Composable
private fun HeroCard(greeting: String, state: HomeUiState, onNewChat: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        scheme.primary.copy(alpha = 0.20f),
                        scheme.tertiary.copy(alpha = 0.10f),
                        scheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    )
                )
            )
            .padding(20.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AuraOrb(size = 66.dp, state = if (state.server.status == ServerStatus.LOADING) com.aura.assistant.ui.components.OrbState.THINKING else com.aura.assistant.ui.components.OrbState.IDLE)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        greeting,
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.secondary,
                    )
                    Text(
                        "Я Aura.",
                        style = MaterialTheme.typography.headlineLarge,
                        color = scheme.onSurface,
                    )
                    Text(
                        "Локальный ИИ на вашем сервере. Приватно и без облака.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GradientButton(
                    text = "Новый диалог",
                    icon = Icons.Rounded.Add,
                    onClick = onNewChat,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                AuraChip(
                    text = "Авто-контекст",
                    icon = Icons.Rounded.Bolt,
                    selected = true,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(
                    color = when (state.server.status) {
                        ServerStatus.ONLINE -> scheme.secondary
                        ServerStatus.OFFLINE -> scheme.error
                        else -> scheme.primary
                    },
                    pulsing = state.server.status == ServerStatus.LOADING,
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    when (state.server.status) {
                        ServerStatus.ONLINE ->
                            "Ollama ${state.server.version ?: ""} · ${state.server.models.size} моделей · ${state.server.running.size} в памяти"
                        ServerStatus.OFFLINE -> "Сервер недоступен · проверьте соединение"
                        ServerStatus.LOADING -> "Подключаюсь к Ollama…"
                        ServerStatus.IDLE -> "Подключение…"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (state.server.status == ServerStatus.LOADING) {
                    Spacer(Modifier.width(7.dp))
                    AnimatedDots()
                }
            }
        }
    }
}

@Composable
private fun ConnectionPill(state: HomeUiState, onRefresh: () -> Unit) {
    val online = state.server.status == ServerStatus.ONLINE
    AuraChip(
        text = if (online) "online" else if (state.server.status == ServerStatus.LOADING) "…" else "offline",
        icon = if (online) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
        selected = online,
        accent = if (online) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
        onClick = onRefresh,
    )
}

@Composable
private fun PromptCard(emoji: String, title: String, body: String, onClick: () -> Unit) {
    AuraCard(
        modifier = Modifier.width(174.dp),
        onClick = onClick,
        contentPadding = PaddingValues(13.dp),
    ) {
        Text(emoji, fontSize = 23.sp)
        Spacer(Modifier.height(6.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(3.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(
    chat: Chat,
    menuOpen: Boolean,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onPin: () -> Unit,
    onArchive: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(scheme.surfaceContainerHigh.copy(alpha = 0.88f))
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = onMenu,
                )
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(43.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                scheme.primary.copy(alpha = 0.20f),
                                scheme.tertiary.copy(alpha = 0.12f),
                            )
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    chat.model.substringAfterLast('/').take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (chat.pinned) {
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        chat.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    chat.preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        relativeTime(chat.updatedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text("·", color = scheme.onSurfaceVariant.copy(alpha = 0.4f))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        chat.model.substringAfterLast('/').take(24),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.secondary.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onMenu, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Rounded.MoreHoriz,
                    contentDescription = "Действия",
                    tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = onDismissMenu,
            containerColor = scheme.surfaceContainerHigh,
        ) {
            DropdownMenuItem(
                text = { Text(if (chat.pinned) "Открепить" else "Закрепить") },
                onClick = onPin,
                leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
            )
            DropdownMenuItem(
                text = { Text(if (chat.archived) "Вернуть из архива" else "В архив") },
                onClick = onArchive,
                leadingIcon = { Icon(Icons.Rounded.Archive, contentDescription = null) },
            )
            DropdownMenuItem(
                text = { Text("Переименовать") },
                onClick = onRename,
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
            )
            DropdownMenuItem(
                text = { Text("Удалить", color = scheme.error) },
                onClick = onDelete,
                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = scheme.error) },
            )
        }
    }
}

@Composable
private fun RenameDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Переименовать диалог") },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it.take(80) },
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.trim().ifBlank { "Новый диалог" }) }) {
                Text("Сохранить")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

@Composable
private fun ErrorBanner(error: String, onDismiss: () -> Unit, onRefresh: () -> Unit) {
    AuraCard(borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.4f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.WifiOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text("Нет связи с Ollama", style = MaterialTheme.typography.titleSmall)
                Text(
                    error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Повторить", modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Закрыть", modifier = Modifier.size(17.dp))
            }
        }
    }
}

private fun groupChats(chats: List<Chat>): List<Pair<String, List<Chat>>> {
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    val buckets = linkedMapOf(
        "Сегодня" to ArrayList<Chat>(),
        "Вчера" to ArrayList<Chat>(),
        "Ранее" to ArrayList<Chat>(),
    )
    chats.forEach { chat ->
        val date = Instant.ofEpochMilli(chat.updatedAt).atZone(zone).toLocalDate()
        when {
            date == today -> buckets["Сегодня"]!!.add(chat)
            date == today.minusDays(1) -> buckets["Вчера"]!!.add(chat)
            else -> buckets["Ранее"]!!.add(chat)
        }
    }
    return buckets.filter { it.value.isNotEmpty() }.map { it.key to it.value }
}
