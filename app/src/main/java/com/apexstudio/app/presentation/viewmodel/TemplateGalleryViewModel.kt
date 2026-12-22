package com.apexstudio.app.presentation.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apexstudio.app.data.template.TemplateCatalogRepository
import com.apexstudio.app.data.template.TemplatePackage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted

/**
 * ViewModel for the Drive-hosted template gallery.
 *
 * Loads the catalog from the configurable Drive manifest URL (wired at app
 * start from remote config), and exposes search + category + duration
 * filtering over the loaded packages. Preview images are lazy-loaded from
 * Drive and cached by [TemplateCatalogRepository.previewImageFile].
 */
class TemplateGalleryViewModel(private val context: Context) : ViewModel() {

    private val _packages = MutableStateFlow<List<TemplatePackage>>(emptyList())
    val packages: StateFlow<List<TemplatePackage>> = _packages.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), ""
    )

    private val _selectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = _selectedCategory.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), null
    )

    private val _selectedDurationSec = MutableStateFlow<Int?>(null)
    val selectedDurationSec: StateFlow<Int?> = _selectedDurationSec.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), null
    )

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), false
    )

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), null
    )

    /** All distinct categories across the loaded catalog, sorted. UI prepends "All". */
    val categories: StateFlow<List<String>> =
        packages.map { it.map { it.category }.distinct().sorted() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Filtered packages: search matches name/category/music title; category + duration filters apply. */
    val filtered: StateFlow<List<TemplatePackage>> = combine(
        packages, query, selectedCategory, selectedDurationSec
    ) { packages, query, category, durationSec ->
        filterPackages(packages, query, category, durationSec)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Pure filter predicate: extracted so search/chips/duration filtering is unit-testable without Android. */
    fun filterPackages(
        packages: List<TemplatePackage>,
        query: String,
        category: String?,
        durationSec: Int?
    ): List<TemplatePackage> {
        val q = query.trim().lowercase()
        return packages.filter { pkg ->
            (durationSec == null || (pkg.durationMs / 1000L).toInt() == durationSec) &&
            (category == null || pkg.category == category) &&
            (q.isEmpty() ||
                pkg.name.lowercase().contains(q) ||
                pkg.category.lowercase().contains(q) ||
                pkg.musicTrack.title.lowercase().contains(q))
        }
    }

    init {
        loadCatalog()
    }

    fun loadCatalog() {
        viewModelScope.launch {
            _loading.value = true
            _error.value = null
            try {
                val loaded = TemplateCatalogRepository.loadCatalog(context)
                _packages.value = loaded
                if (loaded.isEmpty() && TemplateCatalogRepository.catalogUrl.isBlank()) {
                    _error.value = "Drive catalog URL not wired yet — templates load once the manifest link is configured."
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Catalog could not be loaded."
            } finally {
                _loading.value = false
            }
        }
    }

    fun setQuery(query: String) { _query.value = query }
    fun setSelectedCategory(category: String?) { _selectedCategory.value = category }
    fun setSelectedDurationSec(durationSec: Int?) { _selectedDurationSec.value = durationSec }

    override fun onCleared() {
        super.onCleared()
        viewModelScope.cancel()
    }
}

/** Factory for [TemplateGalleryViewModel] so it can be obtained via viewModel(factory = ...). */
class TemplateGalleryViewModelFactory(private val context: Context) :
    ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TemplateGalleryViewModel::class.java)) {
            return TemplateGalleryViewModel(context) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: $modelClass")
    }
}
