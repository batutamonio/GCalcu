package io.github.batutamonio.gcalcu.fragments

import android.content.Context
import android.util.AttributeSet
import io.github.batutamonio.gcalcu.databinding.FragmentProximamenteBinding

/** Pestaña que llega en una fase posterior. */
class ProximamenteFragment(context: Context, attributeSet: AttributeSet) : MyViewPagerFragment(context, attributeSet) {
    private val binding by lazy { FragmentProximamenteBinding.bind(this) }

    fun ponerTexto(texto: String) {
        binding.proximamenteTexto.text = texto
    }

    override fun setupColors(textColor: Int, primaryColor: Int) {
        binding.proximamenteTexto.setTextColor(textColor)
    }
}
