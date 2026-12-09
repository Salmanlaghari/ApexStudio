package com.apexstudio.app.presentation.viewmodel

import kotlinx.coroutines.flow.update

/** UI-thread action. Invalidate photo ownership before cancelling its coroutine. */
fun EditorViewModel.cancelCurrentExport() {
    photoExportRun = null
    photoExportJob?.cancel()
    photoExportJob = null
    matteExportRun = null
    matteExportJob?.cancel()
    matteExportJob = null
    hdVideoExportRun = null
    hdVideoExportJob?.cancel()
    hdVideoExportJob = null
    exportEngine?.cancelExport()
    _export.update { it.copy(isExporting = false, progress = 0f, stage = null, error = null, outputUri = null, warning = null) }
}
