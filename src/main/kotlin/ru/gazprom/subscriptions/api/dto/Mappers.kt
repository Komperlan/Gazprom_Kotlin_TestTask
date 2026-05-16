package ru.gazprom.subscriptions.api.dto

import ru.gazprom.subscriptions.domain.Subscription
import ru.gazprom.subscriptions.domain.SubscriptionStatusHistory

fun Subscription.toResponse() = SubscriptionResponse(
    id = id,
    userId = userId,
    serviceName = serviceName,
    tariffName = tariffName,
    status = status,
    startDate = startDate,
    endDate = endDate,
    price = price,
    currency = currency,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun SubscriptionStatusHistory.toResponse() = SubscriptionStatusHistoryResponse(
    id = id,
    subscriptionId = subscriptionId,
    oldStatus = oldStatus,
    newStatus = newStatus,
    reason = reason,
    changedAt = changedAt
)
