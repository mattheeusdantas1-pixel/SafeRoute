package com.example.saferoute.ui

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.saferoute.MainViewModel
import com.example.saferoute.R

// Uma linha com o texto à esquerda e o switch à direita.
// A linha tem 56dp de altura (mais que os 48dp mínimos) para ficar fácil de acertar com o dedo.
@Composable
fun LinhaSwitch(
    texto: String,
    marcado: Boolean,
    onMudar: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().height(56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = texto,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        // Desligado: a bolinha padrão quase some no modo escuro, por isso a cor mais forte
        Switch(
            checked = marcado,
            onCheckedChange = onMudar,
            colors = SwitchDefaults.colors(
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
    }
}

@Composable
fun PerfilPage(
    modifier: Modifier = Modifier,
    viewModel: MainViewModel
) {
    // null enquanto os dados não chegam do Firebase
    val usuario = viewModel.usuario.collectAsStateWithLifecycle().value
    val activity = LocalActivity.current as Activity
    val nomeSalvo = usuario?.nome ?: ""

    // Cópia local do nome: a pessoa digita à vontade e só vai para o ViewModel no Salvar
    var nome by rememberSaveable(nomeSalvo) { mutableStateOf(nomeSalvo) }
    var erro by rememberSaveable { mutableStateOf<Int?>(null) }
    // Só faz sentido salvar se o nome mudou (e se os dados já chegaram)
    val nomeMudou = usuario != null && nome != nomeSalvo

    // SpaceBetween empurra o Sair para baixo, na zona do polegar.
    // A rolagem é para telas baixas, onde o Sair ficaria fora da tela.
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = stringResource(R.string.conta_titulo),
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(modifier = Modifier.height(16.dp))

            // Avatar grande no topo. Sem nome salvo, usa o e-mail para tirar a inicial
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                AvatarFoto(
                    nome = nomeSalvo.ifBlank { usuario?.email ?: "" },
                    tamanho = 96.dp
                )
            }
            Spacer(modifier = Modifier.height(16.dp))

            DataField(
                label = stringResource(R.string.campo_nome),
                value = nome,
                onValueChange = { nome = it; erro = null },
                modifier = Modifier.fillMaxWidth()
            )
            MensagemErro(erro, Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    erro = viewModel.alterarNome(nome)
                    if (erro == null) {
                        Toast.makeText(activity, R.string.conta_nome_salvo, Toast.LENGTH_SHORT).show()
                    }
                },
                enabled = nomeMudou,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = coresBotaoPositivo()
            ) {
                CadeadoDesabilitado(nomeMudou)
                Text(stringResource(R.string.botao_salvar), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(16.dp))

            // E-mail da conta: só leitura, no mesmo padrão do telefone logo abaixo
            OutlinedTextField(
                value = usuario?.email ?: "",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.conta_campo_email)) },
                supportingText = {
                    Text(
                        text = stringResource(R.string.conta_email_info),
                        style = MaterialTheme.typography.bodyLarge
                    )
                },
                trailingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            // readOnly: aparece igual aos outros campos, mas não deixa editar.
            // O telefone é a "identidade" da conta, por isso não muda (RF04).
            // O cadeado avisa isso sem depender de cor: o texto embaixo explica o motivo
            OutlinedTextField(
                value = formatarTelefone(usuario?.telefone ?: ""),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.campo_telefone)) },
                supportingText = {
                    Text(
                        text = stringResource(R.string.conta_telefone_info),
                        style = MaterialTheme.typography.bodyLarge
                    )
                },
                trailingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Os switches leem o valor do ViewModel e avisam o ViewModel quando mudam
            LinhaSwitch(
                texto = stringResource(R.string.conta_gesto_sacudir),
                marcado = usuario?.gestoSacudirAtivo ?: true,
                onMudar = { viewModel.alterarGestoSacudir(it) }
            )
            // Lembretes de trajeto: fica salvo no Firebase, junto com os dados da pessoa
            LinhaSwitch(
                texto = stringResource(R.string.conta_lembretes_trajeto),
                marcado = usuario?.lembretesTrajeto == true,
                onMudar = { viewModel.alterarLembretes(it) }
            )
            LinhaSwitch(
                texto = stringResource(R.string.conta_modo_escuro),
                marcado = viewModel.modoEscuro,
                onMudar = { viewModel.alterarModoEscuro(it) }
            )
        }

        BotaoContorno(
            onClick = {
                Toast.makeText(activity, R.string.conta_saiu, Toast.LENGTH_SHORT).show()
                // O ViewModel cancela os avisos e encerra a sessão
                viewModel.sair()
            },
            modifier = Modifier.padding(top = 16.dp).fillMaxWidth().height(56.dp)
        ) {
            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null)
            Spacer(modifier = Modifier.size(8.dp))
            Text(stringResource(R.string.conta_botao_sair), style = MaterialTheme.typography.titleMedium)
        }
    }
}
