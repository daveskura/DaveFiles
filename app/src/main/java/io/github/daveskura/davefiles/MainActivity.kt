package io.github.daveskura.davefiles

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import io.github.daveskura.davefiles.ui.ExplorerScreen
import io.github.daveskura.davefiles.ui.PermissionScreen
import io.github.daveskura.davefiles.ui.theme.DaveFilesTheme

class MainActivity : ComponentActivity() {
    private val viewModel: ExplorerViewModel by viewModels()

    // onResume runs after the permission dialog closes and picks up the answer.
    private val legacyPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { !it } && !shouldShowRequestPermissionRationale(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            // Android won't show the dialog again after repeated refusals, so Settings is the only way left.
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DaveFilesTheme {
                if (viewModel.hasAccess) ExplorerScreen(viewModel) else PermissionScreen(::requestAccess)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onResume()
    }

    private fun packageUri() = Uri.fromParts("package", packageName, null)

    private fun requestAccess() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            legacyPermission.launch(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            )
            return
        }
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, packageUri()))
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }
}
