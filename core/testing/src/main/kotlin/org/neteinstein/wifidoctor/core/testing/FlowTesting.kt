package org.neteinstein.wifidoctor.core.testing

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

/**
 * Keeps [flow] collected for the rest of the test, eagerly, so `WhileSubscribed` state flows stay hot
 * and their `value` can be asserted directly.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun TestScope.collectInBackground(flow: Flow<*>): Job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
    flow.collect()
}
