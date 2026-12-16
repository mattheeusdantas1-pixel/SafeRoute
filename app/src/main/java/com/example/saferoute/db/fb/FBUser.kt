package com.example.saferoute.db.fb

import com.example.saferoute.model.Usuario

class FBUser {
    var nome: String? = null
    var email: String? = null
    var telefone: String? = null
    var gestoSacudirAtivo: Boolean? = null
    // Anulável porque quem já tinha conta antes não tem esse campo no Firestore
    var lembretesTrajeto: Boolean? = null

    fun toUsuario(): Usuario {
        return Usuario(
            nome = nome ?: "",
            telefone = telefone ?: "",
            gestoSacudirAtivo = gestoSacudirAtivo ?: true,
            email = email ?: "",
            // Sem o campo no banco, considera desligado
            lembretesTrajeto = lembretesTrajeto ?: false
        )
    }
}

fun Usuario.toFBUser(): FBUser {
    val fb = FBUser()
    fb.nome = this.nome
    fb.email = this.email
    fb.telefone = this.telefone
    fb.gestoSacudirAtivo = this.gestoSacudirAtivo
    // Sem essa linha, o salvarUsuario (que usa set) apagaria o campo do documento
    fb.lembretesTrajeto = this.lembretesTrajeto
    return fb
}
