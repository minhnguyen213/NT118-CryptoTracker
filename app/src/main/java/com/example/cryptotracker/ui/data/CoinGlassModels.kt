package com.example.cryptotracker.ui.data

import androidx.compose.ui.graphics.Color
import com.example.cryptotracker.CryptoCoin
import com.example.cryptotracker.ui.theme.ExchangeBinance
import com.example.cryptotracker.ui.theme.ExchangeBitget
import com.example.cryptotracker.ui.theme.ExchangeBybit
import com.example.cryptotracker.ui.theme.ExchangeCME
import com.example.cryptotracker.ui.theme.ExchangeOKX
import com.example.cryptotracker.ui.theme.ExchangeOther
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

enum class MarketCategory(val label: String) {
    FAVORITES("Yêu thích"),
    CRYPTO("Tiền điện tử"),
    US_STOCKS("Chứng khoán Mỹ"),
    COMMODITIES("Hàng hóa (Vàng/Bạc)"),
    ETF("Quỹ ETF")
}

enum class CryptoSector(val label: String) {
    ALL("Tất cả"),
    LAYER1("Layer 1"),
    DEFI("DeFi"),
    MEME("Meme"),
    AI("AI")
}

enum class AlertType(val key: String, val label: String) {
    PRICE("price", "Cảnh báo giá"),
    LIQUIDATION("liquidation", "Thanh lý lớn"),
    FUNDING("funding", "Biến động Funding");

    companion object {
        fun fromKey(key: String?): AlertType =
            entries.firstOrNull { it.key == key } ?: PRICE
    }
}

data class MarketAsset(
    val id: String,
    val symbol: String,
    val pairSuffix: String = "USDT",
    val name: String,
    val priceUsd: Double,
    val change24h: Double,
    val volume24hUsd: Double,
    val openInterestUsd: Double,
    val fundingRate: Double,
    val liquidation24hUsd: Double,
    val high24hUsd: Double,
    val low24hUsd: Double,
    val imageUrl: String = "",
    val category: MarketCategory = MarketCategory.CRYPTO,
    val sector: CryptoSector = CryptoSector.LAYER1,
    val tickDirection: Int = 0 // 1 = up, -1 = down, 0 = neutral
) {
    val pairDisplay: String
        get() = if (pairSuffix.isBlank()) symbol else "$symbol/$pairSuffix"
}

data class GlobalMarketStats(
    val totalOpenInterestUsd: Double = 68_420_000_000.0,
    val openInterestChange24h: Double = 4.25,
    val totalLiquidation24hUsd: Double = 246_850_000.0,
    val longLiquidation24hUsd: Double = 148_320_000.0,
    val shortLiquidation24hUsd: Double = 98_530_000.0,
    val totalVolume24hUsd: Double = 142_650_000_000.0,
    val volumeChange24h: Double = 11.48,
    val totalMarketCapUsd: Double = 2_480_000_000_000.0,
    val longRatioPercent: Float = 51.42f,
    val shortRatioPercent: Float = 48.58f,
    val fearGreedValue: Int = 62,
    val fearGreedLabelVi: String = "Tham lam",
    val altcoinSeasonIndex: Int = 42
)

data class ExchangeOpenInterest(
    val name: String,
    val openInterestUsd: Double,
    val sharePercent: Float,
    val change24h: Double,
    val color: Color
)

data class OrderBookLevel(
    val price: Double,
    val amount: Double,
    val totalUsd: Double,
    val depthFraction: Float,
    val exchange: String
)

data class LiquidationEvent(
    val time: String,
    val exchange: String,
    val pair: String,
    val isLong: Boolean,
    val price: Double,
    val valueUsd: Double
)

data class ExchangeFundingItem(
    val exchange: String,
    val ratePercent: Double,
    val predictedPercent: Double,
    val openInterestUsd: Double,
    val nextFundingCountdown: String
)

data class CandlePoint(
    val label: String,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val openInterest: Double,
    val liquidationUsd: Double,
    val isLongLiqDominant: Boolean
)

data class ExchangeLongShortItem(
    val exchange: String,
    val longPercent: Float,
    val shortPercent: Float,
    val longShortRatio: Double
)

data class EtfFlowDay(
    val dateLabel: String,
    val netFlowMillionUsd: Double,
    val ibitMillion: Double,
    val fbtcMillion: Double,
    val gbtcMillion: Double
)

