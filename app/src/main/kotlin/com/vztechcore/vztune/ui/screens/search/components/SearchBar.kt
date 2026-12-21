/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.screens.search.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vztechcore.vztune.core.domain.search.SearchFilter
import com.vztechcore.vztune.ui.icons.VzIcons
import com.vztechcore.vztune.ui.icons.actions.Close
import com.vztechcore.vztune.ui.icons.actions.ArrowBack
import com.vztechcore.vztune.ui.screens.search.SearchMicrophone
import com.vztechcore.vztune.ui.screens.search.SearchWaveform

@Composable
fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    selectedFilter: SearchFilter,
    onFilterSelect: (SearchFilter) -> Unit,
    showFilters: Boolean,
    modifier: Modifier = Modifier,
    onHome: () -> Unit = {},
    onVoice: () -> Unit = {},
    onSing: () -> Unit = {},
    extraTab: String? = null,
    onExtraTab: (String) -> Unit = {},
) {
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(query, selection = TextRange(query.length)))
    }

    LaunchedEffect(query) {
        if (query != textFieldValue.text) {
            textFieldValue = TextFieldValue(text = query, selection = TextRange(query.length))
        }
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val pillShape = RoundedCornerShape(50)
            val inputColor = Color(0xFF222225)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(pillShape)
                    .background(inputColor),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onHome) { Icon(VzIcons.ArrowBack, "Voltar à Home", tint = Color.White) }
                BasicTextField(
                    value = textFieldValue,
                    onValueChange = { newValue ->
                        textFieldValue = newValue
                        onQueryChange(newValue.text)
                    },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier.weight(1f).onFocusChanged { onFocusChanged(it.isFocused) },
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (textFieldValue.text.isEmpty()) {
                                Text("Buscar música, artista, álbum...", color = Color.White.copy(alpha = 0.4f), fontSize = 16.sp)
                            }
                            inner()
                        }
                    },
                )
                if (textFieldValue.text.isNotEmpty()) {
                    IconButton(onClick = {
                        textFieldValue = TextFieldValue("")
                        onQueryChange("")
                    }) {
                        Icon(VzIcons.Close, "Limpar", tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                    }
                } else {
                    IconButton(onClick = onVoice) { Icon(SearchMicrophone, "Pesquisar por voz", tint = Color.White) }
                }
            }
            IconButton(onClick = onSing, modifier = Modifier.padding(start = 8.dp).background(inputColor, pillShape)) { Icon(SearchWaveform, "Encontrar música cantando", tint = Color.White) }
        }
        if (showFilters) {
            Spacer(Modifier.height(12.dp))
            FilterChipRow(selectedFilter, onFilterSelect, extraTab, onExtraTab)
        }
    }
}

@Composable
private fun FilterChipRow(
    selected: SearchFilter, onSelect: (SearchFilter) -> Unit,
    extraTab: String?, onExtraTab: (String) -> Unit,
) {
    val tabs = listOf(
        SearchFilter.ALL.label to SearchFilter.ALL, SearchFilter.SONGS.label to SearchFilter.SONGS,
        SearchFilter.ALBUMS.label to SearchFilter.ALBUMS, SearchFilter.ARTISTS.label to SearchFilter.ARTISTS,
        SearchFilter.PLAYLISTS.label to SearchFilter.PLAYLISTS, "Contas" to null,
        SearchFilter.VIDEOS.label to SearchFilter.VIDEOS, "Shorts" to null,
    )
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(tabs, key = { it.first }) { (label, filter) ->
            val isSelected = if (extraTab != null) label == extraTab else filter == selected
            val bg = if (isSelected) Color.White else Color.White.copy(alpha = 0.08f)
            val fg = if (isSelected) Color.Black else Color.White.copy(alpha = 0.75f)
            Box(Modifier.clip(RoundedCornerShape(50)).background(bg).clickable { if (filter != null) onSelect(filter) else onExtraTab(label) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = fg, fontWeight = FontWeight.Bold)
            }
        }
    }
}
