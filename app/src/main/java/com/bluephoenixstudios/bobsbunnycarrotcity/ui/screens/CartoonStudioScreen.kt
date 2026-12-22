package com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.bluephoenixstudios.bobsbunnycarrotcity.data.PlayerProfileState
import com.bluephoenixstudios.bobsbunnycarrotcity.model.*

private val starter = StudioLevel.Layout(
    BiomeTheme.GOLDEN_WORLD_KINGDOM,
    listOf(
        CustomStudioBlock(0, PlatformKind.RAINBOW_BRIDGE, EnemyKind.SLY_SCOUT, PowerUpType.RAINBOW_CARROT),
        CustomStudioBlock(1, PlatformKind.CABLE_CAR_RAIL, EnemyKind.STREET_SWEEPER, null),
        CustomStudioBlock(2, PlatformKind.BOUNCY_AWNING, EnemyKind.MECHA_FOX, PowerUpType.SPRING_KICKS),
        CustomStudioBlock(3, PlatformKind.RHYTHM_BEAT_BLOCK, EnemyKind.ILLUSION_PHANTOM, null),
        CustomStudioBlock(4, PlatformKind.UPDRAFT_VENT, EnemyKind.WRENCH_FOX, PowerUpType.GOLDEN_BOBS),
        CustomStudioBlock(5, PlatformKind.RAINBOW_BRIDGE, EnemyKind.GOLDEN_GUARDIAN_BOSS, PowerUpType.WASABI_CARROT)
    )
)

@Composable
fun CartoonStudioScreen(
    profile: PlayerProfileState,
    initialDraftCode: String? = null,
    onSaveStudioCode: (String) -> Boolean,
    onPlayCustomStage: (StageConfig) -> Unit,
    onBack: () -> Unit
) {
    val saved = remember(profile.savedStudioCode) { StudioLevel.decodeOrNull(profile.savedStudioCode) }
    var draftCode by rememberSaveable { mutableStateOf(StudioLevel.encode(initialDraftCode?.let(StudioLevel::decodeOrNull) ?: saved ?: starter)) }
    var importCode by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    var leaveConfirmation by rememberSaveable { mutableStateOf(false) }
    val layout = remember(draftCode) { StudioLevel.decode(draftCode) }
    val dirty = saved == null || draftCode != profile.savedStudioCode
    val clipboard = LocalClipboardManager.current

    fun replaceLayout(next: StudioLevel.Layout) {
        draftCode = StudioLevel.encode(next)
        status = "Unsaved changes"
    }

    fun updateBlock(index: Int, block: CustomStudioBlock) {
        replaceLayout(layout.copy(blocks = layout.blocks.mapIndexed { i, old -> if (i == index) block else old }))
    }

    if (leaveConfirmation) {
        AlertDialog(
            onDismissRequest = { leaveConfirmation = false },
            title = { Text("Leave unsaved stage?") },
            text = { Text("Your saved stage will not be changed.") },
            confirmButton = { TextButton(onClick = { leaveConfirmation = false; onBack() }) { Text("Discard edits") } },
            dismissButton = { TextButton(onClick = { leaveConfirmation = false }) { Text("Keep editing") } }
        )
    }
    androidx.activity.compose.BackHandler {
        if (dirty) leaveConfirmation = true else onBack()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFF140D2B)).systemBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Cartoon Studio", Modifier.weight(1f), color = Color(0xFFFFD700),
                    style = MaterialTheme.typography.headlineSmall)
                OutlinedButton(onClick = { if (dirty) leaveConfirmation = true else onBack() },
                    modifier = Modifier.heightIn(min = 48.dp)) { Text("World Hub") }
            }
            Text(if (dirty) "Not saved" else "Saved stage loaded", color = Color.White)
            if (saved == null && profile.savedStudioCode.isNotBlank() && profile.savedStudioCode != "GS-RAINBOW-24K") {
                Text("An older or invalid saved code cannot restore this level. Its original value is preserved until you save a new stage.",
                    color = Color(0xFFFFCC80))
                SelectionContainer { Text(profile.savedStudioCode, color = Color.White) }
            }
            if (status.isNotEmpty()) Text(status, color = Color(0xFFFFCC80))
        }
        item {
            StudioPicker("World", layout.biome, StudioLevel.biomes, { it.displayName }) {
                replaceLayout(layout.copy(biome = it))
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                status = if (onSaveStudioCode(draftCode)) "Stage saved locally." else "Save failed. Your draft is still here; retry."
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Save stage") }
            Button(onClick = { onPlayCustomStage(StudioLevel.stage(layout)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Play test") }
            Text("Play tests do not replace your save or earn progression rewards. Return to Studio to keep editing.",
                color = Color.White, style = MaterialTheme.typography.bodySmall)
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Share or import a stage", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = {
                        clipboard.setText(AnnotatedString(draftCode))
                        status = "Current stage code copied."
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Copy current stage code") }
                    OutlinedTextField(
                        value = importCode,
                        onValueChange = {
                            if (it.length <= StudioLevelCodec.MAX_LENGTH) importCode = it
                            else status = "Code is too long. Paste a complete CCS1 stage code."
                        },
                        label = { Text("Paste stage code") },
                        modifier = Modifier.fillMaxWidth(), maxLines = 3
                    )
                    Button(onClick = {
                        val incoming = importCode.trim()
                        val decoded = StudioLevel.decodeOrNull(incoming)
                        if (decoded == null) {
                            status = "Import rejected: unsupported, incomplete, or damaged stage code. Current draft unchanged."
                        } else {
                            replaceLayout(decoded)
                            status = "Stage imported into draft. Save to keep it."
                        }
                    }, enabled = importCode.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("Import into draft")
                    }
                    Text("Only complete CCS1 codes can be imported. Older codes did not store the full layout.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        itemsIndexed(layout.blocks) { index, block ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Segment ${index + 1}", style = MaterialTheme.typography.titleMedium)
                    StudioPicker("Platform", block.platformKind, StudioLevel.platforms, { it.studioLabel }) {
                        updateBlock(index, block.copy(platformKind = it))
                    }
                    StudioPicker("Enemy", block.enemyKind, StudioLevel.enemies, { it?.title ?: "None" }) {
                        updateBlock(index, block.copy(enemyKind = it))
                    }
                    StudioPicker("Power-up", block.powerUpType, StudioLevel.powerUps, { it?.title ?: "None" }) {
                        updateBlock(index, block.copy(powerUpType = it))
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> StudioPicker(label: String, selected: T, choices: List<T>, display: (T) -> String, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("$label: ${display(selected)}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { value ->
                DropdownMenuItem(text = { Text(display(value)) }, onClick = { expanded = false; onSelect(value) })
            }
        }
    }
}