data class AlertItem(
    val id: String,
    val type: AlertType,
    val exchange: String,
    val pair: String,
    val condition: String,
    val targetValue: String,
    val note: String,
    val isEnabled: Boolean,
    val createdAt: String
)

object CoinGlassMockProvider {

    fun classifySector(symbol: String): CryptoSector {
        return when (symbol.uppercase()) {
            "DOGE", "SHIB", "PEPE", "WIF", "FLOKI", "BONK", "MEME", "BRETT", "TRUMP" -> CryptoSector.MEME
            "FET", "RNDR", "RENDER", "TAO", "NEAR", "GRT", "AGIX", "WLD", "AKT", "AR", "ICP" -> CryptoSector.AI
            "UNI", "AAVE", "LINK", "MKR", "LDO", "PENDLE", "JUP", "ENA", "CRV", "SNX", "COMP", "RUNE", "INJ", "CAKE" -> CryptoSector.DEFI
            else -> CryptoSector.LAYER1
        }
    }

    fun fromCryptoCoin(coin: CryptoCoin): MarketAsset {
        val sym = (coin.symbol ?: "BTC").trim().uppercase()
        val price = if (coin.currentPrice > 0) coin.currentPrice else 1.0
        val change = coin.priceChangePercentage24h
        val vol = if (coin.totalVolume > 0) coin.totalVolume else price * 1_500_000.0
        val seed = abs(sym.hashCode())
        val oiRatio = 0.28 + (seed % 35) / 100.0
        val oi = vol * oiRatio
        val fundingBase = ((seed % 36) - 10) * 0.0012 + (change * 0.0008)
        val funding = fundingBase.coerceIn(-0.045, 0.068)
        val liq = vol * (0.0018 + (seed % 15) * 0.0002)
        val spreadFactor = (abs(change) / 100.0).coerceIn(0.015, 0.14)
        return MarketAsset(
            id = coin.id ?: sym.lowercase(),
            symbol = sym,
            pairSuffix = "USDT",
            name = coin.name ?: sym,
            priceUsd = price,
            change24h = change,
            volume24hUsd = vol,
            openInterestUsd = oi,
            fundingRate = funding,
            liquidation24hUsd = liq,
            high24hUsd = price * (1.0 + spreadFactor * 0.65),
            low24hUsd = price * (1.0 - spreadFactor * 0.55),
            imageUrl = coin.imageUrl ?: "",
            category = MarketCategory.CRYPTO,
            sector = classifySector(sym)
        )
    }

