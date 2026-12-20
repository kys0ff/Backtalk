package com.iremindme.app.domain.use_case_bundle

import com.iremindme.app.domain.use_case.CancelScheduledMessage
import com.iremindme.app.domain.use_case.CopyMessagesByIds
import com.iremindme.app.domain.use_case.DeleteMessageById
import com.iremindme.app.domain.use_case.GetAllMessages
import com.iremindme.app.domain.use_case.GetAllScheduledMessages
import com.iremindme.app.domain.use_case.GetMessageById
import com.iremindme.app.domain.use_case.InsertMessage
import com.iremindme.app.domain.use_case.RemoveImageFromMessage
import com.iremindme.app.domain.use_case.RemoveImagesFromMessage
import com.iremindme.app.domain.use_case.ScheduleMessageUseCase
import com.iremindme.app.domain.use_case.TogglePinMessage

/**
 * A bundle of use cases related to message operations.
 *
 * This class serves as a convenient way to inject all message-related use cases
 * into ViewModels or other components.
 */
data class MessagesUseCases(
    val getAllMessages: GetAllMessages,
    val getMessageById: GetMessageById,
    val insertMessage: InsertMessage,
    val deleteMessageById: DeleteMessageById,
    val copyMessagesByIds: CopyMessagesByIds,
    val scheduleMessage: ScheduleMessageUseCase,
    val getAllScheduledMessages: GetAllScheduledMessages,
    val cancelScheduledMessage: CancelScheduledMessage,
    val togglePinMessage: TogglePinMessage,
    val removeImageFromMessage: RemoveImageFromMessage,
    val removeImagesFromMessage: RemoveImagesFromMessage
)
