package com.example.mckgenesis

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberTabRowState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(color = Color(0xFF020617)) {
                    MckGenesisApp()
                }
            }
        }
    }
}

private data class AssetFile(
    val uri: Uri,
    val name: String,
    val sizeLabel: String
)

private enum class PreviewTab(val label: String, val path: String) {
    Manifest("manifest.json", "/manifest.json"),
    Core("entity.core", "/entity.core"),
    Memory("data/memory.json", "/data/memory.json"),
    Log("logs/session.log", "/logs/session.log")
}

@Composable
private fun MckGenesisApp() {
    val context = LocalContext.current
    val assets = remember { mutableStateListOf<AssetFile>() }
    var entityName by remember { mutableStateOf("ENTITY_ZERO") }
    var entityId by remember { mutableStateOf("entity_zero") }
    var activeTab by remember { mutableStateOf(PreviewTab.Manifest) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var latestPhotoUri by remember { mutableStateOf<Uri?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            latestPhotoUri?.let { uri ->
                val name = "photo_${timestamp()}.jpg"
                assets.add(AssetFile(uri, name, "Scatto fotocamera"))
                statusMessage = "Foto aggiunta agli assets."
                statusIsError = false
            }
        } else {
            statusMessage = "Scatto annullato."
            statusIsError = true
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                val name = queryDisplayName(context.contentResolver, uri) ?: "asset_${timestamp()}"
                val sizeLabel = querySizeLabel(context.contentResolver, uri)
                assets.add(AssetFile(uri, name, sizeLabel))
            }
            statusMessage = "${uris.size} file aggiunti agli assets."
            statusIsError = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.values.all { it }
        if (!granted) {
            statusMessage = "Permessi non concessi: alcune funzioni potrebbero non funzionare."
            statusIsError = true
        }
    }

    LaunchedEffect(Unit) {
        val permissions = buildList {
            add(android.Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(android.Manifest.permission.READ_MEDIA_IMAGES)
            } else {
                add(android.Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Header()

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xCC0F172A)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = "CARICA ASSETS",
                    color = Color(0xFFCBD5F5),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                DropZone(
                    onPickFiles = { filePicker.launch(arrayOf("*/*")) },
                    onTakePhoto = {
                        latestPhotoUri = createTempImageUri(context)
                        latestPhotoUri?.let { cameraLauncher.launch(it) }
                    }
                )

                FileList(assets = assets, onRemove = { assets.removeAt(it) })

                Divider(color = Color(0xFF1E293B))

                LabeledInput(
                    label = "NOME ENTITÀ",
                    value = entityName,
                    onChange = { entityName = it.uppercase(Locale.getDefault()) }
                )
                LabeledInput(
                    label = "PACKAGE ID (FOLDER)",
                    value = entityId,
                    onChange = { entityId = it.lowercase(Locale.getDefault()) }
                )
            }
        }

        Button(
            onClick = {
                if (assets.isEmpty()) {
                    statusMessage = "Carica almeno un asset!"
                    statusIsError = true
                } else {
                    val result = createZip(context, entityName, entityId, assets)
                    statusMessage = result.message
                    statusIsError = !result.success
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
        ) {
            Icon(Icons.Default.Save, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("GENERA .MCK.ZIP", fontWeight = FontWeight.Bold)
        }

        Text(
            text = "Nota: lo ZIP verrà salvato nella cartella Download del dispositivo.",
            color = Color(0xFF94A3B8),
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        PreviewPanel(entityName, entityId, assets, activeTab, onTabChange = { activeTab = it })

        PrivacyPolicy()

        statusMessage?.let { message ->
            StatusBanner(message = message, isError = statusIsError)
        }
    }
}

@Composable
private fun Header() {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(id = R.drawable.mck_logo),
                contentDescription = null,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "MCK GENESIS STRUCTURED",
                    color = Color(0xFF3B82F6),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Sistema di Impacchettamento Gerarchico (v1.1)",
                    color = Color(0xFF64748B),
                    fontSize = 12.sp
                )
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, Color(0xFF1E3A8A), RoundedCornerShape(12.dp))
                .background(Color(0x332563EB))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(text = "FORMAT: MCK/1.0", color = Color(0xFF60A5FA), fontSize = 10.sp)
        }
    }
}

