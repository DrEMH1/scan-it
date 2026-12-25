package com.example.docscan.ui.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.docscan.core.imaging.ScanFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterEditorScreen(
    onRecrop: (sourcePath: String, pageId: String) -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit,
    viewModel: FilterEditorViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (state.pageCount > 0) "Page ${state.pageIndex + 1} of ${state.pageCount}"
                        else "Enhance Page"
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    val page = state.page
                    if (page != null) {
                        TextButton(onClick = { onRecrop(page.sourcePath, page.id) }) {
                            Text("Re-crop")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFF131D20)),
                contentAlignment = Alignment.Center
            ) {
                val preview = state.preview
                when {
                    state.error != null -> Text(state.error!!, color = Color.White)
                    preview == null -> CircularProgressIndicator(color = Color(0xFF2DD4BF))
                    else -> Image(
                        bitmap = remember(preview) { preview.asImageBitmap() },
                        contentDescription = "Page preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(14.dp)
                    )
                }
                if (state.isRendering && preview != null) {
                    CircularProgressIndicator(color = Color(0xFF2DD4BF))
                }
            }

            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilterChipRow(
                        selected = state.settings.filter,
                        onSelect = viewModel::setFilter
                    )

                    LabeledSlider(
                        label = "Brightness",
                        value = state.settings.brightness,
                        range = -100f..100f,
                        onValueChange = viewModel::setBrightness
                    )
                    LabeledSlider(
                        label = "Contrast",
                        value = state.settings.contrast,
                        range = 0.5f..2f,
                        onValueChange = viewModel::setContrast
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Apply to all pages", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = state.applyToAll,
                            onCheckedChange = viewModel::setApplyToAll
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TextButton(onClick = viewModel::reset) { Text("Reset") }
                        Button(
                            onClick = { viewModel.save(onDone) },
                            enabled = state.page != null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save Page")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipRow(selected: ScanFilter, onSelect: (ScanFilter) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ScanFilter.entries) { filter ->
            FilterChip(
                selected = filter == selected,
                onClick = { onSelect(filter) },
                label = { Text(filter.label) }
            )
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                if (label == "Contrast") "%.2f".format(value) else "%.0f".format(value),
                style = MaterialTheme.typography.labelMedium
            )
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}
