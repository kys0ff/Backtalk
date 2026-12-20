package com.iremindme.app.data.local.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Keep
@Serializable
@Entity(
    tableName = "spaces",
    indices = [
        Index(value = ["sortOrder"]),
        Index(value = ["isArchived"])
    ]
)
data class SpaceEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val description: String? = null,
    val icon: String? = null,
    val colorToken: String? = null,
    val sortOrder: Int,
    val isDefault: Boolean = false,
    val isArchived: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)
