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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    var rootfsPath by remember { mutableStateOf("") }
    var pathMessage by remember { mutableStateOf("Enter the absolute path to an existing Linux root filesystem.") }

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text("GRAGO-NG", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text("Linux, under your control.", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("ANDROID ROOT ENVIRONMENT", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)

            StatusPanel()

            Text("LINUX ROOT FILESYSTEM", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Use a rootfs from anywhere", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("Grago-NG will ask you where your Linux filesystem is. You choose the path; no fixed install directory is required.", color = Muted, fontSize = 13.sp)
                    OutlinedTextField(
                        value = rootfsPath,
                        onValueChange = {
                            rootfsPath = it
                            pathMessage = "Path entered. Validation will run when rootfs inspection is implemented."
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Absolute rootfs path") },
                        placeholder = { Text("/data/local/stryker/release") },
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            pathMessage = when {
                                rootfsPath.isBlank() -> "Please enter the rootfs path first."
                                !rootfsPath.startsWith("/") -> "Use an absolute path beginning with /."
                                else -> "Path saved for the next setup step. Rootfs existence and permissions are not checked yet."
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Use this path")
                    }
                    Text(pathMessage, color = Muted, fontSize = 12.sp)
                    Text("Examples: /data/local/stryker/release  •  /sdcard/Linux/rootfs  •  /mnt/media_rw/XXXX/rootfs", color = Accent, fontSize = 10.sp)
                }
            }

            Text("SESSION", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Not running", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Mounting and start/stop controls will be enabled after the privileged rootfs controller is implemented.", color = Muted, fontSize = 13.sp)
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
