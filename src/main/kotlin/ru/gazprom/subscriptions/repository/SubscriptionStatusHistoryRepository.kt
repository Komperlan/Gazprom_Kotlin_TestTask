package ru.gazprom.subscriptions.repository

import org.springframework.data.jpa.repository.JpaRepository
import ru.gazprom.subscriptions.domain.SubscriptionStatusHistory
import java.util.UUID

interface SubscriptionStatusHistoryRepository : JpaRepository<SubscriptionStatusHistory, UUID> {
    fun findAllBySubscriptionIdOrderByChangedAtAsc(subscriptionId: UUID): List<SubscriptionStatusHistory>
}
