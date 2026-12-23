package io.github.mangi.eta.ui.screens.meeting

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.res.stringResource
import io.github.mangi.eta.ui.adaptive.EtaDimens
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.rememberCoroutineScope
import io.github.mangi.eta.agent.meeting.MeetingModelSpeaker
import io.github.mangi.eta.agent.model.AgentModelClient
import io.github.mangi.eta.data.datastore.SettingsDataStore
import io.github.mangi.eta.data.repository.ProviderRepository
import io.github.mangi.eta.data.repository.RuntimeConfigRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.meeting.Meeting
import io.github.mangi.eta.agent.meeting.MeetingParticipant
import io.github.mangi.eta.agent.meeting.MeetingParticipantParser
import io.github.mangi.eta.agent.meeting.MeetingPolicy
import io.github.mangi.eta.agent.meeting.MeetingRunner
import io.github.mangi.eta.agent.meeting.MeetingPrompts
import io.github.mangi.eta.agent.meeting.MeetingStatus
import io.github.mangi.eta.agent.meeting.MeetingStore
import java.util.UUID

/**
 * 多智能体会议列表：新建（标题/议题/参与人）与展开看纪要。
 *
 * 这一版只做「看得见」：开会/发言还没接进来，卡片展开显示的是 [MeetingPolicy.minutes]。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MeetingListScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember(context) { MeetingStore(MeetingStore.directory(context)) }
    var meetings by remember { mutableStateOf(store.list()) }
    var showNew by remember { mutableStateOf(false) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var modelOptions by remember { mutableStateOf<List<MeetingModelOption>>(emptyList()) }
    var modelEditing by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val clipboard = LocalClipboardManager.current
    var copiedId by remember { mutableStateOf<String?>(null) }
    var personaEditing by remember { mutableStateOf<Pair<String, Int>?>(null) }
    LaunchedEffect(Unit) {
        modelOptions = withContext(Dispatchers.IO) {
            runCatching {
                ProviderRepository.allProviders().flatMap { provider ->
                    provider.models.filter { it.isEnabled }.map { model ->
                        MeetingModelOption(
                            providerId = provider.id,
                            modelId = model.id,
                            label = provider.name + " · " + model.displayName.ifBlank { model.modelId },
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }

    suspend fun resolveConfig(participant: MeetingParticipant): AgentModelClient.ModelConfig? {
        if (participant.providerId.isNotBlank() && participant.modelId.isNotBlank()) {
            return RuntimeConfigRepository.configForProviderAndModel(participant.providerId, participant.modelId)
        }
        val settings = SettingsDataStore.settings()
        val providerId = settings.selectedProviderId.orEmpty()
        val modelId = settings.selectedModelId.orEmpty()
        if (providerId.isBlank() || modelId.isBlank()) return null
        return RuntimeConfigRepository.configForProviderAndModel(providerId, modelId)
    }

    fun startRun(meeting: Meeting, toEnd: Boolean) {
        if (busy) return
        busy = true
        errorText = null
        scope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    var current = meeting
                    val maxTurns = if (toEnd) {
                        MeetingPolicy.MAX_PARTICIPANTS * MeetingPolicy.MAX_ROUNDS
                    } else 1
                    var done = 0
                    while (done < maxTurns) {
                        val plan = MeetingPolicy.nextTurn(current) ?: break
                        val participant = current.participants[plan.speakerIndex]
                        val config = resolveConfig(participant)
                            ?: error("参与人「${participant.name}」没有可用模型")
                        val speaker = MeetingModelSpeaker(configFor = { _ -> config })
                        val runner = MeetingRunner { prompt -> speaker.speakFor(participant)(prompt) }
                        val next = runner.runTurn(current, System.currentTimeMillis())
                        if (next === current) break
                        current = next
                        done++
                    }
                    // 收尾后让主持人归纳一次决议（只补一次；失败就不能空着，直接报给上层）。
                    if (current.status == MeetingStatus.CONCLUDED && current.resolution.isBlank()) {
                        val moderator = current.participants.first()
                        val config = resolveConfig(moderator)
                            ?: error("参与人「${moderator.name}」没有可用模型")
                        val speaker = MeetingModelSpeaker(configFor = { _ -> config })
                        val prompt = MeetingPrompts.moderatorSummary(current)
                        val reply = speaker.speakFor(moderator)(prompt)
                        if (reply.isNotBlank()) {
                            current = MeetingPolicy.conclude(current, reply, System.currentTimeMillis())
                        }
                    }
                    current
                }
            }
            outcome.onSuccess { updated ->
                if (updated !== meeting) store.save(updated)
                meetings = store.list()
                expandedId = updated.id
            }.onFailure { failure ->
                errorText = failure.message ?: failure.javaClass.simpleName
            }
            busy = false
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            TopAppBar(
                title = { M3Text(stringResource(R.string.meeting_list_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    IconButton(onClick = { showNew = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.meeting_new))
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            errorText?.let { message ->
                M3Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = EtaDimens.SpaceLg),
                )
            }
            if (meetings.isEmpty()) {
                M3Text(
                    text = stringResource(R.string.meeting_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(EtaDimens.SpaceLg),
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(EtaDimens.SpaceLg),
                    verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceMd),
                ) {
                    items(meetings, key = { it.id }) { meeting ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                expandedId = if (expandedId == meeting.id) null else meeting.id
                            },
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(EtaDimens.SpaceMd)) {
                                M3Text(
                                    text = meeting.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                )
                                M3Text(
                                    text = meeting.topic.ifBlank { "—" } + " · " +
                                        meeting.participants.joinToString("、") { it.name },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                )
                                if (expandedId == meeting.id) {
                                    meeting.participants.forEachIndexed { index, participant ->
                                        val label = modelOptions.firstOrNull {
                                            it.providerId == participant.providerId &&
                                                it.modelId == participant.modelId
                                        }?.label ?: if (participant.modelId.isBlank()) {
                                            stringResource(R.string.meeting_model_default)
                                        } else participant.modelId
                                        TextButton(onClick = { modelEditing = meeting.id to index }) {
                                            M3Text(participant.name + " · " + label)
                                        }
                                        TextButton(onClick = { personaEditing = meeting.id to index }) {
                                            M3Text(
                                                participant.persona.ifBlank {
                                                    stringResource(R.string.meeting_add_persona)
                                                },
                                            )
                                        }
                                    }
                                    M3Text(
                                        text = MeetingPolicy.minutes(meeting),
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(top = EtaDimens.SpaceSm),
                                    )
                                    if (MeetingPolicy.nextTurn(meeting) == null) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            M3Text(
                                                text = stringResource(R.string.meeting_concluded),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            // 已收尾但决议还空着：给一个补生成入口，否则旧会议永远补不出决议。
                                            if (meeting.resolution.isBlank()) {
                                                TextButton(
                                                    onClick = { startRun(meeting, toEnd = false) },
                                                    enabled = !busy,
                                                ) { M3Text(stringResource(R.string.meeting_resolution)) }
                                            }
                                            // 复制成一场新会议：清掉 turns 与决议，参与人/轮数原样保留。
                                            TextButton(
                                                onClick = {
                                                    val now = System.currentTimeMillis()
                                                    val restarted = store.save(
                                                        meeting.copy(
                                                            id = UUID.randomUUID().toString(),
                                                            status = MeetingStatus.DRAFT,
                                                            turns = emptyList(),
                                                            resolution = "",
                                                            createdAtMs = now,
                                                            updatedAtMs = now,
                                                        ),
                                                    )
                                                    meetings = store.list()
                                                    expandedId = restarted.id
                                                },
                                            ) { M3Text(stringResource(R.string.meeting_restart)) }
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.padding(top = EtaDimens.SpaceSm),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            TextButton(
                                                onClick = { startRun(meeting, toEnd = false) },
                                                enabled = !busy,
                                            ) { M3Text(stringResource(R.string.meeting_step)) }
                                            TextButton(
                                                onClick = { startRun(meeting, toEnd = true) },
                                                enabled = !busy,
                                            ) { M3Text(stringResource(R.string.meeting_run_all)) }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            TextButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(MeetingPolicy.minutes(meeting)))
                                                    copiedId = meeting.id
                                                },
                                            ) { M3Text(stringResource(R.string.meeting_copy_minutes)) }
                                            if (copiedId == meeting.id) {
                                                M3Text(
                                                    text = stringResource(R.string.meeting_copied),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        TextButton(
                                            onClick = {
                                                store.delete(meeting.id)
                                                meetings = store.list()
                                                if (expandedId == meeting.id) expandedId = null
                                            },
                                        ) { M3Text(stringResource(R.string.meeting_delete)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNew) {
        NewMeetingDialog(
            onDismiss = { showNew = false },
            onCreate = { title, topic, participants, maxRounds ->
                if (title.isNotBlank() &&
                    participants.size in MeetingPolicy.MIN_PARTICIPANTS..MeetingPolicy.MAX_PARTICIPANTS
                ) {
                    val now = System.currentTimeMillis()
                    val saved = store.save(
                        Meeting(
                            id = UUID.randomUUID().toString(),
                            title = title.trim(),
                            topic = topic.trim(),
                            participants = participants,
                            maxRounds = maxRounds,
                            createdAtMs = now,
                            updatedAtMs = now,
                        ),
                    )
                    meetings = store.list()
                    expandedId = saved.id
                    showNew = false
                }
            },
        )
    }

    // 不要在组合期回写状态：target 没了就直接不渲染对话框（下次刷新自然清掉）。
    modelEditing?.let { editing ->
        val meetingId = editing.first
        val index = editing.second
        val target = meetings.firstOrNull { it.id == meetingId }
        if (target != null) {
            MeetingModelDialog(
                options = modelOptions,
                onDismiss = { modelEditing = null },
                onPick = { option ->
                    val parts = target.participants.toMutableList()
                    val current = parts.getOrNull(index)
                    if (current != null) {
                        parts[index] = current.copy(
                            providerId = option?.providerId.orEmpty(),
                            modelId = option?.modelId.orEmpty(),
                        )
                        store.save(target.copy(participants = parts, updatedAtMs = System.currentTimeMillis()))
                        meetings = store.list()
                    }
                    modelEditing = null
                },
            )
        }
    }

    personaEditing?.let { editing ->
        val target = meetings.firstOrNull { it.id == editing.first }
        val current = target?.participants?.getOrNull(editing.second)
        if (target != null && current != null) {
            MeetingPersonaDialog(
                initial = current.persona,
                onDismiss = { personaEditing = null },
                onSave = { text ->
                    val parts = target.participants.toMutableList()
                    parts[editing.second] = parts[editing.second].copy(persona = text.trim())
                    store.save(target.copy(participants = parts, updatedAtMs = System.currentTimeMillis()))
                    meetings = store.list()
                    personaEditing = null
                },
            )
        }
    }
}

@Composable
private fun MeetingPersonaDialog(
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { M3Text(stringResource(R.string.meeting_persona_edit)) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { M3Text(stringResource(R.string.meeting_persona_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }) { M3Text(stringResource(R.string.meeting_persona_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { M3Text(stringResource(R.string.meeting_cancel)) }
        },
    )
}

@Composable
private fun NewMeetingDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, topic: String, participants: List<MeetingParticipant>, maxRounds: Int) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var names by remember { mutableStateOf("") }
    var rounds by remember { mutableStateOf("3") }
    val parsed = MeetingParticipantParser.parse(names)
    val namesValid = parsed.size in MeetingPolicy.MIN_PARTICIPANTS..MeetingPolicy.MAX_PARTICIPANTS
    val roundsValid = rounds.toIntOrNull()?.let { it in MeetingPolicy.MIN_ROUNDS..MeetingPolicy.MAX_ROUNDS } == true

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { M3Text(stringResource(R.string.meeting_new)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { M3Text(stringResource(R.string.meeting_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { M3Text(stringResource(R.string.meeting_topic_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = names,
                    onValueChange = { names = it },
                    label = { M3Text(stringResource(R.string.meeting_participants_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = rounds,
                    onValueChange = { input -> if (input.length <= 2 && input.all { it.isDigit() }) rounds = input },
                    label = { M3Text(stringResource(R.string.meeting_rounds_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (names.isNotBlank() && !namesValid) {
                    M3Text(
                        text = stringResource(R.string.meeting_invalid_participants),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(title, topic, parsed, rounds.toIntOrNull() ?: MeetingPolicy.MIN_ROUNDS) },
                enabled = title.isNotBlank() && namesValid && roundsValid,
            ) { M3Text(stringResource(R.string.meeting_create)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { M3Text(stringResource(R.string.meeting_cancel)) }
        },
    )
}

@Composable
private fun MeetingModelDialog(
    options: List<MeetingModelOption>,
    onDismiss: () -> Unit,
    onPick: (MeetingModelOption?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { M3Text(stringResource(R.string.meeting_pick_model)) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = EtaDimens.SpaceLg * 20)) {
                item {
                    TextButton(onClick = { onPick(null) }) {
                        M3Text(stringResource(R.string.meeting_model_default))
                    }
                }
                items(options, key = { it.providerId + "/" + it.modelId }) { option ->
                    TextButton(onClick = { onPick(option) }) { M3Text(option.label) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { M3Text(stringResource(R.string.meeting_cancel)) }
        },
    )
}

internal data class MeetingModelOption(
    val providerId: String,
    val modelId: String,
    val label: String,
)
