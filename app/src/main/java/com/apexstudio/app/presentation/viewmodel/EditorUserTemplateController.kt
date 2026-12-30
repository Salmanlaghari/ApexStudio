package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.template.UserProjectTemplate
import com.apexstudio.app.data.template.UserProjectTemplateStore
import kotlinx.coroutines.flow.update

/**
 * Save the active project structure as a reusable local template, list saved
 * user templates, delete them, or apply one back into a fresh editable project.
 */
fun EditorViewModel.saveCurrentProjectAsTemplate(name: String): UserProjectTemplate? {
    val ctx = context ?: return null
    val project = _state.value.project ?: return null
    val template = UserProjectTemplateStore.captureFrom(project = project, rawName = name)
    return runCatching {
        UserProjectTemplateStore.save(ctx, template)
        template
    }.getOrNull()
}

fun EditorViewModel.listSavedUserTemplates(): List<UserProjectTemplate> {
    val ctx = context ?: return emptyList()
    return UserProjectTemplateStore.list(ctx)
}

fun EditorViewModel.deleteSavedUserTemplate(templateId: String): Boolean {
    val ctx = context ?: return false
    return UserProjectTemplateStore.delete(ctx, templateId)
}

fun EditorViewModel.applySavedUserTemplate(template: UserProjectTemplate): Boolean {
    val replacementUris = _state.value.project?.clips?.map { it.uri }.orEmpty()
    val editable = UserProjectTemplateStore.toEditableProject(
        template = template,
        replacementUris = replacementUris,
    )
    pushUndo()
    _state.update { it.copy(project = editable, selectedClipId = editable.clips.firstOrNull()?.id) }
    persistProject()
    return true
}
