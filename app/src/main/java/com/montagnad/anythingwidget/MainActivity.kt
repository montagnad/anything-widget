package com.montagnad.anythingwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.montagnad.anythingwidget.data.ConfigRepository
import com.montagnad.anythingwidget.data.LoadedBundle
import com.montagnad.anythingwidget.data.WidgetProfile
import com.montagnad.anythingwidget.widget.refreshAllWidgets
import com.montagnad.anythingwidget.widget.AnythingWidgetReceiver
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private val AppColors = darkColorScheme(
    primary = Color(0xFFFF7A45),
    onPrimary = Color(0xFF1A0F0A),
    background = Color(0xFF17171C),
    surface = Color(0xFF17171C),
    onSurface = Color(0xFFF5F5F7),
    onSurfaceVariant = Color(0xFFB4B4BE),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = ConfigRepository(applicationContext)
        setContent {
            MaterialTheme(colorScheme = AppColors) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    WidgetEditorScreen(repo)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WidgetEditorScreen(repo: ConfigRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var jsonText by remember { mutableStateOf(repo.localJson()) }
    var urlText by remember { mutableStateOf(repo.remoteUrl()) }
    var info by remember { mutableStateOf("Carregando…") }
    var error by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var profiles by remember { mutableStateOf<List<WidgetProfile>>(emptyList()) }
    var activeWidgets by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }

    fun reloadInfo() {
        scope.launch {
            val loaded = repo.loadBundle()
            info = describeLoaded(loaded)
            profiles = loaded.bundle.profiles
            activeWidgets = repo.activeWidgetIds().map { id -> id to repo.effectiveProfileId(id, loaded.bundle) }
        }
    }

    fun applyToWidgets() {
        scope.launch {
            runCatching { refreshAllWidgets(context.applicationContext) }
        }
    }

    LaunchedEffect(Unit) { reloadInfo() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Anything Widget",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Edite o JSON abaixo — ou deixe seu agente de IA editar o widget.json do projeto e rodar scripts/push-widget.ps1 (ou push-widget.sh). " +
                "O arquivo pode ter vários widgets (perfis) em \"widgets\"; cada widget na home usa um perfil, escolhido na lista abaixo. " +
                "Prioridade das fontes: URL remota > config.json externo > este editor > exemplo embutido.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = info,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )

        OutlinedTextField(
            value = jsonText,
            onValueChange = { jsonText = it },
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp),
            label = { Text("widget.json") },
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val failure = runCatching { repo.saveFromEditor(jsonText) }.exceptionOrNull()
                    if (failure != null) {
                        error = failure.message ?: "JSON inválido"
                        status = null
                    } else {
                        error = null
                        status = "Configuração salva. Widgets atualizados."
                        applyToWidgets()
                        reloadInfo()
                    }
                },
                modifier = Modifier.weight(1f),
            ) { Text("Salvar e atualizar") }

            OutlinedButton(
                onClick = {
                    runCatching { jsonText = repo.resetToSample() }
                    error = null
                    status = "Exemplo restaurado. Widgets atualizados."
                    applyToWidgets()
                    reloadInfo()
                },
                modifier = Modifier.weight(1f),
            ) { Text("Restaurar exemplo") }
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        status?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }

        OutlinedButton(
            onClick = {
                val pinned = pinWidget(context)
                status = if (pinned) {
                    "Confirme na janela do launcher para adicionar o widget e toque em \"Atualizar lista de widgets\"."
                } else {
                    "Seu launcher não suporta adicionar o widget automaticamente. Adicione manualmente: segure a tela inicial > Widgets > Anything Widget."
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Adicionar à tela inicial") }

        // ----- Widgets ativos e perfis -----
        Text(
            text = "Widgets na tela inicial",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        if (activeWidgets.isEmpty()) {
            Text(
                text = "Nenhum widget na home ainda. Ao adicionar, cada widget novo pega automaticamente o primeiro perfil livre.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            activeWidgets.forEachIndexed { index, (widgetId, profileId) ->
                val currentName = profiles.firstOrNull { it.id == profileId }?.name ?: profileId
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Widget ${index + 1} (id $widgetId) · perfil atual: $currentName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        profiles.forEach { profile ->
                            val selected = profile.id == profileId
                            val compact = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            if (selected) {
                                Button(onClick = {}, contentPadding = compact) { Text("✓ ${profile.name}") }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            repo.setBinding(widgetId, profile.id)
                                            error = null
                                            status = "Widget ${index + 1} agora usa o perfil \"${profile.name}\"."
                                            runCatching { refreshAllWidgets(context.applicationContext) }
                                            reloadInfo()
                                        }
                                    },
                                    contentPadding = compact,
                                ) { Text(profile.name) }
                            }
                        }
                    }
                }
            }
            TextButton(onClick = { reloadInfo() }) { Text("Atualizar lista de widgets") }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = "URL remota (opcional)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "Se preenchida, o widget busca o JSON nessa URL a cada atualização (a cada ~15 min, ao abrir o app ou ao tocar em ↻).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = urlText,
            onValueChange = { urlText = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("URL do widget.json") },
            placeholder = { Text("http://192.168.0.10:8787/widget.json") },
            singleLine = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val failure = runCatching { repo.saveRemoteUrl(urlText) }.exceptionOrNull()
                    if (failure != null) {
                        error = failure.message ?: "URL inválida"
                        status = null
                    } else {
                        error = null
                        status = if (urlText.isBlank()) {
                            "URL remota removida."
                        } else {
                            "URL salva. O widget vai buscá-la agora (se falhar, usa o cache)."
                        }
                        applyToWidgets()
                        reloadInfo()
                    }
                },
            ) { Text("Salvar URL") }

            OutlinedButton(
                onClick = {
                    urlText = ""
                    runCatching { repo.saveRemoteUrl("") }
                    error = null
                    status = "URL remota removida."
                    applyToWidgets()
                    reloadInfo()
                },
            ) { Text("Limpar URL") }
        }
    }
}

private fun pinWidget(context: Context): Boolean {
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported) return false
    val component = ComponentName(context, AnythingWidgetReceiver::class.java)
    return manager.requestPinAppWidget(component, null, null)
}

private fun describeLoaded(loaded: LoadedBundle): String {
    val time = if (loaded.updatedAtMillis > 0) {
        val format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        " · atualizado em ${format.format(Date(loaded.updatedAtMillis))}"
    } else {
        ""
    }
    val warning = loaded.warning?.let { "\nAviso: $it" } ?: ""
    val names = loaded.bundle.profiles.joinToString(", ") { it.id }
    return "Fonte ativa: ${loaded.source}$time · perfis: $names$warning"
}
