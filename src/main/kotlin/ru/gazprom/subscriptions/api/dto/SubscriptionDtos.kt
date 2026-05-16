package ru.gazprom.subscriptions.api.dto

import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import ru.gazprom.subscriptions.domain.SubscriptionStatus
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class CreateSubscriptionRequest(
    @field:NotNull
    val userId: UUID?,

    @field:NotBlank
    @field:Size(max = 120)
    val serviceName: String?,

    @field:Size(max = 120)
    val tariffName: String?,

    @field:NotNull
    val startDate: LocalDate?,

    @field:NotNull
    val endDate: LocalDate?,

    @field:NotNull
    @field:DecimalMin(value = "0.01")
    val price: BigDecimal?,

    @field:NotBlank
    @field:Pattern(regexp = "[A-Z]{3}")
    val currency: String?,

    val status: SubscriptionStatus? = SubscriptionStatus.ACTIVE
)

data class UpdateSubscriptionStatusRequest(
    @field:NotNull
    val status: SubscriptionStatus?,

    @field:Size(max = 255)
    val reason: String?
)

data class RenewSubscriptionRequest(
    @field:NotNull
    val newEndDate: LocalDate?,

    @field:DecimalMin(value = "0.01")
    val price: BigDecimal?
)

data class SubscriptionResponse(
    val id: UUID,
    val userId: UUID,
    val serviceName: String,
    val tariffName: String?,
    val status: SubscriptionStatus,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val price: BigDecimal,
    val currency: String,
    val createdAt: Instant,
    val updatedAt: Instant
)

data class SubscriptionStatusHistoryResponse(
    val id: UUID,
    val subscriptionId: UUID,
    val oldStatus: SubscriptionStatus?,
    val newStatus: SubscriptionStatus,
    val reason: String?,
    val changedAt: Instant
)

data class SubscriptionStatsResponse(
    val active: Long,
    val paused: Long,
    val canceled: Long,
    val expired: Long,
    val total: Long
)
