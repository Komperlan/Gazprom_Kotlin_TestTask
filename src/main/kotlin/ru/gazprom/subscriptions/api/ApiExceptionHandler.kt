package ru.gazprom.subscriptions.api

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.validation.FieldError
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import ru.gazprom.subscriptions.service.InvalidSubscriptionException
import ru.gazprom.subscriptions.service.SubscriptionNotFoundException

@RestControllerAdvice
class ApiExceptionHandler {
    @ExceptionHandler(SubscriptionNotFoundException::class)
    fun handleNotFound(exception: SubscriptionNotFoundException, request: HttpServletRequest): ProblemDetail {
        return problem(HttpStatus.NOT_FOUND, exception.message.orEmpty(), request)
    }

    @ExceptionHandler(InvalidSubscriptionException::class, IllegalArgumentException::class)
    fun handleInvalid(exception: RuntimeException, request: HttpServletRequest): ProblemDetail {
        return problem(HttpStatus.BAD_REQUEST, exception.message.orEmpty(), request)
    }

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidation(exception: MethodArgumentNotValidException, request: HttpServletRequest): ProblemDetail {
        val detail = exception.bindingResult.fieldErrors.joinToString("; ") { it.message() }
        return problem(HttpStatus.BAD_REQUEST, detail, request)
    }

    private fun problem(status: HttpStatus, detail: String, request: HttpServletRequest): ProblemDetail {
        val problem = ProblemDetail.forStatusAndDetail(status, detail)
        problem.title = status.reasonPhrase
        problem.setProperty("path", request.requestURI)
        return problem
    }

    private fun FieldError.message(): String = "$field ${defaultMessage ?: "is invalid"}"
}
