package dev.grago.ng

import android.os.Bundle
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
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
    var kaliVariant by remember { mutableStateOf("Minimal") }
    var rootfsPath by remember { mutableStateOf("") }
    var mountAllStorage by remember { mutableStateOf(false) }
    var rootStatus by remember { mutableStateOf("Not checked") }
    var busy by remember { mutableStateOf(false) }
    var setupMessage by remember { mutableStateOf("Check root access to unlock the guided Kali setup.") }

    Surface(Modifier.fillMaxSize(), color = Background) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("GRAGO-NG", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text("Linux, under your control.", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("ANDROID ROOT ENVIRONMENT", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)

            StatusPanel(rootStatus)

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
                                    setupMessage = if (rootStatus == "Available") "Root access confirmed. Choose Kali or an existing rootfs." else "Root check failed: ${result.output}"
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
                        Text("KALI ROOTFS", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ModeButton("Minimal", kaliVariant == "Minimal", Modifier.weight(1f)) { kaliVariant = "Minimal" }
                            ModeButton("Full", kaliVariant == "Full", Modifier.weight(1f)) { kaliVariant = "Full" }
                        }
                        Button(
                            enabled = rootStatus == "Available" && !busy,
                            onClick = {
                                setupMessage = "Kali $kaliVariant selected. Download/install is not implemented yet; no files have been downloaded."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Continue with Kali $kaliVariant") }
                        Text("Kali installation is enabled only after a successful root check. Destination and free-space checks will be required before download.", color = Muted, fontSize = 12.sp)
                    } else {
                        Text("Enter the absolute path to an existing Linux rootfs.", color = Muted, fontSize = 13.sp)
                        OutlinedTextField(
                            value = rootfsPath,
                            onValueChange = { rootfsPath = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Absolute rootfs path") },
                            placeholder = { Text("/data/local/stryker/release") },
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
                            Text("Optional: internal shared storage and detected removable volumes.", color = Muted, fontSize = 11.sp)
                        }
                    }
                    if (mountAllStorage) {
                        Text("Storage is exposed inside the selected rootfs at /sdcard and /storage. Only locations accessible to root are mounted.", color = Muted, fontSize = 11.sp)
                        Button(
                            enabled = rootStatus == "Available" && rootfsPath.startsWith("/") && !busy,
                            onClick = {
                                busy = true
                                setupMessage = "Mounting accessible Android storage…"
                                Thread {
                                    val result = StorageMountManager.mountAccessibleStorage(rootfsPath.trim())
                                    activity.runOnUiThread {
                                        setupMessage = result.output
                                        busy = false
                                    }
                                }.start()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Mount accessible storage") }
                        OutlinedButton(
                            enabled = rootStatus == "Available" && !busy,
                            onClick = {
                                busy = true
                                setupMessage = "Cleaning up Grago-NG storage mounts…"
                                Thread {
                                    val result = StorageMountManager.unmountSessionStorage()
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
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("LINUX SESSION", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text("Stopped", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Session start/stop, Kali download, and storage bind mounts are the next implementation stages.", color = Muted, fontSize = 13.sp)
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
private fun StatusPanel(rootStatus: String) {
    Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("ROOT ACCESS", color = Muted, fontSize = 10.sp, letterSpacing = 1.3.sp)
                Text(rootStatus, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("LINUX SESSION", color = Muted, fontSize = 10.sp, letterSpacing = 1.3.sp)
                Text("Stopped", color = Accent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
