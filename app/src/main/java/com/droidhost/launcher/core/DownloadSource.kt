package com.droidhost.launcher.core

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

object DownloadSource {
    const val MODE_AUTO = "auto"
    const val MODE_DIRECT = "direct"
    const val MODE_MIRROR = "mirror"
    const val MODE_CUSTOM = "custom"

    private const val PREFS = "download-source"
    private const val KEY_MODE = "mode"
    private const val KEY_MIRROR = "mirror"
    private const val KEY_CUSTOM = "custom"
    private const val KEY_PROXY = "proxy"
    private const val KEY_FASTEST = "fastest"
    private const val KEY_RATES = "rates"

    private const val DIRECT_KEY = "direct"
    private const val RATE_TTL_MS = 24L * 60 * 60 * 1000

    private const val PROBE = "https://raw.githubusercontent.com/linuszz/DroidHost/main/README.md"
    private const val PROBE_TIMEOUT_MS = 4_000
    private const val PROBE_COOLDOWN_MS = 30_000L
    private const val UA = "DroidHost-Android"

    private val MODES = listOf(MODE_AUTO, MODE_DIRECT, MODE_MIRROR, MODE_CUSTOM)

    private val GITHUB_HOSTS = listOf(
        "github.com",
        "raw.githubusercontent.com",
        "api.github.com",
    )

    // Catalogs carry the pinned sha256 of the rootfs, packs and drivers they name, so they are the
    // trust anchor: they stay direct and never go through a third-party mirror.
    private val CATALOGS = listOf(
        "https://raw.githubusercontent.com/linuszz/DroidHost-CI/",
        "https://raw.githubusercontent.com/Droid-Deck/DroidDeck-Components/",
        "https://raw.githubusercontent.com/Droid-Deck/Drivers-CI/",
    )

    data class Mirror(val host: String, val api: Boolean)

    // ghfast.top no longer resolves and ghproxy.net answers large assets with an error page, so
    // neither is offered any more. Both remaining hosts proxy raw and api requests.
    val MIRRORS = listOf(
        Mirror("gh-proxy.com", true),
        Mirror("gh-proxy.org", true),
    )

    /** Last observed throughput per source host ("" is not a host: [DIRECT_KEY] stands for direct), bytes/s. */
    private val rates = ConcurrentHashMap<String, Long>()
    private val rateAt = ConcurrentHashMap<String, Long>()

    @Volatile
    private var app: Context? = null

    @Volatile
    private var lastGood: String? = null

    private val probing = AtomicBoolean(false)
    private val probedAt = AtomicLong(0L)

    fun init(context: Context) {
        app = context.applicationContext
        val prefs = prefs()
        lastGood = prefs?.getString(KEY_FASTEST, null)
        loadRates(prefs)
    }

    /**
     * Measures which source answers first and remembers the unreachable ones. It is a quick
     * latency check of a small file; real throughput is recorded by [record] as downloads run.
     */
    fun probe() {
        if (app == null || prefs()?.getString(KEY_MODE, MODE_AUTO) == MODE_DIRECT) return
        if (!probing.compareAndSet(false, true)) return
        val now = System.currentTimeMillis()
        if (now - probedAt.get() < PROBE_COOLDOWN_MS) {
            probing.set(false)
            return
        }
        probedAt.set(now)
        Thread {
            try {
                val times = ConcurrentHashMap<String, Long>()
                val unreachable = ConcurrentHashMap.newKeySet<String>()
                val sources = listOf<String?>(null) + MIRRORS.map { it.host }
                val latch = CountDownLatch(sources.size)
                for (mirror in sources) {
                    Thread {
                        try {
                            val ms = latency(probeUrl(mirror))
                            if (ms > 0) times[mirror ?: ""] = ms else unreachable += mirror ?: ""
                        } finally {
                            latch.countDown()
                        }
                    }.apply { isDaemon = true }.start()
                }
                latch.await(PROBE_TIMEOUT_MS * 3L, TimeUnit.MILLISECONDS)
                val nowMs = System.currentTimeMillis()
                for (host in unreachable) markUnreachable(host.ifEmpty { null }, nowMs)
                val best = times.minByOrNull { it.value }?.key ?: return@Thread
                lastGood = best
                prefs()?.edit()?.putString(KEY_FASTEST, best)?.apply()
            } finally {
                probing.set(false)
            }
        }.apply { isDaemon = true }.start()
    }

