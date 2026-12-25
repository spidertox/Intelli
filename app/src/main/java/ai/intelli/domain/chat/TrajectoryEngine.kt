package ai.intelli.domain.chat

import ai.intelli.data.files.AttachedFiles
import ai.intelli.data.files.FileKinds
import ai.intelli.data.media.InlineMediaStore
import ai.intelli.data.remote.services.AgyModelService
import ai.intelli.domain.model.ChatAttachment

/** Bind trajectory processing to the current bridge and the app's live model registry. */
class TrajectoryEngine(toolPreviews: Boolean = false) : TrajectoryProcessor(toolPreviews, InlineMediaStore) {
    override fun resolveCloudModel(name: String) = AgyModelService.modelEnumForCloudName(name)
    override fun formatSize(bytes: Long) = FileKinds.formatSize(bytes)
    override fun attachedFiles(text: String, idPrefix: String) = extractAttachedFiles(text, idPrefix)
}

internal fun extractAttachedFiles(text: String, idPrefix: String): List<ChatAttachment> =
    AttachedFiles.extract(text, idPrefix).second
