package com.example.saferoute.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.saferoute.MainViewModel
import com.example.saferoute.R
import com.example.saferoute.model.StatusTrajeto
import com.example.saferoute.model.Trajeto
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatarData(ms: Long): String =
    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")).format(Date(ms))

// Texto vem do strings.xml, por isso precisa ser @Composable (usa stringResource)
@Composable
private fun formatarDuracao(inicio: Long, fim: Long?): String {
    if (fim == null) return stringResource(R.string.historico_duracao_andamento)

    val minutos = ((fim - inicio) / 60000).toInt()
    return stringResource(R.string.historico_minutos, minutos)
}

@Composable
private fun ItemHistorico(trajeto: Trajeto) {
    val seguro = trajeto.status == StatusTrajeto.SEGURO
    val emAndamento = trajeto.status == StatusTrajeto.EM_ANDAMENTO
    // Mesmo texto no ícone (leitor de tela) e embaixo do destino: status nunca só por cor
    val textoStatus = stringResource(
        when {
            seguro -> R.string.status_seguro
            emAndamento -> R.string.status_em_andamento
            else -> R.string.status_alerta
        }
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Contêiner do ícone: círculo para o que é seguro, cantos arredondados (forma mais "pontuda")
            // para o alerta. Assim a forma já avisa a diferença, não só a cor
            val formaIcone = if (seguro || emAndamento) CircleShape else MaterialTheme.shapes.small
            val fundoIcone = when {
                seguro -> MaterialTheme.colorScheme.primaryContainer
                emAndamento -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.errorContainer
            }
            val corIcone = when {
                seguro -> MaterialTheme.colorScheme.onPrimaryContainer
                emAndamento -> MaterialTheme.colorScheme.onSecondaryContainer
                else -> MaterialTheme.colorScheme.onErrorContainer
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(fundoIcone, formaIcone),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        seguro -> Icons.Filled.CheckCircle
                        emAndamento -> Icons.Filled.Schedule
                        else -> Icons.Filled.Warning
                    },
                    contentDescription = textoStatus,
                    tint = corIcone,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    trajeto.destino ?: stringResource(R.string.historico_sem_destino),
                    style = MaterialTheme.typography.titleMedium
                )

                Text(formatarData(trajeto.inicio))

                Text(stringResource(R.string.historico_duracao, formatarDuracao(trajeto.inicio, trajeto.fim)))

                Text(
                    stringResource(
                        R.string.historico_distancia,
                        "%.1f".format(Locale("pt", "BR"), trajeto.distanciaMetros / 1000)
                    )
                )

                Text(textoStatus)
            }
        }
    }
}

@Composable
fun HistoricoPage(
    modifier: Modifier = Modifier,
    viewModel: MainViewModel
) {
    val itens = viewModel.trajetos.collectAsStateWithLifecycle().value

    if (itens.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(stringResource(R.string.historico_vazio))
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize()
    ) {
        items(itens, key = { it.id }) { trajeto ->
            ItemHistorico(trajeto)
        }
    }
}