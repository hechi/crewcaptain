package com.peoplemanager.adapters.web

import com.peoplemanager.adapters.web.dto.ErrorResponse
import com.peoplemanager.application.ActionItemNotFoundException
import com.peoplemanager.application.ApiKeyLimitExceededException
import com.peoplemanager.application.ApiKeyNotFoundException
import com.peoplemanager.application.FeedbackLinkExpiredException
import com.peoplemanager.application.FeedbackLinkNotFoundException
import com.peoplemanager.application.FeedbackLinkRevokedException
import com.peoplemanager.application.FeedbackLinkTokenNotFoundException
import com.peoplemanager.application.FeedbackResponseNotFoundException
import com.peoplemanager.application.FeedbackSubmissionInvalidException
import com.peoplemanager.application.FeedbackTemplateNotFoundException
import com.peoplemanager.application.KudosNotFoundException
import com.peoplemanager.application.NotificationNotFoundException
import com.peoplemanager.application.OneOnOneEntryNotFoundException
import com.peoplemanager.application.PdpGoalNotFoundException
import com.peoplemanager.application.PdpUpdateNotFoundException
import com.peoplemanager.application.PersonNotFoundException
import com.peoplemanager.application.QuickNoteNotFoundException
import com.peoplemanager.application.WorkspaceNotFoundException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.slf4j.LoggerFactory
import java.time.Instant

@RestControllerAdvice
class GlobalExceptionHandler {

