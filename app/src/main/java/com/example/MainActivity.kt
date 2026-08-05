package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.context.I18nContext
import com.example.ui.context.LocalI18n
import com.example.ui.screens.ERPSystemApp
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.ERPViewModel

class MainActivity : FragmentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val viewModel: ERPViewModel = viewModel()
      val themePref by viewModel.themePreference.collectAsState()
      val darkTheme = when (themePref) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
      }
      
      val currentLang by viewModel.currentLanguage.collectAsState()
      val i18nContext = remember(currentLang) {
        I18nContext(
          locale = currentLang,
          t = { key -> viewModel.translate(key) },
          setLocale = { code -> viewModel.setLanguage(code) }
        )
      }
      
      MyApplicationTheme(darkTheme = darkTheme) {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background
        ) {
          CompositionLocalProvider(LocalI18n provides i18nContext) {
            ERPSystemApp(viewModel = viewModel)
          }
        }
      }
    }
  }
}