@Composable
private fun DropZone(onPickFiles: () -> Unit, onTakePhoto: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1222)),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF334155), RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Seleziona file o scatta una foto.",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = onPickFiles) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Galleria / File")
                }
                TextButton(onClick = onTakePhoto) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scatta foto")
                }
            }
            Text(
                text = "I file caricati andranno in /assets/",
                color = Color(0xFF60A5FA),
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun FileList(assets: List<AssetFile>, onRemove: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (assets.isEmpty()) {
            Text(
                text = "Nessun file selezionato",
                color = Color(0xFF64748B),
                fontSize = 11.sp
            )
        } else {
            assets.forEachIndexed { index, asset ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x80202A3B))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "assets/${asset.name}",
                            color = Color(0xFFE2E8F0),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(text = asset.sizeLabel, color = Color(0xFF94A3B8), fontSize = 9.sp)
                    }
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Rimuovi",
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier
                            .size(20.dp)
                            .clickable { onRemove(index) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LabeledInput(label: String, value: String, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = label, color = Color(0xFF94A3B8), fontSize = 10.sp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0F172A))
                .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                textStyle = TextStyle(
                    color = Color(0xFF93C5FD),
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PreviewPanel(
    entityName: String,
    entityId: String,
    assets: List<AssetFile>,
    activeTab: PreviewTab,
    onTabChange: (PreviewTab) -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1222)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            val tabs = PreviewTab.values().toList()
            TabRow(
                selectedTabIndex = tabs.indexOf(activeTab),
                containerColor = Color(0xFF0F172A),
                contentColor = Color(0xFF60A5FA),
                divider = { Divider(color = Color(0xFF1E293B)) },
                tabRowState = rememberTabRowState()
            ) {
                tabs.forEach { tab ->
                    Tab(
                        selected = tab == activeTab,
                        onClick = { onTabChange(tab) },
                        text = { Text(tab.label, fontSize = 11.sp) }
                    )
                }
            }

            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "PATH: ${activeTab.path}",
                    color = Color(0xFF64748B),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF010410))
                        .padding(12.dp)
                ) {
                    Text(
                        text = buildPreviewText(activeTab, entityName, entityId, assets),
                        color = Color(0xFFBFDBFE),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivacyPolicy() {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xCC0F172A)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Privacy Policy",
                color = Color(0xFFCBD5F5),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "• I file selezionati restano sul dispositivo e vengono letti solo per creare il pacchetto .mck.zip.",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp
            )
            Text(
                text = "• Le foto scattate sono salvate localmente nella cache e incluse solo se l’utente le aggiunge.",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp
            )
            Text(
                text = "• Nessun dato viene inviato a server esterni.",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun StatusBanner(message: String, isError: Boolean) {
    val background = if (isError) Color(0x33262222) else Color(0x33221622)
    val border = if (isError) Color(0xFF7F1D1D) else Color(0xFF14532D)
    val text = if (isError) Color(0xFFFCA5A5) else Color(0xFF86EFAC)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Text(text = message, color = text, fontSize = 12.sp)
    }
}

private fun buildPreviewText(
    tab: PreviewTab,
    entityName: String,
    entityId: String,
    assets: List<AssetFile>
): String {
    return when (tab) {
        PreviewTab.Manifest -> buildManifest(entityName, entityId, assets)
        PreviewTab.Core -> buildCore(entityName, assets)
        PreviewTab.Memory -> buildMemory(assets)
        PreviewTab.Log -> buildLog(assets)
    }
}

private fun buildManifest(entityName: String, entityId: String, assets: List<AssetFile>): String {
    val assetsIndex = assets.joinToString(prefix = "[\n", postfix = "\n]") {
        "    \"assets/${it.name}\""
    }
    return """
        {
          \"format\": \"MCK\",
          \"version\": 1,
          \"id\": \"${entityId.lowercase(Locale.getDefault())}\",
          \"name\": \"${entityName.uppercase(Locale.getDefault())}\",
          \"description\": \"Pacchetto MCK generato con struttura gerarchica v1.1.\",
          \"entrypoint\": \"entity.core\",
          \"created_utc\": \"${isoTimestamp()}\",
          \"folders\": [\"assets\", \"data\", \"logs\", \"research\"],
          \"assets_index\": $assetsIndex,
          \"data_index\": [\"memory.json\"],
          \"rules\": {
            \"required_files\": [\"manifest.json\", \"entity.core\"],
            \"required_folders\": [\"assets\", \"data\", \"logs\", \"research\"]
          }
        }
    """.trimIndent()
}

private fun buildCore(entityName: String, assets: List<AssetFile>): String {
    return """
        [IDENTITY]
        NAME=${entityName.uppercase(Locale.getDefault())}
        PURPOSE=Gestione asset e analisi dati MCK Structured
        ASSETS_COUNT=${assets.size}

        [STATE]
        MODE=READY
        CONFIDENCE=ALTA

        [RULES]
        - Input esterni mappati rigorosamente in /assets/
        - Persistenza logica situata in /data/memory.json
        - Tracciamento sessione in /logs/session.log

        [DIRECTORY_STRUCTURE]
        /manifest.json
        /entity.core
        /assets/     [${assets.size} file esterni]
        /data/       [Persistenza dati]
        /logs/       [Tracciamento eventi]
        /research/   [Documentazione e fonti]
    """.trimIndent()
}

private fun buildMemory(assets: List<AssetFile>): String {
    val entries = assets.joinToString(prefix = "[\n", postfix = "\n]") {
        "    {\n      \"topic\": \"bulk_asset_import\",\n      \"source\": \"${it.name}\",\n      \"full_path\": \"assets/${it.name}\",\n      \"timestamp\": \"${isoTimestamp()}\",\n      \"status\": \"INDEXED\"\n    }"
    }
    return """
        {
          \"facts\": $entries,
          \"history\": [
            { \"event\": \"initial_build\", \"timestamp\": \"${isoTimestamp()}\" }
          ]
        }
    """.trimIndent()
}

private fun buildLog(assets: List<AssetFile>): String {
    return """
        SESSION START
        TIMESTAMP=${isoTimestamp()}
        ACTION=GENERATE_STRUCTURED_PACKAGE
        STATUS=SUCCESS
        ASSETS_INJECTED=${assets.size}
        FOLDERS_INIT=[assets, data, logs, research]
    """.trimIndent()
}

private data class ZipResult(val success: Boolean, val message: String)

private fun createZip(
    context: Context,
    entityName: String,
    entityId: String,
    assets: List<AssetFile>
): ZipResult {
    val safeId = entityId.ifBlank { "entity" }.lowercase(Locale.getDefault())
    val fileName = "$safeId.mck.zip"
    return try {
        val resolver = context.contentResolver
        val uri = createDownloadFile(resolver, fileName)
        if (uri == null) {
            ZipResult(false, "Impossibile salvare lo ZIP in Download.")
        } else {
            resolver.openOutputStream(uri)?.use { outputStream ->
                ZipOutputStream(outputStream).use { zip ->
                    val root = "$safeId.mck/"
                    zip.putNextEntry(ZipEntry(root))
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("${root}manifest.json"))
                    zip.write(buildManifest(entityName, safeId, assets).toByteArray())
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("${root}entity.core"))
                    zip.write(buildCore(entityName, assets).toByteArray())
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("${root}data/memory.json"))
                    zip.write(buildMemory(assets).toByteArray())
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("${root}logs/session.log"))
                    zip.write(buildLog(assets).toByteArray())
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("${root}research/"))
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("${root}assets/"))
                    zip.closeEntry()

                    assets.forEach { asset ->
                        zip.putNextEntry(ZipEntry("${root}assets/${asset.name}"))
                        resolver.openInputStream(asset.uri)?.use { input ->
                            input.copyTo(zip)
                        }
                        zip.closeEntry()
                    }
                }
            }
            ZipResult(true, "Pacchetto v1.1 generato correttamente in Download!")
        }
    } catch (error: Exception) {
        ZipResult(false, "Errore durante la creazione dello ZIP: ${error.message}")
    }
}

