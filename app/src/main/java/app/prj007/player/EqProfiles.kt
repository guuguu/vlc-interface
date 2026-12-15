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
    fun off(device: String) = put(device) { it.copy(active = "", last = it.active.ifEmpty { it.last }) }
    /** The device's equaliser back on (request 317): the profile it had, else its first. */
    fun on(device: String) = put(device) { s -> s.copy(active = s.last.takeIf { id -> s.profiles.any { it.id == id } } ?: s.profiles.minByOrNull { it.num }?.id ?: "") }

    /** A new profile, in use from now on. Null when the device has its 20 profiles already. */
    fun addNew(device: String, user: String, kind: String, eq: DeviceEq, speakers: String = ""): EqProfile? {
        val n = set(device).freeNum(); if (n == 0) return null
        val p = EqProfile(num = n, user = user.trim(), volPct = volumeNow(), kind = kind.trim(), eq = eq.copy(on = true), speakers = speakers.trim())
        put(device) { it.copy(profiles = (it.profiles + p).sortedBy { x -> x.num }, active = p.id) }
        store.update { it.copy(eqUser = user.trim()) }
        return p
    }

    /** [id] gets [eq] (its number kept; the name takes the user name, option and volume now); in use from now on. */
    fun overwrite(device: String, id: String, user: String, kind: String, eq: DeviceEq, speakers: String = "") {
        val vol = volumeNow()
        put(device) { s -> s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(user = user.trim(), kind = kind.trim(), speakers = speakers.trim(), volPct = vol, eq = eq.copy(on = true)) else it }, active = id) }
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

    fun rename(device: String, id: String, user: String, kind: String, speakers: String = "") =
        put(device) { s -> s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(user = user.trim(), kind = kind.trim(), speakers = speakers.trim()) else it }) }

    fun delete(device: String, id: String) =
        put(device) { s -> s.copy(profiles = s.profiles.filterNot { it.id == id }, active = if (s.active == id) "" else s.active) }

    /** Profile [id]'s own settings changed in place (Headroom). */
    fun edit(device: String, id: String, f: (DeviceEq) -> DeviceEq) =
        put(device) { s -> s.copy(profiles = s.profiles.map { if (it.id == id) it.copy(eq = f(it.eq)) else it }) }

    // ---------------------------------------------------------------- between devices (request 288)

    /**
     * Profile [id] of [from] copied to [to] (or moved: taken off [from]; if it was in use there, that device's equaliser goes off).
     * Its order number is kept when free on [to], else the lowest free one; its name's other parts and its curve stay.
     * Not in use on [to] until chosen there. Returns null when done, else why not.
     */
    fun copyTo(from: String, id: String, to: String, move: Boolean): String? {
        val p = set(from).profiles.firstOrNull { it.id == id } ?: return "That profile is gone."
        val dest = to.trim()
        if (dest.isEmpty() || dest == from) return "Choose another device."
        val t = set(dest)
        if (t.profiles.any { it.name == p.name && it.eq == p.eq }) return "$dest already has ${p.name}."
        if (t.profiles.size >= DeviceEqSet.MAX) return "$dest has its ${DeviceEqSet.MAX} profiles: delete one there first."
        val n = if (t.profiles.none { it.num == p.num }) p.num else t.freeNum()
        val q = p.copy(id = java.util.UUID.randomUUID().toString(), num = n)
        store.update { s ->
            var sets = s.eqSets + (dest to (s.eqSets[dest] ?: DeviceEqSet()).let { it.copy(profiles = (it.profiles + q).sortedBy { x -> x.num }) })
            if (move) sets = sets + (from to (sets[from] ?: DeviceEqSet()).let { it.copy(profiles = it.profiles.filterNot { x -> x.id == id }, active = if (it.active == id) "" else it.active) })
            s.copy(eqSets = sets)
        }
        try { App.instance.player.applySoundChain() } catch (_: Exception) {}
        return null
    }

    /** One profile in a file of its own (the same format as [exportJson], so either import reads it), to share or keep. */
    fun exportOne(device: String, id: String): String? {
        val p = set(device).profiles.firstOrNull { it.id == id } ?: return null
        return JSONObject().put("format", "prj007-eq-profiles").put("version", 1).put("user", store.current.eqUser)
            .put("devices", JSONObject().put(device, DeviceEqSet(listOf(p)).toJson())).toString(2)
    }

    /** A profiles file read: each profile with the device it was made for (to choose where each goes before importing). */
    fun readFile(text: String): List<Pair<String, EqProfile>> {
        val o = JSONObject(text)
        if (o.optString("format") != "prj007-eq-profiles") throw IllegalArgumentException("not a prj007 equaliser profiles file")
        val devs = o.optJSONObject("devices") ?: JSONObject()
        val out = ArrayList<Pair<String, EqProfile>>()
        devs.keys().forEach { dev -> DeviceEqSet.fromJson(devs.optJSONObject(dev)).profiles.sortedBy { it.num }.forEach { out += dev to it } }
        return out
    }

    /**
     * [items] (profile → device to add it to; blank = left out) added as [importJson] does: one with the same name and curve
     * already there is skipped, a number taken gets the lowest free one, 20 per device at most; nothing replaced. A summary back.
     */
    fun importTo(items: List<Pair<EqProfile, String>>, fileUser: String = ""): String {
        var added = 0; var same = 0; var full = 0; var skipped = 0
        store.update { s ->
            var sets = s.eqSets
            items.forEach { (p, dev0) ->
                val dev = dev0.trim()
                if (dev.isEmpty()) { skipped++; return@forEach }
                var cur = sets[dev] ?: DeviceEqSet()
                when {
                    cur.profiles.any { it.name == p.name && it.eq == p.eq } -> same++
                    cur.profiles.size >= DeviceEqSet.MAX -> full++
                    else -> {
                        val n = if (cur.profiles.none { it.num == p.num }) p.num else cur.freeNum()
                        val id = if (sets.values.any { st -> st.profiles.any { it.id == p.id } }) java.util.UUID.randomUUID().toString() else p.id
                        cur = cur.copy(profiles = (cur.profiles + p.copy(id = id, num = n)).sortedBy { it.num }); added++
                        sets = sets + (dev to cur)
                    }
                }
            }
            s.copy(eqSets = sets, eqUser = s.eqUser.ifBlank { fileUser })
        }
        try { App.instance.player.applySoundChain() } catch (_: Exception) {}
        return "$added profile" + (if (added == 1) "" else "s") + " added" + (if (same > 0) " · $same already there" else "") +
            (if (full > 0) " · $full left out (20 per device)" else "") + (if (skipped > 0) " · $skipped not imported" else "")
    }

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
