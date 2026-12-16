package com.example.saferoute.db.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.saferoute.model.StatusTrajeto
import com.example.saferoute.model.Trajeto

// Uma linha da tabela LocalTrajeto: a cópia local do histórico de trajetos.
// Só entra aqui o trajeto que já terminou (é o que vai para o Firestore).
// O destinoLocal (ponto no mapa) não é salvo, porque só existe em memória
@Entity
data class LocalTrajeto(
    @PrimaryKey
    var id: String,
    var inicio: Long,
    var previsaoChegada: Long,
    var adiamentos: Int,
    var fim: Long?,
    var destino: String?,
    var distanciaMetros: Double,
    // O enum vira texto (EM_ANDAMENTO, SEGURO, ALERTA), igual é feito no Firestore
    var status: String
)

// Do Room para o modelo: o texto volta a ser o enum
fun LocalTrajeto.toTrajeto() = Trajeto(
    id = this.id, inicio = this.inicio, previsaoChegada = this.previsaoChegada,
    adiamentos = this.adiamentos, fim = this.fim, destino = this.destino,
    distanciaMetros = this.distanciaMetros,
    status = StatusTrajeto.valueOf(this.status)
)

// Do modelo para o Room: o enum vira o nome dele em texto
fun Trajeto.toLocalTrajeto() = LocalTrajeto(
    id = this.id, inicio = this.inicio, previsaoChegada = this.previsaoChegada,
    adiamentos = this.adiamentos, fim = this.fim, destino = this.destino,
    distanciaMetros = this.distanciaMetros, status = this.status.name
)
