package com.apexstudio.app.data.export

object ExportFileNames {
    fun projectExport(projectId: Any?, timestampMs: Long): String =
        "apex_studio_project_${projectId ?: "project"}_${timestampMs}.mp4"
}
