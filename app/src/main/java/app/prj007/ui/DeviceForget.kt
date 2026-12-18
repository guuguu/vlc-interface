package app.prj007.ui

import app.prj007.App

/**
 * Forget devices (request 349, 2026-12-18): an output device used once (a car, a hotel TV …) is removed with everything
 * the app keeps for it — its sound (Preamp, Loudness, Treble, Loudness flat from, Balance, its on / off), its equaliser
 * profiles, its spatializer, its audio sync for videos, its visualisation timing and the remembered pick of it. Not
 * reachable: the per-song Preamp kept per output (310), stored under hashed keys — harmless, never shown or used on
 * another device.
 */
object DeviceForget {
    /** Every output device the app keeps something for (connected now or not). */
    fun known(): List<String> {
        val st = App.instance.store.current
        val conn = try { App.instance.output.devices.value.filter { it.connected }.map { it.name } } catch (_: Exception) { emptyList() }
        val fromSync = st.audioOffsets.keys.mapNotNull { k ->
            when { k.startsWith("vbt:") -> k.removePrefix("vbt:"); k.startsWith("device:") -> k.removePrefix("device:")
                k.startsWith("dev:") -> k.removePrefix("dev:").substringBefore("|file:"); else -> null } }
        return (conn + st.devicePreamp.keys + st.deviceBalance.keys + st.deviceLoudFrom.keys + st.deviceTreble.keys + st.deviceLoud.keys +
            st.eqSets.keys + st.deviceEq.keys + st.deviceSpatial.keys + st.settings.devCorrOff + fromSync)
            .filter { it.isNotBlank() }.distinct()
    }

    fun forget(name: String) {
        if (name.isBlank()) return
        App.instance.store.update { s -> s.copy(
            devicePreamp = s.devicePreamp - name, deviceBalance = s.deviceBalance - name, deviceLoudFrom = s.deviceLoudFrom - name,
            deviceTreble = s.deviceTreble - name, deviceLoud = s.deviceLoud - name, deviceEq = s.deviceEq - name,
            eqSets = s.eqSets - name, deviceSpatial = s.deviceSpatial - name, deviceSpatialCompact = s.deviceSpatialCompact - name, deviceSpatialCorr = s.deviceSpatialCorr - name,
            audioOffsets = s.audioOffsets.filterKeys { k -> k != "vbt:$name" && k != "device:$name" && !k.startsWith("dev:$name|file:") },
            lastOutput = if (s.lastOutput == name) "" else s.lastOutput,
            settings = s.settings.copy(devCorrOff = s.settings.devCorrOff - name)) }
        try {
            val p = App.instance.getSharedPreferences("vissync", android.content.Context.MODE_PRIVATE)
            val e = p.edit(); p.all.keys.filter { it.startsWith("d:$name|e:") }.forEach { e.remove(it) }; e.apply()
        } catch (_: Exception) {}
        try { App.instance.output.forget(name) } catch (_: Exception) {}
        app.prj007.data.ServerLog.log("player", "output", "", "", true, "Output device \"$name\" forgotten: its sound, equaliser profiles, spatializer, audio sync and visualisation timing removed")
        App.instance.player.applySoundChain()
    }
}
