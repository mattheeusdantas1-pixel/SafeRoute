package com.example.saferoute.db.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.saferoute.model.Contato

// Uma linha da tabela LocalContato do Room: é a cópia do contato guardada no celular.
// Assim o SOS ainda enxerga os contatos mesmo sem internet
@Entity
data class LocalContato(
    // O id é a chave da tabela: salvar de novo com o mesmo id troca a linha em vez de duplicar
    @PrimaryKey
    var id: String,
    var nome: String,
    var telefone: String,
    var parentesco: String?,
    var email: String?
)

// Do Room para o modelo que o app usa nas telas
fun LocalContato.toContato() = Contato(
    id = this.id, nome = this.nome, telefone = this.telefone,
    parentesco = this.parentesco, email = this.email
)

// Do modelo do app para o Room
fun Contato.toLocalContato() = LocalContato(
    id = this.id, nome = this.nome, telefone = this.telefone,
    parentesco = this.parentesco, email = this.email
)
