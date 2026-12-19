package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.LastPage
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily

val PAGINATION_PAGE_SIZE_OPTIONS: List<Int> = listOf(5, 10, 15, 20, 50)
const val PAGINATION_DEFAULT_PAGE_SIZE: Int = 10

sealed interface PaginationToken {
    data class Page(val number: Int) : PaginationToken
    data object Ellipsis : PaginationToken
}

data class PaginationWindow(
    val safePage: Int,
    val totalPages: Int,
    val startIndex: Int,
    val endIndexExclusive: Int
)

fun computePaginationWindow(
    totalCount: Int,
    currentPage: Int,
    pageSize: Int
): PaginationWindow {
    val safeSize = pageSize.coerceAtLeast(1)
    val totalPages = if (totalCount <= 0) 1 else ((totalCount - 1) / safeSize) + 1
    val safePage = currentPage.coerceIn(1, totalPages)
    val startIdx = if (totalCount <= 0) 0 else (safePage - 1) * safeSize
    val endIdx = if (totalCount <= 0) 0 else (startIdx + safeSize).coerceAtMost(totalCount)
    return PaginationWindow(
        safePage = safePage,
        totalPages = totalPages,
        startIndex = startIdx,
        endIndexExclusive = endIdx
    )
}

fun formatPaginationSummaryText(
    totalItems: Int,
    startIndex: Int,
    endIndexExclusive: Int,
    itemLabel: String
): String {
    if (totalItems <= 0 || endIndexExclusive <= startIndex) {
        return "Menampilkan 0 $itemLabel no 0 - 0 dari 0 $itemLabel"
    }
    val shownCount = endIndexExclusive - startIndex
    val startNo = startIndex + 1
    val endNo = endIndexExclusive
    return "Menampilkan $shownCount $itemLabel no $startNo - $endNo dari $totalItems $itemLabel"
}

/**
 * Generates condensed page number tokens with ellipses, e.g.:
 * - Page 1 of 15  -> 1, 2, 3, ..., 15
 * - Page 3 of 15  -> 1, 2, 3, 4, ..., 15
 * - Page 8 of 15  -> 1, ..., 7, 8, 9, ..., 15
 * - Page 14 of 15 -> 1, ..., 13, 14, 15
 */
fun buildPaginationTokens(
    currentPage: Int,
    totalPages: Int
): List<PaginationToken> {
    if (totalPages <= 1) return listOf(PaginationToken.Page(1))
    val safePage = currentPage.coerceIn(1, totalPages)

    if (totalPages <= 6) {
        return (1..totalPages).map { PaginationToken.Page(it) }
    }

    val tokens = mutableListOf<PaginationToken>()

    when {
        safePage <= 2 -> {
            for (p in 1..3) tokens.add(PaginationToken.Page(p))
            tokens.add(PaginationToken.Ellipsis)
            tokens.add(PaginationToken.Page(totalPages))
        }
        safePage == 3 -> {
            for (p in 1..4) tokens.add(PaginationToken.Page(p))
            tokens.add(PaginationToken.Ellipsis)
            tokens.add(PaginationToken.Page(totalPages))
        }
        safePage >= totalPages - 1 -> {
            tokens.add(PaginationToken.Page(1))
            tokens.add(PaginationToken.Ellipsis)
            for (p in (totalPages - 2)..totalPages) tokens.add(PaginationToken.Page(p))
        }
        safePage == totalPages - 2 -> {
            tokens.add(PaginationToken.Page(1))
            tokens.add(PaginationToken.Ellipsis)
            for (p in (totalPages - 3)..totalPages) tokens.add(PaginationToken.Page(p))
        }
        else -> {
            val windowStart = safePage - 1
            val windowEnd = safePage + 1
            tokens.add(PaginationToken.Page(1))
            if (windowStart > 3) {
                tokens.add(PaginationToken.Ellipsis)
            } else {
                for (p in 2 until windowStart) tokens.add(PaginationToken.Page(p))
            }
            for (p in windowStart..windowEnd) tokens.add(PaginationToken.Page(p))
            if (windowEnd < totalPages - 2) {
                tokens.add(PaginationToken.Ellipsis)
            } else {
                for (p in (windowEnd + 1) until totalPages) tokens.add(PaginationToken.Page(p))
            }
            tokens.add(PaginationToken.Page(totalPages))
        }
    }

    return tokens
}

