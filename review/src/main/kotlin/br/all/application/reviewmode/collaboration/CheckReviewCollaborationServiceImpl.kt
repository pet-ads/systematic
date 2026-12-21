package br.all.application.reviewmode.collaboration

import br.all.application.shared.service.AuthorizationService
import br.all.application.shared.service.ReviewCollaborationChecker
import br.all.domain.shared.user.Role
import org.springframework.stereotype.Service

@Service
class CheckReviewCollaborationServiceImpl(
    private val authorizationService: AuthorizationService,
    private val reviewCollaborationChecker: ReviewCollaborationChecker,
) : CheckReviewCollaborationService {

    override fun check(
        presenter: CheckReviewCollaborationPresenter,
        request: CheckReviewCollaborationService.RequestModel,
    ) {
        if (authorizationService.authorize(
                presenter,
                request.userId,
                request.systematicStudyId,
                Role.entries.toSet(),
            ) == null
        ) return

        presenter.prepareSuccessView(
            CheckReviewCollaborationService.ResponseModel(
                isCollaborative = reviewCollaborationChecker.isCollaborative(request.systematicStudyId),
            )
        )
    }
}
