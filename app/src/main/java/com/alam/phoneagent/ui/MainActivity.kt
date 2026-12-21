package com.alam.phoneagent.ui

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.alam.phoneagent.PhoneAgentApp
import com.alam.phoneagent.ui.components.FloatingGlassNavDock
import com.alam.phoneagent.ui.tabs.AgentTab
import com.alam.phoneagent.ui.tabs.ControlTab
import com.alam.phoneagent.ui.tabs.ModelsTab
import com.alam.phoneagent.ui.tabs.RoutinesTab
import com.alam.phoneagent.ui.theme.AccentCyan
import com.alam.phoneagent.ui.theme.AccentIndigo
import com.alam.phoneagent.ui.theme.BgDark
import com.alam.phoneagent.ui.theme.BgMid
import com.alam.phoneagent.ui.theme.PhoneAgentTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = applicationContext as PhoneAgentApp
        setContent {
            PhoneAgentTheme {
                PhoneAgentRoot(app)
            }
        }
    }
}

@Composable
private fun PhoneAgentRoot(app: PhoneAgentApp) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val voice by app.voiceController.state.collectAsState()
    val agent by app.agentLoop.uiState.collectAsState()

    // Keep screen awake inside app whenever Live mode is active (including Standby) or agent is running
    val keepAwake = agent.keepScreenAwake && (voice.liveSessionActive || voice.isListening || agent.isRunning)
    LaunchedEffect(keepAwake) {
        val window = (context as? ComponentActivity)?.window ?: return@LaunchedEffect
        if (keepAwake) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = listOf(BgDark, BgMid, BgDark)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Subtle ambient atmospheric glow behind the hero orb
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(360.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            AccentIndigo.copy(alpha = 0.16f),
                            AccentCyan.copy(alpha = 0.06f),
                            Color.Transparent
                        ),
                        radius = 680f
                    )
                )
        )

        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    0 -> AgentTab(app, onOpenModels = { selectedTab = 2 }, onOpenControl = { selectedTab = 3 })
                    1 -> RoutinesTab(app, onJumpToAgent = { selectedTab = 0 })
                    2 -> ModelsTab(app)
                    3 -> ControlTab(app)
                }
            }
            FloatingGlassNavDock(selectedTab = selectedTab, onSelect = { selectedTab = it })
        }
    }
}
