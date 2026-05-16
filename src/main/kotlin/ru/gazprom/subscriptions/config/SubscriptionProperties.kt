package ru.gazprom.subscriptions.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.subscriptions")
data class SubscriptionProperties(
    val reminderDaysBeforeEnd: Long = 3
)
