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
import androidx.compose.foundation.shape.RoundedCornerShape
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
            )) {
                GragoDashboard()
            }
        }
    }
}

@Composable
private fun GragoDashboard() {
    var setupMode by remember { mutableStateOf("Kali Linux") }
    var kaliVariant by remember { mutableStateOf("Minimal") }
    var rootfsPath by remember { mutableStateOf("") }
    var mountAllStorage by remember { mutableStateOf(false) }
    var setupMessage by remember {
        mutableStateOf("Root availability will be checked before Kali setup can begin.")
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text("GRAGO-NG", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text("Linux, under your control.", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("ANDROID ROOT ENVIRONMENT", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)

            StatusPanel()

            Text("ENVIRONMENT SETUP", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Choose your Linux environment", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("When root access is available, Kali Linux is the default guided setup.", color = Muted, fontSize = 13.sp)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (setupMode == "Kali Linux") {
                            Button(onClick = { setupMode = "Kali Linux" }, modifier = Modifier.weight(1f)) { Text("Kali Linux") }
                        } else {
                            OutlinedButton(onClick = { setupMode = "Kali Linux" }, modifier = Modifier.weight(1f)) { Text("Kali Linux") }
                        }
                        if (setupMode == "Existing rootfs") {
                            Button(onClick = { setupMode = "Existing rootfs" }, modifier = Modifier.weight(1f)) { Text("Existing rootfs") }
                        } else {
                            OutlinedButton(onClick = { setupMode = "Existing rootfs" }, modifier = Modifier.weight(1f)) { Text("Existing rootfs") }
                        }
                    }

                    if (setupMode == "Kali Linux") {
                        Text("KALI ROOTFS SIZE", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (kaliVariant == "Minimal") {
                                Button(onClick = { kaliVariant = "Minimal" }, modifier = Modifier.weight(1f)) { Text("Minimal") }
                            } else {
                                OutlinedButton(onClick = { kaliVariant = "Minimal" }, modifier = Modifier.weight(1f)) { Text("Minimal") }
                            }
                            if (kaliVariant == "Full") {
                                Button(onClick = { kaliVariant = "Full" }, modifier = Modifier.weight(1f)) { Text("Full") }
                            } else {
                                OutlinedButton(onClick = { kaliVariant = "Full" }, modifier = Modifier.weight(1f)) { Text("Full") }
                            }
                        }
                        Text("Kali rootfs will be downloaded only after root access, destination, and available storage are checked.", color = Muted, fontSize = 12.sp)
                        Button(
                            onClick = {
                                setupMessage = "Kali $kaliVariant selected. Root detection and the download/install workflow are not implemented yet."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Continue with Kali $kaliVariant") }
                    } else {
                        Text("Use a rootfs from anywhere. Enter its absolute path; Grago-NG will not assume a fixed directory.", color = Muted, fontSize = 13.sp)
                        OutlinedTextField(
                            value = rootfsPath,
                            onValueChange = { rootfsPath = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Absolute rootfs path") },
                            placeholder = { Text("/data/local/stryker/release") },
                            singleLine = true
                        )
                        Button(
                            onClick = {
                                setupMessage = when {
                                    rootfsPath.isBlank() -> "Please enter the rootfs path first."
                                    !rootfsPath.startsWith("/") -> "Use an absolute path beginning with /."
                                    else -> "Path entered. Rootfs inspection and permission checks are not implemented yet."
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Use this rootfs") }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = mountAllStorage, onCheckedChange = { mountAllStorage = it })
                        Column {
                            Text("Mount all accessible storage", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Optional Android storage access inside Linux; subject to root, Android, and filesystem permissions.", color = Muted, fontSize = 11.sp)
                        }
                    }
                    Text(setupMessage, color = Accent, fontSize = 12.sp)
                }
            }

            Text("SESSION", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Not running", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Root detection, downloads, storage binding, and start/stop controls are setup placeholders until their controllers are implemented.", color = Muted, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text("Grago-NG  •  v0.1.0  •  Early development", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun StatusPanel() {
    Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(18.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("ROOT ACCESS", color = Muted, fontSize = 10.sp, letterSpacing = 1.3.sp)
                Text("Not checked", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("LINUX SESSION", color = Muted, fontSize = 10.sp, letterSpacing = 1.3.sp)
                Text("Stopped", color = Accent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
