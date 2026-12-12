package com.naeemhashmi.pdfeditor.ui.components

import androidx.compose.foundation.layout.heightIn

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.naeemhashmi.pdfeditor.ui.common.MenuIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * A tab header whose search lives inside it: a search icon that turns the title into a text
 * field, so search takes no room on the screen until it is wanted.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchHeader(
    title: String,
    query: String,
    onQueryChange: (String) -> Unit,
    searchLabel: String,
    searchActions: @Composable RowScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    var searching by rememberSaveable { mutableStateOf(query.isNotEmpty()) }
    val focus = remember { FocusRequester() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    TopAppBar(
        title = {
            if (searching) {
                androidx.compose.foundation.text.BasicTextField(query,onQueryChange,singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).focusRequester(focus).semantics { contentDescription = searchLabel },
                    decorationBox = { field -> androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.CenterStart) {
                        if (query.isEmpty()) Text(searchLabel,style = MaterialTheme.typography.titleMedium,color = MaterialTheme.colorScheme.onSurfaceVariant)
                        field()
                    } })
                LaunchedEffect(Unit) { focus.requestFocus() }
            } else {
                Text(title, modifier = Modifier.semantics { heading() })
            }
        },
        navigationIcon = {
            if (searching) IconButton(onClick = { searching = false;focusManager.clearFocus(); onQueryChange("") }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close search") }
        },
        actions = {
            if (!searching) IconButton(onClick = { searching = true }) { Icon(Icons.Outlined.Search, searchLabel) }
            else if (query.isNotEmpty()) IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Outlined.Close, "Clear search") }
            if (searching) searchActions() else actions()
        },
    )
}

/** One choice in a [FilterMenuButton] group. */
data class FilterOption(val label: String, val selected: Boolean, val onClick: () -> Unit)

/** A titled group of mutually exclusive choices. */
data class FilterGroup(val title: String, val options: List<FilterOption>)

/**
 * Header button opening every filter and sort choice in one menu; a dot shows when anything
 * other than the defaults is chosen.
 */
@Composable
fun FilterMenuButton(groups: List<FilterGroup>, active: Boolean, description: String = "Filter and sort") {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            BadgedBox(badge = { if (active) Badge() }) {
                Icon(Icons.Outlined.FilterList, if (active) "$description, filters on" else description)
            }
        }
        if (open) com.naeemhashmi.pdfeditor.ui.common.ActionDialog(description, onClose = { open = false }) {
            groups.forEachIndexed { i, group ->
                if (i > 0) HorizontalDivider()
                Text(
                    group.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
                )
                group.options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        leadingIcon = { if (option.selected) Icon(Icons.Outlined.Check, null) else Icon(Icons.Outlined.RadioButtonUnchecked,null) },
                        onClick = { option.onClick(); open = false },
                        modifier = Modifier.semantics { role = Role.RadioButton; selected = option.selected },
                    )
                }
            }
        }
    }
}
