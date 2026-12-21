package com.example.saferoute

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.saferoute.api.WeatherService
import com.example.saferoute.db.fb.FBDatabase
import com.example.saferoute.db.local.LocalDatabase
import com.example.saferoute.monitor.CheckinWorker
import com.example.saferoute.monitor.TrajetoMonitor
import com.example.saferoute.repo.Repository
import com.example.saferoute.ui.LugarViewModel
import com.example.saferoute.ui.LugarViewModelFactory
import com.example.saferoute.ui.nav.BottomNavBar
import com.example.saferoute.ui.nav.BottomNavItem
import com.example.saferoute.ui.nav.MainNavHost
import com.example.saferoute.ui.nav.Route
import com.example.saferoute.ui.theme.SafeRouteTheme
import com.example.saferoute.util.LocalizacaoAparelho
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    // Se a sessão acabar (Sair), volta para o Login e apaga as telas abertas
    private val ouvinteSessao = FirebaseAuth.AuthStateListener { auth ->
        if (auth.currentUser == null) {
            // A sessão pode cair sem passar pelo botão Sair, então para os avisos aqui também
            val monitor = TrajetoMonitor(applicationContext)
            monitor.cancelar()
            monitor.cancelarCheckin()
            startActivity(
                Intent(this, LoginActivity::class.java)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
        }
    }

    override fun onStart() {
        super.onStart()
        Firebase.auth.addAuthStateListener(ouvinteSessao)
    }

    override fun onStop() {
        super.onStop()
        Firebase.auth.removeAuthStateListener(ouvinteSessao)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // applicationContext no monitor: ele vive dentro do ViewModel e não pode segurar a Activity
        val viewModel: MainViewModel by viewModels {
            // Um arquivo de banco local por usuário: assim os contatos de uma conta
            // não aparecem na outra se duas pessoas usarem o mesmo celular
            val uid = Firebase.auth.currentUser?.uid ?: "sem_usuario"
            val repository = Repository(FBDatabase(), LocalDatabase(applicationContext, "db_$uid"))
            MainViewModelFactory(
                repository,
                TrajetoMonitor(applicationContext),
                LocalizacaoAparelho(applicationContext)
            )
        }
        // Mesmo padrão do MainViewModel: criado aqui e passado para baixo
        val lugarViewModel: LugarViewModel by viewModels {
            // applicationContext: não segura a tela na memória como a Activity seguraria
            LugarViewModelFactory(WeatherService(applicationContext))
        }

        setContent {
            val navController = rememberNavController()

            // Na tela de SOS a barra inferior some, para a tela ficar só com o socorro
            val entradaAtual by navController.currentBackStackEntryAsState()
            val naTelaSos = entradaAtual?.destination?.hasRoute(Route.Sos::class) == true

            // Navega quando o ViewModel pede uma página diferente da que está aberta.
            // Se já está nela (ex.: clique na barra), não faz nada.
            LaunchedEffect(viewModel.pagina) {
                val rota = viewModel.pagina ?: return@LaunchedEffect
                val destino = navController.currentDestination
                if (destino?.hasRoute(rota::class) == true) return@LaunchedEffect
                navController.navigate(rota) {
                    launchSingleTop = true
                    // O SOS não limpa a pilha: ao encerrar, o popBackStack volta para a aba de onde veio
                    if (rota !is Route.Sos) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        restoreState = true
                    }
                }
            }

            // Mantém a pagina igual à rota aberta (inclusive no Voltar do celular e no
            // popBackStack do SOS). Sem isso, pedir o SOS de novo não mudaria o valor
            // e a navegação não aconteceria.
            LaunchedEffect(entradaAtual) {
                val destino = entradaAtual?.destination ?: return@LaunchedEffect
                val rotaAtual = listOf(
                    Route.Inicio, Route.Trajeto, Route.Contatos,
                    Route.Historico, Route.Perfil, Route.Sos
                ).firstOrNull { destino.hasRoute(it::class) }
                if (rotaAtual != null) viewModel.pagina = rotaAtual
            }

            // Toque na notificação do trajeto: como a MainActivity é singleTop, o app não abre
            // de novo, ele recebe o Intent aqui. Se vier "tela = trajeto", vai para a aba Trajeto.
            // O DisposableEffect tira o ouvinte quando a tela sai, para não ficar ouvindo à toa.
            DisposableEffect(Unit) {
                val ouvinte = Consumer<Intent> { intent ->
                    if (intent.getStringExtra("tela") == "trajeto") {
                        viewModel.pagina = Route.Trajeto
                    }
                    // Botões da notificação "Chegou bem?": "acao" diz o que a pessoa escolheu.
                    // Se não tem trajeto na memória (app foi fechado), as duas funções não fazem nada
                    when (intent.getStringExtra("acao")) {
                        "chegou" -> viewModel.encerrarTrajeto()
                        "adiar" -> viewModel.adiarChegada()
                    }
                    // Tira a notificação do check-in da barra (o botão de ação não fecha sozinho)
                    getSystemService(NotificationManager::class.java).cancel(CheckinWorker.ID_CHECKIN)
                }
                addOnNewIntentListener(ouvinte)
                onDispose { removeOnNewIntentListener(ouvinte) }
            }

            // "Tá safe!" quando a pessoa confirma que chegou bem (botão, diálogo ou notificação).
            // Depois de mostrar, zera o aviso pra não repetir
            LaunchedEffect(viewModel.chegouBem) {
                if (viewModel.chegouBem) {
                    Toast.makeText(this@MainActivity, R.string.trajeto_ta_safe, Toast.LENGTH_SHORT).show()
                    viewModel.avisoChegouBemMostrado()
                }
            }

            // Android 13 ou mais: pede a permissão de notificação (sem ela o lembrete não aparece).
            // O pedido fica dentro do LaunchedEffect para rodar uma vez só, não a cada redesenho
            val pedirNotificacao = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
                onResult = {}
            )
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        this@MainActivity, Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    pedirNotificacao.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            SafeRouteTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(title = { Text(stringResource(R.string.app_name)) })
                    },
                    bottomBar = {
                        if (!naTelaSos) {
                            val items = listOf(
                                BottomNavItem.InicioButton,
                                BottomNavItem.TrajetoButton,
                                BottomNavItem.ContatosButton,
                                BottomNavItem.HistoricoButton,
                                BottomNavItem.PerfilButton,
                            )
                            BottomNavBar(navController = navController, viewModel = viewModel, items)
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        MainNavHost(
                            navController = navController,
                            viewModel = viewModel,
                            lugarViewModel = lugarViewModel
                        )
                    }
                }
            }
        }
    }
}
