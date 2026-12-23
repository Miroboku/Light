package ua.kyiv.svitlo.data

object Config {
    const val DEFAULT_GROUP = "GPV1.1"
    const val MIRROR_URL = "https://raw.githubusercontent.com/Baskerville42/outage-data-ua/main/data/kyiv.json"
    const val MIRROR_REPO_URL = "https://github.com/Baskerville42/outage-data-ua"
    const val DTEK_SITE_URL = "https://www.dtek-kem.com.ua/ua/shutdowns"

    const val REFRESH_INTERVAL_MS = 5 * 60 * 1000L
    const val FETCH_TIMEOUT_MS = 20_000
    const val MIRROR_STALE_MS = 60 * 60 * 1000L
    const val HISTORY_DAYS = 60
}
