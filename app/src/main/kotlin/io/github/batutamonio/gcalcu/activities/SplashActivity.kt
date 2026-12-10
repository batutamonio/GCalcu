package io.github.batutamonio.gcalcu.activities

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import org.fossify.commons.R
import org.fossify.commons.extensions.baseConfig
import org.fossify.commons.extensions.isAutoTheme
import org.fossify.commons.extensions.isSystemInDarkMode

/**
 * Arranque. No usa BaseSplashActivity de Fossify, que consulta los colores globales de otras apps
 * Fossify y comprueba la instalación: aquí solo se ajusta el tema automático y se abre la app.
 */
class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isAutoTheme()) {
            val oscuro = isSystemInDarkMode()
            baseConfig.textColor = resources.getColor(if (oscuro) R.color.theme_dark_text_color else R.color.theme_light_text_color, theme)
            baseConfig.backgroundColor =
                resources.getColor(if (oscuro) R.color.theme_dark_background_color else R.color.theme_light_background_color, theme)
        }
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
