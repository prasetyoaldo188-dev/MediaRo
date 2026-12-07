package id.my.mediaro.domain.model

enum class ThemePalette(val storageValue: String) {
    DYNAMIC("dynamic"),
    OCEAN("ocean"),
    MIDNIGHT("midnight"),
    SUNSET("sunset"),
    ;

    companion object {
        fun fromStorageValue(value: String?): ThemePalette =
            entries.firstOrNull { it.storageValue == value } ?: DYNAMIC
    }
}
