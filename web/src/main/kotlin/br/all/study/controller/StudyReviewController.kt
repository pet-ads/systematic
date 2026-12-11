package br.all.study.controller

import br.all.application.study.create.CreateStudyReviewService
import br.all.application.study.find.service.*
import br.all.application.study.update.implementation.UpdateStudyReviewExtractionService
import br.all.application.study.update.implementation.UpdateStudyReviewPriorityService
import br.all.application.study.update.implementation.UpdateStudyReviewSelectionService
import br.all.application.study.update.interfaces.*
import br.all.security.service.AuthenticationInfoService
import br.all.study.presenter.*
import br.all.study.requests.*
import br.all.utils.LinksFactory
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.util.*
import br.all.application.study.find.service.FindAllStudyReviewsBySourceService.RequestModel as FindAllBySourceRequest
import br.all.application.study.find.service.FindStudyReviewService.RequestModel as FindOneRequest
import br.all.application.study.update.interfaces.BatchAnswerQuestionService
import br.all.domain.model.study.StudyReviewStage
import br.all.study.presenter.RestfulBatchAnswerQuestionPresenter
import br.all.study.requests.PatchBatchAnswerQuestionStudyReviewRequest
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.Parameters
import io.swagger.v3.oas.annotations.media.ExampleObject
import org.springframework.data.mongodb.core.aggregation.Aggregation.stage

