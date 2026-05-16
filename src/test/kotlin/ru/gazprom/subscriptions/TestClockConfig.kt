package ru.gazprom.subscriptions

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@TestConfiguration
class TestClockConfig {
    @Bean
    @Primary
    fun testClock(): Clock = Clock.fixed(Instant.parse("2026-05-16T10:00:00Z"), ZoneOffset.UTC)
}
