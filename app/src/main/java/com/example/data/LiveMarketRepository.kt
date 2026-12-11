package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class LiveFeedSnapshot(
    val eurRonRate: Double?,
    val usdRonRate: Double?,
    val spotCurve: List<SpotSlot>?,
    val equityUpdates: Map<String, LiveEquityPayload>,
    val syncedTimeLabel: String
)

data class LiveEquityPayload(
    val lastPrice: Double,
    val changePercent: Double,
    val intradayPrices: List<Double>
)

class LiveMarketRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetchAllFeeds(
        tickers: List<String>,
        fallbackEurRon: Double
    ): LiveFeedSnapshot = withContext(Dispatchers.IO) {
        val fxDeferred = async { fetchFxRates() }
        val renDeferred = async { fetchRenewableShareRo() }
        val equitiesDeferred = tickers.map { ticker ->
            async { ticker to fetchYahooQuote(ticker) }
        }

        val fx = fxDeferred.await()
        val eurRon = fx?.first ?: fallbackEurRon
        val usdRon = fx?.second
        val renShare = renDeferred.await()
        val spotCurve = fetchEnergyChartsPzuRo(eurRon, renShare)
        val equityMap = equitiesDeferred.awaitAll()
            .mapNotNull { (ticker, payload) -> payload?.let { ticker to it } }
            .toMap()

        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
        LiveFeedSnapshot(
            eurRonRate = fx?.first,
            usdRonRate = usdRon,
            spotCurve = spotCurve,
            equityUpdates = equityMap,
            syncedTimeLabel = timeFormat.format(Date())
        )
    }

    private fun fetchFxRates(): Pair<Double, Double>? {
        val body = executeGet("https://api.frankfurter.app/latest?from=EUR&to=RON,USD") ?: return null
        return runCatching {
            val json = JSONObject(body)
            val rates = json.getJSONObject("rates")
            val eurToRon = rates.getDouble("RON")
            val eurToUsd = rates.getDouble("USD")
            if (eurToRon <= 0.0 || eurToUsd <= 0.0) return null
            eurToRon to (eurToRon / eurToUsd)
        }.getOrNull()
    }

    private fun fetchRenewableShareRo(): List<Double>? {
        val body = executeGet("https://api.energy-charts.info/ren_share_forecast?country=ro") ?: return null
        return runCatching {
            val json = JSONObject(body)
            val arr = json.optJSONArray("ren_share") ?: return null
            val values = mutableListOf<Double>()
            for (i in 0 until arr.length()) {
                val v = arr.optDouble(i, Double.NaN)
                if (!v.isNaN()) values.add(v.coerceIn(0.0, 100.0))
            }
            if (values.size >= 12) values else null
        }.getOrNull()
    }

    private fun fetchEnergyChartsPzuRo(
        eurRonRate: Double,
        renShareRaw: List<Double>?
    ): List<SpotSlot>? {
        val body = executeGet("https://api.energy-charts.info/price?bzn=RO") ?: return null
        return runCatching {
            val json = JSONObject(body)
            val pricesJson: JSONArray = json.optJSONArray("price") ?: return null
            val eurMwhList = mutableListOf<Double>()
            for (i in 0 until pricesJson.length()) {
                val p = pricesJson.optDouble(i, Double.NaN)
                if (!p.isNaN()) eurMwhList.add(p)
            }
            if (eurMwhList.size < 20) return null

            val normalized96 = resampleTo96(eurMwhList)
            val ren96 = if (renShareRaw != null) resampleTo96(renShareRaw) else null

            normalized96.mapIndexed { idx, eurMwh ->
                val hour = idx / 4
                val minute = (idx % 4) * 15
                val ronKwh = (eurMwh / 1000.0) * eurRonRate
                val ren = ren96?.getOrNull(idx) ?: estimateSolarRenShare(idx)
                SpotSlot(
                    index = idx,
                    timeLabel = String.format(Locale.US, "%02d:%02d", hour, minute),
                    priceEurMwh = (eurMwh * 10.0).roundToInt() / 10.0,
                    priceRonKwh = (ronKwh * 1000.0).roundToInt() / 1000.0,
                    renewableSharePercent = (ren * 10.0).roundToInt() / 10.0
                )
            }
        }.getOrNull()
    }

    private fun fetchYahooQuote(symbol: String): LiveEquityPayload? {
        val url = "https://query1.finance.yahoo.com/v8/finance/chart/$symbol?range=1d&interval=15m"
        val body = executeGet(url) ?: return null
        return runCatching {
            val root = JSONObject(body)
            val result = root.getJSONObject("chart")
                .getJSONArray("result")
                .getJSONObject(0)
            val meta = result.getJSONObject("meta")
            val lastPrice = meta.optDouble("regularMarketPrice", Double.NaN)
            val prevClose = meta.optDouble(
                "chartPreviousClose",
                meta.optDouble("previousClose", lastPrice)
            )
            if (lastPrice.isNaN() || lastPrice <= 0.0) return null

            val changePct = if (!prevClose.isNaN() && prevClose > 0.0) {
                ((lastPrice - prevClose) / prevClose) * 100.0
            } else {
                0.0
            }

            val closes = mutableListOf<Double>()
            val quoteArr = result.optJSONObject("indicators")?.optJSONArray("quote")
            if (quoteArr != null && quoteArr.length() > 0) {
                val closeArr = quoteArr.getJSONObject(0).optJSONArray("close")
                if (closeArr != null) {
                    for (i in 0 until closeArr.length()) {
                        val c = closeArr.optDouble(i, Double.NaN)
                        if (!c.isNaN() && c > 0.0) closes.add(c)
                    }
                }
            }
            if (closes.size < 2) {
                closes.clear()
                closes.add(if (prevClose > 0.0) prevClose else lastPrice)
                closes.add(lastPrice)
            }

            LiveEquityPayload(
                lastPrice = lastPrice,
                changePercent = changePct,
                intradayPrices = closes.takeLast(28)
            )
        }.getOrNull()
    }

    private fun executeGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "VoltGridRO-Android/1.0")
            .header("Accept", "application/json")
            .build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()
            }
        }.getOrNull()
    }

    private fun resampleTo96(source: List<Double>): List<Double> {
        if (source.size == 96) return source
        if (source.size > 96) return source.take(96)
        return List(96) { idx ->
            val pos = idx.toDouble() * (source.size - 1).toDouble() / 95.0
            val lo = pos.toInt().coerceIn(0, source.lastIndex)
            val hi = (lo + 1).coerceIn(0, source.lastIndex)
            val frac = pos - lo
            source[lo] + (source[hi] - source[lo]) * frac
        }
    }

    private fun estimateSolarRenShare(slotIndex: Int): Double {
        val hour = slotIndex / 4.0
        val solarBell = kotlin.math.exp(-((hour - 13.0) * (hour - 13.0)) / 14.0)
        return (21.5 + solarBell * 34.0).coerceIn(15.0, 72.0)
    }
}
