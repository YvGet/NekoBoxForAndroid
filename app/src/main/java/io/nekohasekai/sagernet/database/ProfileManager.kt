package io.nekohasekai.sagernet.database

import android.database.sqlite.SQLiteCantOpenDatabaseException
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.aidl.TrafficData
import io.nekohasekai.sagernet.fmt.AbstractBean
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.ktx.app
import io.nekohasekai.sagernet.ktx.applyDefaultValues
import java.io.IOException
import java.sql.SQLException
import java.util.*


object ProfileManager {

    interface Listener {
        suspend fun onAdd(profile: ProxyEntity)
        suspend fun onUpdated(data: TrafficData)
        suspend fun onUpdated(profile: ProxyEntity, noTraffic: Boolean)
        suspend fun onRemoved(groupId: Long, profileId: Long)
    }

    interface RuleListener {
        suspend fun onAdd(rule: RuleEntity)
        suspend fun onUpdated(rule: RuleEntity)
        suspend fun onRemoved(ruleId: Long)
        suspend fun onCleared()
    }

    private val listeners = ArrayList<Listener>()
    private val ruleListeners = ArrayList<RuleListener>()

    suspend fun iterator(what: suspend Listener.() -> Unit) {
        synchronized(listeners) {
            listeners.toList()
        }.forEach { listener ->
            what(listener)
        }
    }

    suspend fun ruleIterator(what: suspend RuleListener.() -> Unit) {
        val ruleListeners = synchronized(ruleListeners) {
            ruleListeners.toList()
        }
        for (listener in ruleListeners) {
            what(listener)
        }
    }

    fun addListener(listener: Listener) {
        synchronized(listeners) {
            listeners.add(listener)
        }
    }

    fun removeListener(listener: Listener) {
        synchronized(listeners) {
            listeners.remove(listener)
        }
    }

    fun addListener(listener: RuleListener) {
        synchronized(ruleListeners) {
            ruleListeners.add(listener)
        }
    }

    fun removeListener(listener: RuleListener) {
        synchronized(ruleListeners) {
            ruleListeners.remove(listener)
        }
    }

    suspend fun createProfile(groupId: Long, bean: AbstractBean): ProxyEntity {
        bean.applyDefaultValues()

        val profile = ProxyEntity(groupId = groupId).apply {
            id = 0
            putBean(bean)
            userOrder = SagerDatabase.proxyDao.nextOrder(groupId) ?: 1
        }
        profile.id = SagerDatabase.proxyDao.addProxy(profile)
        iterator { onAdd(profile) }
        return profile
    }

    suspend fun updateProfile(profile: ProxyEntity) {
        SagerDatabase.proxyDao.updateProxy(profile)
        iterator { onUpdated(profile, false) }
    }

    suspend fun updateProfile(profiles: List<ProxyEntity>) {
        SagerDatabase.proxyDao.updateProxy(profiles)
        profiles.forEach {
            iterator { onUpdated(it, false) }
        }
    }

    suspend fun deleteProfile2(groupId: Long, profileId: Long) {
        if (SagerDatabase.proxyDao.deleteById(profileId) == 0) return
        if (DataStore.selectedProxy == profileId) {
            DataStore.selectedProxy = 0L
        }
    }

    suspend fun deleteProfile(groupId: Long, profileId: Long) {
        if (SagerDatabase.proxyDao.deleteById(profileId) == 0) return
        if (DataStore.selectedProxy == profileId) {
            DataStore.selectedProxy = 0L
        }
        iterator { onRemoved(groupId, profileId) }
        if (SagerDatabase.proxyDao.countByGroup(groupId) > 1) {
            GroupManager.rearrange(groupId)
        }
    }

    fun getProfile(profileId: Long): ProxyEntity? {
        if (profileId == 0L) return null
        return try {
            SagerDatabase.proxyDao.getById(profileId)
        } catch (ex: SQLiteCantOpenDatabaseException) {
            throw IOException(ex)
        } catch (ex: SQLException) {
            Logs.w(ex)
            null
        }
    }

    fun getProfiles(profileIds: List<Long>): List<ProxyEntity> {
        if (profileIds.isEmpty()) return listOf()
        return try {
            SagerDatabase.proxyDao.getEntities(profileIds)
        } catch (ex: SQLiteCantOpenDatabaseException) {
            throw IOException(ex)
        } catch (ex: SQLException) {
            Logs.w(ex)
            listOf()
        }
    }

    // postUpdate: post to listeners, don't change the DB

    suspend fun postUpdate(profileId: Long, noTraffic: Boolean = false) {
        postUpdate(getProfile(profileId) ?: return, noTraffic)
    }

