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

// Trabalho de uma vez só: roda quando o horário previsto do trajeto acaba e mostra
// o "Chegou bem?" mesmo com o app minimizado. Diferente do TrajetoWorker, que repete.
// Não depende do switch de lembretes: o check-in faz parte da segurança, então sempre agenda.
class CheckinWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    companion object {
        const val CHANNEL_ID = "SAFEROUTE_CHECKIN"
        // Id fixo: se o aviso aparecer de novo, ele substitui o anterior
        const val ID_CHECKIN = 1002
        // Os botões usam requestCode próprio, senão o sistema acharia que os três
        // PendingIntent são o mesmo e só um deles funcionaria
        private const val REQ_ABRIR = 1002
        private const val REQ_CHEGOU = 1003
        private const val REQ_ADIAR = 1004
    }

    // O destino vem do monitor, pelo inputData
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

        criarCanal()

        // Toque na notificação em si: só abre o app na aba Trajeto
        val abrir = criarPendingIntent(REQ_ABRIR, acao = null)
        // Botões: abrem o app na aba Trajeto levando o que a pessoa escolheu em "acao".
        // Quem trata é o ouvinte de novo Intent da MainActivity
        val chegou = criarPendingIntent(REQ_CHEGOU, acao = "chegou")
        val adiar = criarPendingIntent(REQ_ADIAR, acao = "adiar")

        val texto = if (destino.isBlank()) {
            applicationContext.getString(R.string.checkin_aviso_texto)
        } else {
            applicationContext.getString(R.string.checkin_aviso_texto_destino, destino)
        }

        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(applicationContext.getString(R.string.trajeto_checkin_titulo))
            .setContentText(texto)
            // Prioridade alta: aparece como aviso na tela, não só na barra
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(abrir)
            .addAction(0, applicationContext.getString(R.string.trajeto_cheguei), chegou)
            .addAction(0, applicationContext.getString(R.string.trajeto_mais_15), adiar)
            // Some da barra quando a pessoa toca nela
            .setAutoCancel(true)

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(ID_CHECKIN, builder.build())
    }

    // Monta o PendingIntent que abre a MainActivity. É o mesmo esquema do TrajetoWorker:
    // extra "tela" para cair na aba Trajeto e, nos botões, o extra "acao" com a escolha.
    // FLAG_IMMUTABLE é obrigatório nas versões novas do Android
    private fun criarPendingIntent(requestCode: Int, acao: String?): PendingIntent {
        val intent = Intent(applicationContext, MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        intent.putExtra("tela", "trajeto")
        if (acao != null) intent.putExtra("acao", acao)
        return PendingIntent.getActivity(
            applicationContext, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // Canal de notificação: só existe do Android 8 (API 26) para cima.
    // Importância alta para o aviso aparecer na tela, já que é uma pergunta de segurança
    private fun criarCanal() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val canal = NotificationChannel(
            CHANNEL_ID,
            applicationContext.getString(R.string.checkin_canal_nome),
            NotificationManager.IMPORTANCE_HIGH
        ).apply { description = applicationContext.getString(R.string.checkin_canal_descricao) }
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Criar de novo um canal que já existe não faz nada, então não tem problema repetir
        nm.createNotificationChannel(canal)
    }
}