    fun fallbackCryptoAssets(): List<MarketAsset> = listOf(
        MarketAsset("bitcoin", "BTC", "USDT", "Bitcoin", 91_420.50, 2.84, 38_420_000_000.0, 29_850_000_000.0, 0.0108, 78_400_000.0, 92_350.0, 88_910.0, "", MarketCategory.CRYPTO, CryptoSector.LAYER1),
        MarketAsset("ethereum", "ETH", "USDT", "Ethereum", 3_185.40, 3.42, 21_150_000_000.0, 14_620_000_000.0, 0.0124, 52_100_000.0, 3_240.0, 3_068.0, "", MarketCategory.CRYPTO, CryptoSector.LAYER1),
        MarketAsset("solana", "SOL", "USDT", "Solana", 198.65, 5.18, 6_840_000_000.0, 4_290_000_000.0, 0.0165, 24_600_000.0, 203.40, 187.20, "", MarketCategory.CRYPTO, CryptoSector.LAYER1),
        MarketAsset("binancecoin", "BNB", "USDT", "BNB", 648.20, 1.35, 2_120_000_000.0, 1_140_000_000.0, 0.0085, 6_450_000.0, 655.0, 636.4, "", MarketCategory.CRYPTO, CryptoSector.LAYER1),
        MarketAsset("ripple", "XRP", "USDT", "XRP", 2.418, -1.62, 5_420_000_000.0, 2_890_000_000.0, -0.0042, 18_200_000.0, 2.51, 2.34, "", MarketCategory.CRYPTO, CryptoSector.LAYER1),
        MarketAsset("dogecoin", "DOGE", "USDT", "Dogecoin", 0.3485, 6.72, 4_190_000_000.0, 2_140_000_000.0, 0.0215, 19_800_000.0, 0.362, 0.321, "", MarketCategory.CRYPTO, CryptoSector.MEME),
        MarketAsset("pepe", "PEPE", "USDT", "Pepe", 0.00001842, 9.45, 2_310_000_000.0, 780_000_000.0, 0.0280, 11_400_000.0, 0.0000192, 0.0000167, "", MarketCategory.CRYPTO, CryptoSector.MEME),
        MarketAsset("chainlink", "LINK", "USDT", "Chainlink", 21.84, 4.12, 1_140_000_000.0, 690_000_000.0, 0.0112, 4_920_000.0, 22.40, 20.85, "", MarketCategory.CRYPTO, CryptoSector.DEFI),
        MarketAsset("aave", "AAVE", "USDT", "Aave", 294.50, 3.85, 620_000_000.0, 415_000_000.0, 0.0098, 2_840_000.0, 301.0, 282.1, "", MarketCategory.CRYPTO, CryptoSector.DEFI),
        MarketAsset("uniswap", "UNI", "USDT", "Uniswap", 12.64, -2.14, 540_000_000.0, 310_000_000.0, -0.0065, 2_110_000.0, 13.10, 12.28, "", MarketCategory.CRYPTO, CryptoSector.DEFI),
        MarketAsset("bittensor", "TAO", "USDT", "Bittensor", 512.80, 7.64, 495_000_000.0, 285_000_000.0, 0.0192, 5_120_000.0, 528.0, 474.0, "", MarketCategory.CRYPTO, CryptoSector.AI),
        MarketAsset("render-token", "RENDER", "USDT", "Render", 7.82, 4.95, 420_000_000.0, 240_000_000.0, 0.0135, 3_250_000.0, 8.05, 7.38, "", MarketCategory.CRYPTO, CryptoSector.AI),
        MarketAsset("fetch-ai", "FET", "USDT", "Artificial Superintelligence", 1.542, -3.28, 380_000_000.0, 195_000_000.0, -0.0088, 2_680_000.0, 1.62, 1.49, "", MarketCategory.CRYPTO, CryptoSector.AI),
        MarketAsset("sui", "SUI", "USDT", "Sui", 3.845, 8.15, 1_960_000_000.0, 1_120_000_000.0, 0.0176, 9_850_000.0, 3.96, 3.51, "", MarketCategory.CRYPTO, CryptoSector.LAYER1)
    )

    fun usStockAssets(): List<MarketAsset> = listOf(
        MarketAsset("stock_nvda", "NVDA", "USD", "NVIDIA Corp.", 138.62, 3.45, 28_400_000_000.0, 0.0, 0.0, 0.0, 140.20, 134.10, "", MarketCategory.US_STOCKS),
        MarketAsset("stock_mstr", "MSTR", "USD", "MicroStrategy", 372.40, 6.82, 9_820_000_000.0, 0.0, 0.0, 0.0, 381.00, 349.50, "", MarketCategory.US_STOCKS),
        MarketAsset("stock_coin", "COIN", "USD", "Coinbase Global", 268.15, 4.18, 4_250_000_000.0, 0.0, 0.0, 0.0, 274.80, 256.30, "", MarketCategory.US_STOCKS),
        MarketAsset("stock_aapl", "AAPL", "USD", "Apple Inc.", 232.90, 0.86, 12_100_000_000.0, 0.0, 0.0, 0.0, 234.40, 230.15, "", MarketCategory.US_STOCKS),
        MarketAsset("stock_msft", "MSFT", "USD", "Microsoft Corp.", 428.50, 1.12, 9_400_000_000.0, 0.0, 0.0, 0.0, 431.20, 422.90, "", MarketCategory.US_STOCKS),
        MarketAsset("stock_tsla", "TSLA", "USD", "Tesla Inc.", 352.80, -2.15, 22_300_000_000.0, 0.0, 0.0, 0.0, 364.50, 346.20, "", MarketCategory.US_STOCKS),
        MarketAsset("stock_mara", "MARA", "USD", "MARA Holdings", 23.45, 5.24, 1_840_000_000.0, 0.0, 0.0, 0.0, 24.10, 22.15, "", MarketCategory.US_STOCKS)
    )

