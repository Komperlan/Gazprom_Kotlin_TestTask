package ru.gazprom.subscriptions.repository

import org.springframework.data.jpa.domain.Specification
import ru.gazprom.subscriptions.domain.Subscription
import ru.gazprom.subscriptions.domain.SubscriptionStatus
import java.time.LocalDate
import java.util.UUID

object SubscriptionSpecifications {
    fun byFilter(filter: SubscriptionFilter): Specification<Subscription> {
        return Specification.allOf(
            filter.userId?.let { userIdEquals(it) },
            filter.serviceName?.let { serviceNameEquals(it) },
            filter.status?.let { statusEquals(it) },
            filter.startDateFrom?.let { startDateGreaterThanOrEqualTo(it) },
            filter.startDateTo?.let { startDateLessThanOrEqualTo(it) },
            filter.endDateFrom?.let { endDateGreaterThanOrEqualTo(it) },
            filter.endDateTo?.let { endDateLessThanOrEqualTo(it) }
        )
    }

    private fun userIdEquals(userId: UUID) = Specification<Subscription> { root, _, builder ->
        builder.equal(root.get<UUID>("userId"), userId)
    }

    private fun serviceNameEquals(serviceName: String) = Specification<Subscription> { root, _, builder ->
        builder.equal(builder.lower(root.get("serviceName")), serviceName.lowercase())
    }

    private fun statusEquals(status: SubscriptionStatus) = Specification<Subscription> { root, _, builder ->
        builder.equal(root.get<SubscriptionStatus>("status"), status)
    }

    private fun startDateGreaterThanOrEqualTo(date: LocalDate) = Specification<Subscription> { root, _, builder ->
        builder.greaterThanOrEqualTo(root.get("startDate"), date)
    }

    private fun startDateLessThanOrEqualTo(date: LocalDate) = Specification<Subscription> { root, _, builder ->
        builder.lessThanOrEqualTo(root.get("startDate"), date)
    }

    private fun endDateGreaterThanOrEqualTo(date: LocalDate) = Specification<Subscription> { root, _, builder ->
        builder.greaterThanOrEqualTo(root.get("endDate"), date)
    }

    private fun endDateLessThanOrEqualTo(date: LocalDate) = Specification<Subscription> { root, _, builder ->
        builder.lessThanOrEqualTo(root.get("endDate"), date)
    }
}

data class SubscriptionFilter(
    val userId: UUID?,
    val serviceName: String?,
    val status: SubscriptionStatus?,
    val startDateFrom: LocalDate?,
    val startDateTo: LocalDate?,
    val endDateFrom: LocalDate?,
    val endDateTo: LocalDate?
)
