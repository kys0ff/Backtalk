package com.iremindme.app.presentation.viewmodel

import android.app.AlarmManager
import android.app.Application
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.TransferableContent
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.text.input.clearText
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.iremindme.app.R
import com.iremindme.app.common.pref.AppPreferences
import com.iremindme.app.presentation.event.InputBarEvent
import com.iremindme.app.presentation.state.messages.InputBarEffect
import com.iremindme.app.presentation.state.messages.InputBarUiState
import com.iremindme.app.presentation.state.messages.VoicePreviewData
import com.iremindme.app.presentation.status.SchedulingStage
import com.iremindme.app.util.AudioPlayer
import com.iremindme.app.util.AudioRecorder
import com.iremindme.app.util.HashUtils
import com.iremindme.app.util.MediaUtils
import com.iremindme.app.util.escapeMarkdown
import com.iremindme.app.util.unescapeMarkdown
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

class InputBarViewModel(
    private val application: Application,
    private val preferences: AppPreferences,
    private val audioPlayer: AudioPlayer,
    private val onMessageSend: (String) -> Unit,
    private val onVoiceSend: (String, Long, List<Float>, String) -> Unit,
    private val onMessageSchedule: (String, Long) -> Unit,
    private val onSharedImageSendAction: (List<String>, String) -> Unit,
    private val onAttachClickAction: () -> Unit,
    private val onCancelReplyAction: () -> Unit,
    private val onCancelEditAction: () -> Unit
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        InputBarUiState(
            linkPreviewEnabled = preferences.linkPreviewEnabled,
            isHapticFeedbackEnabled = preferences.hapticFeedbackEnabled,
            sendWithEnter = preferences.sendWithEnter,
            is24HourFormat = preferences.timeFormat.is24Hour(application)
        )
    )
    val uiState: StateFlow<InputBarUiState> = _uiState.asStateFlow()

    // A zero-capacity SharedFlow suspends the emitting coroutine until the input bar happens to
    // subscribe, and drops the event entirely when it is composed out (dialog open, app paused).
    private val _effect = MutableSharedFlow<InputBarEffect>(extraBufferCapacity = EFFECT_BUFFER)
    val effect: SharedFlow<InputBarEffect> = _effect.asSharedFlow()

    private val audioRecorder = AudioRecorder(application)
    private var recordingStartTime = 0L
    private var lastEscapedText: String? = null

    init {
        observeAmplitudes()
        observeAudioPlayer()
    }

    private fun observeAudioPlayer() {
        viewModelScope.launch {
            audioPlayer.progress.collect { progress ->
                val preview = _uiState.value.voicePreview
                if (preview != null && audioPlayer.currentPath.value == preview.path) {
                    _uiState.update { it.copy(voicePreviewProgress = progress) }
                }
            }
        }
        viewModelScope.launch {
            audioPlayer.isPlaying.collect { isPlaying ->
                val preview = _uiState.value.voicePreview
                if (preview != null && audioPlayer.currentPath.value == preview.path) {
                    _uiState.update { it.copy(isPlayingVoicePreview = isPlaying) }
                }
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    fun onEvent(event: InputBarEvent) = when (event) {
        is InputBarEvent.SendMessage -> handleSendMessage(event.text)
        is InputBarEvent.ScheduleMessage -> handleScheduleMessage(event.text, event.timestamp)
        is InputBarEvent.UpdateReplyingTo -> _uiState.update { it.copy(replyingTo = event.message) }
        is InputBarEvent.UpdateEditingMessage -> _uiState.update { it.copy(editingMessage = event.message) }
        InputBarEvent.CancelReply -> {
            _uiState.update { it.copy(replyingTo = null) }
            onCancelReplyAction()
        }
        InputBarEvent.CancelEdit -> {
            _uiState.update { it.copy(editingMessage = null) }
            onCancelEditAction()
        }
        InputBarEvent.AttachClicked -> onAttachClickAction()
        InputBarEvent.StartRecording -> startVoiceRecording()
        InputBarEvent.CancelRecording -> cancelVoiceRecording()
        InputBarEvent.StopRecording -> stopVoiceRecording()
        InputBarEvent.CancelVoicePreview -> cancelVoicePreview()
        InputBarEvent.ToggleVoicePreviewPlayback -> toggleVoicePreviewPlayback()
        is InputBarEvent.SendVoiceWithCaption -> sendVoiceWithCaption(event.caption)
        InputBarEvent.ShowTapHint -> handleShowTapHint()
        InputBarEvent.ClearTapHint -> _uiState.update { it.copy(showTapHint = false) }
        is InputBarEvent.UpdateOffsetX -> _uiState.update { it.copy(offsetX = event.x) }
        is InputBarEvent.RequestSchedule -> handleRequestSchedule()
        is InputBarEvent.ChangeSchedulingStage -> _uiState.update { it.copy(schedulingStage = event.stage) }
        InputBarEvent.RequestExactAlarmPermission -> checkAndRequestExactAlarmPermission()
        InputBarEvent.DismissPermissionRationale -> _uiState.update { it.copy(showPermissionRationale = false) }
        InputBarEvent.CancelSharedImage -> _uiState.update { it.copy(sharedImageUris = persistentListOf()) }
        is InputBarEvent.SendSharedImages -> handleSendSharedImages(event.uris, event.caption)
        is InputBarEvent.ContentReceived -> handleContentReceived(event.transferableContent)
        InputBarEvent.EscapeMarkdown -> handleEscapeMarkdown()
        InputBarEvent.RefreshSettings -> {
            _uiState.update {
                it.copy(
                    linkPreviewEnabled = preferences.linkPreviewEnabled,
                    isHapticFeedbackEnabled = preferences.hapticFeedbackEnabled,
                    sendWithEnter = preferences.sendWithEnter,
                    is24HourFormat = preferences.timeFormat.is24Hour(application)
                )
            }
        }
    }

    private fun observeAmplitudes() {
        viewModelScope.launch {
            audioRecorder.amplitudes.collect { list ->
                _uiState.update { it.copy(amplitudes = list.toPersistentList()) }
            }
        }
    }

    private fun handleSendMessage(text: String) {
        if (text.isNotBlank()) {
            onMessageSend(text)
            _uiState.value.textFieldState.clearText()
        } else {
            viewModelScope.launch { _effect.emit(InputBarEffect.TriggerShake) }
        }
    }

    private fun handleRequestSchedule() {
        if (_uiState.value.textFieldState.text.isNotBlank()) {
            if (preferences.hapticFeedbackEnabled) {
                viewModelScope.launch {
                    _effect.emit(InputBarEffect.PerformHapticFeedback(HapticFeedbackType.LongPress))
                }
            }
            _uiState.update { it.copy(schedulingStage = SchedulingStage.SelectingDate) }
        } else {
            viewModelScope.launch { _effect.emit(InputBarEffect.TriggerShake) }
        }
    }

    private fun handleScheduleMessage(text: String, timestamp: Long) {
        if (timestamp > System.currentTimeMillis()) {
            onMessageSchedule(text, timestamp)
            _uiState.value.textFieldState.clearText()
            _uiState.update { it.copy(schedulingStage = SchedulingStage.Hidden) }
        } else {
            viewModelScope.launch {
                _effect.emit(InputBarEffect.TriggerShake)
                _effect.emit(InputBarEffect.ShowError(R.string.message_scheduling_invalid_time))
            }
        }
    }

    private fun startVoiceRecording() {
        if (preferences.hapticFeedbackEnabled) {
            viewModelScope.launch {
                _effect.emit(InputBarEffect.PerformHapticFeedback(HapticFeedbackType.LongPress))
            }
        }
        _uiState.update { it.copy(isRecording = true, secondsElapsed = 0) }
        recordingStartTime = System.currentTimeMillis()
        audioRecorder.startRecording()
        
        viewModelScope.launch {
            while (_uiState.value.isRecording) {
                delay(1000L.milliseconds)
                _uiState.update { it.copy(secondsElapsed = it.secondsElapsed + 1) }
            }
        }
    }

    private fun cancelVoiceRecording() {
        _uiState.update { it.copy(isRecording = false) }
        audioRecorder.cancelRecording()
    }

    private fun stopVoiceRecording() {
        _uiState.update { it.copy(isRecording = false) }
        val file = audioRecorder.stopRecording()
        if (file != null) {
            val duration = System.currentTimeMillis() - recordingStartTime
            _uiState.update {
                it.copy(
                    voicePreview = VoicePreviewData(
                        path = file.absolutePath,
                        duration = duration,
                        amplitudes = it.amplitudes
                    )
                )
            }
        }
    }

    private fun cancelVoicePreview() {
        _uiState.value.voicePreview?.let {
            audioPlayer.stop()
            File(it.path).delete()
        }
        _uiState.update {
            it.copy(
                voicePreview = null,
                isPlayingVoicePreview = false,
                voicePreviewProgress = 0f
            )
        }
        _uiState.value.previewTextFieldState.clearText()
    }

    private fun toggleVoicePreviewPlayback() {
        val preview = _uiState.value.voicePreview ?: return
        val currentPath = audioPlayer.currentPath.value
        
        if (currentPath == preview.path) {
            if (audioPlayer.isPlaying.value) {
                audioPlayer.pause()
            } else {
                audioPlayer.resume()
            }
        } else {
            audioPlayer.playFile(File(preview.path))
        }
    }

    private fun sendVoiceWithCaption(caption: String) {
        val preview = _uiState.value.voicePreview ?: return
        audioPlayer.stop()
        onVoiceSend(preview.path, preview.duration, preview.amplitudes, caption)
        _uiState.update {
            it.copy(
                voicePreview = null,
                isPlayingVoicePreview = false,
                voicePreviewProgress = 0f
            )
        }
        _uiState.value.previewTextFieldState.clearText()
    }

    private fun handleShowTapHint() {
        _uiState.update { it.copy(showTapHint = true) }
        viewModelScope.launch {
            _effect.emit(InputBarEffect.TriggerShake)
            delay(2000L.milliseconds)
            _uiState.update { it.copy(showTapHint = false) }
        }
    }

    private fun checkAndRequestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = application.getSystemService(AlarmManager::class.java)
            if (alarmManager != null && !alarmManager.canScheduleExactAlarms()) {
                _uiState.update { it.copy(showPermissionRationale = true) }
                return
            }
        }
        _uiState.update { it.copy(schedulingStage = SchedulingStage.SelectingDate) }
    }

    private fun handleSendSharedImages(uris: List<String>, caption: String) {
        onSharedImageSendAction(uris, caption)
        _uiState.update { it.copy(sharedImageUris = persistentListOf()) }
    }

    private fun handleEscapeMarkdown() {
        val state = _uiState.value.textFieldState
        val currentText = state.text.toString()
        val selection = state.selection

        if (selection.collapsed) {
            if (currentText == lastEscapedText) {
                // Toggle: Unescape if it matches the last escaped text
                val unescapedText = currentText.unescapeMarkdown()
                state.edit { replace(0, length, unescapedText) }
                lastEscapedText = null
            } else {
                val escapedText = currentText.escapeMarkdown()
                state.edit { replace(0, length, escapedText) }
                lastEscapedText = escapedText
            }
        } else {
            val selectedText = currentText.substring(selection.start, selection.end)
            // For selection, we can just check if it's already "smart-escapable"
            // but for simplicity, let's just toggle based on lastEscapedText or content
            val escapedSelectedText = selectedText.escapeMarkdown()
            if (escapedSelectedText == selectedText) {
                // If escaping doesn't change it, maybe it's already escaped? 
                // Let's try to unescape if it contains backslashes
                val unescapedSelectedText = selectedText.unescapeMarkdown()
                state.edit { replace(selection.start, selection.end, unescapedSelectedText) }
            } else {
                state.edit { replace(selection.start, selection.end, escapedSelectedText) }
            }
            lastEscapedText = null // Reset for selection as it's more dynamic
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    private fun handleContentReceived(transferableContent: TransferableContent) {
        if (!transferableContent.hasMediaType(MediaType.Image)) return

        val clipData = transferableContent.clipEntry.clipData
        viewModelScope.launch(Dispatchers.IO) {
            val processedUris = mutableListOf<String>()
            for (i in 0 until clipData.itemCount) {
                val uri = clipData.getItemAt(i).uri ?: continue
                val mimeType = application.contentResolver.getType(uri) ?: "image/jpeg"
                val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "jpg"
                val mediaDir = File(application.filesDir, "media").apply { mkdirs() }

                val smartPointing = preferences.smartImagePointingEnabled
                val fileName = if (smartPointing) {
                    val hash = application.contentResolver.openInputStream(uri)?.use { HashUtils.calculateSha256(it) }
                        ?: System.currentTimeMillis().toString()
                    "media_$hash.$extension"
                } else {
                    "media_${System.currentTimeMillis()}_${uri.lastPathSegment}.$extension"
                }

                val destFile = File(mediaDir, fileName)
                if (!(smartPointing && destFile.exists())) {
                    application.contentResolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (preferences.removeImageMetadataEnabled && mimeType.startsWith("image/") && mimeType != "image/gif") {
                        MediaUtils.stripImageMetadata(destFile)
                    }
                }
                processedUris.add(Uri.fromFile(destFile).toString())
            }

            if (processedUris.isNotEmpty()) {
                handleSendSharedImages(processedUris, "")
            }
        }
    }

    override fun onCleared() {
        // The screen can be destroyed while a recording is still in progress, which would leave
        // the microphone held and the amplitude loop running with no owner.
        audioRecorder.dispose()
        // Only the preview player is owned here: [audioPlayer] is a singleton that message
        // bubbles keep using for recorded notes.
        if (_uiState.value.voicePreview != null) {
            audioPlayer.stop()
        }
    }

    private companion object {
        const val EFFECT_BUFFER = 16
    }
}