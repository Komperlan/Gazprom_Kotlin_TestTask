package ru.gazprom.subscriptions.repository

import org.springframework.data.jpa.repository.JpaRepository
import ru.gazprom.subscriptions.domain.NotificationType
import ru.gazprom.subscriptions.domain.SubscriptionNotification
import java.time.LocalDate
import java.util.UUID

interface SubscriptionNotificationRepository : JpaRepository<SubscriptionNotification, UUID> {
    fun existsBySubscriptionIdAndTypeAndScheduledFor(
        subscriptionId: UUID,
        type: NotificationType,
        scheduledFor: LocalDate
    ): Boolean
}
