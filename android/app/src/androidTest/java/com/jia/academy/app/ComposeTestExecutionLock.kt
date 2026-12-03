package com.jia.academy.app

import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.util.concurrent.locks.ReentrantLock

/**
 * Compose's instrumentation host is process-global. Serialize Compose UI test
 * lifecycles so parallel test-engine workers cannot replace one another's
 * semantics owner while assertions are running.
 */
internal object ComposeTestExecutionLock {
    private val lock = ReentrantLock(true)

    fun rule(): TestRule = object : TestRule {
        override fun apply(base: Statement, description: Description): Statement =
            object : Statement() {
                override fun evaluate() {
                    lock.lock()
                    try {
                        base.evaluate()
                    } finally {
                        lock.unlock()
                    }
                }
            }
    }
}
