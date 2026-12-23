package com.finitess.bankiness

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.testcontainers.grafana.LgtmStackContainer
import org.testcontainers.kafka.KafkaContainer
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    fun grafanaLgtmContainer(): LgtmStackContainer = grafanaLgtm

    @Bean
    @ServiceConnection
    fun postgresContainer(): PostgreSQLContainer = postgres

    @Bean
    @ServiceConnection
    fun kafkaContainer(): KafkaContainer = kafka

    private companion object {
        val grafanaLgtm = LgtmStackContainer(DockerImageName.parse("grafana/otel-lgtm:0.11.16"))
        val postgres = PostgreSQLContainer(DockerImageName.parse("postgres:17.6-alpine"))
        val kafka = KafkaContainer(DockerImageName.parse("apache/kafka:3.9.1"))
    }
}
