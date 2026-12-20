package br.all.application.shared.service

import br.all.application.collaborator.repository.CollaboratorRepository
import java.util.UUID

class ReviewCollaborationChecker(
    private val collaboratorRepository: CollaboratorRepository
) {
    fun isCollaborative(systematicStudyId: UUID): Boolean =
        collaboratorRepository.findAll(systematicStudyId).size > 1
}