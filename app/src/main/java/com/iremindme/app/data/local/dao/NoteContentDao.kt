package com.iremindme.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.iremindme.app.data.local.entity.NoteContentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteContentDao {
    @Query("SELECT * FROM note_contents WHERE itemId = :itemId")
    suspend fun getNoteContent(itemId: String): NoteContentEntity?

    @Query("SELECT * FROM note_contents WHERE itemId = :itemId")
    fun observeNoteContent(itemId: String): Flow<NoteContentEntity?>

    @Upsert
    suspend fun upsertNoteContent(noteContent: NoteContentEntity)

    @Upsert
    suspend fun upsertNoteContents(noteContents: List<NoteContentEntity>)

    @Query("DELETE FROM note_contents WHERE itemId = :itemId")
    suspend fun deleteByItemId(itemId: String)
}
