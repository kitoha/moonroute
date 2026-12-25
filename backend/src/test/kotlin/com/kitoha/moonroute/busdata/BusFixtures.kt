package com.kitoha.moonroute.busdata

fun busFixture(name: String): String =
    checkNotNull(object {}.javaClass.getResource("/busdata/$name.json")) { "$name fixture is missing" }.readText()
