package com.chessvision.ai.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tutor_messages")
data class TutorMessageEntity(
    @PrimaryKey val id: String,
    val sessionFen: String,
    val role: String,
    val content: String,
    val sourceLabel: String,
    val timestamp: Long
)
