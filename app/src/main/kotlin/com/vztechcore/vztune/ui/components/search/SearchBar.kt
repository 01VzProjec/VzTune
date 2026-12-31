/*
 * Copyright (C) 2026 VzTechCore
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.vztechcore.vztune.ui.components.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.vztechcore.vztune.ui.icons.navigation.Search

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
import com.vztechcore.vztune.ui.icons.AppIcons
import com.vztechcore.vztune.ui.icons.actions.Close
import com.vztechcore.vztune.ui.icons.actions.ArrowBack
import com.vztechcore.vztune.ui.components.search.SearchMicrophone
import com.vztechcore.vztune.ui.components.search.SearchWaveform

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
    lockedFilterLabel: String? = null,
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
                IconButton(onClick = onHome) { Icon(AppIcons.ArrowBack, "Voltar à Home", tint = Color.White) }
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
                        Icon(AppIcons.Close, "Limpar", tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                    }
                } else {
                    IconButton(onClick = onVoice) { Icon(SearchMicrophone, "Pesquisar por voz", tint = Color.White) }
                }
            }
            IconButton(onClick = onSing, modifier = Modifier.padding(start = 8.dp).background(inputColor, pillShape)) { Icon(SearchWaveform, "Encontrar música cantando", tint = Color.White) }
        }
        if (showFilters) {
            Spacer(Modifier.height(12.dp))
            FilterChipRow(selectedFilter, onFilterSelect, extraTab, onExtraTab, lockedFilterLabel)
        }
    }
}

@Composable
private fun FilterChipRow(
    selected: SearchFilter, onSelect: (SearchFilter) -> Unit,
    extraTab: String?, onExtraTab: (String) -> Unit,
    lockedLabel: String? = null,
) {
    val allTabs = listOf(
        SearchFilter.ALL.label to SearchFilter.ALL, SearchFilter.SONGS.label to SearchFilter.SONGS,
        SearchFilter.ALBUMS.label to SearchFilter.ALBUMS, SearchFilter.ARTISTS.label to SearchFilter.ARTISTS,
        SearchFilter.PLAYLISTS.label to SearchFilter.PLAYLISTS, "Canais" to null,
        SearchFilter.VIDEOS.label to SearchFilter.VIDEOS, "Shorts" to null,
    )
    val tabs = if (lockedLabel != null) allTabs.filter { it.first == lockedLabel } else allTabs
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(tabs, key = { it.first }) { (label, filter) ->
            val isSelected = if (lockedLabel != null) true else if (extraTab != null) label == extraTab else filter == selected
            val bg = if (isSelected) Color.White else Color.White.copy(alpha = 0.08f)
            val fg = if (isSelected) Color.Black else Color.White.copy(alpha = 0.75f)
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .clickable(enabled = lockedLabel == null) { if (filter != null) onSelect(filter) else onExtraTab(label) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = fg, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    placeholder: String,
    focusRequester: FocusRequester,
    onSearch: () -> Unit,
    closeOnStart: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (closeOnStart) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape).clickable { onClose() }, contentAlignment = Alignment.Center) {
                Icon(AppIcons.Close, "Fechar busca", tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(8.dp))
        }
        Row(
            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)).border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Search, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) { Text(placeholder, color = Color.White.copy(alpha = 0.45f), fontSize = 15.sp) }
                        inner()
                    }
                },
            )
            if (query.isNotEmpty()) {
                Box(Modifier.size(24.dp).clip(CircleShape).clickable { onQueryChange("") }, contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Close, "Limpar", tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                }
            }
        }
        if (!closeOnStart) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape).clickable { onClose() }, contentAlignment = Alignment.Center) {
                Icon(AppIcons.Close, "Fechar busca", tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }
    }
}
