package com.example.saferoute.db.fb

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull

class FBDatabase {
    private val auth = Firebase.auth
    private val db = Firebase.firestore

    // Os flows avisam toda vez que o dado muda no Firestore. Sem login, não entregam nada.
    // O catch é porque ao sair da conta o Firestore pode dar erro de permissão e fechar o app

    // mapNotNull: se o documento ainda não existe (cadastro gravando), só espera
    val usuario: Flow<FBUser>
        get() {
            if (auth.currentUser == null) return emptyFlow()
            return db.collection("users").document(auth.currentUser!!.uid)
                .snapshots()
                .mapNotNull { it.toObject(FBUser::class.java) }
                .catch { Log.w("SafeRoute WARNING", "" + it.message) }
        }

    // O id de cada contato vem gravado dentro do próprio documento
    val contatos: Flow<List<FBContato>>
        get() {
            if (auth.currentUser == null) return emptyFlow()
            return db.collection("users").document(auth.currentUser!!.uid)
                .collection("contatos")
                .snapshots()
                .map { snapshot -> snapshot.toObjects(FBContato::class.java) }
                .catch { Log.w("SafeRoute WARNING", "" + it.message) }
        }

    val trajetos: Flow<List<FBTrajeto>>
        get() {
            if (auth.currentUser == null) return emptyFlow()
            return db.collection("users").document(auth.currentUser!!.uid)
                .collection("trajetos")
                .snapshots()
                .map { snapshot -> snapshot.toObjects(FBTrajeto::class.java) }
                .catch { Log.w("SafeRoute WARNING", "" + it.message) }
        }

    // Grava (ou substitui) o documento da pessoa: nome, e-mail, telefone e gesto de sacudir
    fun salvarUsuario(user: FBUser) {
        val uid = auth.currentUser?.uid ?: throw RuntimeException("User not logged in!")
        db.collection("users").document(uid).set(user)
    }

    // Muda só o campo lembretesTrajeto, sem recriar o documento
    fun atualizarLembretes(ativo: Boolean) {
        val uid = auth.currentUser?.uid ?: throw RuntimeException("User not logged in!")
        // update com mapa mexe só nas chaves que estão no mapa, o resto do documento fica igual
        val changes = mapOf("lembretesTrajeto" to ativo)
        db.collection("users").document(uid).update(changes)
    }

    fun adicionarContato(contato: FBContato) {
        val uid = auth.currentUser?.uid ?: throw RuntimeException("User not logged in!")
        if (contato.id.isNullOrEmpty()) throw RuntimeException("Contato sem id!")
        db.collection("users").document(uid).collection("contatos")
            .document(contato.id!!).set(contato)
    }

    fun removerContato(contato: FBContato) {
        val uid = auth.currentUser?.uid ?: throw RuntimeException("User not logged in!")
        if (contato.id.isNullOrEmpty()) throw RuntimeException("Contato sem id!")
        db.collection("users").document(uid).collection("contatos")
            .document(contato.id!!).delete()
    }

    // Cada trajeto é um documento em users/{uid}/trajetos/{id}
    fun salvarTrajeto(trajeto: FBTrajeto) {
        val uid = auth.currentUser?.uid ?: throw RuntimeException("User not logged in!")
        if (trajeto.id.isNullOrEmpty()) throw RuntimeException("Trajeto sem id!")
        db.collection("users").document(uid).collection("trajetos")
            .document(trajeto.id!!).set(trajeto)
    }

    companion object {
        // Usado no cadastro, antes de existir um ViewModel
        fun registrarUsuario(user: FBUser) {
            val uid = Firebase.auth.currentUser?.uid ?: throw RuntimeException("User not logged in!")
            Firebase.firestore.collection("users").document(uid).set(user)
        }
    }
}
