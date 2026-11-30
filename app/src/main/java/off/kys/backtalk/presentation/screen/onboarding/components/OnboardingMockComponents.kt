package off.kys.backtalk.presentation.screen.onboarding.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import off.kys.backtalk.R
import off.kys.backtalk.plugin.model.DateStyle
import off.kys.backtalk.plugin.model.DividerToken
import off.kys.backtalk.plugin.model.HostAction
import off.kys.backtalk.plugin.model.IconRef
import off.kys.backtalk.plugin.model.JustifyToken
import off.kys.backtalk.plugin.model.NodeButton
import off.kys.backtalk.plugin.model.NodeCard
import off.kys.backtalk.plugin.model.NodeColumn
import off.kys.backtalk.plugin.model.NodeIcon
import off.kys.backtalk.plugin.model.NodeList
import off.kys.backtalk.plugin.model.NodeRow
import off.kys.backtalk.plugin.model.NodeStyle
import off.kys.backtalk.plugin.model.NodeText
import off.kys.backtalk.plugin.model.OpenTarget
import off.kys.backtalk.plugin.model.ShapeToken
import off.kys.backtalk.plugin.model.SpacingToken
import off.kys.backtalk.plugin.model.SurfaceToken
import off.kys.backtalk.plugin.model.Text as DocumentText
import off.kys.backtalk.plugin.model.TextArg
import off.kys.backtalk.plugin.model.TextContent
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.plugin.model.ToneToken
import off.kys.backtalk.plugin.model.ViewNode
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.presentation.event.InputBarEvent
import off.kys.backtalk.presentation.screen.messages.components.MessageBubble
import off.kys.backtalk.presentation.screen.messages.components.StatelessInputBar
import off.kys.backtalk.presentation.screen.viewmode.components.DocumentRenderer
import off.kys.backtalk.presentation.state.messages.InputBarEffect
import off.kys.backtalk.presentation.state.messages.InputBarUiState
import off.kys.backtalk.presentation.status.SchedulingStage

