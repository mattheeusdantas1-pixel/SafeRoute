package com.example.saferoute.db.local

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// A "porta de entrada" do banco local, igual o FBDatabase é para o Firebase.
// Quem usa (o Repository) não precisa saber nada de Room, só chama estas funções.
// databaseName = nome do arquivo do banco (a MainActivity usa um por usuário)
class LocalDatabase(context: Context, databaseName: String) {
    private var roomDB: LocalRoomDatabase = Room.databaseBuilder(
        context = context,
        klass = LocalRoomDatabase::class.java,
        name = databaseName
    ).build()

    // O Room não deixa mexer no banco na thread principal (a da tela).
    // Por isso as gravações rodam neste escopo, na thread de entrada e saída (IO)
    private var scope: CoroutineScope = CoroutineScope(Dispatchers.IO)

    fun inserirContato(contato: LocalContato) = scope.launch {
        roomDB.localContatoDao().upsert(contato)
    }

    fun removerContato(contato: LocalContato) = scope.launch {
        roomDB.localContatoDao().delete(contato)
    }

    fun salvarTrajeto(trajeto: LocalTrajeto) = scope.launch {
        roomDB.localTrajetoDao().upsert(trajeto)
    }

    // As leituras devolvem Flow: quem coleta é avisado sempre que a tabela mudar
    fun getContatos() = roomDB.localContatoDao().getContatos()

    fun getTrajetos() = roomDB.localTrajetoDao().getTrajetos()
}
