package io.nekohasekai.sagernet.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.core.app.ActivityCompat
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreference
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.ktx.FixedLinearLayoutManager
import io.nekohasekai.sagernet.ktx.app
import io.nekohasekai.sagernet.ktx.needReload
import io.nekohasekai.sagernet.utils.Theme
import moe.matsuri.nb4a.ui.ColorPickerPreference
import moe.matsuri.nb4a.ui.SimpleMenuPreference

class SettingsHomeFragment : PreferenceFragmentCompat() {

    private lateinit var isProxyApps: SwitchPreference

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        listView.layoutManager = FixedLinearLayoutManager(listView)
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceManager.preferenceDataStore = DataStore.configurationStore
        DataStore.initGlobal()
        seedAdvancedDefaults()
        addPreferencesFromResource(R.xml.settings_home_preferences)

        val appTheme = findPreference<ColorPickerPreference>(Key.APP_THEME)!!
        appTheme.setOnPreferenceChangeListener { _, newTheme ->
            if (DataStore.serviceState.started) {
                SagerNet.reloadService()
            }
            val theme = Theme.getTheme(newTheme as Int)
            app.setTheme(theme)
            requireActivity().apply {
                setTheme(theme)
                ActivityCompat.recreate(this)
            }
            true
        }

        val nightTheme = findPreference<SimpleMenuPreference>(Key.NIGHT_THEME)!!
        nightTheme.setOnPreferenceChangeListener { _, newTheme ->
            Theme.currentNightMode = (newTheme as String).toInt()
            Theme.applyNightTheme()
            true
        }

        val serviceMode = findPreference<Preference>(Key.SERVICE_MODE)!!
        serviceMode.setOnPreferenceChangeListener { _, _ ->
            if (DataStore.serviceState.started) SagerNet.stopService()
            true
        }

        isProxyApps = findPreference(Key.PROXY_APPS)!!
        isProxyApps.setOnPreferenceChangeListener { _, newValue ->
            startActivity(Intent(activity, AppManagerActivity::class.java))
            if (newValue as Boolean) DataStore.dirty = true
            newValue
        }

        val speedInterval = findPreference<SimpleMenuPreference>(Key.SPEED_INTERVAL)!!
        val profileTrafficStatistics =
            findPreference<SwitchPreference>(Key.PROFILE_TRAFFIC_STATISTICS)!!
        fun updateTrafficStatisticsState(speedValue: Any?) {
            profileTrafficStatistics.isEnabled = speedValue.toString() != "0"
        }
        updateTrafficStatisticsState(speedInterval.value)
        speedInterval.setOnPreferenceChangeListener { _, newValue ->
            updateTrafficStatisticsState(newValue)
            needReload()
            true
        }

        val showDirectSpeed = findPreference<SwitchPreference>(Key.SHOW_DIRECT_SPEED)!!
        showDirectSpeed.onPreferenceChangeListener = Preference.OnPreferenceChangeListener { _, _ ->
            needReload()
            true
        }

        findPreference<Preference>(KEY_ADVANCED_SETTINGS)?.setOnPreferenceClickListener {
            (parentFragment as? SettingsFragment)?.openAdvancedSettings()
            true
        }
    }

    private fun seedAdvancedDefaults() {
        // Opening the old single settings screen also persisted the XML defaults of
        // advanced items. Keep that behavior now that the advanced screen loads lazily.
        val defaults = preferenceManager.createPreferenceScreen(requireContext())
        preferenceManager.inflateFromResource(requireContext(), R.xml.advanced_preferences, defaults)
    }

    override fun onResume() {
        super.onResume()

        if (::isProxyApps.isInitialized) {
            isProxyApps.isChecked = DataStore.proxyApps
        }
    }

    companion object {
        private const val KEY_ADVANCED_SETTINGS = "advanced_settings"
    }

}
