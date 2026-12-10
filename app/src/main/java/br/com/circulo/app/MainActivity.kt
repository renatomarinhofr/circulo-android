package br.com.circulo.app

import android.Manifest
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.core.net.toUri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.circulo.app.data.BlockedCall
import br.com.circulo.app.ui.CirculoApp
import br.com.circulo.app.ui.CirculoTheme

class MainActivity : ComponentActivity() {
    private val model: CirculoViewModel by viewModels()

    private val roleRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        model.onRoleResult()
    }

    private val contactsRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        model.onContactsPermissionResult(granted)
    }

    private val fallbackPermissionsRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val allGranted = results.values.all { it }
        model.onFallbackPermissionsResult(allGranted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val opening = installSplashScreen()
        super.onCreate(savedInstanceState)
        opening.setOnExitAnimationListener { splash ->
            if (ValueAnimator.areAnimatorsEnabled()) {
                splash.iconView.animate().scaleX(.88f).scaleY(.88f).alpha(0f).setDuration(240).start()
                splash.view.animate().alpha(0f).setDuration(280)
                    .withEndAction { splash.remove() }.start()
            } else {
                splash.remove()
            }
        }
        enableEdgeToEdge()
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            CirculoTheme(state.settings.appearance) { dark ->
                androidx.compose.runtime.SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                CirculoApp(
                    state = state,
                    model = model,
                    requestRole = ::requestScreeningRole,
                    requestContacts = ::requestContactsPermission,
                    requestFallbackShield = ::requestFallbackPermissions,
                    requestBatteryUnrestricted = ::requestBatteryExemption,
                    openAppSettings = ::openAppInfoSettings,
                    saveContact = ::saveContact,
                    copyNumber = ::copyNumber,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        model.refresh()
    }

    private fun requestScreeningRole() {
        val manager = getSystemService(RoleManager::class.java)
        if (manager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) != true) {
            model.message("Este aparelho não oferece o filtro de chamadas do Android.")
            return
        }
        try {
            roleRequest.launch(manager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
        } catch (_: ActivityNotFoundException) {
            model.message("A tela de permissão não está disponível neste aparelho.")
        }
    }

    private fun requestContactsPermission() {
        contactsRequest.launch(Manifest.permission.READ_CONTACTS)
    }

    private fun requestFallbackPermissions() {
        fallbackPermissionsRequest.launch(
            arrayOf(
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.ANSWER_PHONE_CALLS,
            ),
        )
    }

    @SuppressLint("BatteryLife") // Core reliability for background CallScreeningService on OEM devices.
    private fun requestBatteryExemption() {
        val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = "package:$packageName".toUri()
        }
        try {
            startActivity(directIntent)
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                openAppInfoSettings()
            }
        }
    }

    private fun openAppInfoSettings() {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = "package:$packageName".toUri()
                },
            )
        } catch (_: ActivityNotFoundException) {
            model.message("Não foi possível abrir os ajustes do aplicativo.")
        }
    }

    private fun saveContact(call: BlockedCall) {
        if (call.number.isBlank()) return
        try {
            startActivity(
                Intent(ContactsContract.Intents.Insert.ACTION).apply {
                    type = ContactsContract.RawContacts.CONTENT_TYPE
                    putExtra(ContactsContract.Intents.Insert.PHONE, call.number)
                },
            )
        } catch (_: ActivityNotFoundException) {
            model.message("Nenhum aplicativo de contatos foi encontrado.")
        }
    }

    private fun copyNumber(number: String) {
        if (number.isBlank()) return
        val clipboard = getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("Número bloqueado", number))
        model.message("Número copiado.")
    }
}