    private val logger = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidationException(ex: MethodArgumentNotValidException): ResponseEntity<ErrorResponse> {
        val message = ex.bindingResult.fieldErrors
            .joinToString("; ") { "${it.field}: ${it.defaultMessage}" }
            .ifBlank { "Validation failed" }

        val error = ErrorResponse(
            status = HttpStatus.BAD_REQUEST.value(),
            error = HttpStatus.BAD_REQUEST.reasonPhrase,
            message = message,
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error)
    }

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun handleHttpMessageNotReadableException(ex: HttpMessageNotReadableException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.BAD_REQUEST.value(),
            error = HttpStatus.BAD_REQUEST.reasonPhrase,
            message = ex.mostSpecificCause.message ?: "Malformed request body",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error)
    }

    @ExceptionHandler(MissingServletRequestParameterException::class)
    fun handleMissingServletRequestParameterException(ex: MissingServletRequestParameterException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.BAD_REQUEST.value(),
            error = HttpStatus.BAD_REQUEST.reasonPhrase,
            message = "Required parameter '${ex.parameterName}' is missing",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error)
    }

    @ExceptionHandler(PersonNotFoundException::class)
    fun handlePersonNotFoundException(ex: PersonNotFoundException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.NOT_FOUND.value(),
            error = HttpStatus.NOT_FOUND.reasonPhrase,
            message = "Person not found",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error)
    }

    @ExceptionHandler(OneOnOneEntryNotFoundException::class)
    fun handleOneOnOneEntryNotFoundException(ex: OneOnOneEntryNotFoundException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.NOT_FOUND.value(),
            error = HttpStatus.NOT_FOUND.reasonPhrase,
            message = "1:1 entry not found",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error)
    }

    @ExceptionHandler(ActionItemNotFoundException::class)
    fun handleActionItemNotFoundException(ex: ActionItemNotFoundException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.NOT_FOUND.value(),
            error = HttpStatus.NOT_FOUND.reasonPhrase,
            message = "Action item not found",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error)
    }

    @ExceptionHandler(KudosNotFoundException::class)
    fun handleKudosNotFoundException(ex: KudosNotFoundException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.NOT_FOUND.value(),
            error = HttpStatus.NOT_FOUND.reasonPhrase,
            message = "Kudos not found",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error)
    }

    @ExceptionHandler(PdpGoalNotFoundException::class)
    fun handlePdpGoalNotFoundException(ex: PdpGoalNotFoundException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.NOT_FOUND.value(),
            error = HttpStatus.NOT_FOUND.reasonPhrase,
            message = "PDP goal not found",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error)
    }

    @ExceptionHandler(PdpUpdateNotFoundException::class)
    fun handlePdpUpdateNotFoundException(ex: PdpUpdateNotFoundException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.NOT_FOUND.value(),
            error = HttpStatus.NOT_FOUND.reasonPhrase,
            message = "PDP update not found",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error)
    }

    @ExceptionHandler(QuickNoteNotFoundException::class)
    fun handleQuickNoteNotFoundException(ex: QuickNoteNotFoundException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.NOT_FOUND.value(),
            error = HttpStatus.NOT_FOUND.reasonPhrase,
            message = "Quick note not found",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error)
    }

    @ExceptionHandler(NotificationNotFoundException::class)
    fun handleNotificationNotFoundException(ex: NotificationNotFoundException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.NOT_FOUND.value(),
            error = HttpStatus.NOT_FOUND.reasonPhrase,
            message = "Notification not found",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error)
    }

    @ExceptionHandler(WorkspaceNotFoundException::class)
    fun handleWorkspaceNotFoundException(ex: WorkspaceNotFoundException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.NOT_FOUND.value(),
            error = HttpStatus.NOT_FOUND.reasonPhrase,
            message = "Workspace not found",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error)
    }

    @ExceptionHandler(FeedbackTemplateNotFoundException::class)
    fun handleFeedbackTemplateNotFoundException(ex: FeedbackTemplateNotFoundException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.NOT_FOUND.value(),
            error = HttpStatus.NOT_FOUND.reasonPhrase,
            message = "Feedback template not found",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error)
    }

    @ExceptionHandler(FeedbackLinkNotFoundException::class)
    fun handleFeedbackLinkNotFoundException(ex: FeedbackLinkNotFoundException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.NOT_FOUND.value(),
            error = HttpStatus.NOT_FOUND.reasonPhrase,
            message = "Feedback link not found",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error)
    }

    @ExceptionHandler(FeedbackResponseNotFoundException::class)
    fun handleFeedbackResponseNotFoundException(ex: FeedbackResponseNotFoundException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.NOT_FOUND.value(),
            error = HttpStatus.NOT_FOUND.reasonPhrase,
            message = "Feedback response not found",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error)
    }

    @ExceptionHandler(FeedbackLinkTokenNotFoundException::class)
    fun handleFeedbackLinkTokenNotFoundException(ex: FeedbackLinkTokenNotFoundException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.NOT_FOUND.value(),
            error = HttpStatus.NOT_FOUND.reasonPhrase,
            message = "This feedback link was not found",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error)
    }

    @ExceptionHandler(FeedbackLinkExpiredException::class)
    fun handleFeedbackLinkExpiredException(ex: FeedbackLinkExpiredException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.GONE.value(),
            error = HttpStatus.GONE.reasonPhrase,
            message = "This link has expired",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.GONE).body(error)
    }

    @ExceptionHandler(FeedbackLinkRevokedException::class)
    fun handleFeedbackLinkRevokedException(ex: FeedbackLinkRevokedException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.GONE.value(),
            error = HttpStatus.GONE.reasonPhrase,
            message = "This link has been revoked",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.GONE).body(error)
    }

    @ExceptionHandler(FeedbackSubmissionInvalidException::class)
    fun handleFeedbackSubmissionInvalidException(ex: FeedbackSubmissionInvalidException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.BAD_REQUEST.value(),
            error = HttpStatus.BAD_REQUEST.reasonPhrase,
            message = ex.message ?: "Invalid submission",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error)
    }

    @ExceptionHandler(ApiKeyNotFoundException::class)
    fun handleApiKeyNotFoundException(ex: ApiKeyNotFoundException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.NOT_FOUND.value(),
            error = HttpStatus.NOT_FOUND.reasonPhrase,
            message = "API key not found",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error)
    }

    @ExceptionHandler(ApiKeyLimitExceededException::class)
    fun handleApiKeyLimitExceededException(ex: ApiKeyLimitExceededException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.CONFLICT.value(),
            error = HttpStatus.CONFLICT.reasonPhrase,
            message = ex.message ?: "API key limit reached",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.CONFLICT).body(error)
    }

    @ExceptionHandler(IllegalArgumentException::class)
    fun handleIllegalArgumentException(ex: IllegalArgumentException): ResponseEntity<ErrorResponse> {
        val error = ErrorResponse(
            status = HttpStatus.BAD_REQUEST.value(),
            error = HttpStatus.BAD_REQUEST.reasonPhrase,
            message = ex.message ?: "Invalid request",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error)
    }

    @ExceptionHandler(Exception::class)
    fun handleGenericException(ex: Exception): ResponseEntity<ErrorResponse> {
        logger.error("Unhandled exception: ${ex.javaClass.simpleName}: ${ex.message}", ex)
        val error = ErrorResponse(
            status = HttpStatus.INTERNAL_SERVER_ERROR.value(),
            error = HttpStatus.INTERNAL_SERVER_ERROR.reasonPhrase,
            message = "An unexpected error occurred",
            timestamp = Instant.now()
        )
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error)
    }
}