    suspend fun postUpdate(profile: ProxyEntity, noTraffic: Boolean = false) {
        iterator { onUpdated(profile, noTraffic) }
    }

    suspend fun postUpdate(data: TrafficData) {
        iterator { onUpdated(data) }
    }

    suspend fun createRule(rule: RuleEntity, post: Boolean = true): RuleEntity {
        rule.userOrder = SagerDatabase.rulesDao.nextOrder() ?: 1
        rule.id = SagerDatabase.rulesDao.createRule(rule)
        if (post) {
            ruleIterator { onAdd(rule) }
        }
        return rule
    }

    suspend fun updateRule(rule: RuleEntity) {
        SagerDatabase.rulesDao.updateRule(rule)
        ruleIterator { onUpdated(rule) }
    }

    suspend fun deleteRule(ruleId: Long) {
        SagerDatabase.rulesDao.deleteById(ruleId)
        ruleIterator { onRemoved(ruleId) }
    }

    suspend fun deleteRules(rules: List<RuleEntity>) {
        SagerDatabase.rulesDao.deleteRules(rules)
        ruleIterator {
            rules.forEach {
                onRemoved(it.id)
            }
        }
    }

    data class DefaultRuleSpec(
        val nameRes: Int,
        val nameArg: String? = null,
        val domains: String = "",
        val ip: String = "",
        val port: String = "",
        val network: String = "",
        val outbound: Long = 0,
        val enabled: Boolean = false,
    )

    /**
     * Split-routing defaults. The country bypass rules (and the Play Store
     * proxy rule that must win over them) are enabled: without them every
     * connection, domestic and LAN included, falls through to
     * route.final = proxy. The block rules stay opt-in because they change
     * content behaviour (QUIC fallback, ad domains), not just routing.
     */
    fun defaultRuleSpecs(isChinaLocale: Boolean): List<DefaultRuleSpec> {
        val specs = mutableListOf(
            DefaultRuleSpec(
                nameRes = R.string.route_opt_block_quic,
                port = "443",
                network = "udp",
                outbound = -2,
            ),
            DefaultRuleSpec(
                nameRes = R.string.route_opt_block_ads,
                domains = "geosite:category-ads-all",
                outbound = -2,
            ),
        )
        val countries = mutableListOf("cn" to "中国")
        if (!isChinaLocale) {
            countries += "ir" to "Iran"
            countries += "ru" to "Russia"
        }
        for ((country, displayCountry) in countries) {
            if (country == "cn") specs += DefaultRuleSpec(
                nameRes = R.string.route_play_store,
                nameArg = displayCountry,
                domains = "googleapis.cn",
                outbound = 0,
                enabled = true,
            )
            specs += DefaultRuleSpec(
                nameRes = R.string.route_bypass_domain,
                nameArg = displayCountry,
                domains = "geosite:$country",
                outbound = -1,
                enabled = true,
            )
            specs += DefaultRuleSpec(
                nameRes = R.string.route_bypass_ip,
                nameArg = displayCountry,
                ip = "geoip:$country",
                outbound = -1,
                enabled = true,
            )
        }
        return specs
    }

    /**
     * Create the default rules on first use. This must run before a config
     * is built, not only when the route page is opened: otherwise a fresh
     * install that never opens that page silently runs in global-proxy
     * mode. Existing rule tables are never touched, so a user who disabled
     * or deleted rules keeps that choice (rulesFirstCreate guards deletes).
     */
    fun ensureDefaultRules(): List<RuleEntity> {
        var rules = SagerDatabase.rulesDao.allRules()
        if (rules.isEmpty() && !DataStore.rulesFirstCreate) {
            DataStore.rulesFirstCreate = true
            for (spec in defaultRuleSpecs(Locale.getDefault().country == Locale.CHINA.country)) {
                val rule = RuleEntity(
                    name = if (spec.nameArg == null) {
                        app.getString(spec.nameRes)
                    } else {
                        app.getString(spec.nameRes, spec.nameArg)
                    },
                    enabled = spec.enabled,
                    domains = spec.domains,
                    ip = spec.ip,
                    port = spec.port,
                    network = spec.network,
                    outbound = spec.outbound,
                )
                rule.userOrder = SagerDatabase.rulesDao.nextOrder() ?: 1
                rule.id = SagerDatabase.rulesDao.createRule(rule)
            }
            rules = SagerDatabase.rulesDao.allRules()
        }
        return rules
    }

    suspend fun getRules(): List<RuleEntity> = ensureDefaultRules()

}