@Composable
fun PaginationPageSizeDropdown(
    pageSize: Int,
    onPageSizeChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    options: List<Int> = PAGINATION_PAGE_SIZE_OPTIONS,
    tagPrefix: String = "pagination"
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.DropdownList) { expanded = true }
                .semantics { contentDescription = "Pilih jumlah tampilan per halaman, saat ini $pageSize" }
                .testTag("${tagPrefix}_page_size_dropdown")
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (expanded) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    }
                ),
                modifier = Modifier.defaultMinSize(minWidth = 56.dp, minHeight = 34.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "$pageSize",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            options.forEach { sizeOption ->
                val isSelected = sizeOption == pageSize
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "$sizeOption",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                            )
                            Text(
                                text = if (sizeOption == PAGINATION_DEFAULT_PAGE_SIZE) {
                                    "per halaman (Default)"
                                } else {
                                    "per halaman"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Terpilih",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else null,
                    colors = MenuDefaults.itemColors(
                        textColor = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    ),
                    modifier = Modifier
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        )
                        .testTag("${tagPrefix}_page_size_option_$sizeOption"),
                    onClick = {
                        expanded = false
                        if (sizeOption != pageSize) {
                            onPageSizeChange(sizeOption)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PaginationNavIconSymbolButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(9.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .testTag(tag)
    ) {
        Surface(
            shape = RoundedCornerShape(9.dp),
            color = if (enabled) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
            },
            border = BorderStroke(
                width = 1.dp,
                color = if (enabled) {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                }
            ),
            modifier = Modifier.size(width = 30.dp, height = 34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    },
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun PaginationControlsBar(
    currentPage: Int,
    totalPages: Int,
    totalItems: Int,
    startIndex: Int,
    endIndexExclusive: Int,
    pageSize: Int,
    onPageChange: (Int) -> Unit,
    onPageSizeChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemLabel: String = "data",
    tagPrefix: String = "pagination",
    firstButtonTag: String = "${tagPrefix}_first_page",
    prevButtonTag: String = "${tagPrefix}_prev_page",
    nextButtonTag: String = "${tagPrefix}_next_page",
    lastButtonTag: String = "${tagPrefix}_last_page"
) {
    val safeTotalPages = totalPages.coerceAtLeast(1)
    val safePage = currentPage.coerceIn(1, safeTotalPages)
    val tokens = remember(safePage, safeTotalPages) {
        buildPaginationTokens(currentPage = safePage, totalPages = safeTotalPages)
    }
    val summaryText = remember(totalItems, startIndex, endIndexExclusive, itemLabel) {
        formatPaginationSummaryText(
            totalItems = totalItems,
            startIndex = startIndex,
            endIndexExclusive = endIndexExclusive,
            itemLabel = itemLabel
        )
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("${tagPrefix}_controls_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Line 1: "Menampilkan 15 soal no 1 - 15 dari 200 soal" + compact page counter
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp)
                        .testTag("${tagPrefix}_summary_text")
                )
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                ) {
                    Text(
                        text = "$safePage/$safeTotalPages",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Line 2: Dropdown (5,10,15,20,50) + [|<] [<] 1 2 3 ... 15 [>] [>|] on the same row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PaginationPageSizeDropdown(
                    pageSize = pageSize,
                    onPageSizeChange = onPageSizeChange,
                    tagPrefix = tagPrefix
                )

                Spacer(modifier = Modifier.width(2.dp))

                Box(
                    contentAlignment = Alignment.CenterEnd,
                    modifier = Modifier.weight(1f)
                ) {
                    val hasPrev = safePage > 1
                    val hasNext = safePage < safeTotalPages

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy((-14).dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PaginationNavIconSymbolButton(
                            icon = Icons.Rounded.FirstPage,
                            contentDescription = "Halaman awal",
                            enabled = hasPrev,
                            tag = firstButtonTag,
                            onClick = { if (hasPrev) onPageChange(1) }
                        )

                        PaginationNavIconSymbolButton(
                            icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Halaman sebelumnya",
                            enabled = hasPrev,
                            tag = prevButtonTag,
                            onClick = { if (hasPrev) onPageChange(safePage - 1) }
                        )

                        tokens.forEachIndexed { idx, token ->
                            when (token) {
                                is PaginationToken.Page -> {
                                    val isSelected = token.number == safePage
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(9.dp))
                                            .clickable(
                                                role = Role.Button,
                                                enabled = !isSelected
                                            ) {
                                                onPageChange(token.number)
                                            }
                                            .semantics {
                                                selected = isSelected
                                                contentDescription = "Halaman ${token.number}"
                                            }
                                            .testTag("${tagPrefix}_page_${token.number}")
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(9.dp),
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            },
                                            border = if (isSelected) {
                                                null
                                            } else {
                                                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                            },
                                            modifier = Modifier.defaultMinSize(minWidth = 30.dp, minHeight = 34.dp)
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                                            ) {
                                                Text(
                                                    text = token.number.toString(),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.onPrimary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }

                                PaginationToken.Ellipsis -> {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .width(26.dp)
                                            .height(48.dp)
                                            .testTag("${tagPrefix}_ellipsis_$idx")
                                    ) {
                                        Text(
                                            text = "...",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        PaginationNavIconSymbolButton(
                            icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Halaman berikutnya",
                            enabled = hasNext,
                            tag = nextButtonTag,
                            onClick = { if (hasNext) onPageChange(safePage + 1) }
                        )

                        PaginationNavIconSymbolButton(
                            icon = Icons.AutoMirrored.Rounded.LastPage,
                            contentDescription = "Halaman akhir",
                            enabled = hasNext,
                            tag = lastButtonTag,
                            onClick = { if (hasNext) onPageChange(safeTotalPages) }
                        )
                    }
                }
            }
        }
    }
}
