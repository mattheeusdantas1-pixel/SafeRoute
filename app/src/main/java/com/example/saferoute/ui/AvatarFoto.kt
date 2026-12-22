package com.example.saferoute.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Círculo com a primeira letra do nome (a foto entra numa próxima etapa).
// Sem contentDescription de propósito: o nome da pessoa já aparece como texto ao lado.
@Composable
fun AvatarFoto(
    nome: String,
    modifier: Modifier = Modifier,
    tamanho: Dp = 48.dp
) {
    // trim tira o espaço do começo e uppercaseChar deixa a letra maiúscula, mesmo se vier minúscula
    val inicial = nome.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = modifier
            .size(tamanho)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = inicial,
            // No avatar grande a letra também cresce, senão fica perdida no círculo
            style = if (tamanho >= 72.dp) MaterialTheme.typography.headlineLarge
                    else MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}
