package io.nekohasekai.sagernet.ui

import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.fragment.app.FragmentManager
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.widget.ListListener

class SettingsFragment : ToolbarFragment(R.layout.layout_config_settings) {

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            childFragmentManager.popBackStack()
        }
    }

    private val backStackListener = FragmentManager.OnBackStackChangedListener {
        syncToolbar()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        ViewCompat.setOnApplyWindowInsetsListener(view, ListListener)

        if (savedInstanceState == null) {
            childFragmentManager.beginTransaction()
                .replace(R.id.settings, SettingsHomeFragment())
                .commit()
        }
        childFragmentManager.addOnBackStackChangedListener(backStackListener)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)
        syncToolbar()
    }

    override fun onDestroyView() {
        childFragmentManager.removeOnBackStackChangedListener(backStackListener)
        super.onDestroyView()
    }

    fun openAdvancedSettings() {
        if (childFragmentManager.backStackEntryCount > 0) return
        childFragmentManager.beginTransaction()
            .replace(R.id.settings, SettingsAdvancedFragment())
            .addToBackStack("settings_advanced")
            .commit()
    }

    private fun syncToolbar() {
        val advanced = childFragmentManager.backStackEntryCount > 0
        backCallback.isEnabled = advanced

        if (advanced) {
            toolbar.setTitle(R.string.advanced_settings)
            toolbar.setNavigationIcon(R.drawable.baseline_arrow_back_24)
            toolbar.setNavigationOnClickListener {
                childFragmentManager.popBackStack()
            }
        } else {
            toolbar.setTitle(R.string.settings)
            toolbar.setNavigationIcon(R.drawable.ic_navigation_menu)
            toolbar.setNavigationOnClickListener {
                (activity as? MainActivity)?.binding?.drawerLayout?.openDrawer(GravityCompat.START)
            }
        }
    }

}
