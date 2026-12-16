package com.example.saferoute.api

import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import coil.ImageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Call
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class WeatherService(private val context: Context) {
    private var weatherAPI: WeatherServiceAPI

    // allowHardware(false): bitmap de hardware não pode ser lido nem copiado
    private val imageLoader = ImageLoader.Builder(context)
        .allowHardware(false).build()

    init {
        val retrofitAPI = Retrofit.Builder()
            .baseUrl(WeatherServiceAPI.BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
        weatherAPI = retrofitAPI.create(WeatherServiceAPI::class.java)
    }

    // As funções são suspend: quem chama espera a resposta sem travar a tela.
    // Se a rede falhar o execute lança erro, e quem chama é que trata

    // Coordenadas para nome do lugar. Devolve null se não achar
    suspend fun getName(lat: Double, lng: Double): String? {
        return search("$lat,$lng")?.firstOrNull()?.name
    }

    // Nome para coordenadas. Pega só o primeiro resultado, porque buscar por
    // nome costuma devolver várias cidades parecidas
    suspend fun getLocation(name: String): APILocation? {
        return search(name)?.firstOrNull()
    }

    // Busca genérica. Dispatchers.IO é a thread de rede, fora da que desenha a tela
    suspend fun search(query: String): List<APILocation>? = withContext(Dispatchers.IO) {
        val call: Call<List<APILocation>?> = weatherAPI.search(query)
        call.execute().body()
    }

    // Clima atual de um ponto. O query pode ser "lat,lng"
    suspend fun getWeather(query: String): APICurrentWeather? = withContext(Dispatchers.IO) {
        val call: Call<APICurrentWeather?> = weatherAPI.weather(query)
        call.execute().body()
    }

    // Previsão dos próximos dias de um ponto. O query pode ser "lat,lng"
    suspend fun getForecast(query: String): APIWeatherForecast? = withContext(Dispatchers.IO) {
        val call: Call<APIWeatherForecast?> = weatherAPI.forecast(query)
        call.execute().body()
    }

    // Baixa o ícone como Bitmap, porque o marcador do mapa só aceita Bitmap.
    // Devolve null se falhar
    suspend fun getBitmap(imgUrl: String): Bitmap? = withContext(Dispatchers.IO) {
        val request = ImageRequest.Builder(context)
            .data(imgUrl).allowHardware(false).build()
        val response = imageLoader.execute(request)
        response.drawable?.toBitmap()
    }
}
