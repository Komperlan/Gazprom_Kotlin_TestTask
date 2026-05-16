package ru.gazprom.subscriptions.service

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.gazprom.subscriptions.api.dto.CreateSubscriptionRequest
import ru.gazprom.subscriptions.api.dto.RenewSubscriptionRequest
import ru.gazprom.subscriptions.api.dto.SubscriptionStatsResponse
import ru.gazprom.subscriptions.api.dto.UpdateSubscriptionStatusRequest
import ru.gazprom.subscriptions.config.SubscriptionProperties
import ru.gazprom.subscriptions.domain.NotificationType
import ru.gazprom.subscriptions.domain.Subscription
import ru.gazprom.subscriptions.domain.SubscriptionNotification
import ru.gazprom.subscriptions.domain.SubscriptionStatus
import ru.gazprom.subscriptions.domain.SubscriptionStatus.ACTIVE
import ru.gazprom.subscriptions.domain.SubscriptionStatus.CANCELED
import ru.gazprom.subscriptions.domain.SubscriptionStatus.EXPIRED
import ru.gazprom.subscriptions.domain.SubscriptionStatus.PAUSED
import ru.gazprom.subscriptions.domain.SubscriptionStatusHistory
import ru.gazprom.subscriptions.repository.SubscriptionFilter
import ru.gazprom.subscriptions.repository.SubscriptionNotificationRepository
import ru.gazprom.subscriptions.repository.SubscriptionRepository
import ru.gazprom.subscriptions.repository.SubscriptionSpecifications
import ru.gazprom.subscriptions.repository.SubscriptionStatusHistoryRepository
import java.io.StringWriter
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@Service
class SubscriptionService(
    private val subscriptionRepository: SubscriptionRepository,
    private val historyRepository: SubscriptionStatusHistoryRepository,
    private val notificationRepository: SubscriptionNotificationRepository,
    private val properties: SubscriptionProperties,
    private val clock: Clock
) {
    private val statusesThatCanExpire = setOf(ACTIVE, PAUSED)

    @Transactional
    fun create(request: CreateSubscriptionRequest): Subscription {
        val status = request.status ?: ACTIVE
        val startDate = requireNotNull(request.startDate)
        val endDate = requireNotNull(request.endDate)

        validateDates(startDate, endDate)
        if (status == CANCELED) {
            throw InvalidSubscriptionException("Subscription cannot be created as canceled")
        }
        if (status == EXPIRED && !endDate.isBefore(today())) {
            throw InvalidSubscriptionException("Only a subscription with a past end date can be created as expired")
        }
        if (status == ACTIVE && endDate.isBefore(today())) {
            throw InvalidSubscriptionException("Expired subscription cannot be activated without renewal")
        }

        val subscription = Subscription(
            userId = requireNotNull(request.userId),
            serviceName = requireNotNull(request.serviceName).trim(),
            tariffName = request.tariffName?.trim()?.takeIf { it.isNotBlank() },
            status = status,
            startDate = startDate,
            endDate = endDate,
            price = requireNotNull(request.price),
            currency = requireNotNull(request.currency),
            createdAt = now(),
            updatedAt = now()
        )

        validateMoney(subscription)
        val saved = subscriptionRepository.save(subscription)
        historyRepository.save(
            SubscriptionStatusHistory(
                subscriptionId = saved.id,
                oldStatus = null,
                newStatus = saved.status,
                reason = "Subscription created",
                changedAt = now()
            )
        )
        planExpirationReminder(saved)
        return saved
    }

    @Transactional(readOnly = true)
    fun get(id: UUID): Subscription = subscriptionRepository.findById(id)
        .orElseThrow { SubscriptionNotFoundException(id) }

    @Transactional(readOnly = true)
    fun list(filter: SubscriptionFilter, pageable: Pageable): Page<Subscription> {
        validateFilterDates(filter)
        return subscriptionRepository.findAll(SubscriptionSpecifications.byFilter(filter), pageable)
    }

    @Transactional
    fun changeStatus(id: UUID, request: UpdateSubscriptionStatusRequest): Subscription {
        return changeStatus(id, requireNotNull(request.status), request.reason)
    }

    @Transactional
    fun pause(id: UUID): Subscription = changeStatus(id, PAUSED, "Subscription paused")

    @Transactional
    fun cancel(id: UUID): Subscription = changeStatus(id, CANCELED, "Subscription canceled")

    @Transactional
    fun renew(id: UUID, request: RenewSubscriptionRequest): Subscription {
        val subscription = get(id)
        val newEndDate = requireNotNull(request.newEndDate)

        if (subscription.status == CANCELED) {
            throw InvalidSubscriptionException("Canceled subscription cannot be renewed")
        }
        if (!newEndDate.isAfter(subscription.endDate)) {
            throw InvalidSubscriptionException("New end date must be after current end date")
        }
        if (newEndDate.isBefore(today())) {
            throw InvalidSubscriptionException("New end date must not be in the past")
        }
        validateDates(subscription.startDate, newEndDate)

        subscription.endDate = newEndDate
        request.price?.let { subscription.price = it }
        validateMoney(subscription)
        val oldStatus = subscription.status
        subscription.status = ACTIVE
        subscription.updatedAt = now()
        val saved = subscriptionRepository.save(subscription)

        if (oldStatus != ACTIVE) {
            historyRepository.save(
                SubscriptionStatusHistory(
                    subscriptionId = saved.id,
                    oldStatus = oldStatus,
                    newStatus = ACTIVE,
                    reason = "Subscription renewed",
                    changedAt = now()
                )
            )
        }
        planExpirationReminder(saved)
        return saved
    }

    @Transactional(readOnly = true)
    fun getActiveByUser(userId: UUID): List<Subscription> {
        return subscriptionRepository.findAllByUserIdAndStatus(userId, ACTIVE)
            .filter { !it.endDate.isBefore(today()) }
    }

    @Transactional(readOnly = true)
    fun getHistory(subscriptionId: UUID): List<SubscriptionStatusHistory> {
        if (!subscriptionRepository.existsById(subscriptionId)) {
            throw SubscriptionNotFoundException(subscriptionId)
        }
        return historyRepository.findAllBySubscriptionIdOrderByChangedAtAsc(subscriptionId)
    }

    @Transactional(readOnly = true)
    fun getStats(): SubscriptionStatsResponse {
        val counts = subscriptionRepository.countByStatuses().associate { it.status to it.count }
        val active = counts[ACTIVE] ?: 0
        val paused = counts[PAUSED] ?: 0
        val canceled = counts[CANCELED] ?: 0
        val expired = counts[EXPIRED] ?: 0
        return SubscriptionStatsResponse(
            active = active,
            paused = paused,
            canceled = canceled,
            expired = expired,
            total = active + paused + canceled + expired
        )
    }

    @Transactional(readOnly = true)
    fun exportCsv(filter: SubscriptionFilter): String {
        validateFilterDates(filter)
        val subscriptions = subscriptionRepository.findAll(SubscriptionSpecifications.byFilter(filter))
        val writer = StringWriter()
        writer.appendLine("id,userId,serviceName,tariffName,status,startDate,endDate,price,currency,createdAt,updatedAt")
        subscriptions.forEach { subscription ->
            writer.appendLine(
                listOf(
                    subscription.id,
                    subscription.userId,
                    subscription.serviceName,
                    subscription.tariffName.orEmpty(),
                    subscription.status,
                    subscription.startDate,
                    subscription.endDate,
                    subscription.price,
                    subscription.currency,
                    subscription.createdAt,
                    subscription.updatedAt
                ).joinToString(",") { csvCell(it.toString()) }
            )
        }
        return writer.toString()
    }

    @Transactional
    fun expireFinishedSubscriptions(): Int {
        val expired = subscriptionRepository.findAllByStatusInAndEndDateBefore(statusesThatCanExpire, today())
        expired.forEach { subscription ->
            val oldStatus = subscription.status
            subscription.status = EXPIRED
            subscription.updatedAt = now()
            historyRepository.save(
                SubscriptionStatusHistory(
                    subscriptionId = subscription.id,
                    oldStatus = oldStatus,
                    newStatus = EXPIRED,
                    reason = "Subscription expired automatically",
                    changedAt = now()
                )
            )
        }
        subscriptionRepository.saveAll(expired)
        return expired.size
    }

    @Transactional
    fun planUpcomingExpirationReminders(daysBeforeEnd: Long): Int {
        if (daysBeforeEnd < 0) {
            throw InvalidSubscriptionException("Reminder period must not be negative")
        }
        val from = today()
        val to = from.plusDays(daysBeforeEnd)
        val subscriptions = subscriptionRepository.findEndingBetween(ACTIVE, from, to)
        var planned = 0

        subscriptions.forEach { subscription ->
            val scheduledFor = subscription.endDate.minusDays(daysBeforeEnd).coerceAtLeast(today())
            if (!notificationRepository.existsBySubscriptionIdAndTypeAndScheduledFor(
                    subscription.id,
                    NotificationType.EXPIRATION_REMINDER,
                    scheduledFor
                )
            ) {
                notificationRepository.save(
                    SubscriptionNotification(
                        subscriptionId = subscription.id,
                        type = NotificationType.EXPIRATION_REMINDER,
                        scheduledFor = scheduledFor,
                        createdAt = now()
                    )
                )
                planned++
            }
        }

        return planned
    }

    private fun changeStatus(id: UUID, newStatus: SubscriptionStatus, reason: String?): Subscription {
        val subscription = get(id)
        if (subscription.status == newStatus) {
            return subscription
        }

        validateTransition(subscription, newStatus)

        val oldStatus = subscription.status
        subscription.status = newStatus
        subscription.updatedAt = now()
        val saved = subscriptionRepository.save(subscription)

        historyRepository.save(
            SubscriptionStatusHistory(
                subscriptionId = saved.id,
                oldStatus = oldStatus,
                newStatus = newStatus,
                reason = reason,
                changedAt = now()
            )
        )

        return saved
    }

    private fun validateTransition(subscription: Subscription, newStatus: SubscriptionStatus) {
        val current = subscription.status
        if (current == CANCELED) {
            throw InvalidSubscriptionException("Canceled subscription cannot change status")
        }
        if (current == EXPIRED && newStatus != EXPIRED) {
            throw InvalidSubscriptionException("Expired subscription cannot be activated without renewal")
        }
        if (newStatus == ACTIVE && subscription.endDate.isBefore(today())) {
            throw InvalidSubscriptionException("Expired subscription cannot be activated without renewal")
        }
        if (current == PAUSED && newStatus == EXPIRED && !subscription.endDate.isBefore(today())) {
            throw InvalidSubscriptionException("Only finished subscription can become EXPIRED")
        }
        if (current == ACTIVE && newStatus == EXPIRED && !subscription.endDate.isBefore(today())) {
            throw InvalidSubscriptionException("Only finished subscription can become EXPIRED")
        }
    }

    private fun validateDates(startDate: LocalDate, endDate: LocalDate) {
        if (endDate.isBefore(startDate)) {
            throw InvalidSubscriptionException("End date must not be before start date")
        }
    }

    private fun validateFilterDates(filter: SubscriptionFilter) {
        if (filter.startDateFrom != null && filter.startDateTo != null && filter.startDateTo.isBefore(filter.startDateFrom)) {
            throw InvalidSubscriptionException("startDateTo must not be before startDateFrom")
        }
        if (filter.endDateFrom != null && filter.endDateTo != null && filter.endDateTo.isBefore(filter.endDateFrom)) {
            throw InvalidSubscriptionException("endDateTo must not be before endDateFrom")
        }
    }

    private fun validateMoney(subscription: Subscription) {
        if (subscription.price.signum() <= 0) {
            throw InvalidSubscriptionException("Price must be positive")
        }
        if (!Regex("[A-Z]{3}").matches(subscription.currency)) {
            throw InvalidSubscriptionException("Currency must be a three-letter uppercase code")
        }
    }

    private fun planExpirationReminder(subscription: Subscription) {
        if (subscription.status != ACTIVE || subscription.endDate.isBefore(today())) {
            return
        }
        val scheduledFor = subscription.endDate.minusDays(properties.reminderDaysBeforeEnd).coerceAtLeast(today())
        if (!notificationRepository.existsBySubscriptionIdAndTypeAndScheduledFor(
                subscription.id,
                NotificationType.EXPIRATION_REMINDER,
                scheduledFor
            )
        ) {
            notificationRepository.save(
                SubscriptionNotification(
                    subscriptionId = subscription.id,
                    type = NotificationType.EXPIRATION_REMINDER,
                    scheduledFor = scheduledFor,
                    createdAt = now()
                )
            )
        }
    }

    private fun csvCell(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun today(): LocalDate = LocalDate.now(clock)

    private fun now(): Instant = Instant.now(clock)
}