    private fun latency(url: String): Long {
        val started = System.nanoTime()
        var connection: HttpURLConnection? = null
        return try {
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = PROBE_TIMEOUT_MS
                readTimeout = PROBE_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Range", "bytes=0-1023")
                setRequestProperty("User-Agent", UA)
            }
            connection = c
            if (c.responseCode / 100 != 2) 0L else {
                c.inputStream.use { it.read() }
                (System.nanoTime() - started) / 1_000_000
            }
        } catch (e: Exception) {
            0L
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    /** Records what a real transfer just achieved from [source]; the next [candidates] call uses it. */
    fun record(source: String, bytes: Long, nanos: Long) {
        if (bytes <= 0 || nanos <= 0) return
        recordRate(source, bytes * 1_000_000_000L / nanos, System.currentTimeMillis())
    }

    @JvmOverloads
    fun recordRate(source: String, bps: Long, at: Long = System.currentTimeMillis()) {
        val key = key(source)
        rates[key] = bps
        rateAt[key] = at
        saveRates()
    }

    /** A source that just refused or could not serve a transfer is moved behind the others. */
    fun failedSource(source: String) {
        recordRate(source, 0L)
    }

    private fun probeUrl(mirror: String?): String = mirror?.let { "https://$it/$PROBE" } ?: PROBE

    /**
     * Records a probe failure against the host it belongs to (a null host is the direct source).
     * The probe knows hosts, while rates are keyed by download URL, so the URL shape is required.
     */
    internal fun markUnreachable(host: String?, at: Long = System.currentTimeMillis()) {
        recordRate(probeUrl(host), 0L, at)
    }

    fun isGithub(url: String): Boolean = GITHUB_HOSTS.any { url.startsWith("https://$it/") }

    fun isCatalog(url: String): Boolean = CATALOGS.any { url.startsWith(it) }

    fun candidates(target: String): List<String> {
        if (isCatalog(target) || target.startsWith("https://api.github.com/")) return listOf(target)
        val prefs = prefs() ?: return listOf(target)
        if (!isGithub(target)) return listOf(target)
        val api = target.startsWith("https://api.github.com/")
        val proxies = MIRRORS.filter { !api || it.api }.map { it.proxy(target) }
        val ordered = when (prefs.getString(KEY_MODE, MODE_AUTO) ?: MODE_AUTO) {
            MODE_DIRECT -> listOf(target)
            MODE_MIRROR -> listOfNotNull(picked(prefs, api)?.proxy(target)) + listOf(target) + quickest(proxies)
            MODE_CUSTOM -> listOfNotNull(customProxy(prefs, target)) + listOf(target) + quickest(proxies)
            else -> if (api) listOf(target) else ranked(target, proxies)
        }
        return ordered.distinct()
    }

    /**
     * Auto order: sources that measured a throughput come first, fastest first; sources that
     * failed are moved last; anything never measured keeps the default [target] + mirrors order.
     */
    private fun ranked(target: String, proxies: List<String>): List<String> {
        val base = (listOf(target) + quickest(proxies)).distinct()
        if (rates.isEmpty()) return base
        val now = System.currentTimeMillis()
        fun measured(url: String): Long {
            val key = key(url)
            val at = rateAt[key] ?: return -1L
            if (now - at > RATE_TTL_MS) return -1L
            return rates[key] ?: -1L
        }
        val scored = base.map { it to measured(it) }
        val fast = scored.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
        val unknown = scored.filter { it.second < 0 }.map { it.first }
        val broken = scored.filter { it.second == 0L }.map { it.first }
        return (fast + unknown + broken).distinct()
    }

    private fun quickest(sources: List<String>): List<String> =
        sources.sortedBy { if (host(it) == lastGood) 0 else 1 }

    fun succeeded(source: String) {
        lastGood = host(source)
    }

    fun failed() {
        lastGood = null
        prefs()?.edit()?.remove(KEY_FASTEST)?.apply()
    }

    fun mode(context: Context): String = prefs(context)?.getString(KEY_MODE, MODE_AUTO) ?: MODE_AUTO

    fun setMode(context: Context, mode: String) {
        prefs(context)?.edit()?.putString(KEY_MODE, mode.takeIf { it in MODES } ?: MODE_AUTO)?.apply()
    }

    fun mirror(context: Context): String {
        val host = prefs(context)?.getString(KEY_MIRROR, "") ?: ""
        return MIRRORS.firstOrNull { it.host == host }?.host ?: MIRRORS.first().host
    }

    fun setMirror(context: Context, host: String) {
        prefs(context)?.edit()?.putString(KEY_MIRROR, host.takeIf { h -> MIRRORS.any { it.host == h } } ?: "")?.apply()
    }

    fun custom(context: Context): String = prefs(context)?.getString(KEY_CUSTOM, "") ?: ""

    fun setCustom(context: Context, prefix: String) {
        prefs(context)?.edit()?.putString(KEY_CUSTOM, normalizePrefix(prefix))?.apply()
    }

    fun proxyHostPort(context: Context): String = prefs(context)?.getString(KEY_PROXY, "") ?: ""

    fun setProxy(context: Context, value: String) {
        prefs(context)?.edit()?.putString(KEY_PROXY, normalizeProxy(value))?.apply()
    }

    fun httpProxy(): Proxy? = proxyOf(prefs()?.getString(KEY_PROXY, "") ?: "")

    internal fun proxyOf(value: String): Proxy? {
        val host = value.substringBefore(':')
        val port = value.substringAfter(':', "").toIntOrNull() ?: return null
        if (host.isEmpty()) return null
        return Proxy(Proxy.Type.HTTP, InetSocketAddress(host, port))
    }

    fun reset(context: Context) {
        lastGood = null
        rates.clear()
        rateAt.clear()
        prefs(context)?.edit()?.clear()?.apply()
    }

    private fun prefs(): SharedPreferences? = app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun prefs(context: Context): SharedPreferences? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun Mirror.proxy(target: String): String = "https://$host/$target"

    private fun host(url: String): String =
        MIRRORS.firstOrNull { url.startsWith("https://${it.host}/") }?.host ?: ""

    private fun key(url: String): String = host(url).ifEmpty { DIRECT_KEY }

    private fun picked(prefs: SharedPreferences, api: Boolean): Mirror? {
        val chosen = MIRRORS.firstOrNull { it.host == (prefs.getString(KEY_MIRROR, "") ?: "") } ?: MIRRORS.firstOrNull()
        return if (api && chosen != null && !chosen.api) MIRRORS.firstOrNull { it.api } else chosen
    }

    private fun custom(prefs: SharedPreferences): String = prefs.getString(KEY_CUSTOM, "") ?: ""

    private fun customProxy(prefs: SharedPreferences, target: String): String? =
        normalizePrefix(custom(prefs)).takeIf { it.isNotEmpty() }?.let { "$it/$target" }

    private fun normalizePrefix(value: String): String {
        val trimmed = value.trim().trimEnd('/')
        if (trimmed.isEmpty() || trimmed.startsWith("http://")) return ""
        return if (trimmed.startsWith("https://")) trimmed else "https://$trimmed"
    }

    internal fun normalizeProxy(value: String): String {
        val trimmed = value.trim().removePrefix("http://").trimEnd('/')
        val host = trimmed.substringBefore(':')
        val port = trimmed.substringAfter(':', "").toIntOrNull() ?: 0
        return if (host.isNotEmpty() && port in 1..65535) "$host:$port" else ""
    }

    private fun loadRates(prefs: SharedPreferences?) {
        val raw = prefs?.getString(KEY_RATES, null) ?: return
        val now = System.currentTimeMillis()
        runCatching {
            val json = JSONObject(raw)
            for (key in json.keys()) {
                val entry = json.optJSONObject(key) ?: continue
                val bps = entry.optLong("bps", -1L)
                val at = entry.optLong("at", 0L)
                if (bps >= 0 && now - at in 0..RATE_TTL_MS) {
                    rates[key] = bps
                    rateAt[key] = at
                }
            }
        }
    }

    private fun saveRates() {
        val p = prefs() ?: return
        val json = JSONObject()
        for ((key, bps) in rates) {
            val at = rateAt[key] ?: continue
            json.put(key, JSONObject().put("bps", bps).put("at", at))
        }
        p.edit().putString(KEY_RATES, json.toString()).apply()
    }
}
