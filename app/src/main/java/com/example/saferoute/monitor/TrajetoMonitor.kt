package com.example.saferoute.monitor

import android.app.NotificationManager
import android.content.Context
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

// Quem liga e desliga o lembrete do trajeto. O MainViewModel só fala com esta classe,
// sem saber nada de WorkManager.
class TrajetoMonitor(context: Context) {
    private val wm = WorkManager.getInstance(context)
    private val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        private const val NOME_TRABALHO = "trajeto_ativo"
        // Nome do trabalho único do check-in (também só existe um por vez)
        private const val NOME_CHECKIN = "checkin_trajeto"
    }

    // Só existe um trajeto ativo por vez, então o trabalho único tem nome fixo.
    // Começa a avisar 10 segundos depois (para dar para ver na demo) e repete a cada 15 minutos,
    // que é o menor intervalo que o WorkManager aceita para trabalho repetido.
    fun iniciar(destino: String) {
        // Garante que nunca fica dois lembretes ao mesmo tempo
        cancelar()
        val dados = Data.Builder().putString("destino", destino).build()
        val pedido = PeriodicWorkRequestBuilder<TrajetoWorker>(
            repeatInterval = 15, repeatIntervalTimeUnit = TimeUnit.MINUTES
        ).setInitialDelay(10, TimeUnit.SECONDS)
            .setInputData(dados)
            .build()
        wm.enqueueUniquePeriodicWork(
            NOME_TRABALHO, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, pedido
        )
    }

    // Para o trabalho e tira a notificação que ainda estiver na barra
    fun cancelar() {
        wm.cancelUniqueWork(NOME_TRABALHO)
        nm.cancel(TrajetoWorker.ID_NOTIFICACAO)
    }

    // Agenda um aviso único para quando a previsão de chegada acabar ("Chegou bem?").
    // atrasoMs = quanto tempo falta até a previsão. Se já passou, vira 0 e avisa na hora
    fun agendarCheckin(destino: String, atrasoMs: Long) {
        // Só pode existir um aviso agendado: apaga o anterior antes de criar o novo
        cancelarCheckin()
        val dados = Data.Builder().putString("destino", destino).build()
        val pedido = OneTimeWorkRequestBuilder<CheckinWorker>()
            .setInitialDelay(atrasoMs.coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .setInputData(dados)
            .build()
        wm.enqueueUniqueWork(NOME_CHECKIN, ExistingWorkPolicy.REPLACE, pedido)
    }

    // Cancela o aviso que ainda não rodou e tira da barra o que já tiver aparecido
    fun cancelarCheckin() {
        wm.cancelUniqueWork(NOME_CHECKIN)
        nm.cancel(CheckinWorker.ID_CHECKIN)
    }
}
