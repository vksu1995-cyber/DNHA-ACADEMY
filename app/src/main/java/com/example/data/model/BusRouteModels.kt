package com.example.data.model

/**
 * Standard Shifts for DENSO HARYANA PVT. LTD. (DNHA)
 */
enum class BusShift(
    val code: String,
    val displayName: String,
    val arrivalTime: String,
    val description: String
) {
    A("A", "A Shift", "05:40 AM", "Morning Shift (Arrival DNHA: 05:40 AM)"),
    B("B", "B Shift", "01:55 PM", "Afternoon Shift (Arrival DNHA: 01:55 PM)"),
    C("C", "C Shift", "10:10 PM", "Night Shift (Arrival DNHA: 10:10 PM)"),
    G("G", "G Shift", "08:10 AM", "General Shift (Arrival DNHA: 08:10 AM)");

    companion object {
        fun fromCode(code: String?): BusShift? {
            if (code == null) return null
            val clean = code.trim().uppercase()
            return entries.find { it.code == clean || it.displayName.equals(code, ignoreCase = true) }
        }
    }
}

/**
 * Represents an individual sequenced bus stop along a specific route.
 */
data class BusStop(
    val sequence: Int,
    val stopName: String,
    val landmark: String = "",
    val rawTime: String,
    val normalizedTime: String,
    val isDropOnly: Boolean = false,
    val isPickupOnly: Boolean = false,
    val stopRemark: String = "",
    val specialNote: String = ""
)

/**
 * Represents a complete structured Bus Route record extracted directly from the official PDF documents.
 */
data class BusRouteRecord(
    val id: String,
    val shift: BusShift,
    val routeNumber: String,
    val routeName: String, // Bus location / Route description
    val stops: List<BusStop>,
    val vehicleCapacity: String = "",
    val vehicleNumber: String = "",
    val transportName: String = "",
    val transportCategory: String = "", // "Sea Hawk", "Rajeev Travels", "Expatria"
    val driverSupervisorName: String = "",
    val driverSupervisorNumber: String = "",
    val driverName: String = "",
    val driverContact: String = "",
    val supervisorName: String = "",
    val supervisorContact: String = "",
    val coordinatorName: String = "",
    val coordinatorContact: String = "",
    val destination: String = "DNHA",
    val destinationTime: String = "",
    val destinationRawTime: String = "",
    val sourceDocument: String = "Authoritative PDF Roster",
    val sourcePage: Int = 1,
    val effectiveDate: String = "",
    val notes: String = "",
    val isAlternativeRoster: Boolean = false,
    val isAdminModified: Boolean = false,
    val lastModifiedAt: Long = 0L
) {
    /**
     * Helper to resolve primary contact information for one-click calling.
     */
    val effectiveContact: Pair<String, String>?
        get() {
            return when {
                driverSupervisorNumber.isNotBlank() -> Pair(driverSupervisorName.ifBlank { "Supervisor/Driver" }, driverSupervisorNumber)
                driverContact.isNotBlank() -> Pair(driverName.ifBlank { "Driver" }, driverContact)
                supervisorContact.isNotBlank() -> Pair(supervisorName.ifBlank { "Supervisor" }, supervisorContact)
                coordinatorContact.isNotBlank() -> Pair(coordinatorName.ifBlank { "Coordinator" }, coordinatorContact)
                else -> null
            }
        }
}

/**
 * Search result linking a matched stoppage with its route context.
 */
data class BusStopSearchResult(
    val route: BusRouteRecord,
    val stop: BusStop,
    val shift: BusShift,
    val matchType: String = "EXACT" // "EXACT", "PREFIX", "SUBSTRING", "FUZZY", "ALL"
)

/**
 * Shift-wise statistical breakdown for administrative reporting.
 */
data class ShiftSummary(
    val shift: BusShift,
    val routeCount: Int,
    val vehicleCount: Int,
    val stopCount: Int
)

/**
 * Quality and validation report for administrator oversight as mandated by section 24.
 */
data class BusRouteValidationReport(
    val totalShifts: Int,
    val totalRoutes: Int,
    val totalVehicles: Int,
    val totalStoppages: Int,
    val recordsRequiringReview: Int,
    val recordsValidated: Int,
    val routesWithDriver: Int,
    val routesWithSupervisor: Int,
    val routesWithVehicleNo: Int,
    val routesWithCoordinator: Int,
    val shiftSummaries: List<ShiftSummary>,
    val warningsOrNotes: List<String>
)
