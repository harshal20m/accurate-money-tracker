package com.androidwalesir.accuratemoneytracker.ui.feature.categories

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.ui.components.IconBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onAdd: (income: Boolean, parentId: Long) -> Unit,
    vm: CategoriesViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val income = s.type == CategoryType.INCOME
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.categories_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = {
                    TextButton(onClick = vm::toggleArchived) {
                        Text(stringResource(if (s.showArchived) R.string.accounts_hide_archived else R.string.accounts_show_archived))
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onAdd(income, 0) },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text(stringResource(R.string.category_add)) },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = if (income) 1 else 0) {
                Tab(!income, { vm.setType(CategoryType.EXPENSE) }, text = { Text(stringResource(R.string.type_expense)) })
                Tab(income, { vm.setType(CategoryType.INCOME) }, text = { Text(stringResource(R.string.type_income)) })
            }
            LazyColumn(Modifier.fillMaxWidth()) {
                s.tree.forEach { node ->
                    item(key = node.category.id) {
                        CategoryRow(node.category, indent = false, onOpen) {
                            TextButton(onClick = { onAdd(income, node.category.id) }) { Text(stringResource(R.string.category_add_sub)) }
                        }
                    }
                    items(node.children, key = { it.id }) { CategoryRow(it, indent = true, onOpen) }
                }
                item { Spacer(Modifier.height(88.dp)) }
            }
        }
    }
}

@Composable
private fun CategoryRow(c: CategoryEntity, indent: Boolean, onOpen: (Long) -> Unit, trailing: (@Composable () -> Unit)? = null) {
    ListItem(
        leadingContent = { IconBadge(c.icon, c.color) },
        headlineContent = { Text(categoryName(c), style = if (indent) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium) },
        supportingContent = if (c.isArchived) ({ Text(stringResource(R.string.accounts_archived)) }) else null,
        trailingContent = trailing,
        modifier = Modifier
            .clickable { onOpen(c.id) }
            .padding(start = if (indent) 32.dp else 0.dp)
            .alpha(if (c.isArchived) 0.6f else 1f),
    )
}
