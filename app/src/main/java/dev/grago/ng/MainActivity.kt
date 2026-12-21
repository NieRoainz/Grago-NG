package dev.grago.ng

import android.os.Bundle
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Background = Color(0xFF0B0D10)
private val Panel = Color(0xFF15191F)
private val Accent = Color(0xFFB7F34A)
private val Muted = Color(0xFF929AA5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Background,
                surface = Panel,
                primary = Accent,
                onBackground = Color.White,
                onSurface = Color.White
            )) { GragoDashboard() }
        }
    }
}

@Composable
private fun GragoDashboard() {
    val activity = LocalContext.current as ComponentActivity
    var setupMode by remember { mutableStateOf("Kali Linux") }
    var kaliVariant by remember { mutableStateOf(KaliVariant.MINIMAL) }
    var installPath by remember { mutableStateOf("/data/local/grago-ng/kali") }
    var rootfsPath by remember { mutableStateOf("") }
    var mountAllStorage by remember { mutableStateOf(false) }
    var rootStatus by remember { mutableStateOf("Not checked") }
    var busy by remember { mutableStateOf(false) }
    var installProgress by remember { mutableStateOf(-1) }
    var installStage by remember { mutableStateOf("") }
    var selectedRootfs by remember { mutableStateOf("") }
    var sessionRunning by remember { mutableStateOf(false) }
    var terminalOutput by remember { mutableStateOf("Grago-NG terminal is ready when a Linux session starts.") }
    var terminalCommand by remember { mutableStateOf("") }
    var setupMessage by remember { mutableStateOf("Check root access to begin environment setup.") }

    DisposableEffect(activity) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    KaliInstallService.ACTION_PROGRESS -> {
                        installStage = intent.getStringExtra(KaliInstallService.EXTRA_STAGE).orEmpty()
                        installProgress = intent.getIntExtra(KaliInstallService.EXTRA_PERCENT, -1)
                    }
                    KaliInstallService.ACTION_DONE -> {
                        val success = intent.getBooleanExtra(KaliInstallService.EXTRA_SUCCESS, false)
                        setupMessage = intent.getStringExtra(KaliInstallService.EXTRA_MESSAGE).orEmpty()
                        if (success) selectedRootfs = intent.getStringExtra(KaliInstallService.EXTRA_DESTINATION).orEmpty()
                        installStage = if (success) "Installation complete" else "Installation stopped"
                        installProgress = if (success) 100 else -1
                        busy = false
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(KaliInstallService.ACTION_PROGRESS)
            addAction(KaliInstallService.ACTION_DONE)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            activity.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            activity.registerReceiver(receiver, filter)
        }
        onDispose { runCatching { activity.unregisterReceiver(receiver) } }
    }

    Surface(Modifier.fillMaxSize(), color = Background) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("GRAGO-NG", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text("Linux, under your control.", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("ANDROID ROOT ENVIRONMENT", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)

            StatusPanel(rootStatus, sessionRunning)

            Text("ENVIRONMENT SETUP", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Root access", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Button(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            setupMessage = "Requesting root permission…"
                            Thread {
                                val result = RootAccess.check()
                                activity.runOnUiThread {
                                    rootStatus = if (result.success && result.output.trim() == "0") "Available" else "Unavailable"
                                    setupMessage = if (rootStatus == "Available") "Root access confirmed. Choose a setup route." else "Root check failed: ${result.output}"
                                    busy = false
                                }
                            }.start()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (busy) "Please wait…" else "Check root access") }

                    Text("Choose your Linux environment", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ModeButton("Kali Linux", setupMode == "Kali Linux", Modifier.weight(1f)) { setupMode = "Kali Linux" }
                        ModeButton("Existing rootfs", setupMode == "Existing rootfs", Modifier.weight(1f)) { setupMode = "Existing rootfs" }
                    }

                    if (setupMode == "Kali Linux") {
                        Text("KALI ROOTFS • ${KaliRootfsCatalog.RELEASE}", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            KaliVariant.values().forEach { variant ->
                                ModeButton(variant.label, kaliVariant == variant, Modifier.weight(1f)) { kaliVariant = variant }
                            }
                        }
                        Text(
                            "${kaliVariant.archiveSize} download • ${KaliRootfsCatalog.architecture()} architecture",
                            color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = installPath,
                            onValueChange = { installPath = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Installation destination") },
                            placeholder = { Text("/data/local/grago-ng/kali") },
                            singleLine = true
                        )
                        Button(
                            enabled = rootStatus == "Available" && !busy && installPath.startsWith("/") &&
                                KaliRootfsCatalog.downloadUrl(kaliVariant) != null,
                            onClick = {
                                busy = true
                                installProgress = 0
                                installStage = "Starting background installer…"
                                setupMessage = "Kali installation is running in a foreground service."
                                val installIntent = Intent(activity, KaliInstallService::class.java).apply {
                                    putExtra(KaliInstallService.EXTRA_VARIANT, kaliVariant.name)
                                    putExtra(KaliInstallService.EXTRA_DESTINATION, installPath.trim())
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    activity.startForegroundService(installIntent)
                                } else {
                                    activity.startService(installIntent)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (busy) "Installing…" else "Download and install Kali ${kaliVariant.label}") }
                        if (installStage.isNotBlank()) {
                            Text(installStage, color = Muted, fontSize = 12.sp)
                            if (installProgress >= 0) {
                                LinearProgressIndicator(
                                    progress = { installProgress / 100f },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text("$installProgress%", color = Accent, fontSize = 11.sp)
                            } else if (busy) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                        Text(
                            "Downloads the official Kali NetHunter rootfs, verifies SHA-256, then extracts as root into a new destination. Existing destinations are never overwritten.",
                            color = Muted, fontSize = 11.sp
                        )
                    } else {
                        Text("Enter the absolute path to an existing Linux rootfs.", color = Muted, fontSize = 13.sp)
                        OutlinedTextField(
                            value = rootfsPath,
                            onValueChange = { rootfsPath = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Absolute rootfs path") },
                            placeholder = { Text("/data/local/linux/rootfs") },
                            singleLine = true
                        )
                        Button(
                            enabled = rootStatus == "Available" && !busy,
                            onClick = {
                                if (rootfsPath.isBlank() || !rootfsPath.startsWith("/")) {
                                    setupMessage = "Enter a valid absolute path beginning with /."
                                } else {
                                    busy = true
                                    setupMessage = "Checking rootfs path and Linux markers…"
                                    Thread {
                                        val result = RootAccess.validateRootfs(rootfsPath.trim())
                                        activity.runOnUiThread {
                                            setupMessage = result.output
                                            selectedRootfs = if (result.success) rootfsPath.trim() else selectedRootfs
                                            busy = false
                                        }
                                    }.start()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Validate rootfs") }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = mountAllStorage, onCheckedChange = { mountAllStorage = it })
                        Column {
                            Text("Mount all accessible storage", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Optional internal and dynamically detected external storage.", color = Muted, fontSize = 11.sp)
                        }
                    }
                    if (mountAllStorage) {
                        Text("Storage will be exposed inside the selected rootfs at /sdcard and /storage. External volume names are detected on the device, not hardcoded.", color = Muted, fontSize = 11.sp)
                        Button(
                            enabled = rootStatus == "Available" && !busy && selectedRootfs.isNotBlank(),
                            onClick = {
                                val selectedPath = selectedRootfs
                                busy = true
                                setupMessage = "Mounting accessible Android storage…"
                                Thread {
                                    val result = StorageMountManager.mountAccessibleStorage(selectedPath)
                                    activity.runOnUiThread {
                                        setupMessage = result.output
                                        busy = false
                                    }
                                }.start()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Mount accessible storage") }

                    }
                    if (selectedRootfs.isNotBlank()) {
                        OutlinedButton(
                            enabled = rootStatus == "Available" && !busy,
                            onClick = {
                                busy = true
                                setupMessage = "Cleaning up Grago-NG storage mounts…"
                                Thread {
                                    val result = StorageMountManager.unmountSessionStorage(selectedRootfs)
                                    activity.runOnUiThread {
                                        setupMessage = result.output
                                        busy = false
                                    }
                                }.start()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Unmount Grago-NG storage") }
                    }
                    Text(setupMessage, color = Accent, fontSize = 12.sp)
                }
            }

            Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("LINUX SESSION", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text(if (sessionRunning) "Running" else "Stopped", color = if (sessionRunning) Accent else Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (selectedRootfs.isBlank()) "Install Kali or validate an existing rootfs to prepare a Linux session." else "Rootfs: $selectedRootfs", color = Muted, fontSize = 12.sp)
                    Button(
                        enabled = rootStatus == "Available" && !busy && (sessionRunning || selectedRootfs.isNotBlank()),
                        onClick = {
                            busy = true
                            if (sessionRunning) {
                                val result = RootSessionManager.stop()
                                setupMessage = result.output
                                busy = false
                            } else {
                                val path = selectedRootfs
                                Thread {
                                    val mountResult = if (mountAllStorage) StorageMountManager.mountAccessibleStorage(path) else RootResult(true, "Storage mounts disabled.")
                                    if (!mountResult.success) {
                                        activity.runOnUiThread {
                                            setupMessage = mountResult.output
                                            busy = false
                                        }
                                    } else {
                                        val result = RootSessionManager.start(
                                            path,
                                            onOutput = { line ->
                                                activity.runOnUiThread {
                                                    terminalOutput = (terminalOutput + "\n" + line).takeLast(12000)
                                                }
                                            },
                                            onExit = { code ->
                                                val cleanup = if (mountAllStorage) {
                                                    StorageMountManager.unmountSessionStorage(path)
                                                } else {
                                                    RootResult(true, "No optional storage mounts to clean.")
                                                }
                                                activity.runOnUiThread {
                                                    sessionRunning = false
                                                    terminalOutput = (terminalOutput + "\n[session exited: $code]").takeLast(12000)
                                                    if (mountAllStorage) setupMessage = cleanup.output
                                                }
                                            }
                                        )
                                        activity.runOnUiThread {
                                            setupMessage = result.output
                                            sessionRunning = result.success
                                            busy = false
                                        }
                                    }
                                }.start()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (sessionRunning) "Stop Linux session" else "Start Linux session") }
                    Surface(color = Background, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            terminalOutput,
                            modifier = Modifier.padding(12.dp),
                            color = Color(0xFFD5E0D0),
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                    OutlinedTextField(
                        value = terminalCommand,
                        onValueChange = { terminalCommand = it },
                        enabled = sessionRunning,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Linux command") },
                        placeholder = { Text("whoami") },
                        singleLine = true
                    )
                    OutlinedButton(
                        enabled = sessionRunning && terminalCommand.isNotBlank(),
                        onClick = {
                            val command = terminalCommand
                            val result = RootSessionManager.send(command)
                            terminalOutput = (terminalOutput + "\n$ $command").takeLast(12000)
                            if (!result.success) setupMessage = result.output
                            terminalCommand = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Send command") }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text("Grago-NG • v0.1.0 • Early development", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun ModeButton(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (selected) Button(onClick = onClick, modifier = modifier) { Text(label) }
    else OutlinedButton(onClick = onClick, modifier = modifier) { Text(label) }
}

@Composable
private fun StatusPanel(rootStatus: String, sessionRunning: Boolean = false) {
    Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("ROOT ACCESS", color = Muted, fontSize = 10.sp, letterSpacing = 1.3.sp)
                Text(rootStatus, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("LINUX SESSION", color = Muted, fontSize = 10.sp, letterSpacing = 1.3.sp)
                Text(if (sessionRunning) "Running" else "Stopped", color = Accent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
