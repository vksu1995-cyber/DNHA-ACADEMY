package com.example.data.local

import com.example.data.model.BusRouteRecord

/**
 * Authoritative Repository of DENSO HARYANA PVT. LTD. (DNHA) Bus Routes & Stoppages
 * Replaced and completely wiped clean of old data, containing strictly the 46 routes
 * extracted page-by-page, column-by-column, row-by-row from the authoritative PDF rosters:
 * 1. G SHIFT (13 Routes - Page 1 to 13 of G Shift Roster)
 * 2. A SHIFT (12 Routes - Pages from Shift Roster)
 * 3. B SHIFT (12 Routes - Pages from Shift Roster)
 * 4. C SHIFT (9 Routes - Pages from Shift Roster)
 */
object BusRouteDataSeeder {

    fun getAllRoutes(): List<BusRouteRecord> {
        return BusRouteGShiftSeeder.getRoutes() +
                BusRouteAShiftSeeder.getRoutes() +
                BusRouteBShiftSeeder.getRoutes() +
                BusRouteCShiftSeeder.getRoutes()
    }
}
