package com.example.saferoute.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.saferoute.MAX_ADIAMENTOS
import com.example.saferoute.METROS_POR_MINUTO
import com.example.saferoute.MainViewModel
import com.example.saferoute.R
import com.example.saferoute.model.Clima
import com.example.saferoute.model.Localizacao
import com.example.saferoute.ui.theme.NoitePetroleo
import com.example.saferoute.ui.theme.VerdeAgua
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import java.util.Locale

// Lê o clima de um ponto no flow e dispara as buscas (sempre em LaunchedEffect)
@Composable
private fun climaDoPonto(lugarViewModel: LugarViewModel, local: Localizacao): Clima {
    val chave = chaveDoLocal(local)
    val climas = lugarViewModel.clima.collectAsStateWithLifecycle(emptyMap()).value
    LaunchedEffect(chave) { lugarViewModel.carregarClima(chave) }
    // Quando o clima chega o valor muda, e aí busca o ícone
    LaunchedEffect(climas[chave]) { lugarViewModel.carregarBitmap(chave) }
    return climas[chave] ?: Clima.CARREGANDO
}

// Linha de clima do destino: "Carregando..." até a resposta da API chegar
@Composable
private fun LinhaClima(lugarViewModel: LugarViewModel, local: Localizacao) {
    val clima = climaDoPonto(lugarViewModel, local)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Carregando ou com erro, imgUrl é uma URL inválida: o Coil cai no "loading"
        AsyncImage(
            model = clima.imgUrl,
            modifier = Modifier.size(32.dp),
            placeholder = painterResource(id = R.drawable.loading),
            error = painterResource(id = R.drawable.loading),
            contentDescription = clima.desc
        )
        Text(
            text = when (clima) {
                Clima.CARREGANDO -> stringResource(R.string.clima_carregando)
                Clima.ERROR -> stringResource(R.string.clima_indisponivel)
                else -> stringResource(R.string.clima_destino, clima.desc, clima.temp)
            },
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
    }
}

// Texto do balão do marcador. Null enquanto carrega ou se deu erro (o balão fica com o endereço)
@Composable
private fun descricaoClima(lugarViewModel: LugarViewModel, local: Localizacao?): String? {
    if (local == null) return null
    val clima = climaDoPonto(lugarViewModel, local)
    if (clima == Clima.CARREGANDO || clima == Clima.ERROR) return null
    return stringResource(R.string.clima_agora_linha, clima.desc, clima.temp)
}

// Ícone do clima como Bitmap para o marcador. Sem bitmap, o mapa mostra o pino padrão
@Composable
private fun iconeClima(lugarViewModel: LugarViewModel, local: Localizacao?): Bitmap? {
    if (local == null) return null
    return climaDoPonto(lugarViewModel, local).bitmap
}

// Transforma milissegundos em "mm:ss". Se for negativo (já passou), mostra 00:00
private fun formatarTempo(ms: Long): String {
    val totalSegundos = maxOf(ms, 0L) / 1000
    return "%02d:%02d".format(totalSegundos / 60, totalSegundos % 60)
}

