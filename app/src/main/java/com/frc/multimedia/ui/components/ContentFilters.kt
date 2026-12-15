package com.frc.multimedia.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.frc.multimedia.core.model.ContentType
import com.frc.multimedia.core.model.ImportedFile

enum class ContentFilter(val label: String, val type: ContentType?) {
    ALL("Todos", null),
    PPTX("PPTX", ContentType.PPTX),
    PDF("PDF", ContentType.PDF),
    IMAGE("Imágenes", ContentType.IMAGE)
}

enum class ContentSort(val label: String) {
    FECHA("Recientes"),
    NOMBRE("Nombre"),
    TAMANO("Tamaño")
}

/** Aplica filtro y orden a la lista de archivos. */
fun filterAndSortFiles(
    files: List<ImportedFile>,
    filter: ContentFilter,
    sort: ContentSort
): List<ImportedFile> {
    val filtered = if (filter.type == null) {
        files
    } else {
        files.filter { it.contentType == filter.type }
    }
    return when (sort) {
        ContentSort.FECHA -> filtered.sortedByDescending { it.addedAt }
        ContentSort.NOMBRE -> filtered.sortedBy { it.name.lowercase() }
        ContentSort.TAMANO -> filtered.sortedByDescending { it.size }
    }
}

/** Fila de filtros por tipo y orden, reutilizada en la lista y en el selector. */
@Composable
fun ContentFilterRow(
    filter: ContentFilter,
    onFilterChange: (ContentFilter) -> Unit,
    sort: ContentSort,
    onSortChange: (ContentSort) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        ContentFilter.entries.forEach { option ->
            FilterChip(
                selected = filter == option,
                onClick = { onFilterChange(option) },
                label = { Text(option.label) }
            )
        }
        IconButton(onClick = {
            val next = ContentSort.entries[(sort.ordinal + 1) % ContentSort.entries.size]
            onSortChange(next)
        }) {
            Icon(
                Icons.Default.SortByAlpha,
                contentDescription = "Ordenar por ${sort.label}"
            )
        }
        Text(
            sort.label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
