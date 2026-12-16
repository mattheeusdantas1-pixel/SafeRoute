package com.example.saferoute.repo

import com.example.saferoute.db.fb.FBContato
import com.example.saferoute.db.fb.FBDatabase
import com.example.saferoute.db.fb.FBTrajeto
import com.example.saferoute.db.fb.FBUser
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
import kotlinx.coroutines.launch

// Fica entre o MainViewModel e os dois bancos (Firebase e Room).
// O caminho é: o ViewModel manda gravar no Firebase, o Firebase avisa o Repository,
// o Repository grava no Room e o Flow do Room avisa o ViewModel.
// Assim o ViewModel não sabe de onde os dados vêm, só conversa com o Repository.
class Repository(
    private val fbDB: FBDatabase,
    private val localDB: LocalDatabase
) : FBDatabase.Listener {

    // Avisos que o Repository manda para o ViewModel, já com os tipos do app (sem FB nem Local)
    interface Listener {
        fun onUserLoaded(user: Usuario)
        fun onUserSignOut()
        fun onContatoAdded(contato: Contato)
        fun onContatoRemoved(contato: Contato)
        fun onTrajetoAdded(trajeto: Trajeto)
        fun onTrajetoUpdated(trajeto: Trajeto)
    }

    private var listener: Listener? = null

    fun setListener(listener: Listener? = null) {
        this.listener = listener
    }

    private var ioScope: CoroutineScope = CoroutineScope(Dispatchers.IO)

    // Cópia da última lista que o Room mandou, para descobrir o que mudou na próxima.
    // O Flow do Room entrega a lista inteira toda vez, e o ViewModel quer só as diferenças
    private var contatoMap = emptyMap<String, Contato>()
    private var trajetoMap = emptyMap<String, Trajeto>()

    init {
        // Passa a ouvir o Firebase
        fbDB.setListener(this)

        // Contatos: compara a lista nova do Room com a anterior
        ioScope.launch {
            localDB.getContatos().collect { localList ->
                val lista = localList.map { it.toContato() }
                val ids = lista.map { it.id }
                // Estava na lista antiga e não está mais na nova = foi removido
                val removidos = contatoMap.filter { it.key !in ids }.values
                // Está na nova e não estava na antiga = é novo
                val novos = lista.filter { it.id !in contatoMap.keys }

                novos.forEach { listener?.onContatoAdded(it) }
                removidos.forEach { listener?.onContatoRemoved(it) }

                contatoMap = lista.associateBy { it.id }
            }
        }

        // Trajetos: só avisa os novos e os que de fato mudaram
        ioScope.launch {
            localDB.getTrajetos().collect { localList ->
                val lista = localList.map { it.toTrajeto() }
                val novos = lista.filter { it.id !in trajetoMap.keys }
                // O "it != trajetoMap[it.id]" evita avisar trajeto que continua igual
                val alterados = lista.filter { it.id in trajetoMap.keys && it != trajetoMap[it.id] }

                novos.forEach { listener?.onTrajetoAdded(it) }
                alterados.forEach { listener?.onTrajetoUpdated(it) }

                trajetoMap = lista.associateBy { it.id }
            }
        }
    }

    // ===== O que o ViewModel pede (vai para o Firebase, que depois avisa o Repository) =====

    fun salvarUsuario(usuario: Usuario) = fbDB.salvarUsuario(usuario.toFBUser())

    fun atualizarLembretes(ativo: Boolean) = fbDB.atualizarLembretes(ativo)

    fun adicionarContato(contato: Contato) = fbDB.adicionarContato(contato.toFBContato())

    fun removerContato(contato: Contato) = fbDB.removerContato(contato.toFBContato())

    fun salvarTrajeto(trajeto: Trajeto) = fbDB.salvarTrajeto(trajeto.toFBTrajeto())

    // ===== Avisos que vêm do Firebase =====

    // O usuário não tem tabela no Room, então passa direto para o ViewModel
    override fun onUserLoaded(user: FBUser) = listener?.onUserLoaded(user.toUsuario()) ?: Unit

    override fun onUserSignOut() = listener?.onUserSignOut() ?: Unit

    // Contatos e trajetos vão para o Room. Quem avisa o ViewModel é o Flow lá em cima (init),
    // então a tela só muda depois que o dado já está salvo no celular
    override fun onContatoAdded(contato: FBContato) {
        localDB.inserirContato(contato.toContato().toLocalContato())
    }

    override fun onContatoRemoved(contato: FBContato) {
        localDB.removerContato(contato.toContato().toLocalContato())
    }

    override fun onTrajetoAdded(trajeto: FBTrajeto) {
        localDB.salvarTrajeto(trajeto.toTrajeto().toLocalTrajeto())
    }

    override fun onTrajetoUpdated(trajeto: FBTrajeto) {
        localDB.salvarTrajeto(trajeto.toTrajeto().toLocalTrajeto())
    }
}
