package app.prj007.player

import app.prj007.App
import app.prj007.data.DeviceEq
import app.prj007.data.DeviceEqSet
import app.prj007.data.EqProfile
import org.json.JSONObject

/**
 * Equaliser profiles per output device (request 263): up to 20 each, named "NN/user/+vol%/linear·bassy·highs"; the one
 * chosen stays in use on that device until another is chosen (or the equaliser is switched off).
 */
object EqProfiles {
    private val store get() = App.instance.store

    fun set(device: String): DeviceEqSet = store.current.eqSets[device] ?: DeviceEqSet()

    private fun put(device: String, f: (DeviceEqSet) -> DeviceEqSet) {
        store.update { s -> s.copy(eqSets = s.eqSets + (device to f(s.eqSets[device] ?: DeviceEqSet()))) }
        try { App.instance.player.applySoundChain() } catch (_: Exception) {}
    }

    /** The phone's media volume now, % (for the profile's name). */
    fun volumeNow(): Int = try { Math.round(App.instance.player.volumeNowPct()).coerceIn(0, 100) } catch (_: Exception) { 0 }

    /** 0.11.0's single equaliser per device becomes that device's first profile, in use if it was on (once, at start). */
    fun migrate() {
        val old = store.current.deviceEq
        if (old.isEmpty()) return
        val vol = volumeNow()
        store.update { s ->
            var sets = s.eqSets
            old.forEach { (dev, eq) ->
                val cur = sets[dev] ?: DeviceEqSet()
                if (cur.profiles.isEmpty() && (!eq.flat || eq.preampDb != 0f)) {
                    val p = EqProfile(num = 1, user = "generic", volPct = vol, kind = "linear", eq = eq.copy(on = true))
                    sets = sets + (dev to DeviceEqSet(listOf(p), if (eq.on) p.id else ""))
                }
            }
            s.copy(eqSets = sets, deviceEq = emptyMap())
        }
    }

    fun use(device: String, id: String) = put(device) { it.copy(active = if (it.profiles.any { p -> p.id == id }) id else "") }
    fun off(device: String) = put(device) { it.copy(active = "") }

    /** A new profile, in use from now on. Null when the device has its 20 profiles already. */
    fun addNew(device: String, user: String, kind: String, eq: DeviceEq): EqProfile? {
        val n = set(device).freeNum(); if (n == 0) return null
        val p = EqProfile(num = n, user = user.trim(), volPct = volumeNow(), kind = kind.trim(), eq = eq.copy(on = true))
        put(device) { it.copy(profiles = (it.profiles + p).sortedBy { x -> x.num }, active = p.id) }
        store.update { it.copy(eqUser = user.trim()) }
        return p
    }

    /** [id] gets [eq] (its number kept; the name takes the user name, option and volume now); in use from now on. */
    fun overwrite(device: String, id: String, user: String, kind: String, eq: DeviceEq) {
        val vol = volumeNow()
        put(device) { s -> s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(user = user.trim(), kind = kind.trim(), volPct = vol, eq = eq.copy(on = true)) else it }, active = id) }
        store.update { it.copy(eqUser = user.trim()) }
    }

    /** Band [band] of profile [id] only (level, balance and Q), the rest of it kept. */
    fun overwriteBand(device: String, id: String, band: Int, from: DeviceEq) {
        put(device) { s -> s.copy(profiles = s.profiles.map { p ->
            if (p.id != id) p else {
                // Another band layout: the page's bands (centres, widths) with this profile's values carried over by position.
                val same = p.eq.bands == from.bands && p.eq.freqs == from.freqs
                val e = if (same) p.eq else p.eq.copy(bands = from.bands, freqs = from.freqs, qs = from.qs,
                    gains = EqBands.resample(List(p.eq.bands) { p.eq.gain(it) }, from.bands), bal = EqBands.resample(List(p.eq.bands) { p.eq.balance(it) }, from.bands))
                EqBands.setQ(e.copy(gains = List(e.bands) { if (it == band) from.gain(band) else e.gain(it) },
                    bal = List(e.bands) { if (it == band) from.balance(band) else e.balance(it) }), band, from.qSet(band)).let { p.copy(eq = it) }
            } }, active = id) }
    }

    fun rename(device: String, id: String, user: String, kind: String) =
        put(device) { s -> s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(user = user.trim(), kind = kind.trim()) else it }) }

    fun delete(device: String, id: String) =
        put(device) { s -> s.copy(profiles = s.profiles.filterNot { it.id == id }, active = if (s.active == id) "" else s.active) }

    /** Profile [id]'s own settings changed in place (Headroom). */
    fun edit(device: String, id: String, f: (DeviceEq) -> DeviceEq) =
        put(device) { s -> s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(eq = f(it.eq)) else it }) }

    // ---------------------------------------------------------------- export / import (own file)

    /** Every device's profiles in one file. */
    fun exportJson(): String = JSONObject().put("format", "prj007-eq-profiles").put("version", 1)
        .put("user", store.current.eqUser)
        .put("devices", JSONObject().also { o -> store.current.eqSets.forEach { (k, v) -> if (v.profiles.isNotEmpty()) o.put(k, v.toJson()) } })
        .toString(2)

    /**
     * Adds the file's profiles: one already here with the same name and curve is skipped; a number already taken gets the
     * lowest free one; at most 20 per device (the rest counted as left out). Nothing here is replaced. Returns a summary.
     */
    fun importJson(text: String): String {
        val o = JSONObject(text)
        if (o.optString("format") != "prj007-eq-profiles") throw IllegalArgumentException("not a prj007 equaliser profiles file")
        val devs = o.optJSONObject("devices") ?: JSONObject()
        var added = 0; var same = 0; var full = 0
        store.update { s ->
            var sets = s.eqSets
            devs.keys().forEach { dev ->
                val inc = DeviceEqSet.fromJson(devs.optJSONObject(dev))
                var cur = sets[dev] ?: DeviceEqSet()
                inc.profiles.sortedBy { it.num }.forEach { p ->
                    when {
                        cur.profiles.any { it.name == p.name && it.eq == p.eq } || cur.profiles.any { it.id == p.id } -> same++
                        cur.profiles.size >= DeviceEqSet.MAX -> full++
                        else -> {
                            val n = if (cur.profiles.none { it.num == p.num }) p.num else cur.freeNum()
                            cur = cur.copy(profiles = (cur.profiles + p.copy(num = n)).sortedBy { it.num }); added++
                        }
                    }
                }
                sets = sets + (dev to cur)
            }
            s.copy(eqSets = sets, eqUser = s.eqUser.ifBlank { o.optString("user") })
        }
        try { App.instance.player.applySoundChain() } catch (_: Exception) {}
        return "$added profile" + (if (added == 1) "" else "s") + " added" +
            (if (same > 0) " · $same already here" else "") + (if (full > 0) " · $full left out (20 per device)" else "")
    }
}
