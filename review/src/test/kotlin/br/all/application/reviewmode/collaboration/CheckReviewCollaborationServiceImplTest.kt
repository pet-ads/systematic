package br.all.application.reviewmode.collaboration

import br.all.application.shared.service.AuthorizationService
import br.all.application.shared.service.ReviewCollaborationChecker
import br.all.domain.shared.user.Role
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.extension.ExtendWith
import java.util.UUID
import kotlin.test.Test

@Tag("ServiceTest")
@Tag("UnitTest")
@ExtendWith(MockKExtension::class)
class CheckReviewCollaborationServiceImplTest {
    @MockK
    private lateinit var authorizationService: AuthorizationService

    @MockK
    private lateinit var reviewCollaborationChecker: ReviewCollaborationChecker

    @MockK(relaxed = true)
    private lateinit var presenter: CheckReviewCollaborationPresenter

    @InjectMockKs
    private lateinit var sut: CheckReviewCollaborationServiceImpl

    private val userId = UUID.randomUUID()
    private val systematicStudyId = UUID.randomUUID()
    private val request = CheckReviewCollaborationService.RequestModel(userId, systematicStudyId)

    @Test
    fun `should authorize any role and return whether the review is collaborative`() {
        every {
            authorizationService.authorize(presenter, userId, systematicStudyId, Role.entries.toSet())
        } returns mockk<AuthorizationService.AuthorizationContext>()
        every { reviewCollaborationChecker.isCollaborative(systematicStudyId) } returns true

        sut.check(presenter, request)

        verify(exactly = 1) {
            presenter.prepareSuccessView(
                CheckReviewCollaborationService.ResponseModel(isCollaborative = true)
            )
        }
    }

    @Test
    fun `should not check collaboration when researcher is not authorized`() {
        every { authorizationService.authorize(presenter, userId, systematicStudyId, any()) } returns null

        sut.check(presenter, request)

        verify(exactly = 0) { reviewCollaborationChecker.isCollaborative(any()) }
        verify(exactly = 0) { presenter.prepareSuccessView(any()) }
    }
}
