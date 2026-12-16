package com.example.saferoute.monitor

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.example.saferoute.MainActivity
import com.example.saferoute.R

// O "trabalhador" que roda em background, mesmo com o app fechado.
// Cada vez que o WorkManager chama o doWork, ele mostra a notificação do trajeto.
class TrajetoWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    companion object {
        const val CHANNEL_ID = "SAFEROUTE_TRAJETO"
        // Id fixo: a notificação nova substitui a anterior em vez de empilhar
        const val ID_NOTIFICACAO = 1001
    }

    // Roda a cada rodada do trabalho. O destino vem do monitor, pelo inputData
    override fun doWork(): Result {
        val destino = inputData.getString("destino") ?: ""
        mostrarNotificacao(destino)
        return Result.success()
    }

    // O lint não enxerga que a permissão é conferida logo abaixo, por isso o SuppressLint
    @SuppressLint("MissingPermission")
    private fun mostrarNotificacao(destino: String) {
        // No Android 13 ou mais, sem a permissão não notifica (e também não dá erro)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        // Ao tocar na notificação, abre a MainActivity e avisa que é para ir na aba Trajeto
        val intent = Intent(applicationContext, MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        intent.putExtra("tela", "trajeto")

        // PendingIntent = "intent que o sistema guarda e dispara quando a pessoa toca".
        // FLAG_IMMUTABLE é obrigatório nas versões novas do Android
        val pendingIntent = PendingIntent.getActivity(
            applicationContext, ID_NOTIFICACAO, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        criarCanal()

        val texto = if (destino.isBlank()) "Trajeto em andamento. Toque para fazer o check-in."
                    else "Trajeto em andamento para $destino. Toque para fazer o check-in."

        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("SafeRoute")
            .setContentText(texto)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            // Some da barra quando a pessoa toca nela
            .setAutoCancel(true)

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(ID_NOTIFICACAO, builder.build())
    }

    // Canal de notificação: só existe do Android 8 (API 26) para cima.
    // Antes disso não precisa e a classe nem existe, por isso o return
    private fun criarCanal() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val canal = NotificationChannel(CHANNEL_ID, "Trajeto", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Lembretes do trajeto em andamento" }
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Criar de novo um canal que já existe não faz nada, então não tem problema repetir
        nm.createNotificationChannel(canal)
    }
}
