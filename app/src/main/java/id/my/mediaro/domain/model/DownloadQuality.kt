package id.my.mediaro.domain.model

enum class DownloadQuality(val storageValue: String) {
    BEST("best"),
    SAVER("saver"),
    ;

    companion object {
        fun fromStorageValue(value: String?): DownloadQuality =
            entries.firstOrNull { it.storageValue == value } ?: BEST
    }
}
