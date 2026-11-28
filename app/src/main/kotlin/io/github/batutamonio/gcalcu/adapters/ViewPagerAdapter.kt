package io.github.batutamonio.gcalcu.adapters

import android.view.View
import android.view.ViewGroup
import androidx.viewpager.widget.PagerAdapter
import io.github.batutamonio.gcalcu.R
import io.github.batutamonio.gcalcu.activities.MainActivity
import io.github.batutamonio.gcalcu.databinding.FragmentCalculadoraBinding
import io.github.batutamonio.gcalcu.databinding.FragmentProximamenteBinding
import io.github.batutamonio.gcalcu.fragments.MyViewPagerFragment
import io.github.batutamonio.gcalcu.helpers.TAB_CIENTIFICA
import io.github.batutamonio.gcalcu.helpers.TAB_SIMPLE
import io.github.batutamonio.gcalcu.models.MODO_CIENTIFICA
import io.github.batutamonio.gcalcu.models.MODO_SIMPLE
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor

class ViewPagerAdapter(private val activity: MainActivity) : PagerAdapter() {
    private val fragmentos = HashMap<Int, MyViewPagerFragment>()

    override fun instantiateItem(container: ViewGroup, position: Int): Any {
        val inflater = activity.layoutInflater
        val fragmento: MyViewPagerFragment = when (position) {
            TAB_SIMPLE, TAB_CIENTIFICA -> FragmentCalculadoraBinding.inflate(inflater, container, false).root.apply {
                configurar(if (position == TAB_SIMPLE) MODO_SIMPLE else MODO_CIENTIFICA)
            }
            else -> FragmentProximamenteBinding.inflate(inflater, container, false).root.apply {
                ponerTexto(activity.getString(R.string.proximamente_conversion))
            }
        }
        fragmentos[position] = fragmento
        container.addView(fragmento)
        fragmento.setupColors(activity.getProperTextColor(), activity.getProperPrimaryColor())
        fragmento.iniciar()
        return fragmento
    }

    override fun destroyItem(container: ViewGroup, position: Int, item: Any) {
        (item as MyViewPagerFragment).guardarEstado()
        fragmentos.remove(position)
        container.removeView(item as View)
    }

    override fun getCount() = 3

    override fun isViewFromObject(view: View, item: Any) = view == item

    fun todos(): Collection<MyViewPagerFragment> = fragmentos.values

    fun en(posicion: Int) = fragmentos[posicion]
}
