package com.tycoon.trading

import android.content.Context
import androidx.compose.runtime.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.*
import kotlin.random.Random

data class Market(val name: String, val base: Double, val vol: Double, val spread: Double, val level: Int)
data class Candle(val o: Double, val h: Double, val l: Double, val c: Double)
data class Trade(val m: Int, val dir: Int, val stake: Double, val entry: Double, val sl: Double, val tp: Double)
data class Item(val name: String, val cost: Int, val level: Int)

val markets = listOf(Market("EURUSD", 1.09, .00025, .00008, 1), Market("GBPUSD", 1.27, .0003, .0001, 2),
    Market("XAUUSD", 2400.0, .0005, .3, 3), Market("NAS100", 18500.0, .0006, 2.0, 5), Market("BTCUSD", 65000.0, .001, 20.0, 7))
val businesses = listOf(Item("Trading community", 500, 3), Item("Education company", 2500, 6),
    Item("Research studio", 10000, 10), Item("Fintech company", 50000, 15))
val shop = listOf(Item("Better smartphone", 200, 1), Item("Gaming computer", 1200, 4), Item("Trading monitors", 2000, 6),
    Item("Office upgrade", 8000, 10), Item("Apartment", 40000, 15), Item("Luxury car", 100000, 20))
const val HISTORY = 14400

class Game(context: Context) {
    private val prefs = context.getSharedPreferences("save", Context.MODE_PRIVATE)
    var cash by mutableDoubleStateOf(0.0)
    var capital by mutableDoubleStateOf(0.0)
    var xp by mutableIntStateOf(0)
    var t by mutableIntStateOf(HISTORY)
    var news by mutableStateOf("Markets are calm.")
    var message by mutableStateOf("You start with $0. Study and take quizzes to earn your first capital.")
    val open = mutableStateListOf<Trade>()
    val log = mutableStateListOf<String>()
    val owned = mutableStateListOf<String>()
    // counters: today's missions, lifetime stats, weekly profit
    val stats = mutableStateMapOf<String, Double>()
    private var seed = Random.nextInt()
    private val data = List(markets.size) { arrayOfNulls<Candle>(HISTORY) }

    init {
        val saved = prefs.getString("game", null)
        if (saved != null) runCatching {
            val j = JSONObject(saved)
            seed = j.getInt("seed"); t = j.getInt("t"); cash = j.getDouble("cash"); capital = j.getDouble("capital"); xp = j.getInt("xp")
            j.getJSONArray("open").let { a -> repeat(a.length()) { val x = a.getJSONArray(it)
                open.add(Trade(x.getInt(0), x.getInt(1), x.getDouble(2), x.getDouble(3), x.getDouble(4), x.getDouble(5))) } }
            j.getJSONArray("log").let { a -> repeat(a.length()) { log.add(a.getString(it)) } }
            j.getJSONArray("owned").let { a -> repeat(a.length()) { owned.add(a.getString(it)) } }
            j.getJSONObject("stats").let { o -> o.keys().forEach { stats[it] = o.getDouble(it) } }
        }
        // Rebuild the market from its seed, so it resumes exactly where it stopped.
        markets.indices.forEach { m ->
            var price = markets[m].base
            for (i in 0 until t) { val c = candle(m, i, price); price = c.c; data[m][i % HISTORY] = c }
        }
        newDay()
    }

    private fun candle(m: Int, i: Int, o: Double): Candle {
        val r = Random(seed + i * 31 + m * 1000003)
        val v = markets[m].vol
        val shock = if (i % 90 == 0) (r.nextDouble() - .5) * v * 12 else 0.0
        val c = o * exp((r.nextDouble() - .5) * v * 3 + shock + ln(markets[m].base / o) * .001)
        return Candle(o, max(o, c) * (1 + r.nextDouble() * v), min(o, c) * (1 - r.nextDouble() * v), c)
    }

    fun price(m: Int) = data[m][(t - 1) % HISTORY]!!.c
    fun candles(m: Int, tf: Int, count: Int = 40): List<Candle> {
        val start = (t - 1) / tf * tf - (count - 1) * tf
        return (0 until count).mapNotNull { n ->
            val part = (start + n * tf until min(start + (n + 1) * tf, t)).filter { it >= t - HISTORY && it >= 0 }.map { data[m][it % HISTORY]!! }
            if (part.isEmpty()) null else Candle(part.first().o, part.maxOf { it.h }, part.minOf { it.l }, part.last().c)
        }
    }

    val level get() = min(30, 1 + sqrt(xp / 50.0).toInt())
    val netWorth get() = cash + capital + open.sumOf { it.stake + pnl(it) } +
        (shop + businesses).filter { it.name in owned }.sumOf { it.cost * 0.7 }
    fun stat(k: String) = stats[k] ?: 0.0
    private fun add(k: String, v: Double = 1.0) { stats[k] = stat(k) + v }
    private fun gain(n: Int) { xp += n * (10 + owned.count { o -> shop.any { it.name == o } }) / 10 }
    private fun note(s: String) { message = s; log.add(0, s); while (log.size > 60) log.removeAt(log.lastIndex) }

