package com.kimia.appstore.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.kimia.appstore.KimiaApplication
import com.kimia.appstore.ui.theme.KimiaTheme
import com.kimia.appstore.util.LocaleManager

class MainActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        val language = newBase.getSharedPreferences("kimia_settings", Context.MODE_PRIVATE)
            .getString("language", "en") ?: "en"
        super.attachBaseContext(LocaleManager.attach(newBase, language))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val viewModel = ViewModelProvider(this, StoreViewModelFactory(application)).get(StoreViewModel::class.java)
        setContent {
            val settings by viewModel.settings.collectAsState()
            KimiaTheme(mode = settings.theme, accent = settings.accent, language = settings.language) {
                PermissionRequest()
                StoreApp(viewModel)
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun PermissionRequest() {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    companion object {
        const val EXTRA_OPEN_UPDATES = "open_updates"
    }
}
