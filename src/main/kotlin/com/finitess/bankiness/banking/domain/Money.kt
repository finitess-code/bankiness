package com.finitess.bankiness.banking.domain

import org.jmolecules.ddd.annotation.ValueObject

@ValueObject
data class Money(val minor: Long) : Comparable<Money> {

    init {
        require(minor >= 0) { "Money cannot be negative" }
    }

    override fun compareTo(other: Money): Int = minor.compareTo(other.minor)

    override fun toString(): String = minor.toString()

    companion object {
        val ZERO = Money(0)
    }
}
