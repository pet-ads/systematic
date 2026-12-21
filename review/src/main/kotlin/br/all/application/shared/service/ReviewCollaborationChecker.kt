package br.all.application.shared.service

import br.all.application.collaborator.repository.CollaboratorRepository
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class ReviewCollaborationChecker(
    private val collaboratorRepository: CollaboratorRepository
) {
    fun isCollaborative(systematicStudyId: UUID): Boolean =
        collaboratorRepository.findAll(systematicStudyId).size > 1
}