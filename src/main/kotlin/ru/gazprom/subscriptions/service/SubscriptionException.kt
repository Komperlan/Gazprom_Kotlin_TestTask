package ru.gazprom.subscriptions.service

import java.util.UUID

class SubscriptionNotFoundException(id: UUID) : RuntimeException("Subscription $id was not found")

class InvalidSubscriptionException(message: String) : RuntimeException(message)
