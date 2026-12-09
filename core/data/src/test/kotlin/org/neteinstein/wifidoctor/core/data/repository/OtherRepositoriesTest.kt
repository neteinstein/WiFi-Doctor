package org.neteinstein.wifidoctor.core.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cash.turbine.test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.neteinstein.wifidoctor.core.data.mapper.ConnectionInfoMapper
import org.neteinstein.wifidoctor.core.data.source.RawConnectionInfo
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.ThemeMode
import org.neteinstein.wifidoctor.core.model.UserPreferences

class OtherRepositoriesTest {
    @get:Rule
    val temporaryFolder: TemporaryFolder = TemporaryFolder.builder().assureDeletion().build()

    @Test
    fun `connection repository maps connection updates`() = runTest {
        val dataSource = FakeConnectionDataSource()
        val repository = DefaultConnectionRepository(dataSource, ConnectionInfoMapper(), backgroundScope)

        repository.connectedNetwork.test {
            assertNull(awaitItem())
            dataSource.connectionInfo.value = RawConnectionInfo("\"Home\"", "aa:bb:cc:dd:ee:ff", 2437, -50, 300, 6)
            assertEquals(6, awaitItem()?.channel)
            dataSource.connectionInfo.value = null
            assertNull(awaitItem())
        }
    }

    @Test
    fun `preferences repository persists every setting`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(temporaryFolder.root, "prefs.preferences_pb")
        }
        val repository = DataStoreUserPreferencesRepository(dataStore)

        assertEquals(UserPreferences(), repository.preferences.first())

        repository.setThemeMode(ThemeMode.DARK)
        repository.setDynamicColor(true)
        repository.setAutoScan(false)
        repository.setPingPaused(true)

        assertEquals(
            UserPreferences(themeMode = ThemeMode.DARK, useDynamicColor = true, autoScanEnabled = false, pingPaused = true),
            repository.preferences.first(),
        )
    }

    @Test
    fun `owned networks repository stores SSIDs and hidden BSSIDs`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(temporaryFolder.root, "owned.preferences_pb")
        }
        val repository = DataStoreOwnedNetworksRepository(dataStore)

        repository.ownedNetworks.test {
            assertEquals(emptySet(), awaitItem().keys)
            repository.setOwned(NetworkKey.Ssid("Home"), owned = true)
            assertEquals(setOf(NetworkKey.Ssid("Home")), awaitItem().keys)
            repository.setOwned(NetworkKey.HiddenBssid("AA:BB:CC:00:00:01"), owned = true)
            assertEquals(setOf(NetworkKey.Ssid("Home"), NetworkKey.HiddenBssid("aa:bb:cc:00:00:01")), awaitItem().keys)
            repository.setOwned(NetworkKey.Ssid("Home"), owned = false)
            assertEquals(setOf(NetworkKey.HiddenBssid("aa:bb:cc:00:00:01")), awaitItem().keys)
        }
    }
}
