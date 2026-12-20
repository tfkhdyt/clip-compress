package dev.hidayat.clipcompress.ui

import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hidayat.clipcompress.domain.validateBitrateLimit
import dev.hidayat.clipcompress.model.BatchSettings
import dev.hidayat.clipcompress.model.DestinationFolder
import dev.hidayat.clipcompress.model.EncoderMode
import dev.hidayat.clipcompress.model.HardwareCapabilities
import dev.hidayat.clipcompress.model.label
import dev.hidayat.clipcompress.model.Preset
import dev.hidayat.clipcompress.model.RateControlMode
import dev.hidayat.clipcompress.model.ResolutionPreset
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ReviewScreen(
    state: ReviewUiState,
    onPickFiles: () -> Unit,
    onPickFolder: () -> Unit,
    onPickDestination: () -> Unit,
    onToggleEntry: (Uri, Boolean) -> Unit,
    onRemoveEntry: (Uri) -> Unit,
    onUpdateSettings: (((BatchSettings) -> BatchSettings) -> Unit),
    onStart: () -> Unit
) {
    val blockReason = startBlockReason(state)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(title = { Text("Clip Compress") })
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 8.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    when {
                        blockReason != null -> {
                            Text(
                                text = blockReason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        state.message != null -> {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                    Button(
                        onClick = onStart,
                        enabled = blockReason == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (state.convertibleCount > 0) {
                                "Start compression (${state.convertibleCount})"
                            } else {
                                "Start compression"
                            }
                        )
                    }
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DestinationCard(
                    destination = state.destination,
                    onPickDestination = onPickDestination
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${state.entries.size} selected file(s)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPickFiles,
                            enabled = !state.selecting
                        ) {
                            Text("Pick files")
                        }
                        OutlinedButton(
                            onClick = onPickFolder,
                            enabled = !state.selecting
                        ) {
                            Text("Pick folder")
                        }
                    }
                    Text(
                        text = "Picking again replaces the current list.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            itemsIndexed(
                items = state.entries,
                key = { _, entry -> entry.input.uri.toString() }
            ) { _, entry ->
                EntryCard(
                    entry = entry,
                    settings = state.settings,
                    caps = state.hardwareCaps,
                    onToggle = { enabled -> onToggleEntry(entry.input.uri, enabled) },
                    onRemove = { onRemoveEntry(entry.input.uri) }
                )
            }

            if (state.selecting) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Reading media files...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                SettingsCard(
                    state = state,
                    onUpdateSettings = onUpdateSettings
                )
            }
        }
    }
}

private fun startBlockReason(state: ReviewUiState): String? {
    if (state.selecting || state.entries.any { it.probing }) {
        return "Reading media files..."
    }
    state.validationError?.let { return it }
    if (state.destination == null) {
        return "Choose an output folder."
    }
    if (state.convertibleCount == 0) {
        return "Select at least one convertible file."
    }
    return null
}

@Composable
private fun DestinationCard(
    destination: DestinationFolder?,
    onPickDestination: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Delivery folder",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = destination?.label() ?: "No folder selected",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (destination == null) {
                        "Choose where output files go."
                    } else {
                        "Outputs go flat in this folder. Existing files are skipped."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onPickDestination) {
                Text(if (destination == null) "Choose" else "Change")
            }
        }
    }
}