    private fun newDay() {
        val day = LocalDate.now().toEpochDay()
        if (stat("day") != day.toDouble()) {
            listOf("trades", "study", "quiz", "profit", "claim0", "claim1", "claim2", "claim3").forEach { stats.remove(it) }
            stats["day"] = day.toDouble()
        }
        val week = (day / 7).toDouble()
        if (stat("week") != week) {
            if (stat("week") > 0 && stat("weekProfit") > rivals(stat("week")).maxOf { it.second }) {
                add("trophies"); cash += 500; gain(200); note("You won the weekly cup: +$500")
            }
            stats["week"] = week; stats["weekProfit"] = 0.0
        }
    }

    fun rivals(week: Double = stat("week")) = listOf("Ava Bot", "Kenji Bot", "Zara Bot", "Max Bot")
        .mapIndexed { i, n -> n to Random(week.toInt() * 10 + i).nextDouble(20.0, 150.0 * (i + 1)) }

    fun tick() {
        val i = t
        markets.indices.forEach { m -> data[m][i % HISTORY] = candle(m, i, price(m)) }
        t = i + 1
        if (i % 90 == 0) news = listOf("Central bank surprises traders", "Jobs report shakes markets", "Tech earnings stir NAS100",
            "Gold demand shifts", "Crypto regulation rumour")[Random(seed + i).nextInt(5)]
        open.toList().forEach { x ->
            val p = price(x.m)
            if (pnl(x) <= -x.stake || (p - x.sl) * x.dir <= 0 || (p - x.tp) * x.dir >= 0) close(x)
        }
        if (i % 10 == 0) { newDay(); save() }
    }

    fun pnl(x: Trade) = x.stake * 100 * x.dir * (price(x.m) - x.dir * markets[x.m].spread / 2 - x.entry) / x.entry

    fun trade(m: Int, dir: Int, stake: Double, slPct: Double, tpPct: Double) {
        if (level < markets[m].level) { message = "${markets[m].name} unlocks at level ${markets[m].level}"; return }
        if (capital < stake) { message = "Not enough capital. Deposit from your wallet on Home."; return }
        capital -= stake
        val e = price(m) + dir * markets[m].spread / 2
        open.add(Trade(m, dir, stake, e, e * (1 - dir * slPct / 100), e * (1 + dir * tpPct / 100)))
        note("Opened ${if (dir > 0) "BUY" else "SELL"} ${markets[m].name} $${stake.toInt()}"); save()
    }

    fun close(x: Trade) {
        if (!open.remove(x)) return
        val result = max(pnl(x) - x.stake * .01, -x.stake)
        capital += x.stake + result
        add("trades"); add("total"); add("profit", result); add("weekProfit", result)
        if (result > 0) add("wins")
        gain(if (result > 0) 30 else 10)
        note("Closed ${markets[x.m].name}: ${money(result)}"); save()
    }

    fun move(amount: Double) { // positive deposits into trading, negative withdraws
        val a = if (amount > 0) min(amount, cash) else max(amount, -capital)
        cash -= a; capital += a; save()
    }

    fun study() { add("study"); if (stat("study") <= 10) { cash += 10; gain(10) }; save() }
    fun answer(correct: Boolean) {
        if (!correct) { message = "Not quite. Try again."; return }
        add("quiz"); add("answered")
        if (stat("quiz") <= 10) { cash += 25; gain(20); message = "Correct: +$25" } else message = "Correct. Daily quiz pay limit reached."
        save()
    }

    fun missions() = listOf(Triple("Complete 3 trades", stat("trades"), 3.0), Triple("Study 5 patterns", stat("study"), 5.0),
        Triple("Pass 3 quiz questions", stat("quiz"), 3.0), Triple("Make $20 profit today", stat("profit"), 20.0))
    fun claim(i: Int) { if (stat("claim$i") == 0.0) { add("claim$i"); cash += 50; gain(50); note("Mission reward: +$50"); save() } }

    fun buy(item: Item) {
        if (item.name in owned || level < item.level || cash < item.cost) return
        cash -= item.cost; owned.add(item.name); gain(50); note("Bought ${item.name}")
        if (item in businesses) stats["collected"] = System.currentTimeMillis().toDouble()
        save()
    }
    // Each business earns 1% of its cost per hour, stored for up to 8 hours.
    fun income(): Double {
        val hours = min(8.0, (System.currentTimeMillis() - stat("collected")) / 3_600_000.0)
        return businesses.filter { it.name in owned }.sumOf { it.cost * .01 * hours }
    }
    fun collect() { val v = income(); cash += v; stats["collected"] = System.currentTimeMillis().toDouble(); note("Collected ${money(v)}"); save() }

    fun achievements() = listOf("First Trade" to (stat("total") >= 1), "First Profitable Trade" to (stat("wins") >= 1),
        "$1,000 Net Worth" to (netWorth >= 1000), "$10,000 Net Worth" to (netWorth >= 10000), "Millionaire" to (netWorth >= 1e6),
        "Empire Builder" to businesses.all { it.name in owned }, "Trading Tycoon" to (level == 30))

    fun save() {
        val j = JSONObject().put("seed", seed).put("t", t).put("cash", cash).put("capital", capital).put("xp", xp)
            .put("open", JSONArray(open.map { JSONArray(listOf(it.m, it.dir, it.stake, it.entry, it.sl, it.tp)) }))
            .put("log", JSONArray(log.toList())).put("owned", JSONArray(owned.toList())).put("stats", JSONObject(stats.toMap()))
        prefs.edit().putString("game", j.toString()).apply()
    }
}

fun money(v: Double) = (if (v < 0) "-$" else "$") + "%,.2f".format(abs(v))
