package com.example.saferoute.db.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// DAO da tabela LocalTrajeto.
// Não tem delete: o app nunca apaga trajeto do histórico
@Dao
interface LocalTrajetoDAO {
    // Insere o trajeto novo ou atualiza um que já existe com o mesmo id
    @Upsert
    suspend fun upsert(trajeto: LocalTrajeto)

    // Flow: avisa toda vez que a tabela muda
    @Query("SELECT * FROM LocalTrajeto")
    fun getTrajetos(): Flow<List<LocalTrajeto>>
}
