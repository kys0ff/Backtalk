package com.iremindme.app.presentation.state.messages

data class SelectionMetrics(
    val selectedMessagesCount: Int = 0,
    val selectedImagesCount: Int = 0,
    val totalSelectedCount: Int = 0,
    val totalDeletableCount: Int = 0
)