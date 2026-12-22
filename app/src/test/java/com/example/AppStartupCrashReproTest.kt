package com.example

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.repository.SimpRepository
import com.example.service.PrayerTimeScheduler
import com.example.ui.SimpViewModel
import com.example.util.BackupManager
import com.example.util.BiometricAuthManager
import com.example.util.NetworkMonitor
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppStartupCrashReproTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun coldStart_signInScreen_rendersWithoutCrash() {
        composeRule.waitForIdle()
    }

    @Test
    fun authenticatedSession_dashboardAndTopAppBar_renderWithoutCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("niswa_login_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("is_authenticated_session", true)
            .putString("active_session_user_id", "usr_superadmin")
            .commit()

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        composeRule.waitForIdle()
        controller.pause().stop().destroy()

        prefs.edit().clear().commit()
    }

    @Test
    fun corruptedSharedPreferences_doNotCrashActivityOrSchedulers() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Write wrong types into login, theme, and prayer prefs to simulate schema/type corruption
        val loginPrefs = context.getSharedPreferences("niswa_login_prefs", Context.MODE_PRIVATE)
        loginPrefs.edit()
            .putString("is_authenticated_session", "corrupted_boolean")
            .putInt("active_session_user_id", 12345)
            .putString("remember_me", "yes")
            .putInt("saved_password", 999)
            .commit()

        val themePrefs = context.getSharedPreferences("simp_theme_prefs", Context.MODE_PRIVATE)
        themePrefs.edit()
            .putInt("app_visual_mode", 42)
            .putString("is_dark_mode", "not_a_boolean")
            .putString("is_classic_theme", "not_a_boolean")
            .commit()

        val prayerPrefs = context.getSharedPreferences("prayer_times_prefs", Context.MODE_PRIVATE)
        prayerPrefs.edit()
            .putString("prayer_schedule_version", "invalid_int")
            .putInt("time_1", 999)
            .putString("enabled_1", "invalid_bool")
            .commit()

        val prayerTimes = PrayerTimeScheduler.getPrayerTimes(context)
        assertEquals(PrayerTimeScheduler.defaultPrayerTimes.size, prayerTimes.size)

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        composeRule.waitForIdle()
        controller.pause().stop().destroy()

        loginPrefs.edit().clear().commit()
        themePrefs.edit().clear().commit()
        prayerPrefs.edit().clear().commit()
    }

    @Test
    fun securityBackupAndNetworkUtilities_handleCorruptedStateSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // NetworkMonitor should never throw even when connectivity APIs are unavailable/restricted
        val networkMonitor = NetworkMonitor(context)
        val connected = networkMonitor.isCurrentlyConnected()
        assertTrue(connected || !connected)
        val emitted = runBlocking { networkMonitor.isOnlineFlow.first() }
        assertTrue(emitted || !emitted)

        // BiometricAuthManager should gracefully handle unavailable hardware and corrupted prefs
        val biometricManager = BiometricAuthManager(context)
        assertNotNull(biometricManager.checkBiometricAvailability())
        context.getSharedPreferences("simp_biometric_prefs", Context.MODE_PRIVATE)
            .edit()
            .putInt("linked_user_id", 777)
            .commit()
        assertNull(biometricManager.getBiometricBinding())
        biometricManager.clearBiometricBinding()

        // BackupManager should gracefully ignore corrupted snapshot files
        val backupManager = BackupManager(context)
        val backupDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "backups")
        backupDir.mkdirs()
        val corruptSnapshot = File(backupDir, BackupManager.AUTO_SYNC_SNAPSHOT_FILENAME)
        corruptSnapshot.writeText("{corrupted-json-payload!!!")
        assertNull(backupManager.loadLatestAutoSyncSnapshot())
        corruptSnapshot.delete()
    }

    @Test
    fun simpViewModel_coreFlowsInitializeAndCollectWithoutCrash() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SimpRepository.getInstance(context)
        val vm = SimpViewModel(repo)

        val students = vm.accessibleStudents.first()
        val badgeCount = vm.roleNotificationBadgeCount.first()
        assertNotNull(students)
        assertTrue(badgeCount >= 0)
    }

    @Test
    fun allAppDrawablesAndAdaptiveIcons_decodeSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher))
        assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_background))

        val bitmapIds = listOf(
            R.drawable.simp_app_icon,
            R.drawable.kop_surat_menubar_bg,
            R.drawable.logo_imtihan,
            R.drawable.login_bg,
            R.drawable.kts_card_front_bg,
            R.drawable.kts_card_back_bg
        )
        bitmapIds.forEach { resId ->
            val bmp = BitmapFactory.decodeResource(context.resources, resId)
            assertNotNull("Drawable $resId failed to decode", bmp)
            assertTrue("Drawable $resId has non-positive size", bmp.width > 0 && bmp.height > 0)
        }
    }

    @Test
    fun roomDatabaseAndRepositoryInit_succeedsWithoutCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getDatabase(context)
        val sqlite = db.openHelper.writableDatabase
        assertTrue(sqlite.isOpen)
        val repo = SimpRepository.getInstance(context)
        assertNotNull(repo)
    }
}
