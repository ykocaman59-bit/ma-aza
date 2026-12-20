package com.magaza.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Installer.cleanup(this)
        setContent { StoreTheme { StoreApp() } }
    }
}

@Composable
fun StoreApp() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var selectedPkg by rememberSaveable { mutableStateOf<String?>(null) }
    val progress = remember { mutableStateMapOf<String, Float>() }
    val errors = remember { mutableStateMapOf<String, String>() }

    fun load() {
        scope.launch {
            loading = true
            error = null
            try {
                apps = Catalog.load()
            } catch (e: Exception) {
                error = "Liste yüklenemedi. İnternet bağlantını kontrol et.\n(${e.message})"
            }
            loading = false
        }
    }
    LaunchedEffect(Unit) { load() }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    BackHandler(enabled = selectedPkg != null) { selectedPkg = null }

    val installed = remember(tick, Installer.installTick.intValue, apps) {
        apps.associate { it.packageName to Installer.installedVersion(ctx, it.packageName) }
    }

    fun startInstall(item: AppItem) {
        scope.launch {
            errors.remove(item.packageName)
            progress[item.packageName] = 0f
            try {
                val f = Installer.download(ctx, item) { progress[item.packageName] = it }
                progress.remove(item.packageName)
                if (!Installer.install(ctx, f, item.packageName)) {
                    errors[item.packageName] = "Önce izni ver, sonra tekrar dene."
                }
            } catch (e: Exception) {
                progress.remove(item.packageName)
                errors[item.packageName] = "Hata: ${e.message}"
            }
        }
    }

    fun onAction(item: AppItem) {
        val inst = installed[item.packageName]
        if (inst != null && inst == item.version) Installer.open(ctx, item.packageName)
        else startInstall(item)
    }

    val selected = apps.find { it.packageName == selectedPkg }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        if (selected != null) {
            DetailScreen(
                item = selected,
                installed = installed[selected.packageName],
                progress = progress[selected.packageName],
                installing = Installer.installing[selected.packageName] == true,
                error = errors[selected.packageName] ?: Installer.messages[selected.packageName],
                onBack = { selectedPkg = null },
                onAction = { onAction(selected) },
                ctx = ctx
            )
        } else {
            HomeScreen(
                apps = apps,
                loading = loading,
                error = error,
                installed = installed,
                progress = progress,
                errors = errors,
                onRefresh = { load() },
                onOpenDetail = { selectedPkg = it.packageName },
                onAction = { onAction(it) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    apps: List<AppItem>,
    loading: Boolean,
    error: String?,
    installed: Map<String, String?>,
    progress: Map<String, Float>,
    errors: Map<String, String>,
    onRefresh: () -> Unit,
    onOpenDetail: (AppItem) -> Unit,
    onAction: (AppItem) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf("Tümü") }
    val cats = remember(apps) {
        listOf("Tümü") + apps.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val filtered = remember(apps, query, cat) {
        apps.filter {
            (cat == "Tümü" || it.category == cat) &&
                (query.isBlank() || it.name.contains(query, true) || it.description.contains(query, true))
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Mağaza", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                Text(
                    "${apps.size} uygulama",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, contentDescription = "Yenile") }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Uygulama ara") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Temizle") }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
        )

        if (cats.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(cats) { c ->
                    FilterChip(selected = c == cat, onClick = { cat = c }, label = { Text(c) })
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        Box(Modifier.fillMaxSize()) {
            when {
                loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                error != null -> Column(
                    Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(error, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onRefresh) { Text("Tekrar dene") }
                }
                filtered.isEmpty() -> Text(
                    if (apps.isEmpty()) "Henüz uygulama yok." else "Sonuç bulunamadı.",
                    Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filtered, key = { it.packageName }) { item ->
                        AppRow(
                            item = item,
                            installed = installed[item.packageName],
                            progress = progress[item.packageName],
                            installing = Installer.installing[item.packageName] == true,
                            error = errors[item.packageName] ?: Installer.messages[item.packageName],
                            onClick = { onOpenDetail(item) },
                            onAction = { onAction(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AppRow(
    item: AppItem,
    installed: String?,
    progress: Float?,
    installing: Boolean,
    error: String?,
    onClick: () -> Unit,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(item, 56.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sub = listOf(item.category, item.size).filter { it.isNotBlank() }.joinToString(" • ")
                    if (sub.isNotBlank()) {
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (item.description.isNotBlank()) {
                        Text(
                            item.description,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                ActionButton(installed, item.version, progress, installing, onAction)
            }
            if (progress != null) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            } else if (installing) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (error != null) {
                Spacer(Modifier.height(6.dp))
                Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun ActionButton(installed: String?, version: String, progress: Float?, installing: Boolean, onClick: () -> Unit) {
    val label = when {
        progress != null -> "${(progress * 100).toInt()}%"
        installing -> "Kuruluyor"
        installed == null -> "Yükle"
        installed != version -> "Güncelle"
        else -> "Aç"
    }
    if (progress == null && !installing && installed != null && installed == version) {
        FilledTonalButton(onClick = onClick) { Text(label) }
    } else {
        Button(onClick = onClick, enabled = progress == null && !installing) { Text(label) }
    }
}

@Composable
fun AppIcon(item: AppItem, size: Dp) {
    var loaded by remember(item.iconUrl) { mutableStateOf(false) }
    Box(
        Modifier.size(size)
            .clip(RoundedCornerShape(size * 0.24f))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        if (!loaded) {
            Text(
                item.name.take(1).uppercase(),
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.4f).sp,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        if (item.iconUrl.isNotBlank()) {
            AsyncImage(
                model = item.iconUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { loaded = true }
            )
        }
    }
}

@Composable
fun InfoBox(title: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun DetailScreen(
    item: AppItem,
    installed: String?,
    progress: Float?,
    installing: Boolean,
    error: String?,
    onBack: () -> Unit,
    onAction: () -> Unit,
    ctx: Context
) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())
    ) {
        IconButton(onClick = onBack, modifier = Modifier.padding(4.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri")
        }

        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(item, 88.dp)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(item.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                if (item.category.isNotBlank()) {
                    Text(item.category, color = MaterialTheme.colorScheme.primary)
                }
                if (installed != null) {
                    Text(
                        "Yüklü sürüm: $installed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                val label = when {
                    progress != null -> "İndiriliyor %${(progress * 100).toInt()}"
                    installing -> "Kuruluyor..."
                    installed == null -> "Yükle"
                    installed != item.version -> "Güncelle"
                    else -> "Aç"
                }
                Button(
                    onClick = onAction,
                    enabled = progress == null && !installing,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text(label) }
            }
            if (installed != null) {
                OutlinedButton(
                    onClick = { Installer.uninstall(ctx, item.packageName) },
                    modifier = Modifier.height(48.dp)
                ) { Text("Kaldır") }
            }
        }
        if (progress != null) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
        } else if (installing) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
        }
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBox("Sürüm", item.version, Modifier.weight(1f))
            InfoBox("Boyut", item.size.ifBlank { "-" }, Modifier.weight(1f))
            InfoBox("Kategori", item.category.ifBlank { "-" }, Modifier.weight(1f))
        }

        if (item.screenshots.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text(
                "Ekran görüntüleri",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(item.screenshots) { url ->
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .height(320.dp)
                            .aspectRatio(9f / 16f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                }
            }
        }

        if (item.description.isNotBlank()) {
            Spacer(Modifier.height(24.dp))
            Text(
                "Hakkında",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(item.description, modifier = Modifier.padding(horizontal = 20.dp))
        }

        if (item.changelog.isNotBlank()) {
            Spacer(Modifier.height(24.dp))
            Text(
                "Yenilikler",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(item.changelog, modifier = Modifier.padding(horizontal = 20.dp))
        }

        Spacer(Modifier.height(32.dp))
    }
}
