package com.example.saferoute.db.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// DAO = as operações que o app pode fazer na tabela LocalContato.
// É só a interface: o Room (via KSP) escreve o código de verdade na hora de compilar
@Dao
interface LocalContatoDAO {
    // Upsert = se o id não existe, insere; se já existe, atualiza
    @Upsert
    suspend fun upsert(contato: LocalContato)

    @Delete
    suspend fun delete(contato: LocalContato)

    // Flow: avisa de novo toda vez que a tabela muda, então a lista se atualiza sozinha
    @Query("SELECT * FROM LocalContato")
    fun getContatos(): Flow<List<LocalContato>>
}
