package com.androidwalesir.accuratemoneytracker.ui.feature.categories

import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.prefs.SetupItem
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.data.repo.CategoryRepository
import com.androidwalesir.accuratemoneytracker.ui.navigation.CategoryEditRoute
import com.androidwalesir.accuratemoneytracker.ui.theme.PickerColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A top-level category with its children, for display. */
data class CategoryNode(val category: CategoryEntity, val children: List<CategoryEntity>)

data class CategoriesUiState(
    val type: CategoryType = CategoryType.EXPENSE,
    val tree: List<CategoryNode> = emptyList(),
    val showArchived: Boolean = false,
    val hasArchived: Boolean = false,
)

@HiltViewModel
class CategoriesViewModel @Inject constructor(
    repo: CategoryRepository,
    prefs: UserPrefsRepository,
) : ViewModel() {
    private val type = MutableStateFlow(CategoryType.EXPENSE)
    private val showArchived = MutableStateFlow(false)

    init { viewModelScope.launch { prefs.markSetupDone(SetupItem.CATEGORIES) } }

    val state: StateFlow<CategoriesUiState> = combine(repo.observeAll(includeArchived = true), type, showArchived) { all, t, arch ->
        val visible = all.filter { it.type == t && (arch || !it.isArchived) }
        val children = visible.filter { it.parentId != null }.groupBy { it.parentId }
        CategoriesUiState(
            type = t,
            tree = visible.filter { it.parentId == null }.map { CategoryNode(it, children[it.id].orEmpty()) },
            showArchived = arch,
            hasArchived = all.any { it.type == t && it.isArchived },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoriesUiState())

    fun setType(t: CategoryType) { type.value = t }
    fun toggleArchived() = showArchived.update { !it }
}

data class CategoryEditUiState(
    val loaded: Boolean = false,
    val id: Long = 0,
    val name: String = "",
    val originalName: String = "",
    val nameResKey: String? = null,
    val icon: String = "🏷️",
    val color: Int = PickerColors[0],
    val type: CategoryType = CategoryType.EXPENSE,
    val parentId: Long? = null,
    val isArchived: Boolean = false,
    val parents: List<CategoryEntity> = emptyList(),
    val hasChildren: Boolean = false,
    val canDelete: Boolean = false,
    val nameError: Boolean = false,
    val done: Boolean = false,
)

@HiltViewModel
class CategoryEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: CategoryRepository,
    private val toasts: ToastCenter,
) : ViewModel() {
    private val route = savedState.toRoute<CategoryEditRoute>()
    private val _state = MutableStateFlow(CategoryEditUiState())
    val state = _state.asStateFlow()

    /** [displayName] is the localized name of a built-in category, so the field shows what the user sees. */
    fun load(displayName: (CategoryEntity) -> String) {
        if (_state.value.loaded) return
        viewModelScope.launch {
            val existing = if (route.id != 0L) repo.get(route.id) else null
            val parent = if (route.parentId != 0L) repo.get(route.parentId) else null
            val type = existing?.type ?: parent?.type ?: if (route.income) CategoryType.INCOME else CategoryType.EXPENSE
            _state.value = CategoryEditUiState(
                loaded = true,
                id = existing?.id ?: 0,
                name = existing?.let(displayName) ?: "",
                originalName = existing?.let(displayName) ?: "",
                nameResKey = existing?.nameResKey,
                icon = existing?.icon ?: parent?.icon ?: "🏷️",
                color = existing?.color ?: parent?.color ?: PickerColors[0],
                type = type,
                parentId = existing?.parentId ?: parent?.id,
                isArchived = existing?.isArchived ?: false,
                parents = repo.topLevel(type).filter { it.id != route.id },
                hasChildren = existing != null && repo.hasChildren(existing.id),
                canDelete = existing != null && repo.canDelete(existing.id),
            )
        }
    }

    fun update(f: (CategoryEditUiState) -> CategoryEditUiState) = _state.update { f(it).copy(nameError = false) }

    fun setType(t: CategoryType) = viewModelScope.launch {
        val parents = repo.topLevel(t).filter { it.id != route.id }
        _state.update { it.copy(type = t, parentId = null, parents = parents) }
    }

    /** Set on the first valid Save, so a double tap can't save twice. */
    private var saving = false

    fun save() {
        val s = _state.value
        val name = s.name.trim()
        if (name.isEmpty()) { _state.update { it.copy(nameError = true) }; return }
        // Keep the translatable key only while the user hasn't changed the name.
        val keepKey = s.nameResKey != null && name == s.originalName
        if (saving) return
        saving = true
        viewModelScope.launch {
            repo.save(
                CategoryEntity(
                    id = s.id,
                    parentId = s.parentId,
                    name = if (keepKey) s.nameResKey!! else name,
                    nameResKey = if (keepKey) s.nameResKey else null,
                    icon = s.icon.ifEmpty { "🏷️" },
                    color = s.color,
                    type = s.type,
                    isArchived = s.isArchived,
                    sortOrder = repo.get(s.id)?.sortOrder ?: 0,
                )
            )
            toasts.saved(R.string.toast_category_saved, name)
            _state.update { it.copy(done = true) }
        }
    }

    fun setArchived(archived: Boolean) = viewModelScope.launch {
        repo.setArchived(_state.value.id, archived)
        toasts.saved(if (archived) R.string.toast_archived else R.string.toast_unarchived, _state.value.name)
        _state.update { it.copy(done = true) }
    }

    fun delete() = viewModelScope.launch {
        if (repo.delete(_state.value.id)) {
            toasts.deleted(R.string.toast_category_deleted, _state.value.name)
            _state.update { it.copy(done = true) }
        }
    }
}
