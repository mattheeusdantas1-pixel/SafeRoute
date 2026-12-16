package com.example.saferoute.ui

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.saferoute.api.WeatherService
import com.example.saferoute.api.toClima
import com.example.saferoute.api.toPrevisao
import com.example.saferoute.model.Clima
import com.example.saferoute.model.Localizacao
import com.example.saferoute.model.Previsao
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

    // Sugestões da busca enquanto a pessoa digita
    var sugestoes by mutableStateOf<List<Localizacao>>(emptyList())
        private set

    // Busca em andamento, para poder cancelar quando a pessoa digita rápido
    private var busca: Job? = null

    fun buscar(texto: String) {
        // Cancela a busca anterior para uma resposta velha não sobrescrever a nova
        busca?.cancel()
        if (texto.length < 3) {
            sugestoes = emptyList()
            return
        }
        busca = viewModelScope.launch {
            runCatching {
                service.search(texto)
            }.onSuccess { res ->
                // null é resposta sem corpo: mantém as sugestões como estavam
                res?.let { lista ->
                    sugestoes = lista.mapNotNull { item ->
                        val lat = item.lat
                        val lon = item.lon
                        val nome = item.name
                        if (lat != null && lon != null && nome != null) {
                            // Nome e região, para diferenciar cidades com o mesmo nome
                            Localizacao(lat, lon, listOfNotNull(nome, item.region).joinToString(", "))
                        } else null
                    }
                }
            }.onFailure {
                // Falhou ou foi cancelada: não mexe nas sugestões
                Log.w("SafeRoute WARNING", "" + it.message)
            }
        }
    }

    fun limparSugestoes() {
        busca?.cancel()
        sugestoes = emptyList()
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
