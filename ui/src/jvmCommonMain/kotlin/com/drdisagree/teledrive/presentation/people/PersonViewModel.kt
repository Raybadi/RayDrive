package com.drdisagree.teledrive.presentation.people

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.drdisagree.teledrive.core.faces.People
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.Person
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.presentation.preview.PreviewLists
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PersonViewModel(
    savedStateHandle: SavedStateHandle,
    private val people: People,
    private val previewLists: PreviewLists
) : ViewModel() {

    private val id = savedStateHandle.toRoute<Route.Person>().id

    /** False once there is nobody left under this number, such as after joining two. */
    val person: StateFlow<Pair<Boolean, Person?>> = people.observe().map { all -> all.firstOrNull { it.id == id }.let { (it != null) to it } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true to null)

    val photos: StateFlow<List<DriveFile>?> = people.observePhotos(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _selection = MutableStateFlow<Set<String>>(emptySet())
    val selection: StateFlow<Set<String>> = _selection.asStateFlow()

    fun toggle(fileId: String) = _selection.update { if (fileId in it) it - fileId else it + fileId }

    fun clearSelection() {
        _selection.value = emptySet()
    }

    fun rename(name: String) = viewModelScope.launch { people.rename(id, name) }

    fun setHidden(hidden: Boolean) = viewModelScope.launch { people.setHidden(id, hidden) }

    fun takeOut() = viewModelScope.launch {
        val chosen = _selection.value.toList()
        clearSelection()
        people.takeOut(id, chosen)
    }

    fun sequence(): PreviewSequence = previewLists.keep(photos.value.orEmpty().map { it.id })
}
