package com.mapgie.kitchensync.decisions

import org.junit.AssumptionViolatedException
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Marks a test that protects a choice the app's owner made about how a feature works.
 * [what] is that choice in plain words. Ask the owner before changing the behaviour or the test.
 *
 * The test class also needs `@get:Rule val decisions = ProtectsDecisions()`, which puts [what]
 * at the top of the failure.
 */
@Target(AnnotationTarget.FUNCTION)
annotation class Decision(val what: String)

/** Makes a failing [Decision] test say which decision it protects. */
class ProtectsDecisions : TestRule {
    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            try {
                base.evaluate()
            } catch (e: AssumptionViolatedException) {
                throw e
            } catch (e: Throwable) {
                val decision = description.getAnnotation(Decision::class.java) ?: throw e
                throw AssertionError(
                    "This breaks a decision the app's owner made: \"${decision.what}\" " +
                        "Ask them before changing how this works, or this test.\n${e.message ?: e}",
                    e,
                )
            }
        }
    }
}
