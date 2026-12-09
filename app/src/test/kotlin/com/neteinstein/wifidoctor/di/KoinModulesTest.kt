package com.neteinstein.wifidoctor.di

import android.app.Application
import android.content.Context
import androidx.lifecycle.SavedStateHandle
import org.junit.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.module
import org.koin.test.verify.verify

class KoinModulesTest {
    /** Fails when a constructor-injected dependency of any module has no definition. */
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun `dependency graph is complete`() {
        module { includes(appModules) }.verify(
            extraTypes = listOf(Context::class, Application::class, SavedStateHandle::class),
        )
    }
}
