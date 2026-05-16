package ru.gazprom.subscriptions.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import ru.gazprom.subscriptions.domain.Subscription
import ru.gazprom.subscriptions.domain.SubscriptionStatus
import java.time.LocalDate
import java.util.UUID

interface SubscriptionRepository : JpaRepository<Subscription, UUID>, JpaSpecificationExecutor<Subscription> {
    fun findAllByStatusInAndEndDateBefore(statuses: Collection<SubscriptionStatus>, endDate: LocalDate): List<Subscription>

    fun findAllByUserIdAndStatus(userId: UUID, status: SubscriptionStatus): List<Subscription>

    @Query(
        """
        select s.status as status, count(s.id) as count
        from Subscription s
        group by s.status
        """
    )
    fun countByStatuses(): List<SubscriptionStatusCount>

    @Query(
        """
        select s
        from Subscription s
        where s.status = :status
          and s.endDate between :from and :to
        """
    )
    fun findEndingBetween(
        @Param("status") status: SubscriptionStatus,
        @Param("from") from: LocalDate,
        @Param("to") to: LocalDate
    ): List<Subscription>
}

interface SubscriptionStatusCount {
    val status: SubscriptionStatus
    val count: Long
}
