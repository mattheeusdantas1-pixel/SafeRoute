package com.example.saferoute.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.saferoute.R
import com.example.saferoute.model.Localizacao
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

// Quanto tempo espera o GPS antes de desistir, pra não travar o SOS
private const val ESPERA_GPS_MS = 10_000L

// Pega a posição real do aparelho. O ViewModel não tem Context, então essa classe faz o trabalho.
class LocalizacaoAparelho(private val context: Context) {
    private val cliente = LocationServices.getFusedLocationProviderClient(context)

    // Devolve a posição atual ou null se não tiver permissão ou não achar nada
    @SuppressLint("MissingPermission")
    suspend fun atual(): Localizacao? {
        val temPermissao = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!temPermissao) return null
        return try {
            // Primeiro tenta uma posição nova; se não vier, usa a última que o aparelho conhece
            val loc = withTimeoutOrNull(ESPERA_GPS_MS) {
                cliente.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
            } ?: cliente.lastLocation.await()
            loc?.let {
                Localizacao(it.latitude, it.longitude, context.getString(R.string.localizacao_minha_posicao))
            }
        } catch (e: CancellationException) {
            // Cancelaram o SOS no meio da espera: deixa cancelar de verdade
            throw e
        } catch (e: Exception) {
            null
        }
    }
}
