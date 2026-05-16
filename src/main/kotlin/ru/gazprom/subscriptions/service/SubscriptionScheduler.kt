package ru.gazprom.subscriptions.service

import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import ru.gazprom.subscriptions.config.SubscriptionProperties

@Component
class SubscriptionScheduler(
    private val subscriptionService: SubscriptionService,
    private val properties: SubscriptionProperties
) {
    @Scheduled(cron = "\${app.subscriptions.expiration-cron}")
    fun updateExpiredSubscriptions() {
        subscriptionService.expireFinishedSubscriptions()
        subscriptionService.planUpcomingExpirationReminders(properties.reminderDaysBeforeEnd)
    }
}
