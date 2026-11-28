package io.github.batutamonio.gcalcu.activities

import android.os.Bundle
import io.github.batutamonio.gcalcu.R
import io.github.batutamonio.gcalcu.databinding.ActivityAjustesBinding
import io.github.batutamonio.gcalcu.extensions.config
import io.github.batutamonio.gcalcu.helpers.Historial
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.models.RadioItem

class AjustesActivity : SimpleActivity() {
    private val binding by viewBinding(ActivityAjustesBinding::inflate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        setupEdgeToEdge(padBottomSystem = listOf(binding.ajustesScroll))
        setupMaterialScrollListener(binding.ajustesScroll, binding.ajustesAppbar)
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.ajustesAppbar, NavigationIcon.Arrow)
        configurar()
        updateTextColors(binding.ajustesScroll)
        arrayOf(binding.ajustesSeccionColores, binding.ajustesSeccionGeneral, binding.ajustesSeccionDatos)
            .forEach { it.setTextColor(getProperPrimaryColor()) }
    }

    private fun configurar() {
        binding.apply {
            ajustesColoresHolder.setOnClickListener { abrirPersonalizarColores() }

            ajustesAngulo.text = getString(if (config.radianesAlAbrir) R.string.radianes else R.string.grados)
            ajustesAnguloHolder.setOnClickListener {
                val opciones = arrayListOf(
                    RadioItem(0, getString(R.string.grados), false),
                    RadioItem(1, getString(R.string.radianes), true)
                )
                RadioGroupDialog(this@AjustesActivity, opciones, if (config.radianesAlAbrir) 1 else 0, R.string.unidad_angulo_al_abrir) {
                    config.radianesAlAbrir = it as Boolean
                    ajustesAngulo.text = getString(if (config.radianesAlAbrir) R.string.radianes else R.string.grados)
                }
            }

            ajustesVibrar.isChecked = config.vibrar
            ajustesVibrarHolder.setOnClickListener {
                ajustesVibrar.toggle()
                config.vibrar = ajustesVibrar.isChecked
            }

            ajustesPantalla.isChecked = config.pantallaEncendida
            ajustesPantallaHolder.setOnClickListener {
                ajustesPantalla.toggle()
                config.pantallaEncendida = ajustesPantalla.isChecked
                aplicarPantallaEncendida()
            }

            ajustesBorrarHolder.setOnClickListener {
                ConfirmationDialog(
                    this@AjustesActivity,
                    message = getString(R.string.borrar_todos_pregunta),
                    positive = R.string.borrar,
                    negative = org.fossify.commons.R.string.cancel
                ) {
                    Historial.borrarTodo(this@AjustesActivity) { toast(R.string.historiales_borrados) }
                }
            }
        }
    }
}