@Composable
fun TrajetoPage(
    modifier: Modifier = Modifier,
    viewModel: MainViewModel,
    lugarViewModel: LugarViewModel,
    onSosClick: () -> Unit
) {
    val trajeto = viewModel.trajetoAtual
    val usuario = viewModel.usuario.collectAsStateWithLifecycle().value

    // O texto do destino mora no LugarViewModel. Main.immediate: atualiza na mesma hora,
    // senão o cursor do campo pode pular enquanto a pessoa digita
    val destino = lugarViewModel.consulta
        .collectAsStateWithLifecycle(context = Dispatchers.Main.immediate).value
    val carregando = lugarViewModel.carregando.collectAsStateWithLifecycle().value
    val sugestoes = lugarViewModel.sugestoes.collectAsStateWithLifecycle().value
    // Onde o destino fica no mapa. Só em memória: se a tela for recriada, o app procura de novo ao iniciar
    var destinoLocal by remember { mutableStateOf<Localizacao?>(null) }
    var minutos by rememberSaveable { mutableStateOf("30") }   // RN12: sugestão de 30 min
    var erro by rememberSaveable { mutableStateOf<Int?>(null) }

    // "Relógio" da tela: atualiza a cada segundo para o tempo decorrido/restante andar
    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            agora = System.currentTimeMillis()
        }
    }

    // Se o SOS foi acionado (por exemplo, o check-in ficou sem resposta), abre a tela de SOS
    LaunchedEffect(viewModel.sosAtual) {
        if (viewModel.sosAtual != null) onSosClick()
    }

    // RF30: o horário previsto passou, pergunta "Chegou bem?"
    if (viewModel.checkinPendente && trajeto != null) {
        CheckinDialog(
            podeAdiar = trajeto.adiamentos < MAX_ADIAMENTOS,
            onCheguei = { viewModel.encerrarTrajeto() },
            onAdiar = { erro = viewModel.adiarChegada() }
        )
    }

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.trajeto_titulo),
            style = MaterialTheme.typography.headlineMedium
        )

        if (trajeto == null) {
            // Ainda não tem trajeto: mostra o formulário.
            // O botão fica logo abaixo dos campos para não sumir atrás do teclado.

            // Toda vez que o formulário aparece, o campo começa limpo
            LaunchedEffect(Unit) {
                lugarViewModel.limpar()
                destinoLocal = null
            }
            DataField(
                label = stringResource(R.string.trajeto_campo_destino),
                value = destino,
                // Texto editado à mão: o marcador antigo não vale mais
                onValueChange = {
                    destinoLocal = null
                    erro = null
                    lugarViewModel.mudarConsulta(it)
                },
                modifier = Modifier.fillMaxWidth()
            )
            // Sugestões em Column com forEach (não LazyColumn), por causa da rolagem da tela
            // Barrinha enquanto a busca não volta
            if (carregando) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (sugestoes.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth(), colors = coresCard()) {
                    Column {
                        sugestoes.take(4).forEach { lugar ->
                            Text(
                                text = lugar.endereco ?: "",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        destinoLocal = lugar
                                        lugarViewModel.escolher(lugar.endereco ?: "")
                                    }
                                    .padding(16.dp)
                            )
                        }
                    }
                }
            }
            destinoLocal?.let { local ->
                LinhaClima(lugarViewModel, local)
                // Faixa com os próximos dias. Lista vazia (carregando ou sem dados): não mostra nada
                val chave = chaveDoLocal(local)
                val previsoes = lugarViewModel.previsao.collectAsStateWithLifecycle(emptyMap()).value[chave]
                LaunchedEffect(chave) { lugarViewModel.carregarPrevisao(chave) }
                if (!previsoes.isNullOrEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.clima_previsao),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            previsoes.take(3).forEach { dia ->
                                PrevisaoItem(dia, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            DataField(
                label = stringResource(R.string.trajeto_campo_minutos),
                value = minutos,
                onValueChange = { minutos = it.filter { c -> c.isDigit() }.take(3); erro = null },
                modifier = Modifier.fillMaxWidth(),
                keyboardType = KeyboardType.Number
            )
            MensagemErro(erro)
            Button(
                onClick = {
                    // Esconde as sugestões sem apagar o que está no campo
                    lugarViewModel.escolher(destino)
                    val previsao =System.currentTimeMillis() + (minutos.toLongOrNull() ?: 0L) * 60_000L
                    if (destino.isNotBlank() && destinoLocal == null) {
                        // Digitou mas não escolheu no mapa: procura o lugar. Se não achar
                        // (lugar nulo), o trajeto começa do mesmo jeito, só sem marcador
                        lugarViewModel.resolverDestino(destino.trim()) { lugar ->
                            erro = viewModel.iniciarTrajeto(destino, previsao, lugar)
                        }
                    } else {
                        erro = viewModel.iniciarTrajeto(destino, previsao, destinoLocal)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = coresBotaoPositivo()
            ) {
                Text(stringResource(R.string.trajeto_iniciar), style = MaterialTheme.typography.titleMedium)
            }
            // O mapa ocupa o espaço que sobra embaixo do formulário
            MapaTrajeto(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(MaterialTheme.shapes.medium),
                destino = destinoLocal,
                descDestino = descricaoClima(lugarViewModel, destinoLocal),
                iconeDestino = iconeClima(lugarViewModel, destinoLocal),
                // Segurar o dedo no mapa descobre o nome do lugar e preenche o campo
                aoSegurar = { ponto ->
                    lugarViewModel.nomeDoLugar(ponto) { lugar ->
                        if (lugar != null) {
                            lugarViewModel.escolher(lugar.endereco ?: "")
                            destinoLocal = lugar
                            erro = null
                        } else {
                            erro = R.string.lugar_erro_nome
                        }
                    }
                }
            )
        } else {
            // Tem trajeto: mostra os tempos
            val decorrido = agora - trajeto.inicio
            val minutosAndados = decorrido / 60_000
            val km = minutosAndados * METROS_POR_MINUTO / 1000

            // Em tela baixa os cards e o mapa rolam e o botão continua fixo embaixo
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Card de cima: o que mais importa, quanto falta
                    Card(modifier = Modifier.fillMaxWidth(), colors = coresCard()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.inicio_trajeto_ativo),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = stringResource(R.string.trajeto_restante, formatarTempo(trajeto.previsaoChegada - agora)),
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                    }

                    // Card de baixo: detalhes do trajeto (o padding garante um respiro entre os cards)
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        colors = coresCard()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                // Destino e sino na mesma linha. O sino só aparece com trajeto em andamento,
                                // porque este bloco inteiro só existe quando há trajeto
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = trajeto.destino ?: stringResource(R.string.trajeto_sem_destino),
                                        style = MaterialTheme.typography.titleLarge,
                                        modifier = Modifier.weight(1f)
                                    )
                                    // Sino cheio = lembretes ligados, só o contorno = desligados.
                                    // Tocar nele liga/desliga, igual ao switch do Perfil
                                    val lembretesLigados = usuario?.lembretesTrajeto == true
                                    val iconeSino = if (lembretesLigados) Icons.Filled.Notifications
                                                    else Icons.Outlined.Notifications
                                    // Área de toque de 48dp, com o ícone de 32dp no meio (padding de 8dp)
                                    Icon(
                                        imageVector = iconeSino,
                                        contentDescription = stringResource(R.string.trajeto_lembretes),
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clickable { viewModel.alterarLembretes(!lembretesLigados) }
                                            .padding(8.dp)
                                    )
                                }
                                Text(stringResource(R.string.trajeto_decorrido, formatarTempo(decorrido)))
                                Text(stringResource(R.string.trajeto_distancia, "%.1f".format(Locale.forLanguageTag("pt-BR"), km)))
                                trajeto.destinoLocal?.let { LinhaClima(lugarViewModel, it) }
                            }
                            // Enfeite (por isso sem contentDescription): o texto ao lado já diz o destino
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(VerdeAgua, MaterialTheme.shapes.small),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Place,
                                    contentDescription = null,
                                    tint = NoitePetroleo
                                )
                            }
                        }
                    }

                    // Altura fixa: o mapa está numa coluna com rolagem e não pode ocupar altura infinita
                    MapaTrajeto(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .height(240.dp)
                            .clip(MaterialTheme.shapes.medium),
                        destino = trajeto.destinoLocal,
                        descDestino = descricaoClima(lugarViewModel, trajeto.destinoLocal),
                        iconeDestino = iconeClima(lugarViewModel, trajeto.destinoLocal)
                    )
                }
            }
            MensagemErro(erro)
            Button(
                onClick = { viewModel.encerrarTrajeto() },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = coresBotaoPositivo()
            ) {
                Text(stringResource(R.string.trajeto_cheguei), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
