package ru.gazprom.subscriptions.api

import com.fasterxml.jackson.databind.ObjectMapper
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import ru.gazprom.subscriptions.TestClockConfig
import ru.gazprom.subscriptions.api.dto.CreateSubscriptionRequest
import ru.gazprom.subscriptions.api.dto.UpdateSubscriptionStatusRequest
import ru.gazprom.subscriptions.domain.SubscriptionStatus.ACTIVE
import ru.gazprom.subscriptions.domain.SubscriptionStatus.PAUSED
import ru.gazprom.subscriptions.repository.SubscriptionNotificationRepository
import ru.gazprom.subscriptions.repository.SubscriptionRepository
import ru.gazprom.subscriptions.repository.SubscriptionStatusHistoryRepository
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

@SpringBootTest(properties = ["spring.datasource.url=jdbc:h2:mem:subscriptions-controller-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH"])
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestClockConfig::class)
class SubscriptionControllerTest @Autowired constructor(
    private val mockMvc: MockMvc,
    private val objectMapper: ObjectMapper,
    private val subscriptionRepository: SubscriptionRepository,
    private val historyRepository: SubscriptionStatusHistoryRepository,
    private val notificationRepository: SubscriptionNotificationRepository
) {
    private val userId = UUID.fromString("00000000-0000-0000-0000-000000000002")

    @BeforeEach
    fun setUp() {
        notificationRepository.deleteAll()
        historyRepository.deleteAll()
        subscriptionRepository.deleteAll()
    }

    @Test
    fun `creates gets filters and exports subscription`() {
        val id = createSubscription()

        mockMvc.perform(get("/api/v1/subscriptions/{id}", id))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.id").value(id.toString()))
            .andExpect(jsonPath("$.status").value("ACTIVE"))

        mockMvc.perform(
            get("/api/v1/subscriptions")
                .param("userId", userId.toString())
                .param("serviceName", "CloudStorage")
                .param("status", "ACTIVE")
                .param("size", "5")
                .param("sort", "endDate,desc")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.content[0].id").value(id.toString()))
            .andExpect(jsonPath("$.totalElements").value(1))

        mockMvc.perform(get("/api/v1/subscriptions/export.csv").param("userId", userId.toString()))
            .andExpect(status().isOk)
            .andExpect(header().string("Content-Disposition", containsString("subscriptions.csv")))
            .andExpect(content().string(containsString("CloudStorage")))
    }

    @Test
    fun `changes status and returns history`() {
        val id = createSubscription()

        mockMvc.perform(
            patch("/api/v1/subscriptions/{id}/status", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(UpdateSubscriptionStatusRequest(PAUSED, "user request")))
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("PAUSED"))

        mockMvc.perform(get("/api/v1/subscriptions/{id}/history", id))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].newStatus").value("ACTIVE"))
            .andExpect(jsonPath("$[1].newStatus").value("PAUSED"))
    }

    @Test
    fun `returns bad request for invalid subscription`() {
        val request = CreateSubscriptionRequest(
            userId = userId,
            serviceName = "CloudStorage",
            tariffName = "Basic",
            startDate = LocalDate.parse("2026-07-01"),
            endDate = LocalDate.parse("2026-06-01"),
            price = BigDecimal("99.00"),
            currency = "RUB",
            status = ACTIVE
        )

        mockMvc.perform(
            post("/api/v1/subscriptions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
        )
            .andExpect(status().isBadRequest)
    }

    private fun createSubscription(): UUID {
        val request = CreateSubscriptionRequest(
            userId = userId,
            serviceName = "CloudStorage",
            tariffName = "Basic",
            startDate = LocalDate.parse("2026-05-16"),
            endDate = LocalDate.parse("2026-06-16"),
            price = BigDecimal("99.00"),
            currency = "RUB",
            status = ACTIVE
        )

        val response = mockMvc.perform(
            post("/api/v1/subscriptions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.serviceName").value("CloudStorage"))
            .andReturn()
            .response
            .contentAsString

        return UUID.fromString(objectMapper.readTree(response).get("id").asText())
    }
}
