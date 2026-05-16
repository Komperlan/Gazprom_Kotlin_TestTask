package ru.gazprom.subscriptions.domain

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "subscription_status_history")
class SubscriptionStatusHistory(
    @Id
    val id: UUID = UUID.randomUUID(),

    @Column(name = "subscription_id", nullable = false)
    val subscriptionId: UUID,

    @Enumerated(EnumType.STRING)
    @Column(name = "old_status")
    val oldStatus: SubscriptionStatus?,

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false)
    val newStatus: SubscriptionStatus,

    @Column
    val reason: String?,

    @Column(name = "changed_at", nullable = false)
    val changedAt: Instant = Instant.now()
)
