package com.zyke.message

import com.zyke.message.testsupport.Sources

/** The text of the container and its wiring modules (`di/`, apart from the demo seeder): what the policy tests that pin wiring read. */
internal fun diWiring(): String = Sources.main("di").files.filter { it.name != "DemoSeeder.kt" }.joinToString("\n") { it.text }
