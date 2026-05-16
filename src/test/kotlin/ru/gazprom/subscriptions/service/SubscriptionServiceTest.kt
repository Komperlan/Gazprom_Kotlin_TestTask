package ru.gazprom.subscriptions.service

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.data.domain.PageRequest
import org.springframework.test.context.ActiveProfiles
import ru.gazprom.subscriptions.TestClockConfig
import ru.gazprom.subscriptions.api.dto.CreateSubscriptionRequest
import ru.gazprom.subscriptions.api.dto.RenewSubscriptionRequest
import ru.gazprom.subscriptions.api.dto.UpdateSubscriptionStatusRequest
import ru.gazprom.subscriptions.domain.Subscription
import ru.gazprom.subscriptions.domain.SubscriptionStatus.ACTIVE
import ru.gazprom.subscriptions.domain.SubscriptionStatus.CANCELED
import ru.gazprom.subscriptions.domain.SubscriptionStatus.EXPIRED
import ru.gazprom.subscriptions.domain.SubscriptionStatus.PAUSED
import ru.gazprom.subscriptions.repository.SubscriptionFilter
import ru.gazprom.subscriptions.repository.SubscriptionNotificationRepository
import ru.gazprom.subscriptions.repository.SubscriptionRepository
import ru.gazprom.subscriptions.repository.SubscriptionStatusHistoryRepository
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

