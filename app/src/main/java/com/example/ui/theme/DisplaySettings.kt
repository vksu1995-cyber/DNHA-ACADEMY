package com.example.ui.theme

enum class AppFontSize(val label: String, val scaleFactor: Float, val description: String) {
    SMALL("Small", 0.85f, "Smaller compact text size"),
    NORMAL("Normal", 1.0f, "Standard default text size"),
    LARGE("Large", 1.18f, "Larger text for enhanced readability"),
    EXTRA_LARGE("Extra Large", 1.35f, "Maximum text size for easy reading");

    companion object {
        fun fromName(name: String?): AppFontSize =
            entries.find { it.name.equals(name, ignoreCase = true) } ?: NORMAL
    }
}

enum class AppUiScale(val label: String, val densityFactor: Float, val description: String) {
    COMPACT("Compact", 0.82f, "High information density, smaller spacing & headers"),
    NORMAL("Normal", 1.0f, "Balanced standard padding, buttons & card spacing"),
    COMFORTABLE("Comfortable", 1.18f, "Spacious layout with generous padding & touch targets");

    companion object {
        fun fromName(name: String?): AppUiScale =
            entries.find { it.name.equals(name, ignoreCase = true) } ?: NORMAL
    }
}

enum class AppFontStyle(val label: String, val description: String) {
    DEFAULT("Modern Sans", "Clean Material Design 3 system sans-serif"),
    SERIF("Classic Serif", "Elegant serif typography"),
    MONOSPACE("Monospace", "Technical fixed-width typography");

    companion object {
        fun fromName(name: String?): AppFontStyle =
            entries.find { it.name.equals(name, ignoreCase = true) } ?: DEFAULT
    }
}
