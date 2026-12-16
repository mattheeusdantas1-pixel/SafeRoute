package com.example.saferoute.model

data class Usuario(
    val nome: String,
    val telefone: String,
    val gestoSacudirAtivo: Boolean = true,
    val email: String = "",
    // Se está ligado, o app avisa de tempos em tempos enquanto o trajeto está em andamento
    val lembretesTrajeto: Boolean = false
)
