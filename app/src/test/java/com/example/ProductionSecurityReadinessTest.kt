package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.FirestoreSimpRepository
import com.example.service.GeminiPesantrenService
import com.example.service.PaymentGatewayService
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProductionSecurityReadinessTest {

    @Test
    fun paymentGateway_enforcesHttpsInProductionAndRejectsServerKeys() {
        val service = PaymentGatewayService()

        // Production mode MUST reject cleartext http://
        val httpProdError = service.validateGatewayConfiguration(
            rawBackendUrl = "http://midtrans-proxy.almustaqim.id/",
            rawClientKey = "Mid-client-TestKey12345",
            isProduction = true
        )
        assertNotNull(httpProdError)
        assertTrue(httpProdError!!.contains("HTTPS", ignoreCase = true))

        // Production mode accepts valid https:// with client key
        val validProdError = service.validateGatewayConfiguration(
            rawBackendUrl = "https://midtrans-proxy.almustaqim.id/",
            rawClientKey = "Mid-client-TestKey12345",
            isProduction = true
        )
        assertNull(validProdError)

        // Server key in client config MUST always be rejected
        val serverKeyError = service.validateGatewayConfiguration(
            rawBackendUrl = "https://midtrans-proxy.almustaqim.id/",
            rawClientKey = "SB-Mid-server-LeakTest999",
            isProduction = false
        )
        assertNotNull(serverKeyError)
        assertTrue(serverKeyError!!.contains("Server Key", ignoreCase = true))
    }

    @Test
    fun paymentGateway_blocksUnsafeRedirectSchemes() {
        val service = PaymentGatewayService()

        assertTrue(service.isSafeGatewayRedirectUrl("https://app.midtrans.com/snap/v2/vtweb/abc", isProduction = true))
        assertFalse(service.isSafeGatewayRedirectUrl("http://app.midtrans.com/snap/v2/vtweb/abc", isProduction = true))
        assertTrue(service.isSafeGatewayRedirectUrl("http://localhost:8080/snap", isProduction = false))

        assertFalse(service.isSafeGatewayRedirectUrl("javascript:alert(1)", isProduction = false))
        assertFalse(service.isSafeGatewayRedirectUrl("file:///data/local/tmp/secret", isProduction = false))
        assertFalse(service.isSafeGatewayRedirectUrl("intent://scan/#Intent;scheme=zxing;end", isProduction = false))
        assertFalse(service.isSafeGatewayRedirectUrl("   ", isProduction = false))
    }

    @Test
    fun paymentGateway_classifiesOfflineAndTimeoutErrorsUserFriendlily() {
        val service = PaymentGatewayService()

        val offlineMsg = service.classifyNetworkExceptionMessage("Checkout Midtrans", UnknownHostException("api.midtrans.com"))
        val timeoutMsg = service.classifyNetworkExceptionMessage("Checkout Midtrans", SocketTimeoutException("Read timed out"))
        val sslMsg = service.classifyNetworkExceptionMessage("Checkout Midtrans", SSLException("Cert failed"))
        val ioMsg = service.classifyNetworkExceptionMessage("Checkout Midtrans", IOException("Broken pipe"))

        assertTrue(offlineMsg.contains("koneksi internet", ignoreCase = true))
        assertTrue(timeoutMsg.contains("timeout", ignoreCase = true))
        assertTrue(sslMsg.contains("HTTPS/SSL", ignoreCase = true))
        assertTrue(ioMsg.contains("jaringan", ignoreCase = true))
    }

    @Test
    fun geminiService_classifiesOfflineTimeoutQuotaAndAppCheckErrors() {
        val service = GeminiPesantrenService()

        val offlineMsg = service.classifyAiErrorMessage(RuntimeException("wrapper", UnknownHostException("firebasevertexai.googleapis.com")))
        val timeoutMsg = service.classifyAiErrorMessage(SocketTimeoutException("timed out"))
        val sslMsg = service.classifyAiErrorMessage(SSLException("handshake error"))
        val quotaMsg = service.classifyAiErrorMessage(IllegalStateException("429 RESOURCE_EXHAUSTED"))
        val appCheckMsg = service.classifyAiErrorMessage(IllegalStateException("403 App Check token invalid"))

        assertTrue(offlineMsg.contains("offline", ignoreCase = true))
        assertTrue(timeoutMsg.contains("Waktu tunggu", ignoreCase = true))
        assertTrue(sslMsg.contains("HTTPS/SSL", ignoreCase = true))
        assertTrue(quotaMsg.contains("kuota", ignoreCase = true))
        assertTrue(appCheckMsg.contains("App Check", ignoreCase = true))
    }

    @Test
    fun firestoreSimpRepository_classifiesOfflineAndPermissionErrorsSafely() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val repo = FirestoreSimpRepository(context)

        val offlineMsg = repo.classifyFirestoreError(
            FirebaseFirestoreException("Unavailable", FirebaseFirestoreException.Code.UNAVAILABLE)
        )
        val deniedMsg = repo.classifyFirestoreError(
            FirebaseFirestoreException("Denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        )

        assertTrue(offlineMsg.contains("offline", ignoreCase = true) || offlineMsg.contains("lokal", ignoreCase = true))
        assertTrue(deniedMsg.contains("keamanan", ignoreCase = true))
    }

    @Test
    fun paymentGateway_separatesSandboxAndProductionEndpointsAndBlocksLocalhostInProduction() {
        val service = PaymentGatewayService()

        // Mode Sandbox memakai MIDTRANS_SANDBOX_BACKEND_URL jika valid
        val sandboxResolved = service.resolveBackendBaseUrlForMode(
            isProduction = false,
            primaryUrl = "https://fallback.almustaqim.id/proxy",
            sandboxUrl = "https://sandbox.almustaqim.id/midtransProxy",
            productionUrl = "https://prod.almustaqim.id/midtransProxy"
        )
        assertTrue(sandboxResolved == "https://sandbox.almustaqim.id/midtransProxy/")

        // Mode Production memakai MIDTRANS_PRODUCTION_BACKEND_URL jika valid
        val prodResolved = service.resolveBackendBaseUrlForMode(
            isProduction = true,
            primaryUrl = "https://fallback.almustaqim.id/proxy",
            sandboxUrl = "https://sandbox.almustaqim.id/midtransProxy",
            productionUrl = "https://prod.almustaqim.id/midtransProxy"
        )
        assertTrue(prodResolved == "https://prod.almustaqim.id/midtransProxy/")

        // Production MUST reject localhost / loopback even over https://
        val localhostErr = service.validateGatewayConfiguration(
            rawBackendUrl = "https://localhost:8080/midtrans-proxy/",
            rawClientKey = "Mid-client-LiveKey12345",
            isProduction = true
        )
        assertNotNull(localhostErr)
        assertTrue(localhostErr!!.contains("localhost", ignoreCase = true))

        // Production MUST reject SB-Mid-* Sandbox Client Key
        val sandboxKeyInProdErr = service.validateGatewayConfiguration(
            rawBackendUrl = "https://prod.almustaqim.id/midtransProxy/",
            rawClientKey = "SB-Mid-client-SandboxKey123",
            isProduction = true
        )
        assertNotNull(sandboxKeyInProdErr)
        assertTrue(sandboxKeyInProdErr!!.contains("Sandbox", ignoreCase = true))
    }

    @Test
    fun roleBasedAccess_revokesDisallowedRoutesImmediatelyWhenRoleChanges() {
        // 1. Pindah peran via RoleSwitcherDialog / Uji Role (SUPER_ADMIN -> GUARDIAN) langsung mencabut tab admin
        val repo1 = com.example.data.repository.SimpRepository()
        // Sesi default kini profil tamu tanpa privilege; skenario ini membutuhkan Super Admin terautentikasi.
        repo1.loginWithCredentials("widodo", "135790")
        val vm1 = com.example.ui.SimpViewModel(repository = repo1)
        vm1.setTab(com.example.ui.MainNavigationTab.SUPER_ADMIN_USER_MANAGEMENT)
        assertTrue(vm1.uiState.value.currentTab == com.example.ui.MainNavigationTab.SUPER_ADMIN_USER_MANAGEMENT)

        vm1.switchUserByRole(com.example.data.model.UserRole.GUARDIAN)
        assertTrue(vm1.currentUser.value.role == com.example.data.model.UserRole.GUARDIAN)
        assertTrue(
            vm1.uiState.value.currentTab in com.example.ui.allowedTabsForRole(com.example.data.model.UserRole.GUARDIAN)
        )
        assertFalse(vm1.uiState.value.currentTab == com.example.ui.MainNavigationTab.SUPER_ADMIN_USER_MANAGEMENT)
        assertFalse(
            com.example.ui.MainNavigationTab.DAPUR_SANTRI in com.example.ui.allowedTabsForRole(com.example.data.model.UserRole.GUARDIAN)
        )

        // 2. Ubah peran akun aktif di SuperAdminUserManagementScreen (SUPER_ADMIN -> TEACHER) saat di DAPUR_SANTRI
        val repo2 = com.example.data.repository.SimpRepository()
        repo2.loginWithCredentials("widodo", "135790")
        val vm2 = com.example.ui.SimpViewModel(repository = repo2)
        val activeSuperAdmin = vm2.currentUser.value
        vm2.setTab(com.example.ui.MainNavigationTab.DAPUR_SANTRI)
        assertTrue(vm2.uiState.value.currentTab == com.example.ui.MainNavigationTab.DAPUR_SANTRI)

        vm2.updateManagedUserRoleAndCredentials(
            userId = activeSuperAdmin.id,
            newRole = com.example.data.model.UserRole.TEACHER,
            newTitle = "Ustadz Pengajar",
            newUsername = activeSuperAdmin.effectiveUsername,
            newPassword = "",
            isActive = true
        )
        // TEACHER tidak memiliki akses DAPUR_SANTRI -> harus langsung dialihkan ke DASHBOARD secara real-time
        assertTrue(vm2.currentUser.value.role == com.example.data.model.UserRole.TEACHER)
        assertTrue(vm2.uiState.value.currentTab == com.example.ui.MainNavigationTab.DASHBOARD)
    }
}
