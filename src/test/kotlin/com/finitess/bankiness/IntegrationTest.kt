package com.finitess.bankiness

import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

@SpringBootTest(properties = ["spring.testcontainers.beans.startup=parallel"])
@Import(TestcontainersConfiguration::class)
annotation class IntegrationTest
