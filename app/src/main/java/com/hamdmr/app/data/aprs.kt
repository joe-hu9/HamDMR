package com.hamdmr.app.data

import java.util.Locale
import kotlin.math.abs

/**
 * APRS 位置信标工具：支持梅登黑德网格（Maidenhead）与经纬度互转，以及 APRS 位置报文组包。
 */
object Aprs {
    fun gridToLatLon(grid: String): Pair<Double, Double>? {
        val g = grid.trim().uppercase(Locale.US)
        if (g.length < 4 || g.length % 2 != 0) return null
        if (g[0] !in 'A'..'R' || g[1] !in 'A'..'R') return null
        if (!g[2].isDigit() || !g[3].isDigit()) return null
        var lon = (g[0] - 'A') * 20.0 - 180.0 + (g[2] - '0') * 2.0
        var lat = (g[1] - 'A') * 10.0 - 90.0 + (g[3] - '0') * 1.0
        var lonWidth = 2.0
        var latHeight = 1.0
        if (g.length >= 6) {
            if (g[4] !in 'A'..'X' || g[5] !in 'A'..'X') return null
            lonWidth = 2.0 / 24.0
            latHeight = 1.0 / 24.0
            lon += (g[4] - 'A') * lonWidth
            lat += (g[5] - 'A') * latHeight
        }
        return Pair(lat + latHeight / 2.0, lon + lonWidth / 2.0)
    }

    fun latLonToGrid(latitude: Double, longitude: Double): String {
        val latAdj = (latitude.coerceIn(-89.9999, 89.9999) + 90.0)
        var lonAdj = (longitude + 180.0) % 360.0
        if (lonAdj < 0) lonAdj += 360.0
        val lonField = (lonAdj / 20.0).toInt().coerceIn(0, 17)
        val latField = (latAdj / 10.0).toInt().coerceIn(0, 17)
        val lonRemain = lonAdj - lonField * 20.0
        val latRemain = latAdj - latField * 10.0
        val lonSquare = (lonRemain / 2.0).toInt().coerceIn(0, 9)
        val latSquare = latRemain.toInt().coerceIn(0, 9)
        val lonSub = ((lonRemain - lonSquare * 2.0) / (2.0 / 24.0)).toInt().coerceIn(0, 23)
        val latSub = ((latRemain - latSquare) / (1.0 / 24.0)).toInt().coerceIn(0, 23)
        return buildString {
            append(('A' + lonField))
            append(('A' + latField))
            append(lonSquare)
            append(latSquare)
            append(('A' + lonSub))
            append(('A' + latSub))
        }
    }

    fun passcode(callsign: String): Int {
        val call = callsign.trim().uppercase(Locale.US).substringBefore('-')
        if (call.isEmpty()) return -1
        var hash = 0x73e2
        var i = 0
        while (i < call.length) {
            hash = hash xor (call[i].code shl 8)
            if (i + 1 < call.length) hash = hash xor call[i + 1].code
            i += 2
        }
        return hash and 0x7fff
    }

    fun positionPacket(
        callsign: String,
        latitude: Double,
        longitude: Double,
        comment: String
    ): String {
        val ns = if (latitude >= 0) 'N' else 'S'
        val ew = if (longitude >= 0) 'E' else 'W'
        val absLat = abs(latitude)
        val absLon = abs(longitude)
        val latDeg = absLat.toInt()
        val latMin = (absLat - latDeg) * 60.0
        val lonDeg = absLon.toInt()
        val lonMin = (absLon - lonDeg) * 60.0
        val call = callsign.trim().uppercase(Locale.US).ifBlank { "N0CALL" }
        val info = comment.trim().take(43)
        return String.format(
            Locale.US,
            "%s>APDMR,TCPIP*:!%02d%05.2f%s/%03d%05.2f%s>%s",
            call, latDeg, latMin, ns, lonDeg, lonMin, ew, info
        )
    }
}
