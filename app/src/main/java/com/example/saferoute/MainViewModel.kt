package com.example.saferoute

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.saferoute.model.AlertaSos
import com.example.saferoute.model.Contato
import com.example.saferoute.model.Localizacao
import com.example.saferoute.model.StatusTrajeto
import com.example.saferoute.model.Trajeto
import com.example.saferoute.monitor.TrajetoMonitor
import com.example.saferoute.repo.Repository
import com.example.saferoute.ui.nav.Route
import com.example.saferoute.util.LocalizacaoAparelho
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val MINUTO = 60_000L

// RN01: no máximo 5 contatos de confiança
const val MAX_CONTATOS = 5

// ===== Constantes do trajeto e do SOS =====
const val CONTAGEM_SOS_SEGUNDOS = 5          // RN06: tempo para cancelar antes de enviar
const val INTERVALO_SOS_MS = 60_000L         // RN07: reenvio a cada 1 minuto
const val MAX_ADIAMENTOS = 3                 // RN13: no máximo 3 vezes "Mais 15 min"
const val METROS_POR_MINUTO = 80.0           // distância simulada (GPS de verdade fica para a 3ª etapa)
private const val ADIAMENTO_MS = 15 * MINUTO
private const val DURACAO_MINIMA_MIN = 5        // RN12: trajeto de no mínimo 5 minutos
private const val DURACAO_MAXIMA_MIN = 180      // RN12: e no máximo 3 horas

// Quantos minutos faltam da hora atual até a previsão, arredondado
private fun duracaoMinutos(previsao: Long, agora: Long): Long =
    Math.round((previsao - agora) / MINUTO.toDouble())
const val TEMPO_RESPOSTA_CHECKIN_MS = 5 * MINUTO

