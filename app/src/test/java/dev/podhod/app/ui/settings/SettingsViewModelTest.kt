package dev.podhod.app.ui.settings

import android.app.Activity
import dev.podhod.app.data.AppUser
import dev.podhod.app.data.AuthRepository
import dev.podhod.app.data.InMemoryWorkoutRepository
import dev.podhod.app.ui.system.ThemeMode
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private class FakeAuth : AuthRepository {
        val user = MutableStateFlow<AppUser?>(AppUser("u1", "Тестовый пользователь", "test@example.com"))
        override val currentUser: StateFlow<AppUser?> = user
        override suspend fun signIn(activity: Activity) = Result.success(Unit)
        override suspend fun signOut() {
            user.value = null
        }
    }

    private val repo = InMemoryWorkoutRepository.seeded()
    private val auth = FakeAuth()
    private val theme = MutableStateFlow(ThemeMode.Dark)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): SettingsViewModel {
        val vm = SettingsViewModel(
            auth = auth,
            repository = repo,
            themeMode = theme,
            saveTheme = { theme.value = it },
            io = UnconfinedTestDispatcher(testScheduler),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        return vm
    }

    @Test
    fun `state shows the user, sync, theme and weight step`() = runTest {
        val state = viewModel().state.value
        assertEquals("Тестовый пользователь", state.user?.displayName)
        assertFalse(state.pendingWrites)
        assertEquals(ThemeMode.Dark, state.theme)
        assertEquals(2.5, state.weightStepKg, 0.0)
    }

    @Test
    fun `theme choice is written to the device store`() = runTest {
        val vm = viewModel()
        vm.setTheme(ThemeMode.Light)
        assertEquals(ThemeMode.Light, theme.value)
        assertEquals(ThemeMode.Light, vm.state.value.theme)
        vm.setTheme(ThemeMode.System)
        assertEquals(ThemeMode.System, vm.state.value.theme)
    }

    @Test
    fun `weight step is written to the synced settings`() = runTest {
        val vm = viewModel()
        vm.setWeightStep(5.0)
        assertEquals(5.0, repo.settings().first().weightStepKg, 0.0)
        assertEquals(5.0, vm.state.value.weightStepKg, 0.0)
    }

    @Test
    fun `export writes JSON and reports success`() = runTest {
        val vm = viewModel()
        val out = ByteArrayOutputStream()
        vm.export { out }
        assertEquals(ExportStatus.Done, vm.state.value.export)
        assertTrue(out.toString(Charsets.UTF_8).contains("\"schemaVersion\": 1"))
    }

    @Test
    fun `sign out asks first`() = runTest {
        val vm = viewModel()
        vm.requestSignOut()
        assertTrue(vm.state.value.confirmSignOut)
        vm.dismissSignOut()
        assertFalse(vm.state.value.confirmSignOut)
        assertEquals("u1", auth.user.value?.uid)

        vm.requestSignOut()
        vm.signOut()
        assertNull(auth.user.value)
        assertFalse(vm.state.value.confirmSignOut)
    }
}
