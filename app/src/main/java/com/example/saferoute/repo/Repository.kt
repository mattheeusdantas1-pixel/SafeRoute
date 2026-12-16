package com.example.saferoute.repo

import com.example.saferoute.db.fb.FBDatabase
import com.example.saferoute.db.fb.toFBContato
import com.example.saferoute.db.fb.toFBTrajeto
import com.example.saferoute.db.fb.toFBUser
import com.example.saferoute.db.local.LocalDatabase
import com.example.saferoute.db.local.toContato
import com.example.saferoute.db.local.toLocalContato
import com.example.saferoute.db.local.toLocalTrajeto
import com.example.saferoute.db.local.toTrajeto
import com.example.saferoute.model.Contato
import com.example.saferoute.model.Trajeto
import com.example.saferoute.model.Usuario
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// Fica entre o MainViewModel e os dois bancos (Firebase e Room).
// O caminho é: o ViewModel manda gravar no Firebase, o flow do Firebase chega no Repository,
// o Repository grava no Room e o flow do Room chega no ViewModel.
// Assim o ViewModel não sabe de onde os dados vêm, só conversa com o Repository.
class Repository(
    private val fbDB: FBDatabase,
    private val localDB: LocalDatabase
) {
    private val ioScope = CoroutineScope(Dispatchers.IO)

    // Última lista que veio do Firebase, para descobrir o que mudou na próxima
    private var contatoMap = emptyMap<String, Contato>()
    private var trajetoMap = emptyMap<String, Trajeto>()

    // Contatos e trajetos vêm do Room, já nas classes da tela
    val contatos = localDB.getContatos().map { lista -> lista.map { it.toContato() } }
    val trajetos = localDB.getTrajetos().map { lista -> lista.map { it.toTrajeto() } }

    // O usuário não tem tabela no Room, continua vindo direto do Firebase
    val usuario = fbDB.usuario.map { it.toUsuario() }

    init {
        // Contatos: o Firebase mudou, então põe os novos no Room e tira os removidos
        ioScope.launch {
            fbDB.contatos.collect { fbLista ->
                val lista = fbLista.map { it.toContato() }
                val ids = lista.map { it.id }
                val removidos = contatoMap.filter { it.key !in ids }.values
                val novos = lista.filter { it.id !in contatoMap.keys }

                novos.forEach { localDB.inserirContato(it.toLocalContato()) }
                removidos.forEach { localDB.removerContato(it.toLocalContato()) }

                contatoMap = lista.associateBy { it.id }
            }
        }

        // Trajetos: só grava os novos e os que mudaram (não apaga trajeto)
        ioScope.launch {
            fbDB.trajetos.collect { fbLista ->
                val lista = fbLista.map { it.toTrajeto() }
                val mudaram = lista.filter { it != trajetoMap[it.id] }

                mudaram.forEach { localDB.salvarTrajeto(it.toLocalTrajeto()) }

                trajetoMap = lista.associateBy { it.id }
            }
        }
    }

    // ===== O que o ViewModel pede (vai para o Firebase, numa corrotina de IO) =====

    fun salvarUsuario(usuario: Usuario) = ioScope.launch { fbDB.salvarUsuario(usuario.toFBUser()) }

    fun atualizarLembretes(ativo: Boolean) = ioScope.launch { fbDB.atualizarLembretes(ativo) }

    fun adicionarContato(contato: Contato) = ioScope.launch { fbDB.adicionarContato(contato.toFBContato()) }

    fun removerContato(contato: Contato) = ioScope.launch { fbDB.removerContato(contato.toFBContato()) }

    fun salvarTrajeto(trajeto: Trajeto) = ioScope.launch { fbDB.salvarTrajeto(trajeto.toFBTrajeto()) }
}
