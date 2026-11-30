package com.zyke.message

import java.io.File

/** The text of the container and its wiring modules (`di/`, apart from the demo seeder): what the policy tests that pin wiring read. */
internal fun diWiring(): String =
    File("src/main/java/com/zyke/message/di").listFiles().orEmpty()
        .filter { it.extension == "kt" && it.name != "DemoSeeder.kt" }.sortedBy { it.name }.joinToString("\n") { it.readText() }