@Composable
fun WelcomeMock() {
    Box(
        modifier = Modifier.height(320.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.round_chat_bubble_outline_24),
            contentDescription = null,
            modifier = Modifier.size(160.dp),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun MessagingMock() {
    val scrollState = rememberScrollState()

    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .verticalScroll(scrollState)
                .padding(start = 16.dp, end = 16.dp, top = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MessageBubble(
                message = OnboardingMocks.messageUi1,
                repliedMessage = null,
                blinkMessageId = null,
                isTop = true,
                isBottom = true,
                selectMode = false,
                isSelected = false,
                onReplyPreviewClick = {},
                onClick = {},
                onLongClick = {},
                hapticFeedbackEnabled = false
            )

            MessageBubble(
                message = OnboardingMocks.messageUi2,
                repliedMessage = OnboardingMocks.messageUi1,
                blinkMessageId = null,
                isTop = true,
                isBottom = true,
                selectMode = false,
                isSelected = false,
                onReplyPreviewClick = {},
                onClick = {},
                onLongClick = {},
                hapticFeedbackEnabled = false
            )

            MessageBubble(
                message = OnboardingMocks.reminderMessageUi,
                repliedMessage = null,
                blinkMessageId = null,
                isTop = true,
                isBottom = true,
                selectMode = false,
                isSelected = false,
                onReplyPreviewClick = {},
                onClick = {},
                onLongClick = {},
                hapticFeedbackEnabled = false
            )

            MessageBubble(
                message = OnboardingMocks.imageMessageUi,
                repliedMessage = null,
                blinkMessageId = null,
                isTop = true,
                isBottom = true,
                selectMode = false,
                isSelected = false,
                onReplyPreviewClick = {},
                onClick = {},
                onLongClick = {},
                hapticFeedbackEnabled = false
            )
        }

        // Visual hint that there is more content below
        if (scrollState.canScrollForward) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                            )
                        )
                    )
            )

            Icon(
                painterResource(R.drawable.round_keyboard_arrow_down_24),
                contentDescription = "Scroll for more",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
fun VoiceMock() {
    Box(
        modifier = Modifier
            .height(320.dp)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        MessageBubble(
            message = OnboardingMocks.voiceMessageUi,
            repliedMessage = null,
            blinkMessageId = null,
            isTop = true,
            isBottom = true,
            selectMode = false,
            isSelected = false,
            onReplyPreviewClick = {},
            onClick = {},
            onLongClick = {},
            hapticFeedbackEnabled = false
        )
    }
}

/**
 * The words the preview row speaks. This is onboarding chrome rather than a plugin's output, so the app
 * writes them itself and hands the renderer plain text — the same route a package takes now that it carries
 * its own translations instead of borrowing the app's.
 */
private class MockViewModeWords(
    val you: String,
    val atYouTimestamp: String,
    val repliesCount: String,
    val copy: String,
    val share: String
)

/** The alternative-reading page: the plugin renderer drawing a canned document, with no VM involved. */
@Composable
fun ViewModesMock() {
    val words = MockViewModeWords(
        you = stringResource(R.string.chat_you),
        atYouTimestamp = stringResource(R.string.onboarding_mock_at_you_timestamp),
        repliesCount = stringResource(R.string.onboarding_mock_replies_count),
        copy = stringResource(R.string.common_copy),
        share = stringResource(R.string.common_share)
    )
    Box(
        modifier = Modifier
            .height(320.dp)
            .fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        DocumentRenderer(
            document = remember(words) { viewModesMockDocument(words) },
            // No package stands behind this id: the preview is the renderer drawing a document the app
            // wrote itself, which is what a view mode gets when it ships no art of its own.
            pluginId = PREVIEW_PLUGIN,
            messages = mapOf("1" to OnboardingMocks.message1),
            onOpen = {},
            onCopy = {},
            onShare = {},
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private const val PREVIEW_PLUGIN = "preview"

private fun viewModesMockDocument(words: MockViewModeWords) = ViewDocument(
    title = null,
    emptyText = null,
    rows = listOf(
        NodeList(
            key = null,
            style = NodeStyle(gap = SpacingToken.NORMAL),
            sticky = false,
            title = null,
            children = listOf(mockThreadCard(words))
        )
    )
)

/** The shape a view mode row is made of: a box that frames itself, with an avatar, the post and a bar of
 * verbs inside it — the primitives a package composes, with no package composing them. */
private fun mockThreadCard(words: MockViewModeWords) = NodeCard(
    key = null,
    style = NodeStyle(
        gap = SpacingToken.NORMAL,
        padStart = SpacingToken.WIDE,
        padEnd = SpacingToken.WIDE,
        padTop = SpacingToken.ROOMY,
        padBottom = SpacingToken.NORMAL
    ),
    sticky = false,
    divider = DividerToken.HAIRLINE,
    action = HostAction.Open(OpenTarget(pluginId = PREVIEW_PLUGIN, focusId = "1")),
    children = listOf(
        NodeRow(
            key = null,
            style = NodeStyle(gap = SpacingToken.NORMAL),
            sticky = false,
            children = listOf(
                NodeIcon(
                    key = null,
                    style = NodeStyle(
                        surface = SurfaceToken.PRIMARY_CONTAINER,
                        shape = ShapeToken.PILL,
                        pad = SpacingToken.NORMAL
                    ),
                    sticky = false,
                    // A name nothing ships, so the app's own placeholder stands in for the disc.
                    name = IconRef("avatar.svg")
                ),
                NodeColumn(
                    key = null,
                    style = NodeStyle(flex = 1, gap = SpacingToken.TIGHT),
                    sticky = false,
                    children = listOf(
                        mockLabel(
                            text = DocumentText(TextRef.Literal(words.you)),
                            tier = TextTier.BODY,
                            tone = ToneToken.EMPHASIZED
                        ),
                        mockLabel(
                            text = DocumentText(
                                ref = TextRef.Literal(words.atYouTimestamp),
                                args = listOf(TextArg.Timestamp(sourceId = "1", style = DateStyle.DATE))
                            ),
                            tier = TextTier.CAPTION,
                            tone = ToneToken.MUTED
                        ),
                        NodeText(
                            key = null,
                            style = NodeStyle(),
                            sticky = false,
                            tier = TextTier.BODY,
                            value = TextContent.FromMessage(sourceId = "1", maxLines = 5)
                        )
                    )
                )
            )
        ),
        NodeRow(
            key = null,
            style = NodeStyle(gap = SpacingToken.WIDE, justify = JustifyToken.SPACE_BETWEEN),
            sticky = false,
            children = listOf(
                mockAction(
                    action = HostAction.Inert,
                    text = DocumentText(
                        ref = TextRef.Literal(words.repliesCount),
                        args = listOf(TextArg.Number(value = 1L))
                    )
                ),
                mockAction(
                    action = HostAction.Copy(sourceId = "1"),
                    text = DocumentText(TextRef.Literal(words.copy))
                ),
                mockAction(
                    action = HostAction.Share(sourceId = "1"),
                    text = DocumentText(TextRef.Literal(words.share))
                )
            )
        )
    )
)

private fun mockLabel(text: DocumentText, tier: TextTier, tone: ToneToken) = NodeText(
    key = null,
    style = NodeStyle(tone = tone),
    sticky = false,
    tier = tier,
    value = TextContent.Static(text = text, maxLines = 1)
)

private fun mockAction(action: HostAction, text: DocumentText) = NodeButton(
    key = null,
    style = NodeStyle(gap = SpacingToken.TIGHT),
    sticky = false,
    action = action,
    label = text,
    icon = null,
    children = emptyList()
)

@Composable
fun RulesMock() {
    Column(
        modifier = Modifier
            .padding(24.dp)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        RuleItem(
            icon = R.drawable.round_calendar_clock_24,
            title = R.string.onboarding_rules_reminders_title,
            description = R.string.onboarding_rules_reminders_desc,
            color = MaterialTheme.colorScheme.primary
        )
        RuleItem(
            icon = R.drawable.round_update_24,
            title = R.string.onboarding_rules_edit_delete_title,
            description = R.string.onboarding_rules_edit_delete_desc,
            color = MaterialTheme.colorScheme.secondary
        )
        RuleItem(
            icon = R.drawable.round_edit_24,
            title = R.string.onboarding_rules_one_edit_title,
            description = R.string.onboarding_rules_one_edit_desc,
            color = MaterialTheme.colorScheme.tertiary
        )
    }
}

@Composable
fun ReminderInteractiveMock() {
    var success by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf(InputBarUiState()) }
    var showLongPressHint by remember { mutableStateOf(false) }
    val effect = remember { MutableSharedFlow<InputBarEffect>() }
    val coroutineScope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .height(320.dp)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AnimatedVisibility(
                visible = !success,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimatedVisibility(
                        visible = showLongPressHint,
                        enter = fadeIn() + slideInVertically { it },
                        exit = fadeOut() + slideOutVertically { it }
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.round_info_24),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = stringResource(R.string.onboarding_rules_reminders_desc),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    StatelessInputBar(
                        state = state,
                        onEvent = { event ->
                            when (event) {
                                is InputBarEvent.SendMessage -> {
                                    if (state.textFieldState.text.isNotBlank()) {
                                        showLongPressHint = true
                                        coroutineScope.launch {
                                            effect.emit(InputBarEffect.TriggerShake)
                                        }
                                    }
                                }
                                is InputBarEvent.RequestSchedule -> {
                                    showLongPressHint = false
                                    state = state.copy(schedulingStage = SchedulingStage.SelectingDate)
                                }
                                is InputBarEvent.ChangeSchedulingStage -> {
                                    state = state.copy(schedulingStage = event.stage)
                                }
                                is InputBarEvent.ScheduleMessage -> {
                                    success = true
                                    state = state.copy(schedulingStage = SchedulingStage.Hidden)
                                }
                                is InputBarEvent.UpdateOffsetX -> {
                                    state = state.copy(offsetX = event.x)
                                }
                                else -> {}
                            }
                        },
                        effect = effect
                    )
                }
            }

            AnimatedVisibility(
                visible = success,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_check_24),
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.onboarding_reminder_success),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun SyncMock() {
    Box(
        modifier = Modifier.height(320.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.round_sync_24),
            contentDescription = null,
            modifier = Modifier.size(140.dp),
            tint = MaterialTheme.colorScheme.tertiary
        )
    }
}

@Composable
fun SecurityMock() {
    Box(
        modifier = Modifier.height(320.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.round_lock_24),
            contentDescription = null,
            modifier = Modifier.size(120.dp),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun PermissionsMock() {
    Box(
        modifier = Modifier.height(320.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.round_security_24),
            contentDescription = null,
            modifier = Modifier.size(140.dp),
            tint = MaterialTheme.colorScheme.secondary
        )
    }
}

@Composable
private fun RuleItem(
    @DrawableRes icon: Int,
    @StringRes title: Int,
    @StringRes description: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(28.dp),
            tint = color
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
