package com.magaza.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { StoreScreen() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen() {
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }

    fun load() {
        scope.launch {
            loading = true; error = null
            try { apps = Catalog.load() } catch (e: Exception) { error = "Liste yüklenemedi: ${e.message}" }
            loading = false
        }
    }
    LaunchedEffect(Unit) { load() }
    // Kurulumdan dönünce "Yüklü" durumunu yenile
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Mağaza") },
                actions = { TextButton(onClick = { load() }) { Text("Yenile") } }
            )
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                error != null -> Text(error!!, Modifier.align(Alignment.Center).padding(24.dp))
                apps.isEmpty() -> Text("Henüz uygulama yok.", Modifier.align(Alignment.Center))
                else -> LazyColumn(
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) { items(apps) { AppCard(it, tick) } }
            }
        }
    }
}

@Composable
fun AppCard(item: AppItem, tick: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Float?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    val installed = remember(tick, item) { Installer.installedVersion(ctx, item.packageName) }

    val label = when {
        installed == null -> "Yükle"
        installed != item.version -> "Güncelle"
        else -> "Yüklü"
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) { Text(item.name.take(1).uppercase(), fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.name, fontWeight = FontWeight.Bold)
                    Text("v${item.version}  •  ${item.size}", style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    enabled = label != "Yüklü" && progress == null,
                    onClick = {
                        scope.launch {
                            progress = 0f; msg = null
                            try {
                                val f = Installer.download(ctx, item) { progress = it }
                                progress = null
                                if (!Installer.install(ctx, f)) msg = "İzin ver, sonra tekrar dene."
                            } catch (e: Exception) {
                                progress = null; msg = "Hata: ${e.message}"
                            }
                        }
                    }
                ) { Text(label) }
            }
            if (item.description.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(item.description, style = MaterialTheme.typography.bodyMedium)
            }
            progress?.let {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth())
            }
            msg?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
