package dev.grago.ng

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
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
    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text("GRAGO-NG", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text("Linux, under your control.", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("ANDROID ROOT ENVIRONMENT", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)

            StatusPanel()
            Text("ENVIRONMENT", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("No rootfs configured", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("Choose or import a Linux root filesystem to get started.", color = Muted, fontSize = 13.sp)
                    Text("ROOTFS  /  NOT CONFIGURED", color = Accent, fontSize = 10.sp, letterSpacing = 1.sp)
                }
            }

            Text("QUICK ACCESS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Terminal", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Terminal integration will be connected after the rootfs controller is in place.", color = Muted, fontSize = 13.sp)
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
