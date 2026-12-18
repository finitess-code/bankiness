package com.finitess.bankiness

import org.springframework.boot.fromApplication
import org.springframework.boot.with


fun main(args: Array<String>) {
	fromApplication<BankinessApplication>().with(TestcontainersConfiguration::class).run(*args)
}
