package core.ui.testing

import org.junit.rules.ExternalResource
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.Module

/** Starts Koin with [modules] before each test and stops it after. */
class KoinRule(private val modules: List<Module>) : ExternalResource() {
    override fun before() {
        startKoin { modules(modules) }
    }

    override fun after() {
        stopKoin()
    }
}
