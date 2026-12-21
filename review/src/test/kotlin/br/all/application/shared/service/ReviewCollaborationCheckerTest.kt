package br.all.application.shared.service

import br.all.application.collaborator.repository.CollaboratorDto
import br.all.application.collaborator.repository.CollaboratorRepository
import io.github.serpro69.kfaker.Faker
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.util.UUID

@ExtendWith(MockKExtension::class)
class ReviewCollaborationCheckerTest {
    @MockK
    private lateinit var collaboratorRepository: CollaboratorRepository

    @InjectMockKs
    private lateinit var sut: ReviewCollaborationChecker

    private val systematicStudyId = UUID.randomUUID()
    private val faker = Faker()

    @Test
    fun `should not be collaborative when review has only one owner`() {
        every { collaboratorRepository.findAll(systematicStudyId) } returns
                listOf(collaborator(role = "OWNER"))

        assertFalse(sut.isCollaborative(systematicStudyId))
    }

    @Test
    fun `should be collaborative when review has an owner and an editor`() {
        every { collaboratorRepository.findAll(systematicStudyId) } returns
                listOf(collaborator(role = "OWNER"), collaborator())

        assertTrue(sut.isCollaborative(systematicStudyId))
    }

    private fun collaborator(role: String = "EDITOR") = CollaboratorDto(
        researcherId = UUID.randomUUID(),
        systematicStudyId = systematicStudyId,
        username = faker.name.firstName(),
        email = faker.internet.email(),
        role = role,
    )
}