@Composable
private fun EntryCard(
    entry: ReviewEntry,
    settings: BatchSettings,
    caps: HardwareCapabilities?,
    onToggle: (Boolean) -> Unit,
    onRemove: () -> Unit
) {
    var expanded by remember(entry.input.uri) { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Checkbox(
                    checked = entry.enabled,
                    onCheckedChange = onToggle,
                    enabled = !entry.probing && entry.error == null
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 8.dp)
                ) {
                    Text(
                        text = entry.input.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    if (entry.probing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Reading media info...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Text(
                            text = mediaSummary(entry.info),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (entry.error != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = entry.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Spacer(Modifier.height(4.dp))
                            val outputLabel = entry.outputName.ifBlank { "..." }
                            if (entry.outputSkippedExisting) {
                                Text(
                                    text = "Output: $outputLabel (exists, will be skipped)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            } else {
                                Text(
                                    text = "Output: $outputLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!entry.enabled) {
                                Text(
                                    text = "Unchecked, not included in this batch.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Default.Close, contentDescription = "Remove file")
                }
            }

            if (!entry.probing && entry.error == null && entry.enabled) {
                val preview = remember(entry.info, settings, caps) {
                    buildEntryPreview(entry, settings, caps)
                }
                Row(
                    modifier = Modifier.padding(start = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "Hide command" else "Show command")
                    }
                    preview.warnings.firstOrNull()?.let { warning ->
                        Text(
                            text = warning,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (expanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        when {
                            preview.error != null -> Text(
                                text = preview.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            preview.command != null -> {
                                preview.details?.let { details ->
                                    Text(
                                        text = details,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                preview.warnings.forEach { warning ->
                                    Text(
                                        text = warning,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = preview.command,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        modifier = Modifier
                                            .horizontalScroll(rememberScrollState())
                                            .padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SettingsCard(
    state: ReviewUiState,
    onUpdateSettings: (((BatchSettings) -> BatchSettings) -> Unit)
) {
    val settings = state.settings
    val caps = state.hardwareCaps

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            SettingsSection(
                title = "Output resolution",
                description = "Reduces larger videos only. Keeps the aspect ratio."
            ) {
                ChipRow(
                    options = ResolutionPreset.entries.map { it to it.label },
                    selected = settings.resolutionPreset,
                    onSelect = { preset ->
                        onUpdateSettings { it.copy(resolutionPreset = preset) }
                    }
                )
                if (settings.resolutionPreset == ResolutionPreset.CUSTOM) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = settings.customWidth,
                            onValueChange = { value ->
                                if (value.length <= 5 && value.all { it.isDigit() }) {
                                    onUpdateSettings { it.copy(customWidth = value) }
                                }
                            },
                            label = { Text("Width") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = settings.customHeight,
                            onValueChange = { value ->
                                if (value.length <= 5 && value.all { it.isDigit() }) {
                                    onUpdateSettings { it.copy(customHeight = value) }
                                }
                            },
                            label = { Text("Height") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    val width = settings.customWidth.toIntOrNull()
                    val height = settings.customHeight.toIntOrNull()
                    val customMessage = when {
                        width == null || height == null || width <= 0 || height <= 0 ->
                            "Enter a positive even width and height."
                        width % 2 != 0 || height % 2 != 0 ->
                            "Width and height must be even numbers."
                        width > 8192 || height > 8192 ->
                            "Width and height must be 8192 or less."
                        else -> null
                    }
                    if (customMessage != null) {
                        Text(
                            text = customMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            HorizontalDivider()

            SettingsSection(
                title = "Bitrate limit (Mb/s)",
                description = "Blank means Auto. Auto scales from output resolution and source frame rate."
            ) {
                val bitrateError = validateBitrateLimit(settings.bitrateLimitMbps)
                OutlinedTextField(
                    value = settings.bitrateLimitMbps,
                    onValueChange = { value ->
                        if (value.length <= 8 && value.all { it.isDigit() || it == '.' || it == ',' }) {
                            onUpdateSettings { it.copy(bitrateLimitMbps = value) }
                        }
                    },
                    placeholder = { Text("Auto") },
                    singleLine = true,
                    isError = bitrateError != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText = {
                        Text(
                            text = bitrateError ?: "Manual peak: average is 0.8x, buffer is 2x the limit."
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HorizontalDivider()

            SettingsSection(
                title = "Encoder",
                description = when {
                    caps == null -> "Checking hardware encoder..."
                    settings.encoderMode == EncoderMode.SOFTWARE -> "Uses libx264 on the CPU."
                    !caps.usable && settings.encoderMode == EncoderMode.HARDWARE ->
                        "Hardware encoding is not usable on this device."
                    !caps.usable -> "Hardware encoding is not usable. Auto uses libx264."
                    settings.encoderMode == EncoderMode.HARDWARE -> "Uses h264_mediacodec on the device."
                    else -> "Uses hardware encoding when the test encode passes, otherwise libx264."
                }
            ) {
                ChipRow(
                    options = EncoderMode.entries.map { it to it.label },
                    selected = settings.encoderMode,
                    onSelect = { mode ->
                        onUpdateSettings { it.copy(encoderMode = mode) }
                    }
                )
            }

            HorizontalDivider()

            SettingsSection(
                title = "Preset",
                description = "Applies to libx264. Hardware encoding ignores it."
            ) {
                ChipRow(
                    options = Preset.entries.map { it to it.label },
                    selected = settings.preset,
                    onSelect = { preset ->
                        onUpdateSettings { it.copy(preset = preset) }
                    }
                )
            }

            HorizontalDivider()

            SettingsSection(
                title = "Rate control",
                description = "VBR uses the bitrate target. Quality mode uses a quality value and caps the peak bitrate."
            ) {
                ChipRow(
                    options = RateControlMode.entries.map { it to it.label },
                    selected = settings.rateControlMode,
                    onSelect = { mode ->
                        onUpdateSettings { it.copy(rateControlMode = mode) }
                    }
                )
                if (settings.rateControlMode == RateControlMode.QUALITY) {
                    Text(
                        text = "Quality value: ${settings.qualityValue} (lower is better)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.qualityValue.toFloat(),
                        onValueChange = { value ->
                            onUpdateSettings { it.copy(qualityValue = value.roundToInt().coerceIn(0, 51)) }
                        },
                        valueRange = 0f..51f
                    )
                    val effectiveHardware = settings.encoderMode != EncoderMode.SOFTWARE && caps?.usable == true
                    if (effectiveHardware && !caps.cqSupported) {
                        Text(
                            text = "Hardware CQ is not supported on this device. VBR will be used.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (effectiveHardware && caps.cqSupported) {
                        Text(
                            text = "Hardware CQ does not apply the bitrate limit or peak cap.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider()

            SettingsSection(
                title = "Parallel jobs",
                description = "Sequential is safer on phones. Two jobs can use more memory and battery."
            ) {
                ChipRow(
                    options = listOf(1 to "1 (sequential)", 2 to "2"),
                    selected = settings.parallelJobs,
                    onSelect = { jobs ->
                        onUpdateSettings { it.copy(parallelJobs = jobs) }
                    }
                )
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    description: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                label = { Text(label) }
            )
        }
    }
}
