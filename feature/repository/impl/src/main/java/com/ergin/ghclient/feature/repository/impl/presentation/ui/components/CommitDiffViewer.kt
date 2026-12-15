package com.ergin.ghclient.feature.repository.impl.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.ergin.ghclient.feature.repository.domain.model.ChangedFile

private val AddedBg = Color(0xFF123B29)
private val RemovedBg = Color(0xFF482525)
private val HunkBg = Color(0xFF17333A)

@Composable
fun CommitDiffViewer(files: List<ChangedFile>, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        files.forEach { file ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = CutCornerShape(0.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.path, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                            Text(file.status.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                        Text(
                            text = "+${file.additions}  −${file.deletions}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    val patch = file.patch
                    if (patch.isNullOrBlank()) {
                        Text(
                            text = "GitHub не вернул текстовый patch для этого файла.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                .padding(vertical = 6.dp)
                        ) {
                            patch.lineSequence().forEach { line ->
                                val (background, foreground) = when {
                                    line.startsWith("@@") -> HunkBg to MaterialTheme.colorScheme.secondary
                                    line.startsWith("+") -> AddedBg to Color(0xFF9AF0B8)
                                    line.startsWith("-") -> RemovedBg to Color(0xFFFFB4AB)
                                    else -> Color.Transparent to MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Text(
                                    text = line.ifEmpty { " " },
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = foreground,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(background)
                                        .padding(horizontal = 12.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