private fun createDownloadFile(resolver: ContentResolver, fileName: String): Uri? {
    val contentValues = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
        put(MediaStore.Downloads.MIME_TYPE, "application/zip")
        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
    }
    return resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
}

private fun createTempImageUri(context: Context): Uri? {
    val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
    val file = File(context.cacheDir, "mck_photo_$timeStamp.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
    val projection = arrayOf(MediaStore.MediaColumns.DISPLAY_NAME)
    resolver.query(uri, projection, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
        if (cursor.moveToFirst() && nameIndex >= 0) {
            return cursor.getString(nameIndex)
        }
    }
    return null
}

private fun querySizeLabel(resolver: ContentResolver, uri: Uri): String {
    val projection = arrayOf(MediaStore.MediaColumns.SIZE)
    resolver.query(uri, projection, null, null, null)?.use { cursor ->
        val sizeIndex = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
        if (cursor.moveToFirst() && sizeIndex >= 0) {
            val size = cursor.getLong(sizeIndex)
            return formatSize(size)
        }
    }
    return "Dimensione sconosciuta"
}

private fun formatSize(size: Long): String {
    val kb = size / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1 -> String.format(Locale.getDefault(), "%.1f MB", mb)
        kb >= 1 -> String.format(Locale.getDefault(), "%.1f KB", kb)
        else -> "$size B"
    }
}

private fun isoTimestamp(): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.getDefault()).format(Date())

private fun timestamp(): String =
    SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