    fun commodityAssets(): List<MarketAsset> = listOf(
        MarketAsset("comm_xau", "XAU", "USD", "Vàng giao ngay (Gold)", 2_684.50, 0.74, 84_500_000_000.0, 12_400_000_000.0, 0.0021, 0.0, 2_696.00, 2_661.20, "", MarketCategory.COMMODITIES),
        MarketAsset("comm_xag", "XAG", "USD", "Bạc giao ngay (Silver)", 31.42, 1.48, 14_200_000_000.0, 3_150_000_000.0, 0.0018, 0.0, 31.88, 30.84, "", MarketCategory.COMMODITIES),
        MarketAsset("comm_wti", "WTI", "USD", "Dầu thô Mỹ (Crude Oil)", 71.28, -1.12, 32_100_000_000.0, 8_920_000_000.0, -0.0015, 0.0, 72.60, 70.45, "", MarketCategory.COMMODITIES),
        MarketAsset("comm_brent", "BRENT", "USD", "Dầu Brent Biển Bắc", 74.85, -0.94, 29_400_000_000.0, 7_640_000_000.0, -0.0012, 0.0, 76.10, 74.12, "", MarketCategory.COMMODITIES),
        MarketAsset("comm_hg", "COPPER", "USD", "Đồng (High Grade Copper)", 4.215, 0.62, 6_800_000_000.0, 1_920_000_000.0, 0.0009, 0.0, 4.26, 4.17, "", MarketCategory.COMMODITIES)
    )

    fun etfAssets(): List<MarketAsset> = listOf(
        MarketAsset("etf_ibit", "IBIT", "USD", "BlackRock Bitcoin ETF", 52.14, 2.91, 3_420_000_000.0, 0.0, 0.0, 0.0, 52.80, 50.65, "", MarketCategory.ETF),
        MarketAsset("etf_fbtc", "FBTC", "USD", "Fidelity Wise Origin BTC", 79.85, 2.86, 1_180_000_000.0, 0.0, 0.0, 0.0, 80.70, 77.50, "", MarketCategory.ETF),
        MarketAsset("etf_arkb", "ARKB", "USD", "ARK 21Shares Bitcoin ETF", 91.22, 2.79, 412_000_000.0, 0.0, 0.0, 0.0, 92.10, 88.90, "", MarketCategory.ETF),
        MarketAsset("etf_bitb", "BITB", "USD", "Bitwise Bitcoin ETF", 49.76, 2.84, 298_000_000.0, 0.0, 0.0, 0.0, 50.35, 48.40, "", MarketCategory.ETF),
        MarketAsset("etf_gbtc", "GBTC", "USD", "Grayscale Bitcoin Trust", 72.40, 2.71, 385_000_000.0, 0.0, 0.0, 0.0, 73.15, 70.55, "", MarketCategory.ETF),
        MarketAsset("etf_etha", "ETHA", "USD", "BlackRock Ethereum ETF", 24.36, 3.54, 510_000_000.0, 0.0, 0.0, 0.0, 24.92, 23.48, "", MarketCategory.ETF)
    )

    fun exchangeOpenInterestList(): List<ExchangeOpenInterest> = listOf(
        ExchangeOpenInterest("Binance", 21_480_000_000.0, 31.4f, 4.82, ExchangeBinance),
        ExchangeOpenInterest("Bybit", 14_570_000_000.0, 21.3f, 5.14, ExchangeBybit),
        ExchangeOpenInterest("OKX", 10_610_000_000.0, 15.5f, 3.26, ExchangeOKX),
        ExchangeOpenInterest("CME", 9_920_000_000.0, 14.5f, 6.08, ExchangeCME),
        ExchangeOpenInterest("Bitget", 7_180_000_000.0, 10.5f, 2.95, ExchangeBitget),
        ExchangeOpenInterest("Sàn khác", 4_660_000_000.0, 6.8f, 1.42, ExchangeOther)
    )