@SpringBootTest(properties = ["spring.datasource.url=jdbc:h2:mem:subscriptions-service-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH"])
@ActiveProfiles("test")
@Import(TestClockConfig::class)
class SubscriptionServiceTest @Autowired constructor(
    private val subscriptionService: SubscriptionService,
    private val subscriptionRepository: SubscriptionRepository,
    private val historyRepository: SubscriptionStatusHistoryRepository,
    private val notificationRepository: SubscriptionNotificationRepository
) {
    private val userId = UUID.fromString("00000000-0000-0000-0000-000000000001")

    @BeforeEach
    fun setUp() {
        notificationRepository.deleteAll()
        historyRepository.deleteAll()
        subscriptionRepository.deleteAll()
    }

    @Test
    fun `creates active subscription with history and reminder`() {
        val subscription = subscriptionService.create(request())

        assertThat(subscription.id).isNotNull()
        assertThat(subscription.status).isEqualTo(ACTIVE)
        assertThat(historyRepository.findAllBySubscriptionIdOrderByChangedAtAsc(subscription.id))
            .hasSize(1)
        assertThat(notificationRepository.findAll()).hasSize(1)
    }

    @Test
    fun `pauses and cancels subscription`() {
        val subscription = subscriptionService.create(request())

        val paused = subscriptionService.pause(subscription.id)
        val canceled = subscriptionService.cancel(subscription.id)

        assertThat(paused.status).isEqualTo(PAUSED)
        assertThat(canceled.status).isEqualTo(CANCELED)
        assertThat(historyRepository.findAllBySubscriptionIdOrderByChangedAtAsc(subscription.id))
            .extracting("newStatus")
            .containsExactly(ACTIVE, PAUSED, CANCELED)
    }

    @Test
    fun `keeps same terminal status without extra history`() {
        val subscription = subscriptionService.create(request())
        subscriptionService.cancel(subscription.id)

        val canceledAgain = subscriptionService.changeStatus(
            subscription.id,
            UpdateSubscriptionStatusRequest(CANCELED, "duplicate request")
        )

        assertThat(canceledAgain.status).isEqualTo(CANCELED)
        assertThat(historyRepository.findAllBySubscriptionIdOrderByChangedAtAsc(subscription.id))
            .extracting("newStatus")
            .containsExactly(ACTIVE, CANCELED)
    }

    @Test
    fun `does not activate expired subscription without renewal`() {
        val subscription = subscriptionService.create(
            request(
                status = EXPIRED,
                startDate = LocalDate.parse("2026-01-01"),
                endDate = LocalDate.parse("2026-01-31")
            )
        )

        assertThatThrownBy {
            subscriptionService.changeStatus(
                subscription.id,
                UpdateSubscriptionStatusRequest(ACTIVE, "try activate")
            )
        }.isInstanceOf(InvalidSubscriptionException::class.java)
    }

    @Test
    fun `renews expired subscription and activates it`() {
        val subscription = subscriptionService.create(
            request(
                status = EXPIRED,
                startDate = LocalDate.parse("2026-01-01"),
                endDate = LocalDate.parse("2026-01-31")
            )
        )

        val renewed = subscriptionService.renew(
            subscription.id,
            RenewSubscriptionRequest(LocalDate.parse("2026-07-31"), BigDecimal("299.00"))
        )

        assertThat(renewed.status).isEqualTo(ACTIVE)
        assertThat(renewed.endDate).isEqualTo(LocalDate.parse("2026-07-31"))
        assertThat(renewed.price).isEqualByComparingTo("299.00")
    }

    @Test
    fun `does not renew canceled subscription`() {
        val subscription = subscriptionService.create(request())
        subscriptionService.cancel(subscription.id)

        assertThatThrownBy {
            subscriptionService.renew(
                subscription.id,
                RenewSubscriptionRequest(LocalDate.parse("2026-07-31"), BigDecimal("299.00"))
            )
        }.isInstanceOf(InvalidSubscriptionException::class.java)
    }

    @Test
    fun `filters subscriptions by user service status and date range`() {
        subscriptionService.create(request(serviceName = "MusicBox"))
        subscriptionService.create(request(userId = UUID.randomUUID(), serviceName = "VideoBox"))

        val result = subscriptionService.list(
            SubscriptionFilter(
                userId = userId,
                serviceName = "musicbox",
                status = ACTIVE,
                startDateFrom = LocalDate.parse("2026-05-01"),
                startDateTo = LocalDate.parse("2026-05-31"),
                endDateFrom = LocalDate.parse("2026-06-01"),
                endDateTo = LocalDate.parse("2026-12-31")
            ),
            PageRequest.of(0, 10)
        )

        assertThat(result.totalElements).isEqualTo(1)
        assertThat(result.content.first().serviceName).isEqualTo("MusicBox")
    }

    @Test
    fun `expires finished active subscriptions`() {
        val subscription = subscriptionRepository.save(
            Subscription(
                userId = userId,
                serviceName = "MusicBox",
                tariffName = "Premium",
                status = ACTIVE,
                startDate = LocalDate.parse("2026-01-01"),
                endDate = LocalDate.parse("2026-05-15"),
                price = BigDecimal("199.00"),
                currency = "RUB"
            )
        )

        val count = subscriptionService.expireFinishedSubscriptions()

        assertThat(count).isEqualTo(1)
        assertThat(subscriptionService.get(subscription.id).status).isEqualTo(EXPIRED)
    }

    @Test
    fun `expires finished paused subscriptions`() {
        val subscription = subscriptionRepository.save(
            Subscription(
                userId = userId,
                serviceName = "MusicBox",
                tariffName = "Premium",
                status = PAUSED,
                startDate = LocalDate.parse("2026-01-01"),
                endDate = LocalDate.parse("2026-05-15"),
                price = BigDecimal("199.00"),
                currency = "RUB"
            )
        )

        val count = subscriptionService.expireFinishedSubscriptions()

        assertThat(count).isEqualTo(1)
        assertThat(subscriptionService.get(subscription.id).status).isEqualTo(EXPIRED)
    }

    @Test
    fun `validates dates and price`() {
        assertThatThrownBy {
            subscriptionService.create(
                request(
                    startDate = LocalDate.parse("2026-07-01"),
                    endDate = LocalDate.parse("2026-06-01")
                )
            )
        }.isInstanceOf(InvalidSubscriptionException::class.java)

        assertThatThrownBy {
            subscriptionService.create(request(price = BigDecimal.ZERO))
        }.isInstanceOf(InvalidSubscriptionException::class.java)
    }

    private fun request(
        userId: UUID = this.userId,
        serviceName: String = "MusicBox",
        status: ru.gazprom.subscriptions.domain.SubscriptionStatus = ACTIVE,
        startDate: LocalDate = LocalDate.parse("2026-05-16"),
        endDate: LocalDate = LocalDate.parse("2026-06-16"),
        price: BigDecimal = BigDecimal("199.00")
    ) = CreateSubscriptionRequest(
        userId = userId,
        serviceName = serviceName,
        tariffName = "Premium",
        startDate = startDate,
        endDate = endDate,
        price = price,
        currency = "RUB",
        status = status
    )
}