// O ViewModel não fala com o Firebase nem com o Room direto: usa o Repository e lê os flows dele.
// O lembrete em background também não é com ele: quem liga e desliga é o TrajetoMonitor.
// E a posição do aparelho quem busca é o LocalizacaoAparelho
class MainViewModel(
    private val repository: Repository,
    private val monitor: TrajetoMonitor,
    private val localizacao: LocalizacaoAparelho
) : ViewModel() {
    // ===== CONTA, CONTATOS E HISTÓRICO =====

    // stateIn transforma o flow num StateFlow, que sempre guarda o último valor.
    // null = os dados da pessoa ainda não chegaram.
    // Eagerly: começa a ouvir já, porque o ViewModel usa o .value (no SOS, por exemplo)
    // mesmo que nenhuma tela esteja coletando
    val usuario = repository.usuario.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val contatos = repository.contatos.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Lazily: só começa quando o Histórico pede. O mais recente fica no topo
    val trajetos = repository.trajetos
        .map { lista -> lista.sortedByDescending { it.fim ?: it.inicio } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // Modo escuro escolhido no Perfil. Por enquanto só guarda a escolha;
    // o tema ainda não usa esse valor
    var modoEscuro by mutableStateOf(false)
        private set

    // RF03: editar o nome no Perfil. Devolve null se salvou; se não, o id do erro.
    // Não muda nada na mão: grava no Firebase e o flow do usuário traz o valor novo
    fun alterarNome(nome: String): Int? {
        val erro = if (nome.isBlank()) R.string.erro_nome_vazio else null
        if (erro == null) {
            // Sem os dados carregados não grava, senão apagaria o que está no banco
            val atual = usuario.value ?: return null
            repository.salvarUsuario(atual.copy(nome = nome.trim()))
        }
        return erro
    }

    // RF19: liga/desliga o gesto de sacudir o celular para pedir SOS
    fun alterarGestoSacudir(ativo: Boolean) {
        val atual = usuario.value ?: return
        repository.salvarUsuario(atual.copy(gestoSacudirAtivo = ativo))
    }

    // Lembretes de trajeto: liga/desliga e guarda no Firebase
    fun alterarLembretes(ativo: Boolean) {
        repository.atualizarLembretes(ativo)
        // Se já tem trajeto em andamento, o lembrete liga ou desliga na hora
        val t = trajetoAtual
        if (t != null) {
            if (ativo) monitor.iniciar(t.destino ?: "") else monitor.cancelar()
        }
    }

    fun alterarModoEscuro(ativo: Boolean) {
        modoEscuro = ativo
    }

    // Sair da conta: primeiro para o check-in, o lembrete e as notificações, depois encerra a sessão.
    // Quem leva para o Login é o ouvinte da MainActivity
    fun sair() {
        jobCheckin?.cancel()
        monitor.cancelar()
        monitor.cancelarCheckin()
        Firebase.auth.signOut()
    }

    // Devolve null se adicionou; se não, o id da mensagem de erro (R.string...)
    fun adicionarContato(nome: String, telefone: String, parentesco: String, email: String): Int? {
        val atuais = contatos.value
        val erro = when {
            atuais.size >= MAX_CONTATOS -> R.string.erro_limite_contatos   // RN01
            nome.isBlank() -> R.string.erro_nome_contato_vazio
            validarTelefone(telefone) != null -> R.string.erro_telefone      // RN02
            // E-mail é opcional: vazio passa, mas se foi digitado tem que ser válido
            email.isNotBlank() && validarEmail(email) != null -> R.string.erro_email
            // Não faz sentido avisar a si mesma: compara só os dígitos dos dois telefones
            telefone.filter { it.isDigit() } == usuario.value?.telefone?.filter { it.isDigit() } ->
                R.string.erro_telefone_proprio
            // RN03: o mesmo telefone duas vezes mandaria o alerta repetido
            atuais.any { it.telefone == telefone } -> R.string.erro_telefone_repetido
            else -> null
        }
        if (erro == null) {
            // Só manda para o banco: a lista muda quando o flow trouxer o contato novo
            val contato = Contato(
                nome = nome.trim(),
                telefone = telefone,
                // Campos opcionais: em branco vira null, para a tela saber que não tem
                parentesco = parentesco.trim().ifBlank { null },
                email = email.trim().ifBlank { null }
            )
            repository.adicionarContato(contato)
        }
        return erro
    }

    fun removerContato(contato: Contato) {
        repository.removerContato(contato)
    }

    // ===== TRAJETO, SOS E HISTÓRICO =====

    // null = nenhum trajeto ativo agora
    var trajetoAtual by mutableStateOf<Trajeto?>(null)
        private set

    // true = o horário previsto venceu e a tela tem que perguntar "Chegou bem?"
    var checkinPendente by mutableStateOf(false)
        private set

    // null = nenhum SOS ativo agora
    var sosAtual by mutableStateOf<AlertaSos?>(null)
        private set

    // Página que deve estar aberta. A MainActivity observa e navega.
    // Ela também acompanha a rota atual: assim, pedir o SOS de novo sempre
    // muda o valor e dispara a navegação.
    var pagina by mutableStateOf<Route?>(null)

    // Guardam as "tarefas que esperam" para poder cancelar quando precisar
    private var jobCheckin: Job? = null
    private var jobSos: Job? = null

    // RF09, RF29, RN09: começa um trajeto. Devolve null se deu certo, ou o id do erro
    fun iniciarTrajeto(
        destino: String,
        previsaoChegada: Long,
        destinoLocal: Localizacao? = null
    ): Int? {
        val agora = System.currentTimeMillis()
        val erro = when {
            trajetoAtual != null -> R.string.erro_trajeto_ja_ativo
            // RN12: de 5 minutos a 3 horas. Arredonda pra minuto inteiro, porque a tela calcula
            // a previsão um pouquinho antes (a busca do destino pode demorar alguns segundos)
            duracaoMinutos(previsaoChegada, agora) < DURACAO_MINIMA_MIN -> R.string.erro_duracao_curta
            duracaoMinutos(previsaoChegada, agora) > DURACAO_MAXIMA_MIN -> R.string.erro_duracao_longa
            else -> null
        }
        if (erro == null) {
            trajetoAtual = Trajeto(
                inicio = agora,
                previsaoChegada = previsaoChegada,
                destino = destino.trim().ifBlank { null },
                destinoLocal = destinoLocal
            )
            agendarCheckin()
            // Só avisa em background se a pessoa deixou os lembretes ligados
            if (usuario.value?.lembretesTrajeto == true) monitor.iniciar(destino.trim())
        }
        return erro
    }

    // RF30: espera o horário previsto, pergunta "Chegou bem?", e se ninguém responder aciona o SOS
    private fun agendarCheckin() {
        jobCheckin?.cancel()
        val previsao = trajetoAtual?.previsaoChegada ?: return
        // Agenda também o aviso em background, para o "Chegou bem?" aparecer com o app minimizado.
        // O agendarCheckin do monitor já apaga o aviso antigo, por isso não repete o cancelamento aqui
        monitor.agendarCheckin(trajetoAtual?.destino ?: "", previsao - System.currentTimeMillis())
        jobCheckin = viewModelScope.launch {
            delay(previsao - System.currentTimeMillis())
            checkinPendente = true
            delay(TEMPO_RESPOSTA_CHECKIN_MS)
            if (checkinPendente) {
                checkinPendente = false
                acionarSos()
            }
        }
    }

    // RF30, RN13: "Mais 15 min", no máximo 3 vezes
    fun adiarChegada(): Int? {
        val trajeto = trajetoAtual ?: return null
        if (trajeto.adiamentos >= MAX_ADIAMENTOS) return R.string.erro_limite_adiamentos
        trajetoAtual = trajeto.copy(
            previsaoChegada = System.currentTimeMillis() + ADIAMENTO_MS,
            adiamentos = trajeto.adiamentos + 1
        )
        checkinPendente = false
        agendarCheckin()
        return null
    }

    // true = acabou de confirmar "Cheguei bem": a MainActivity mostra o "Tá safe!" e zera isso.
    // Fica aqui (e não na tela) porque a confirmação pode vir do botão, do diálogo ou da notificação
    var chegouBem by mutableStateOf(false)
        private set

    fun avisoChegouBemMostrado() {
        chegouBem = false
    }

    // RF11: "Cheguei bem". O trajeto vai para o histórico
    fun encerrarTrajeto() {
        val trajeto = trajetoAtual ?: return
        chegouBem = true
        jobCheckin?.cancel()
        // Chegou: o aviso de check-in não faz mais sentido (nem o que já está na barra)
        monitor.cancelarCheckin()
        checkinPendente = false
        val agora = System.currentTimeMillis()
        val minutos = (agora - trajeto.inicio) / MINUTO
        val terminado = trajeto.copy(
            fim = agora,
            distanciaMetros = minutos * METROS_POR_MINUTO,
            // se um SOS tinha marcado como ALERTA, continua ALERTA
            status = if (trajeto.status == StatusTrajeto.ALERTA) StatusTrajeto.ALERTA else StatusTrajeto.SEGURO
        )
        repository.salvarTrajeto(terminado)
        trajetoAtual = null
        // Chegou: não tem mais o que lembrar
        monitor.cancelar()
    }

    // RF14, RN05, RN09: aciona o SOS. A contagem de 5 segundos fica na SosPage.
    fun acionarSos(): Int? {
        if (contatos.value.isEmpty()) return R.string.erro_sos_sem_contatos   // RN05
        if (sosAtual != null) return null                                 // já está ativo
        // Em SOS o lembrete de "faça o check-in" não faz mais sentido
        monitor.cancelar()
        jobCheckin?.cancel()
        // Em SOS ninguém precisa responder "Chegou bem?", então tira o aviso também
        monitor.cancelarCheckin()
        checkinPendente = false
        // RN09: se tinha trajeto, ele vira ALERTA
        trajetoAtual = trajetoAtual?.copy(status = StatusTrajeto.ALERTA)
        sosAtual = AlertaSos()
        return null
    }

    // RN07: depois da contagem, começa a "enviar" e repete a cada 1 minuto
    fun iniciarEnvios() {
        if (sosAtual == null || jobSos != null) return
        jobSos = viewModelScope.launch {
            while (sosAtual != null) {
                // Ainda não manda SMS de verdade: só conta e guarda a localização.
                // Pede a posição de novo a cada envio. Se não vier, repete a última enviada
                // (e se nunca teve nenhuma, fica null e o SOS sai do mesmo jeito)
                val local = localizacao.atual() ?: sosAtual?.ultimaLocalizacao
                sosAtual = sosAtual?.copy(
                    enviosRealizados = (sosAtual?.enviosRealizados ?: 0) + 1,
                    ultimaLocalizacao = local
                )
                delay(INTERVALO_SOS_MS)
            }
        }
    }

    // RN06: cancelou durante a contagem, nada foi enviado
    fun cancelarSos() {
        jobSos?.cancel()
        jobSos = null
        sosAtual = null
        trajetoAtual = trajetoAtual?.copy(status = StatusTrajeto.EM_ANDAMENTO)
        agendarCheckin()
        // O trajeto voltou ao normal: se os lembretes estão ligados, retoma
        if (trajetoAtual != null && usuario.value?.lembretesTrajeto == true) {
            monitor.iniciar(trajetoAtual?.destino ?: "")
        }
    }

    // RF17, RN08: encerrou o SOS. Vai para o histórico como ALERTA
    fun encerrarSos() {
        val sos = sosAtual ?: return
        // O trajeto acaba junto com o SOS, então garante que não sobra lembrete
        monitor.cancelar()
        jobSos?.cancel()
        jobSos = null
        val agora = System.currentTimeMillis()
        val trajeto = trajetoAtual
        val registro = if (trajeto != null) {
            trajeto.copy(fim = agora, status = StatusTrajeto.ALERTA)
        } else {
            // SOS sem trajeto: cria um registro só para aparecer no histórico
            Trajeto(
                inicio = sos.inicio,
                previsaoChegada = agora,
                fim = agora,
                destino = "SOS",
                status = StatusTrajeto.ALERTA
            )
        }
        repository.salvarTrajeto(registro)
        trajetoAtual = null
        sosAtual = null
        checkinPendente = false
    }

    // O init fica aqui no fim pra todas as propriedades já existirem quando ele rodar
    init {
        // Se o app foi reaberto, o trajeto (que só vive na memória) já se perdeu.
        // Então não pode sobrar lembrete, aviso de check-in nem notificação antiga
        monitor.cancelar()
        monitor.cancelarCheckin()
    }
}

// A Factory existe porque o ViewModel precisa de três parâmetros: o repository, o monitor e a localização
class MainViewModelFactory(
    private val repository: Repository,
    private val monitor: TrajetoMonitor,
    private val localizacao: LocalizacaoAparelho
): ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            return MainViewModel(repository, monitor, localizacao) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
