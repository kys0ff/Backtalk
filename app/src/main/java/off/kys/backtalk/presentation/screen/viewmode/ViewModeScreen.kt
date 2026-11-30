package off.kys.backtalk.presentation.screen.viewmode

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import off.kys.backtalk.R
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.presentation.components.HintTooltip
import off.kys.backtalk.presentation.screen.viewmode.components.DocumentError
import off.kys.backtalk.presentation.screen.viewmode.components.DocumentRenderer
import off.kys.backtalk.presentation.screen.viewmode.components.documentString
import off.kys.backtalk.presentation.viewmodel.ViewModeViewModel
import off.kys.backtalk.util.AudioPlayer
import off.kys.backtalk.util.copyToClipboard
import off.kys.backtalk.util.shareText
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The screen every view-mode plugin renders into. It knows nothing about threads: it opens a plugin by
 * id, asks it for either its feed or one focused conversation, and hands the document to the renderer.
 *
 * @param pluginId which plugin to run.
 * @param focusId optional message to build a single conversation around.
 */
class ViewModeScreen(
    private val pluginId: String,
    private val focusId: String? = null
) : Screen {

    override val key: String = viewModeKey(pluginId, focusId)

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val audioPlayer = koinInject<AudioPlayer>()
        val viewModel = koinViewModel<ViewModeViewModel>(parameters = { parametersOf(pluginId, focusId.orEmpty()) })
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val modeTitle = documentString(state.title, state.messages)
            .orEmpty()
            .ifEmpty { pluginId }

        DisposableEffect(Unit) {
            onDispose { audioPlayer.stop() }
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(text = modeTitle, maxLines = 1)
                    },
                    navigationIcon = {
                        HintTooltip(stringResource(R.string.common_back)) {
                            IconButton(onClick = { navigator.pop() }) {
                                Icon(
                                    painter = painterResource(R.drawable.round_arrow_back_24),
                                    contentDescription = stringResource(R.string.common_back)
                                )
                            }
                        }
                    }
                )
            }
        ) { padding ->
            val content = Modifier
                .padding(padding)
                .fillMaxSize()
            val document = state.document
            val error = state.error

            when {
                error != null -> PluginErrorBody(error, content)

                document == null -> PreparingBody(modeTitle, content)

                else -> DocumentRenderer(
                    document = document,
                    pluginId = pluginId,
                    messages = state.messages,
                    onOpen = { target ->
                        openViewMode(navigator, target.pluginId, target.focusId)
                    },
                    onCopy = { text -> context.copyToClipboard(text) },
                    onShare = { text -> context.shareText(text) },
                    modifier = content,
                    timings = viewModel.timings,
                    emptyMessage = documentString(document.emptyText, state.messages)
                        ?: stringResource(R.string.plugin_empty)
                )
            }
        }
    }
}

/**
 * What a view mode shows until its first document is worth drawing: the plugin running, the rows it points
 * at arriving, and the package's own glyphs being read so that no row has to be drawn twice.
 */
@Composable
private fun PreparingBody(title: String, modifier: Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(modifier = Modifier.size(36.dp))
        Text(
            text = stringResource(R.string.plugin_preparing, title),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 16.dp)
        )
    }
}

@Composable
private fun PluginErrorBody(error: PluginError, modifier: Modifier) {
    val details = DocumentError.of(error)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.round_broken_image_24),
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.outline
        )
        Text(
            text = stringResource(details.labelRes),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp)
        )
        details.reason?.let { reason ->
            Text(
                text = reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Center,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
