package com.example.saferoute.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.saferoute.api.WeatherService
import com.example.saferoute.api.toClima
import com.example.saferoute.api.toPrevisao
import com.example.saferoute.model.Clima
import com.example.saferoute.model.Localizacao
import com.example.saferoute.model.Previsao
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds

// Chave do clima e da previsão: o ponto no formato "lat,lng", que a API entende
fun chaveDoLocal(local: Localizacao): String = "${local.latitude},${local.longitude}"

// Guarda a conversa com a API de lugares fora da tela
class LugarViewModel(private val service: WeatherService) : ViewModel() {

    // Nome digitado para coordenadas. Entrega null se não achou
    fun resolverDestino(nome: String, onResponse: (Localizacao?) -> Unit) {
        viewModelScope.launch {
            // runCatching: se a internet cair o app não fecha
            runCatching {
                service.getLocation(nome)
            }.onSuccess { achado ->
                val lat = achado?.lat
                val lng = achado?.lon
                if (lat != null && lng != null) {
                    onResponse(Localizacao(lat, lng, nome))
                } else {
                    onResponse(null)
                }
            }.onFailure {
                Log.w("SafeRoute WARNING", "" + it.message)
                onResponse(null)
            }
        }
    }

    // Ponto do mapa para nome do lugar. Entrega null se não achou
    fun nomeDoLugar(ponto: LatLng, onResponse: (Localizacao?) -> Unit) {
        viewModelScope.launch {
            runCatching {
                service.getName(ponto.latitude, ponto.longitude)
            }.onSuccess { nome ->
                if (nome != null) {
                    onResponse(Localizacao(ponto.latitude, ponto.longitude, nome))
                } else {
                    onResponse(null)
                }
            }.onFailure {
                Log.w("SafeRoute WARNING", "" + it.message)
                onResponse(null)
            }
        }
    }

    // ===== Campo de destino e sugestões =====

    // O que está escrito no campo
    private val _consulta = MutableStateFlow("")
    val consulta = _consulta.asStateFlow()

    // true enquanto está esperando a API responder
    private val _carregando = MutableStateFlow(false)
    val carregando = _carregando.asStateFlow()

    private val _sugestoes = MutableStateFlow<List<Localizacao>>(emptyList())
    val sugestoes = _sugestoes.asStateFlow()

    // Nome que a pessoa já escolheu (na sugestão ou no mapa): esse não precisa buscar
    private var escolhido: String? = null

    // O init vem depois dos flows de cima, senão eles ainda não existiriam
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private fun observarConsulta() {
        viewModelScope.launch {
            _consulta
                // Espera a pessoa parar de digitar. Campo limpo ou nome escolhido passa na hora,
                // para cancelar logo a busca que estiver no meio
                .debounce { texto ->
                    if (texto.isEmpty() || texto == escolhido) 0.milliseconds else 400.milliseconds
                }
                .map { it.trim() }
                .distinctUntilChanged()   // ignora o mesmo texto repetido
                .mapLatest { texto ->     // chegou texto novo: cancela a busca anterior
                    if (texto.length < 3 || texto == escolhido?.trim()) {
                        _carregando.value = false
                        emptyList<Localizacao>()
                    } else {
                        _carregando.value = true
                        buscarLugares(texto)
                    }
                }
                .collect { lugares ->
                    _carregando.value = false
                    _sugestoes.value = lugares
                }
        }
    }

    init {
        observarConsulta()
    }

    private suspend fun buscarLugares(texto: String): List<Localizacao> {
        return try {
            service.search(texto)?.mapNotNull { item ->
                val lat = item.lat
                val lon = item.lon
                val nome = item.name
                if (lat != null && lon != null && nome != null) {
                    // Nome e região, para diferenciar cidades com o mesmo nome
                    Localizacao(lat, lon, listOfNotNull(nome, item.region).joinToString(", "))
                } else null
            } ?: emptyList()
        } catch (e: CancellationException) {
            throw e   // cancelamento não é erro, deixa passar
        } catch (e: Exception) {
            // Sem internet: fica sem sugestões e o app não fecha
            Log.w("SafeRoute WARNING", "" + e.message)
            emptyList()
        }
    }

    // A pessoa digitou: volta a buscar
    fun mudarConsulta(valor: String) {
        escolhido = null
        _consulta.update { valor }
    }

    // Preenche o campo com um lugar escolhido, sem buscar de novo
    fun escolher(nome: String) {
        escolhido = nome
        _consulta.update { nome }
        _sugestoes.update { emptyList() }
    }

    fun limpar() {
        escolhido = null
        _consulta.update { "" }
        _sugestoes.update { emptyList() }
    }

    // Clima atual guardado por ponto. Flow: quando o mapa muda, a tela que coleta recompõe
    private val _clima = MutableStateFlow<Map<String, Clima>>(emptyMap())
    val clima = _clima.asSharedFlow()

    fun carregarClima(chave: String) {
        if (_clima.value[chave] != null) return   // já tem (ou já está buscando)

        // Marca antes da corrotina, assim dois pedidos juntos não buscam duas vezes
        _clima.update { atual -> atual + (chave to Clima.CARREGANDO) }
        viewModelScope.launch {
            runCatching {
                service.getWeather(chave)?.toClima()
            }.onSuccess { clima ->
                _clima.update { atual -> atual + (chave to (clima ?: Clima.ERROR)) }
            }.onFailure {
                Log.w("SafeRoute WARNING", "" + it.message)
                _clima.update { atual -> atual + (chave to Clima.ERROR) }
            }
        }
    }

    // Baixa o ícone como Bitmap para o marcador do mapa.
    // Só faz algo se o clima já chegou e ainda não tem o ícone
    fun carregarBitmap(chave: String) {
        val clima = _clima.value[chave] ?: return
        if (clima == Clima.CARREGANDO || clima == Clima.ERROR || clima.bitmap != null) return

        viewModelScope.launch {
            runCatching {
                service.getBitmap(clima.imgUrl)
            }.onSuccess { bitmap ->
                // copy cria uma cópia trocando só o bitmap; a mudança no mapa recompõe a tela
                if (bitmap != null) {
                    _clima.update { atual -> atual + (chave to clima.copy(bitmap = bitmap)) }
                }
            }.onFailure {
                Log.w("SafeRoute WARNING", "" + it.message)
            }
        }
    }

    private val _previsao = MutableStateFlow<Map<String, List<Previsao>?>>(emptyMap())
    val previsao = _previsao.asSharedFlow()

    fun carregarPrevisao(chave: String) {
        if (_previsao.value[chave] != null) return

        // Lista vazia enquanto carrega (a tela não mostra nada). Se falhar, fica vazia
        _previsao.update { atual -> atual + (chave to emptyList()) }
        viewModelScope.launch {
            runCatching {
                service.getForecast(chave)?.toPrevisao()
            }.onSuccess { dias ->
                _previsao.update { atual -> atual + (chave to (dias ?: emptyList())) }
            }.onFailure {
                Log.w("SafeRoute WARNING", "" + it.message)
            }
        }
    }
}
