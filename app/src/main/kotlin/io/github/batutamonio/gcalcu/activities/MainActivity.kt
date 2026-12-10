package io.github.batutamonio.gcalcu.activities

import android.content.Intent
import android.os.Bundle
import androidx.viewpager.widget.ViewPager
import io.github.batutamonio.gcalcu.BuildConfig
import io.github.batutamonio.gcalcu.R
import io.github.batutamonio.gcalcu.adapters.ViewPagerAdapter
import io.github.batutamonio.gcalcu.databinding.ActivityMainBinding
import io.github.batutamonio.gcalcu.extensions.config
import org.fossify.commons.databinding.BottomTablayoutItemBinding
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.extensions.getBottomNavigationBackgroundColor
import org.fossify.commons.extensions.getColoredDrawableWithColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.onTabSelectionChanged
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.updateBottomTabItemColors
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.viewBinding

class MainActivity : SimpleActivity() {
    override var isSearchBarEnabled = true

    private val binding by viewBinding(ActivityMainBinding::inflate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        // Sin el aviso de Fossify sobre el color del icono al entrar en Personalizar colores.
        // No se llama a appLaunched() de Fossify: miraba el almacenamiento, cambiaba componentes de
        // la app y lanzaba los avisos de donar y valorar. Solo hace falta el identificador de la app.
        config.wasAppIconCustomizationWarningShown = true
        config.appId = BuildConfig.APPLICATION_ID
        // Al abrir la app, Científica empieza en la unidad elegida en Ajustes
        if (savedInstanceState == null) config.radianes = config.radianesAlAbrir
        configurarMenu()
        setupEdgeToEdge(padBottomImeAndSystem = listOf(binding.mainTabsHolder))
        configurarPestanas()
        binding.viewPager.adapter = ViewPagerAdapter(this)
        binding.viewPager.offscreenPageLimit = 2
        binding.viewPager.addOnPageChangeListener(object : ViewPager.SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) {
                binding.mainTabsHolder.getTabAt(position)?.select()
                // El buscador es del historial de la pestaña abierta
                if (binding.mainMenu.isSearchOpen) binding.mainMenu.closeSearch()
            }
        })
        binding.viewPager.currentItem = config.ultimaPestana
        binding.mainTabsHolder.getTabAt(config.ultimaPestana)?.select()
    }

    override fun onResume() {
        super.onResume()
        binding.mainMenu.updateColors()
        updateTextColors(binding.mainHolder)
        colorearPestanas()
        val texto = getProperTextColor()
        val primario = getProperPrimaryColor()
        adaptador()?.todos()?.forEach {
            it.setupColors(texto, primario)
            it.iniciar()
        }
    }

    override fun onPause() {
        super.onPause()
        config.ultimaPestana = binding.viewPager.currentItem
        adaptador()?.todos()?.forEach { it.guardarEstado() }
    }

    override fun onBackPressedCompat(): Boolean {
        return if (binding.mainMenu.isSearchOpen) {
            binding.mainMenu.closeSearch()
            true
        } else {
            false
        }
    }

    private fun adaptador() = binding.viewPager.adapter as? ViewPagerAdapter

    private fun actual() = adaptador()?.en(binding.viewPager.currentItem)

    // ---------- Menú y pestañas ----------

    private fun configurarMenu() {
        binding.mainMenu.requireToolbar().inflateMenu(R.menu.menu_main)
        binding.mainMenu.toggleHideOnScroll(false)
        binding.mainMenu.setupMenu()
        binding.mainMenu.updateHintText(getString(R.string.buscar_historial))
        binding.mainMenu.onSearchTextChangedListener = { texto -> actual()?.buscar(texto) }
        binding.mainMenu.onSearchClosedListener = { adaptador()?.todos()?.forEach { it.buscar("") } }
        binding.mainMenu.requireToolbar().setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.borrar_historial -> borrarHistorial()
                R.id.ajustes -> startActivity(Intent(this, AjustesActivity::class.java))
                R.id.acerca_de -> startActivity(Intent(this, AcercaDeActivity::class.java))
                else -> return@setOnMenuItemClickListener false
            }
            true
        }
    }

    private fun borrarHistorial() {
        val pestana = actual()
        if (pestana == null || !pestana.tieneHistorial()) {
            toast(R.string.historial_ya_vacio)
            return
        }
        val nombre = getString(PESTANAS[binding.viewPager.currentItem].second)
        ConfirmationDialog(
            this,
            message = pestana.preguntaBorrar() ?: getString(R.string.borrar_historial_pregunta, nombre),
            positive = R.string.borrar,
            negative = org.fossify.commons.R.string.cancel
        ) {
            pestana.borrarHistorial()
        }
    }

    private fun configurarPestanas() {
        binding.mainTabsHolder.removeAllTabs()
        PESTANAS.forEach { (icono, texto) ->
            binding.mainTabsHolder.newTab().setCustomView(org.fossify.commons.R.layout.bottom_tablayout_item).apply {
                val item = BottomTablayoutItemBinding.bind(customView!!)
                item.tabItemIcon.setImageDrawable(resources.getColoredDrawableWithColor(icono, getProperTextColor()))
                item.tabItemLabel.setText(texto)
                binding.mainTabsHolder.addTab(this)
            }
        }
        binding.mainTabsHolder.onTabSelectionChanged(
            tabUnselectedAction = { updateBottomTabItemColors(it.customView, false) },
            tabSelectedAction = {
                binding.viewPager.currentItem = it.position
                updateBottomTabItemColors(it.customView, true)
            }
        )
    }

    private fun colorearPestanas() {
        for (i in 0 until binding.mainTabsHolder.tabCount) {
            updateBottomTabItemColors(binding.mainTabsHolder.getTabAt(i)?.customView, i == binding.viewPager.currentItem)
        }
        binding.mainTabsHolder.setBackgroundColor(getBottomNavigationBackgroundColor())
    }

    companion object {
        private val PESTANAS = listOf(
            R.drawable.ic_simple_vector to R.string.simple,
            R.drawable.ic_cientifica_vector to R.string.cientifica,
            R.drawable.ic_conversion_vector to R.string.conversion
        )
    }
}