    fun generateCandles(symbol: String, basePrice: Double, timeframe: String, count: Int = 44): List<CandlePoint> {
        val safeBase = if (basePrice > 0) basePrice else 100.0
        val seed = abs((symbol + "_" + timeframe).hashCode())
        val rng = Random(seed)
        val volScale = when (timeframe) {
            "1p" -> 0.0022
            "5p" -> 0.0045
            "15p" -> 0.008
            "1H" -> 0.014
            "4H" -> 0.025
            else -> 0.042
        }
        val rawCloses = DoubleArray(count)
        var cursor = safeBase * (0.94 + rng.nextDouble() * 0.06)
        for (i in 0 until count) {
            val drift = (safeBase - cursor) * 0.08
            val wave = sin(i * 0.42 + (seed % 7)) * safeBase * volScale * 0.35
            val shock = (rng.nextDouble() - 0.48) * safeBase * volScale
            cursor = (cursor + drift + wave + shock).coerceAtLeast(safeBase * 0.72)
            rawCloses[i] = cursor
        }
        // Align final candle cleanly to current live price
        val adjust = safeBase / rawCloses.last()
        val points = mutableListOf<CandlePoint>()
        var prevClose = rawCloses[0] * adjust
        for (i in 0 until count) {
            val close = rawCloses[i] * adjust
            val open = if (i == 0) close * (1.0 - (rng.nextDouble() - 0.5) * volScale) else prevClose
            val wickUp = (rng.nextDouble() * 0.65 + 0.15) * safeBase * volScale
            val wickDown = (rng.nextDouble() * 0.65 + 0.15) * safeBase * volScale
            val high = maxOf(open, close) + wickUp
            val low = (minOf(open, close) - wickDown).coerceAtLeast(safeBase * 0.5)
            val vol = (15_000_000.0 + rng.nextDouble() * 85_000_000.0)
            val oi = 8_000_000_000.0 + i * 45_000_000.0 + sin(i * 0.3) * 320_000_000.0
            val liq = if (rng.nextDouble() > 0.62) (rng.nextDouble() * 42_000_000.0 + 4_000_000.0) else 0.0
            points.add(
                CandlePoint(
                    label = "${i + 1}",
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = vol,
                    openInterest = oi,
                    liquidationUsd = liq,
                    isLongLiqDominant = close < open
                )
            )
            prevClose = close
        }
        return points
    }

    fun generateOrderBook(symbol: String, price: Double): Pair<List<OrderBookLevel>, List<OrderBookLevel>> {
        val safePrice = if (price > 0) price else 100.0
        val rng = Random(abs(symbol.hashCode()) + 17)
        val exchanges = listOf("Binance", "Bybit", "OKX", "Bitget")
        val step = safePrice * 0.00045
        val bidsRaw = mutableListOf<OrderBookLevel>()
        val asksRaw = mutableListOf<OrderBookLevel>()
        var maxBidTotal = 1.0
        var maxAskTotal = 1.0
        var cumBid = 0.0
        var cumAsk = 0.0

        for (i in 1..10) {
            val bidPrice = safePrice - step * i
            val bidAmount = (rng.nextDouble() * 18.0 + 1.2) * (1000.0 / safePrice.coerceAtLeast(1.0)).coerceAtLeast(0.05)
            cumBid += bidPrice * bidAmount
            maxBidTotal = maxOf(maxBidTotal, cumBid)
            bidsRaw.add(OrderBookLevel(bidPrice, bidAmount, cumBid, 0f, exchanges[i % exchanges.size]))

            val askPrice = safePrice + step * i
            val askAmount = (rng.nextDouble() * 18.0 + 1.2) * (1000.0 / safePrice.coerceAtLeast(1.0)).coerceAtLeast(0.05)
            cumAsk += askPrice * askAmount
            maxAskTotal = maxOf(maxAskTotal, cumAsk)
            asksRaw.add(OrderBookLevel(askPrice, askAmount, cumAsk, 0f, exchanges[(i + 1) % exchanges.size]))
        }
        val bids = bidsRaw.map { it.copy(depthFraction = (it.totalUsd / maxBidTotal).toFloat().coerceIn(0.08f, 1f)) }
        val asks = asksRaw.map { it.copy(depthFraction = (it.totalUsd / maxAskTotal).toFloat().coerceIn(0.08f, 1f)) }
        return bids to asks
    }

    fun generateLiquidations(symbol: String, price: Double): List<LiquidationEvent> {
        val safePrice = if (price > 0) price else 100.0
        val rng = Random(abs(symbol.hashCode()) + 99)
        val exchanges = listOf("Binance", "Bybit", "OKX", "Bitget", "HTX")
        val times = listOf("09:20:41", "09:19:55", "09:18:12", "09:16:04", "09:14:29", "09:11:48", "09:08:33", "09:05:19")
        return times.mapIndexed { idx, time ->
            val isLong = rng.nextBoolean()
            val offset = (rng.nextDouble() - 0.5) * 0.004 * safePrice
            val value = 48_000.0 + rng.nextDouble() * 1_850_000.0
            LiquidationEvent(
                time = time,
                exchange = exchanges[idx % exchanges.size],
                pair = "${symbol.uppercase()}/USDT",
                isLong = isLong,
                price = safePrice + offset,
                valueUsd = value
            )
        }
    }

