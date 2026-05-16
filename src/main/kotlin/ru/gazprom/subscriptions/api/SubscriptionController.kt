package ru.gazprom.subscriptions.api

import jakarta.validation.Valid
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import ru.gazprom.subscriptions.api.dto.CreateSubscriptionRequest
import ru.gazprom.subscriptions.api.dto.RenewSubscriptionRequest
import ru.gazprom.subscriptions.api.dto.SubscriptionResponse
import ru.gazprom.subscriptions.api.dto.SubscriptionStatsResponse
import ru.gazprom.subscriptions.api.dto.SubscriptionStatusHistoryResponse
import ru.gazprom.subscriptions.api.dto.UpdateSubscriptionStatusRequest
import ru.gazprom.subscriptions.api.dto.toResponse
import ru.gazprom.subscriptions.domain.SubscriptionStatus
import ru.gazprom.subscriptions.repository.SubscriptionFilter
import ru.gazprom.subscriptions.service.SubscriptionService
import java.net.URI
import java.time.LocalDate
import java.util.UUID

@RestController
@RequestMapping("/api/v1/subscriptions")
class SubscriptionController(
    private val subscriptionService: SubscriptionService
) {
    @PostMapping
    fun create(@Valid @RequestBody request: CreateSubscriptionRequest): ResponseEntity<SubscriptionResponse> {
        val created = subscriptionService.create(request)
        return ResponseEntity.created(URI.create("/api/v1/subscriptions/${created.id}"))
            .body(created.toResponse())
    }

    @PatchMapping("/{id}/status")
    fun changeStatus(
        @PathVariable id: UUID,
        @Valid @RequestBody request: UpdateSubscriptionStatusRequest
    ): SubscriptionResponse {
        return subscriptionService.changeStatus(id, request).toResponse()
    }

    @PatchMapping("/{id}/pause")
    fun pause(@PathVariable id: UUID): SubscriptionResponse {
        return subscriptionService.pause(id).toResponse()
    }

    @PatchMapping("/{id}/cancel")
    fun cancel(@PathVariable id: UUID): SubscriptionResponse {
        return subscriptionService.cancel(id).toResponse()
    }

    @PatchMapping("/{id}/renew")
    fun renew(
        @PathVariable id: UUID,
        @Valid @RequestBody request: RenewSubscriptionRequest
    ): SubscriptionResponse {
        return subscriptionService.renew(id, request).toResponse()
    }

    @GetMapping("/{id}")
    fun getById(@PathVariable id: UUID): SubscriptionResponse {
        return subscriptionService.get(id).toResponse()
    }

    @GetMapping
    fun list(
        @RequestParam(required = false) userId: UUID?,
        @RequestParam(required = false) serviceName: String?,
        @RequestParam(required = false) status: SubscriptionStatus?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) startDateFrom: LocalDate?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) startDateTo: LocalDate?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) endDateFrom: LocalDate?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) endDateTo: LocalDate?,
        @PageableDefault(size = 20, sort = ["createdAt"]) pageable: Pageable
    ): Page<SubscriptionResponse> {
        val filter = SubscriptionFilter(userId, serviceName, status, startDateFrom, startDateTo, endDateFrom, endDateTo)
        return subscriptionService.list(filter, pageable).map { it.toResponse() }
    }

    @GetMapping("/users/{userId}/active")
    fun getActiveByUser(@PathVariable userId: UUID): List<SubscriptionResponse> {
        return subscriptionService.getActiveByUser(userId).map { it.toResponse() }
    }

    @GetMapping("/{id}/history")
    fun getHistory(@PathVariable id: UUID): List<SubscriptionStatusHistoryResponse> {
        return subscriptionService.getHistory(id).map { it.toResponse() }
    }

    @GetMapping("/stats")
    fun getStats(): SubscriptionStatsResponse = subscriptionService.getStats()

    @GetMapping("/export.csv", produces = ["text/csv"])
    fun exportCsv(
        @RequestParam(required = false) userId: UUID?,
        @RequestParam(required = false) serviceName: String?,
        @RequestParam(required = false) status: SubscriptionStatus?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) startDateFrom: LocalDate?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) startDateTo: LocalDate?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) endDateFrom: LocalDate?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) endDateTo: LocalDate?
    ): ResponseEntity<String> {
        val filter = SubscriptionFilter(userId, serviceName, status, startDateFrom, startDateTo, endDateFrom, endDateTo)
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType("text/csv"))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=subscriptions.csv")
            .body(subscriptionService.exportCsv(filter))
    }
}