@RestController
@RequestMapping("/api/v1/systematic-study/{systematicStudy}")
class StudyReviewController(
    private val createService: CreateStudyReviewService,
    private val updateService: UpdateStudyReviewService,
    private val findAllService: FindAllStudyReviewsService,
    private val findAllBySourceService: FindAllStudyReviewsBySourceService,
    private val findAllBySessionService: FindAllStudyReviewsBySessionService,
    private val findAllByAuthorService: FindAllStudyReviewsByAuthorService,
    private val findAllByReviewerService: FindAllStudyReviewsByReviewerService,
    private val findReviewerStudyService: FindReviewerStudyService,
    private val findAllReviewerStudiesBySearchService: FindAllReviewerStudiesBySearchService,
    private val findAllIncludedStudyReviewsService: FindAllIncludedStudyReviewsService,
    private val findAllStudyReviewsByAdvancedSearchService: FindAllStudyReviewsByAdvancedSearchService,
    private val findOneService: FindStudyReviewService,
    private val updateSelectionService: UpdateStudyReviewSelectionService,
    private val updateExtractionService: UpdateStudyReviewExtractionService,
    private val updateReadingPriorityService: UpdateStudyReviewPriorityService,
    private val removeCriteriaService: RemoveCriteriaService,
    private val markAsDuplicatedService: MarkAsDuplicatedService,
    private val markReviewerStudyAsDuplicatedService: MarkReviewerStudyAsDuplicatedService,
    private val batchAnswerQuestionService: BatchAnswerQuestionService,
    private val authenticationInfoService: AuthenticationInfoService,
    private val linksFactory: LinksFactory
) {

    @PostMapping("/study-review")
    @Operation(summary = "Create a study review in the systematic study")
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "201", description = "Success creating study review",
                content = [Content(
                    mediaType = "application/json",
                    schema = Schema(implementation = CreateStudyReviewService.ResponseModel::class)
                )]),
            ApiResponse(responseCode = "400", description = "Fail creating study review - invalid input",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(responseCode = "401", description = "Fail creating study review - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(responseCode = "403", description = "Fail creating study review - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]),
        ]
    )
    fun createStudyReview(
        @PathVariable systematicStudy: UUID,
        @RequestBody postRequest: PostStudyReviewRequest
    ): ResponseEntity<*> {
        val presenter = RestfulCreateStudyReviewPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = postRequest.toRequestModel(userId, systematicStudy)
        createService.createFromStudy(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @GetMapping("/study-review")
    @Operation(summary = "Get all existing studies of a systematic review")
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "Success getting studies of a systematic review, either found all studies or found none",
                content = [Content(
                    mediaType = "application/json",
                    schema = Schema(implementation = FindAllStudyReviewsService.ResponseModel::class)
                )]
            ),
            ApiResponse(responseCode = "401", description = "Fail getting all study reviews - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(responseCode = "403", description = "Fail getting all study reviews - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]),
        ]
    )
    fun findAllStudyReviews(
        @PathVariable systematicStudy: UUID,
        @RequestParam("page", required = false, defaultValue = "0") page: Int,
        @RequestParam("size", required = false, defaultValue = "20") size: Int,
        @RequestParam("sort", required = false, defaultValue = "id,asc") sort: String,
    ): ResponseEntity<*> {
        val presenter = RestfulFindAllStudyReviewsPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = FindAllStudyReviewsService.RequestModel(userId, systematicStudy, page, size, sort)
        findAllService.findAllFromReview(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @GetMapping("/study-review/selection-included")
    @Operation(summary = "Get all existing studies of a systematic review with included selection status")
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "Success getting studies of a systematic review with included selection status, either found all studies or found none",
                content = [Content(
                    mediaType = "application/json",
                    schema = Schema(implementation = FindAllStudyReviewsService.ResponseModel::class)
                )]
            ),
            ApiResponse(responseCode = "401", description = "Fail getting all study reviews with included selection status - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(responseCode = "403", description = "Fail getting all study reviews with included selection status - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]),
        ]
    )
    fun findAllIncludedStudyReviews(
        @PathVariable systematicStudy: UUID,
        @RequestParam("page", required = false, defaultValue = "0") page: Int,
        @RequestParam("size", required = false, defaultValue = "20") size: Int,
        @RequestParam("sort", required = false, defaultValue = "id,asc") sort: String,
    ): ResponseEntity<*> {
        val presenter = RestfulFindAllIncludedStudyReviewsPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = FindAllIncludedStudyReviewsService.RequestModel(userId, systematicStudy, page, size, sort)
        findAllIncludedStudyReviewsService.findAllIncluded(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @GetMapping("/search-source/{searchSource}")
    @Operation(summary = "Get all existing studies of a systematic review search source")
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "Success getting studies of a systematic review search source, either found all studies or found none",
                content = [Content(
                    mediaType = "application/json",
                    schema = Schema(implementation = FindAllStudyReviewsBySourceService.ResponseModel::class)
                )]
            ),
            ApiResponse(responseCode = "401", description = "Fail getting all study reviews by source - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(responseCode = "403", description = "Fail getting all study reviews by source - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]),
        ]
    )
    fun findAllStudyReviewsBySource(
        @PathVariable systematicStudy: UUID,
        @PathVariable searchSource: String,
    ): ResponseEntity<*> {
        val presenter = RestfulFindAllStudyReviewsBySourcePresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = FindAllBySourceRequest(userId, systematicStudy, searchSource)
        findAllBySourceService.findAllFromSearchSession(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @GetMapping("/find-by-search-session/{searchSessionId}")
    @Operation(summary = "Get all existing studies of a systematic review of a given search session")
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "Success getting studies of a systematic review of a given search session, " +
                        "either found all studies or found none",
                content = [Content(
                    mediaType = "application/json",
                    schema = Schema(implementation = FindAllStudyReviewsBySessionService.ResponseModel::class)
                )]
            ),
            ApiResponse(responseCode = "401", description = "Fail getting all study reviews by search session - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(responseCode = "403", description = "Fail getting all study reviews by search session - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]),
        ]
    )
    fun findAllStudyReviewsBySession(
        @PathVariable systematicStudy: UUID,
        @PathVariable searchSessionId: UUID,
        @RequestParam("page", required = false, defaultValue = "0") page: Int,
        @RequestParam("size", required = false, defaultValue = "20") size: Int,
        @RequestParam("sort", required = false, defaultValue = "id,asc") sort: String
    ): ResponseEntity<*> {
        val presenter = RestfulFindAllStudyReviewsBySessionPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = FindAllStudyReviewsBySessionService.RequestModel(
            userId = userId,
            systematicStudyId = systematicStudy,
            searchSessionId = searchSessionId,
            page = page,
            pageSize = size,
            sort = sort
        )
        findAllBySessionService.findAllBySearchSession(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @GetMapping("/study-review/author/{author}")
    @Operation(summary = "Get all existing study reviews of a systematic study by author")
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "Success getting study reviews of a systematic study by author, either found studies or found none",
                content = [Content(
                    mediaType = "application/json",
                    schema = Schema(implementation = FindAllStudyReviewsByAuthorService.ResponseModel::class)
                )]
            ),
            ApiResponse(responseCode = "401", description = "Fail getting study reviews by author - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(responseCode = "403", description = "Fail getting study reviews by author - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]),
        ]
    )
    fun findAllStudyReviewsByAuthor(
        @PathVariable systematicStudy: UUID,
        @PathVariable author: String
    ): ResponseEntity<*> {
        val presenter = RestfulFindAllStudyReviewsByAuthorPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = FindAllStudyReviewsByAuthorService.RequestModel(userId, systematicStudy, author)
        findAllByAuthorService.findAllByAuthor(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @GetMapping("/study-review/reviewer/{reviewerId}")
    @Operation(summary = "Get the study reviews of a systematic study assigned to a reviewer (optionally filtered by stage)")
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "Success getting study reviews assigned to the reviewer, either found studies or found none",
                content = [Content(
                    mediaType = "application/json",
                    schema = Schema(implementation = FindAllStudyReviewsByReviewerService.ResponseModel::class)
                )]
            ),
            ApiResponse(responseCode = "401", description = "Fail getting study reviews by reviewer - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(responseCode = "403", description = "Fail getting study reviews by reviewer - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(responseCode = "404", description = "Fail getting study reviews by reviewer - systematic study not found",
                content = [Content(schema = Schema(hidden = true))]),
        ]
    )
    fun findAllStudyReviewsByReviewer(
        @PathVariable systematicStudy: UUID,
        @PathVariable reviewerId: UUID,
        @RequestParam("stage", required = false) stage: StudyReviewStage?,
        @RequestParam("page", required = false, defaultValue = "0") page: Int,
        @RequestParam("size", required = false, defaultValue = "20") size: Int,
        @RequestParam("sort", required = false, defaultValue = "id,asc") sort: String,
    ): ResponseEntity<*> {
        val presenter = RestfulFindAllStudyReviewsByReviewerPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = FindAllStudyReviewsByReviewerService.RequestModel(
            userId, systematicStudy, reviewerId, stage, page, size, sort
        )
        findAllByReviewerService.findAllByReviewer(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @GetMapping("/study-review/reviewer/{reviewerId}/search")
    @Operation(summary = "Search the logged reviewer's own study copies (filters, pagination and sorting)")
    fun searchReviewerStudies(
        @PathVariable systematicStudy: UUID,
        @PathVariable reviewerId: UUID,
        @RequestParam(required = false) stage: StudyReviewStage?,
        @RequestParam(required = false) id: Long?,
        @RequestParam(required = false) title: String?,
        @RequestParam(required = false) authors: String?,
        @RequestParam(required = false) venue: String?,
        @RequestParam(required = false) year: Int?,
        @RequestParam(required = false) selectionStatus: String?,
        @RequestParam(required = false) extractionStatus: String?,
        @RequestParam(required = false) score: Double?,
        @RequestParam(required = false) readingPriority: Int?,
        @RequestParam(required = false, defaultValue = "0") page: Int,
        @RequestParam(required = false, defaultValue = "20") size: Int,
        @RequestParam(required = false, defaultValue = "id,asc") sort: String,
    ): ResponseEntity<*> {
        val presenter = RestfulFindAllStudyReviewsByAdvancedSearchPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = FindAllReviewerStudiesBySearchService.RequestModel(
            userId = userId,
            systematicStudyId = systematicStudy,
            reviewerId = reviewerId,
            stage = stage,
            id = id,
            title = title,
            authors = authors,
            venue = venue,
            year = year,
            selectionStatus = selectionStatus,
            extractionStatus = extractionStatus,
            score = score,
            readingPriority = readingPriority,
            page = page,
            pageSize = size,
            sort = sort,
        )
        findAllReviewerStudiesBySearchService.findAllBySearch(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @GetMapping("/study-review/reviewer/{reviewerId}/{studyReview}")
    @Operation(summary = "Get the logged reviewer's own copy of a study review in a stage")
    fun findReviewerStudy(
        @PathVariable systematicStudy: UUID,
        @PathVariable reviewerId: UUID,
        @PathVariable studyReview: Long,
        @RequestParam("stage") stage: StudyReviewStage,
    ): ResponseEntity<*> {
        val presenter = RestfulFindStudyReviewPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = FindReviewerStudyService.RequestModel(userId, systematicStudy, reviewerId, studyReview, stage)
        findReviewerStudyService.findOne(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @GetMapping("/study-review/{studyReview}")
    @Operation(summary = "Get an existing study review of a systematic study")
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200", description = "Success getting a study review of a systematic study",
                content = [Content(
                    mediaType = "application/json",
                    schema = Schema(implementation = FindStudyReviewService.ResponseModel::class)
                )]
            ),
            ApiResponse(responseCode = "401", description = "Fail getting study review - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(responseCode = "403", description = "Fail getting study review - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(
                responseCode = "404",
                description = "Fail getting study review - not found",
                content = [Content(schema = Schema(hidden = true))]
            ),
        ]
    )
    fun findStudyReview(
        @PathVariable systematicStudy: UUID,
        @PathVariable studyReview: Long,
    ): ResponseEntity<*> {
        val presenter = RestfulFindStudyReviewPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = FindOneRequest(userId, systematicStudy, studyReview)
        findOneService.findOne(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @PutMapping("/study-review/{studyReview}")
    @Operation(summary = "Update an existing study review of a systematic study")
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "Success updating an existing study review of a systematic study",
                content = [Content(
                    mediaType = "application/json",
                    schema = Schema(implementation = UpdateStudyReviewService.ResponseModel::class)
                )]
            ),
            ApiResponse(responseCode = "400", description = "Fail to update an existing study review - invalid status",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(
                responseCode = "401",
                description = "Fail to update an existing study review - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]
            ),ApiResponse(
                responseCode = "403",
                description = "Fail to update an existing study review - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "404",
                description = "Fail to update an existing study review - study not found",
                content = [Content(schema = Schema(hidden = true))]
            ),
        ]
    )
    fun updateStudyReview(
        @PathVariable systematicStudy: UUID,
        @PathVariable studyReview: Long,
        @RequestBody putRequest: PutStudyReviewRequest
    ): ResponseEntity<*> {
        val presenter = RestfulUpdateStudyReviewPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = putRequest.toRequestModel(userId, systematicStudy, studyReview)
        updateService.updateFromStudy(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @PatchMapping("/study-review/selection-status")
    @Operation(summary = "Update the selection status of study review")
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "Success updating selection status of study review",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(
                responseCode = "400",
                description = "Fail updating selection status of study review - invalid status",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "401",
                description = "Fail updating selection status of study review - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "403",
                description = "Fail updating selection status of study review - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]
            ),
        ]
    )
    fun updateStudyReviewSelectionStatus(
        @PathVariable systematicStudy: UUID,
        @RequestBody patchRequest: PatchStatusStudyReviewRequest
    ): ResponseEntity<*> {
        val presenter = RestfulUpdateStudyReviewStatusPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = patchRequest.toRequestModel(userId, systematicStudy, userId)
        updateSelectionService.changeStatus(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @PatchMapping("/study-review/extraction-status")
    @Operation(summary = "Update a extraction status of study review")
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "Success updating extraction status of study review",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(
                responseCode = "400",
                description = "Fail updating extraction status of study review - invalid status",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "401",
                description = "Fail updating extraction status of study review - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "403",
                description = "Fail updating extraction status of study review - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]
            ),
        ]
    )
    fun updateStudyReviewExtractionStatus(
        @PathVariable systematicStudy: UUID,
        @RequestBody patchRequest: PatchStatusStudyReviewRequest
    ): ResponseEntity<*> {
        val presenter = RestfulUpdateStudyReviewStatusPresenter(linksFactory)
        val userID = authenticationInfoService.getAuthenticatedUserId()
        val request = patchRequest.toRequestModel(userID, systematicStudy, userID)
        updateExtractionService.changeStatus(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @PatchMapping("/study-review/reading-priority")
    @Operation(summary = "Update the reading priority of study review")
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "Success updating reading priority of study review",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(
                responseCode = "400",
                description = "Fail updating reading priority of study review - invalid status",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "401",
                description = "Fail updating reading priority of study review - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "403",
                description = "Fail updating reading priority of study review - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]
            ),
        ]
    )
    fun updateStudyReviewReadingPriority(
        @PathVariable systematicStudy: UUID,
        @RequestBody patchRequest: PatchStatusStudyReviewRequest
    ): ResponseEntity<*> {
        val presenter = RestfulUpdateStudyReviewStatusPresenter(linksFactory)
        val userID = authenticationInfoService.getAuthenticatedUserId()
        val request = patchRequest.toRequestModel(userID, systematicStudy, userID)
        updateReadingPriorityService.changeStatus(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @PatchMapping("/study-review/{studyReview}/batch-answer-question")
    @Operation(summary = "Update a batch of answers for both rob and/or extraction questions")
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "Success updating a batch of answers",
                content = [Content(
                    mediaType = "application/json",
                    schema = Schema(implementation = BatchAnswerQuestionService.ResponseModel::class)
                )]
            ),
            ApiResponse(
                responseCode = "400",
                description = "Fail updating answers - invalid payload",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "401",
                description = "Fail updating answers - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "403",
                description = "Fail updating answers - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]
            ),
        ]
    )
    fun batchAnswerQuestions(
        @PathVariable systematicStudy: UUID,
        @PathVariable studyReview: Long,
        @RequestBody requestBody: PatchBatchAnswerQuestionStudyReviewRequest
    ): ResponseEntity<*> {
        val presenter = RestfulBatchAnswerQuestionPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = requestBody.toRequestModel(userId, systematicStudy, studyReview, userId)

        batchAnswerQuestionService.batchAnswerQuestion(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @PatchMapping("/study-review/{referenceStudyId}/duplicated")
    @Operation(summary = "Mark multiple existing studies as duplicated in the systematic study")
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "Success marking the studies as duplicated in the systematic study",
                content = [Content(
                    mediaType = "application/json",
                    schema = Schema(implementation = MarkAsDuplicatedService.ResponseModel::class)
                )]
            ),
            ApiResponse(
                responseCode = "401",
                description = "Fail marking studies as duplicated in the systematic study - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "403",
                description = "Fail marking studies as duplicated in the systematic study - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "404",
                description = "Fail marking studies as duplicated in the systematic study - not found",
                content = [Content(schema = Schema(hidden = true))]
            )
        ]
    )
    fun markAsDuplicated(
        @PathVariable systematicStudy: UUID,
        @PathVariable referenceStudyId: Long,
        @RequestBody duplicatedRequest: PatchDuplicatedStudiesRequest
    ): ResponseEntity<*> {
        val presenter = RestfulMarkAsDuplicatedPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = duplicatedRequest.toRequestModel(userId, systematicStudy, referenceStudyId)
        markAsDuplicatedService.markAsDuplicated(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @PatchMapping("/study-review/reviewer/{reviewerId}/{referenceStudyId}/duplicated")
    @Operation(summary = "Mark multiple of the logged reviewer's own study copies as duplicated")
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "Success marking the reviewer's copies as duplicated",
                content = [Content(
                    mediaType = "application/json",
                    schema = Schema(implementation = MarkAsDuplicatedService.ResponseModel::class)
                )]
            ),
            ApiResponse(responseCode = "400", description = "Invalid request, e.g. a study marked as duplicate of itself",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(responseCode = "401", description = "Unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(responseCode = "403", description = "Unauthorized user or copies of another reviewer",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(responseCode = "404", description = "Systematic study not found or study not assigned to the reviewer in the stage",
                content = [Content(schema = Schema(hidden = true))]),
        ]
    )
    fun markReviewerStudyAsDuplicated(
        @PathVariable systematicStudy: UUID,
        @PathVariable reviewerId: UUID,
        @PathVariable referenceStudyId: Long,
        @RequestBody duplicatedRequest: PatchDuplicatedStudiesRequest
    ): ResponseEntity<*> {
        val presenter = RestfulMarkAsDuplicatedPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()
        val request = duplicatedRequest.toReviewerRequestModel(userId, systematicStudy, reviewerId, referenceStudyId)
        markReviewerStudyAsDuplicatedService.markAsDuplicated(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @PatchMapping("/study-review/remove-criteria/{studyReviewId}")
    @Operation(summary = "Remove a criteria from study review")
    @ApiResponses(
        value = [
            ApiResponse(responseCode = "200", description = "Success removing criteria of study review",
                content = [Content(schema = Schema(hidden = true))]),
            ApiResponse(
                responseCode = "400",
                description = "Fail removing criteria of study review - invalid status",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "401",
                description = "Fail removing criteria of study review - unauthenticated user",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "403",
                description = "Fail removing criteria of study review - unauthorized user",
                content = [Content(schema = Schema(hidden = true))]
            ),
        ]
    )
    fun removeCriterion(
        @PathVariable systematicStudy: UUID,
        @PathVariable studyReviewId: Long,
        @RequestBody patchRequest: RemoveCriteriaRequest
    ): ResponseEntity<*> {

        val presenter = RestfulRemoveCriteriaPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()

        val request = patchRequest.toRequestModel(
            userId,
            systematicStudy,
            studyReviewId,
            patchRequest.stage,
            userId
        )

        removeCriteriaService.removeCriteria(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }

    @GetMapping("/study-review/search")
    @Operation(
        summary = "Advanced search for study reviews within a systematic study",
        description = """
        Performs a flexible multi-criteria search across study reviews belonging to a given systematic study.
        You can filter by fields such as id, studyReviewId, title, authors, venue, year, selectionStatus,
        extractionStatus, score, and readingPriority. Supports pagination, sorting, and partial (case-insensitive)
        text matches for textual fields.
    """
    )
    @ApiResponses(
        value = [
            ApiResponse(
                responseCode = "200",
                description = "Successfully executed the advanced search for study reviews. The response may include zero or more results.",
                content = [Content(
                    mediaType = "application/json",
                    schema = Schema(implementation = FindAllStudyReviewsByAdvancedSearchService.ResponseModel::class),
                    examples = [
                        ExampleObject(
                            name = "ComplexSearchExample",
                            summary = "Example of a multi-criteria advanced search",
                            description = "This example demonstrates how to combine multiple filters and sorting options.",
                            value = "GET /api/v1/systematic-study/7b8e22cc-4e09-4d4f-86bb-0a1f908d2f64/study-review/search?title=deep%20learning&authors=Goodfellow&venue=IEEE&year=2021&selectionStatus=INCLUDED&extractionStatus=PENDING&readingPriority=2&page=0&size=10&sort=year,desc"
                        )
                    ]
                )]
            ),
            ApiResponse(
                responseCode = "401",
                description = "Unauthorized – the user must be authenticated to perform this search.",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "403",
                description = "Forbidden – the authenticated user does not have permission to access this systematic study.",
                content = [Content(schema = Schema(hidden = true))]
            ),
            ApiResponse(
                responseCode = "500",
                description = "Internal server error – unexpected failure during search execution.",
                content = [Content(schema = Schema(hidden = true))]
            )
        ]
    )
    @Parameters(
        Parameter(name = "id", description = "Internal numeric ID of the study review", example = "15"),
        Parameter(name = "studyReviewId", description = "External study review identifier (partial match allowed)", example = "S123"),
        Parameter(name = "title", description = "Partial title match (case-insensitive)", example = "deep learning"),
        Parameter(name = "authors", description = "Partial author name match (case-insensitive)", example = "Goodfellow"),
        Parameter(name = "venue", description = "Conference or journal name match (case-insensitive)", example = "IEEE"),
        Parameter(name = "year", description = "Exact publication year", example = "2021"),
        Parameter(name = "selectionStatus", description = "Exact selection status filter", example = "INCLUDED"),
        Parameter(name = "extractionStatus", description = "Exact extraction status filter", example = "PENDING"),
        Parameter(name = "score", description = "Exact numeric score filter", example = "0.85"),
        Parameter(name = "readingPriority", description = "Exact reading priority filter", example = "2"),
        Parameter(name = "page", description = "Page index (0-based, default = 0)", example = "0"),
        Parameter(name = "size", description = "Number of elements per page (default = 20)", example = "20"),
        Parameter(name = "sort", description = "Sorting criteria in the format `<field>,<asc|desc>` (default = id,asc)", example = "year,desc")
    )
    fun searchStudyReviews(
        @PathVariable systematicStudy: UUID,
        @Parameter(name = "scope", description = "AUTO (default): reviewer's own studies, solo and collaborative workflows. AGREEMENT: always all studies of the systematic study.", example = "AGREEMENT")
        @RequestParam(required = false, defaultValue = "AUTO") scope: StudyReviewScope,
        @RequestParam(required = false) id: Long?,
        @RequestParam(required = false) studyReviewId: String?,
        @RequestParam(required = false) title: String?,
        @RequestParam(required = false) authors: String?,
        @RequestParam(required = false) venue: String?,
        @RequestParam(required = false) year: Int?,
        @RequestParam(required = false) selectionStatus: String?,
        @RequestParam(required = false) extractionStatus: String?,
        @RequestParam(required = false) stage: String?,
        @RequestParam(required = false) score: Double?,
        @RequestParam(required = false) readingPriority: Int?,
        @RequestParam(required = false, defaultValue = "0") page: Int,
        @RequestParam(required = false, defaultValue = "20") size: Int,
        @RequestParam(required = false, defaultValue = "id,asc") sort: String,
    ): ResponseEntity<*> {
        val presenter = RestfulFindAllStudyReviewsByAdvancedSearchPresenter(linksFactory)
        val userId = authenticationInfoService.getAuthenticatedUserId()

        val request = FindAllStudyReviewsByAdvancedSearchService.RequestModel(
            userId = userId,
            systematicStudyId = systematicStudy,
            id = id,
            studyReviewId = studyReviewId,
            title = title,
            authors = authors,
            venue = venue,
            year = year,
            selectionStatus = selectionStatus,
            extractionStatus = extractionStatus,
            score = score,
            readingPriority = readingPriority,
            page = page,
            pageSize = size,
            sort = sort,
            scope = scope,
            stage = stage,
        )

        findAllStudyReviewsByAdvancedSearchService.findAllByAdvancedSearch(presenter, request)
        return presenter.responseEntity ?: ResponseEntity<Void>(HttpStatus.INTERNAL_SERVER_ERROR)
    }
}