    fun generateExchangeFunding(symbol: String, baseRate: Double): List<ExchangeFundingItem> {
        val rng = Random(abs(symbol.hashCode()) + 53)
        val exchanges = listOf("Binance", "Bybit", "OKX", "Bitget", "dYdX", "Gate")
        val ois = listOf(8_420_000_000.0, 5_810_000_000.0, 4_120_000_000.0, 2_760_000_000.0, 1_190_000_000.0, 940_000_000.0)
        return exchanges.mapIndexed { idx, ex ->
            val delta = (rng.nextDouble() - 0.45) * 0.008
            val rate = (baseRate + delta).coerceIn(-0.05, 0.08)
            val predicted = (rate + (rng.nextDouble() - 0.5) * 0.004).coerceIn(-0.05, 0.08)
            ExchangeFundingItem(
                exchange = ex,
                ratePercent = rate,
                predictedPercent = predicted,
                openInterestUsd = ois[idx],
                nextFundingCountdown = "02:39:14"
            )
        }
    }

    fun exchangeLongShortList(timeframe: String): List<ExchangeLongShortItem> {
        val shift = when (timeframe) {
            "5p" -> 1.8f
            "15p" -> 0.9f
            "1H" -> 0.0f
            "4H" -> -1.4f
            else -> 2.3f
        }
        val base = listOf(
            "Binance" to 52.4f,
            "Bybit" to 50.8f,
            "OKX" to 49.3f,
            "Bitget" to 53.1f,
            "Gate" to 48.6f,
            "HTX" to 51.7f
        )
        return base.map { (ex, l) ->
            val longP = (l + shift).coerceIn(38f, 64f)
            val shortP = 100f - longP
            ExchangeLongShortItem(ex, longP, shortP, (longP / shortP).toDouble())
        }
    }

    fun etfFlowsHistory(): List<EtfFlowDay> = listOf(
        EtfFlowDay("10/12", 412.6, 325.4, 118.2, -31.0),
        EtfFlowDay("11/12", 284.1, 219.0, 96.5, -31.4),
        EtfFlowDay("12/12", -128.4, 42.1, -64.0, -106.5),
        EtfFlowDay("13/12", 538.9, 410.5, 162.8, -34.4),
        EtfFlowDay("14/12", 196.2, 168.4, 54.0, -26.2),
        EtfFlowDay("15/12", -76.5, 28.0, -41.5, -63.0),
        EtfFlowDay("16/12", 624.8, 492.3, 174.5, -42.0)
    )

    fun defaultAlerts(): List<AlertItem> = listOf(
        AlertItem(
            id = "alert_btc_price",
            type = AlertType.PRICE,
            exchange = "Binance",
            pair = "BTC/USDT",
            condition = "Vượt lên trên",
            targetValue = "$95,000",
            note = "Cảnh báo đột phá vùng kháng cự tâm lý",
            isEnabled = true,
            createdAt = "Hôm nay, 08:15"
        ),
        AlertItem(
            id = "alert_eth_liq",
            type = AlertType.LIQUIDATION,
            exchange = "Tất cả sàn",
            pair = "ETH/USDT",
            condition = "Thanh lý lớn vượt",
            targetValue = "$15,000,000",
            note = "Theo dõi cụm thanh lý đòn bẩy 50x trong 5 phút",
            isEnabled = true,
            createdAt = "Hôm nay, 07:40"
        ),
        AlertItem(
            id = "alert_sol_funding",
            type = AlertType.FUNDING,
            exchange = "Bybit",
            pair = "SOL/USDT",
            condition = "Funding Rate vượt",
            targetValue = "+0,0300%",
            note = "Cảnh báo thị trường quá nóng phía Long",
            isEnabled = true,
            createdAt = "Hôm qua, 22:10"
        ),
        AlertItem(
            id = "alert_btc_drop",
            type = AlertType.PRICE,
            exchange = "OKX",
            pair = "BTC/USDT",
            condition = "Giảm xuống dưới",
            targetValue = "$86,500",
            note = "Kiểm tra vùng hỗ trợ thanh khoản dưới",
            isEnabled = false,
            createdAt = "15/12, 19:30"
        )
    )
}
