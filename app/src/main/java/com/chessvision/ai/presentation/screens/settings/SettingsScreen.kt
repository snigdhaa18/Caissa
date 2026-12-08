package com.chessvision.ai.presentation.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.chessvision.ai.data.models.AnalysisDepthPreset
import com.chessvision.ai.data.models.BoardTheme
import com.chessvision.ai.data.models.CameraOrientation
import com.chessvision.ai.data.models.ExplanationLevel
import com.chessvision.ai.presentation.components.ChessTopBar
import com.chessvision.ai.presentation.theme.CharcoalBackground
import com.chessvision.ai.presentation.theme.CharcoalBorder
import com.chessvision.ai.presentation.theme.CharcoalSurface
import com.chessvision.ai.presentation.theme.CrimsonAlert
import com.chessvision.ai.presentation.theme.EmeraldAccent
import com.chessvision.ai.presentation.theme.GoldPrimary
import com.chessvision.ai.presentation.theme.ObsidianBlack
import com.chessvision.ai.presentation.theme.TextPrimary
import com.chessvision.ai.presentation.theme.TextSecondary

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onReplayOnboarding: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsState()
    val apiTestStatus by viewModel.apiTestStatus.collectAsState()
    val isTestingApi by viewModel.isTestingApi.collectAsState()

    var baseUrl by remember { mutableStateOf(prefs.aiBaseUrl) }
    var modelName by remember { mutableStateOf(prefs.aiModel) }
    var apiKey by remember { mutableStateOf(prefs.aiApiKey) }
    var showKey by remember { mutableStateOf(false) }

    LaunchedEffect(prefs.aiBaseUrl, prefs.aiModel, prefs.aiApiKey) {
        baseUrl = prefs.aiBaseUrl
        modelName = prefs.aiModel
        apiKey = prefs.aiApiKey
    }

    val languages = listOf("English", "Spanish", "French", "German", "Hindi")

    Scaffold(
        containerColor = CharcoalBackground,
        topBar = { ChessTopBar(title = "Settings", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SettingsSectionCard("Analysis & Coaching") {
                    Text("Explanation Difficulty", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExplanationLevel.entries.forEach { lvl ->
                            FilterChip(
                                selected = prefs.explanationLevel == lvl,
                                onClick = { viewModel.setExplanationLevel(lvl) },
                                label = { Text(lvl.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldPrimary.copy(alpha = 0.22f),
                                    selectedLabelColor = GoldPrimary
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Analysis Strength", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AnalysisDepthPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = prefs.analysisDepth == preset,
                                onClick = { viewModel.setAnalysisDepth(preset) },
                                label = { Text(preset.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldAccent.copy(alpha = 0.22f),
                                    selectedLabelColor = EmeraldAccent
                                )
                            )
                        }
                    }
                }
            }

            // Camera Orientation & Board Theme
            item {
                SettingsSectionCard("Camera & Board Visuals") {
                    Text("Camera Orientation", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CameraOrientation.entries.forEach { ori ->
                            FilterChip(
                                selected = prefs.cameraOrientation == ori,
                                onClick = { viewModel.setCameraOrientation(ori) },
                                label = { Text(ori.label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Board Color Theme", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BoardTheme.entries.forEach { theme ->
                            val selected = prefs.boardTheme == theme
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        1.dp,
                                        if (selected) EmeraldAccent else CharcoalBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { viewModel.setBoardTheme(theme) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(theme.label, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .background(Color(theme.lightSquareHex), RoundedCornerShape(4.dp))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .background(Color(theme.darkSquareHex), RoundedCornerShape(4.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                SettingsSectionCard("Audio & Caissa Voice") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Caissa Voiceover", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                            Text("Speak Caissa's move explanations aloud", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(
                            checked = prefs.caissaVoiceEnabled,
                            onCheckedChange = { viewModel.setCaissaVoiceEnabled(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = EmeraldAccent)
                        )
                    }

                    OutlinedButton(
                        onClick = { viewModel.playCaissaIntroduction() },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.5.dp, CharcoalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Hear Caissa's Introduction", color = GoldPrimary)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sound Feedback", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                            Text("Audio tones for move tracking & analysis completion", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(
                            checked = prefs.soundEnabled,
                            onCheckedChange = { viewModel.setSoundEnabled(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = EmeraldAccent)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Language", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        languages.forEach { lang ->
                            FilterChip(
                                selected = prefs.language == lang,
                                onClick = { viewModel.setLanguage(lang) },
                                label = { Text(lang) }
                            )
                        }
                    }
                }
            }

            // AI API Configuration
            item {
                SettingsSectionCard("Caissa Cloud Connection") {
                    Text(
                        text = "Optional custom AI endpoint and API key for Caissa cloud responses. Leave blank for instant on-device chess guidance.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("API Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = modelName,
                        onValueChange = { modelName = it },
                        label = { Text("Model Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(
                                    imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle Key Visibility"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { viewModel.saveAiConfig(baseUrl, modelName, apiKey) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = ObsidianBlack)
                        ) {
                            Text("Save Config", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { viewModel.testAiConnection(baseUrl, modelName, apiKey) },
                            enabled = !isTestingApi && apiKey.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isTestingApi) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text("Test Connection")
                        }
                    }

                    apiTestStatus?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (status.contains("failed", ignoreCase = true)) CrimsonAlert else EmeraldAccent
                        )
                    }
                }
            }

            // Privacy & Data
            item {
                SettingsSectionCard("Privacy & Data") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("On-Device Privacy Mode", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                            Text("Keep all chess analysis and coaching 100% offline on your device", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(
                            checked = prefs.localOnlyPrivacyMode,
                            onCheckedChange = { viewModel.setLocalOnlyPrivacyMode(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = EmeraldAccent)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { viewModel.resetOnboarding(onReplayOnboarding) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Replay Intro")
                        }
                        OutlinedButton(
                            onClick = { viewModel.clearAllHistory() },
                            border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear History", color = CrimsonAlert)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            modifier = Modifier.padding(start = 4.dp)
        )
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                content()
            }
        }
    }
}
