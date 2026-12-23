package com.tycoon.trading

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

val Gold = Color(0xFFE8B84A)
val Green = Color(0xFF2FD08A)
val Red = Color(0xFFF2555A)

class MainActivity : ComponentActivity() {
    private lateinit var game: Game
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        game = Game(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Color(0xFF050914),
                surface = Color(0xFF0A1022), surfaceVariant = Color(0xFF131C36), secondaryContainer = Color(0xFF2B2A26))) { App(game) }
        }
    }
    override fun onStop() { super.onStop(); game.save() }
}

@Composable fun App(g: Game) {
    var tab by remember { mutableIntStateOf(0) }
    var market by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); g.tick() } }
    Scaffold(bottomBar = {
        NavigationBar {
            listOf("🏠" to "Home", "📊" to "Markets", "💹" to "Trade", "🏛" to "Empire", "👤" to "Profile").forEachIndexed { i, (icon, name) ->
                NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(icon) }, label = { Text(name) })
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Text(g.message, Modifier.padding(12.dp), color = Gold)
            Crossfade(tab, label = "tab") { page ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp), Arrangement.spacedBy(10.dp)) {
                    when (page) {
                        0 -> Home(g)
                        1 -> Markets(g) { market = it; tab = 2 }
                        2 -> TradeScreen(g, market) { market = it }
                        3 -> Empire(g)
                        else -> Profile(g)
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) = Card(Modifier.fillMaxWidth(), RoundedCornerShape(14.dp)) {
    Column(Modifier.padding(14.dp), Arrangement.spacedBy(6.dp)) {
        Text(title, color = Gold, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable fun Line(text: String, button: String? = null, enabled: Boolean = true, onClick: () -> Unit = {}) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f))
        if (button != null) Button(onClick, enabled = enabled) { Text(button) }
    }

@Composable fun <T> Chips(options: List<T>, selected: T, label: (T) -> String, pick: (T) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
        options.forEach { FilterChip(selected == it, { pick(it) }, { Text(label(it)) }) }
    }

val patterns = listOf("Doji: open and close are nearly equal, showing indecision.",
    "Hammer: small body, long lower wick. Sellers pushed down, buyers answered.",
    "Shooting star: long upper wick after a rise. Buyers may be tiring.",
    "Bullish engulfing: a green body covers the prior red body.",
    "Bearish engulfing: a red body covers the prior green body.")
val quiz = listOf("What limits your loss on a trade?" to listOf("Stop loss", "Take profit", "Spread"),
    "Which shows indecision?" to listOf("Doji", "Engulfing", "Hammer"),
    "A SELL trade profits when price…" to listOf("Falls", "Rises", "Stays flat"),
    "A sensible risk per trade is…" to listOf("1–2% of capital", "50% of capital", "All of it"),
    "The spread is…" to listOf("The buy/sell price gap", "Your profit", "A chart type"))

@Composable fun Home(g: Game) {
    Panel("Net worth") {
        Text(money(g.netWorth), fontSize = 34.sp, fontWeight = FontWeight.Black)
        Line("Wallet ${money(g.cash)}\nTrading capital ${money(g.capital)}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ g.move(100.0) }, enabled = g.cash > 0) { Text("Deposit $100") }
            OutlinedButton({ g.move(-100.0) }, enabled = g.capital > 0) { Text("Withdraw $100") }
        }
        Text("Level ${g.level} of 30, ${g.xp} XP")
        LinearProgressIndicator(progress = { if (g.level == 30) 1f else {
            val from = 50f * (g.level - 1) * (g.level - 1)
            (g.xp - from) / (50f * g.level * g.level - from) } }, modifier = Modifier.fillMaxWidth())
    }
    Panel("Daily missions") {
        g.missions().forEachIndexed { i, (name, have, need) ->
            val claimed = g.stat("claim$i") > 0
            Line("$name (${have.coerceIn(0.0, need).toInt()}/${need.toInt()})", if (claimed) "Done" else "Claim $50", !claimed && have >= need) { g.claim(i) }
        }
    }
    var p by remember { mutableIntStateOf(0) }
    Panel("Pattern study") { Line(patterns[p]); Button({ g.study(); p = (p + 1) % patterns.size }) { Text("Mark as studied") } }
    var q by remember { mutableIntStateOf(0) }
    Panel("Risk and trading quiz") {
        val (question, answers) = quiz[q]
        Text(question)
        remember(q) { answers.shuffled() }.forEach { a ->
            OutlinedButton({ val ok = a == answers[0]; g.answer(ok); if (ok) q = (q + 1) % quiz.size }, Modifier.fillMaxWidth()) { Text(a) }
        }
    }
    Panel("Market news") { Text("Open 24/7 (simulated). ${g.news}") }
    Panel("Recent transactions") { if (g.log.isEmpty()) Text("Nothing yet.") else g.log.take(5).forEach { Text(it) } }
}

@Composable fun Markets(g: Game, pick: (Int) -> Unit) = markets.forEachIndexed { i, m ->
    Panel(m.name) {
        val unlocked = g.level >= m.level
        Line(price(g.price(i)) + if (unlocked) "" else "\nUnlocks at level ${m.level}", "Open chart") { pick(i) }
        Chart(g, i, 5, false, 70)
    }
}

fun price(v: Double) = if (v < 10) "%.5f".format(v) else "%,.2f".format(v)

@Composable fun Chart(g: Game, m: Int, tf: Int, average: Boolean, height: Int) = Canvas(Modifier.fillMaxWidth().height(height.dp)) {
    val c = g.candles(m, tf)
    val hi = c.maxOf { it.h }
    val range = (hi - c.minOf { it.l }).coerceAtLeast(1e-9)
    val w = size.width / c.size
    fun y(v: Double) = ((hi - v) / range * size.height).toFloat()
    c.forEachIndexed { i, k ->
        val color = if (k.c >= k.o) Green else Red
        val x = i * w + w / 2
        drawLine(color, Offset(x, y(k.h)), Offset(x, y(k.l)), 2f)
        drawRect(color, Offset(x - w * .35f, y(maxOf(k.o, k.c))), Size(w * .7f, maxOf(2f, y(minOf(k.o, k.c)) - y(maxOf(k.o, k.c)))))
        if (average && i >= 10) {
            fun avg(end: Int) = c.subList(end - 9, end + 1).sumOf { it.c } / 10
            drawLine(Gold, Offset(x - w, y(avg(i - 1))), Offset(x, y(avg(i))), 3f)
        }
    }
    g.open.filter { it.m == m }.forEach { drawLine(Color.White, Offset(0f, y(it.entry)), Offset(size.width, y(it.entry)), 1f) }
}

@Composable fun TradeScreen(g: Game, m: Int, pick: (Int) -> Unit) {
    var tf by remember { mutableIntStateOf(1) }
    var stake by remember { mutableDoubleStateOf(25.0) }
    var sl by remember { mutableDoubleStateOf(0.3) }
    var tp by remember { mutableDoubleStateOf(0.6) }
    var average by remember { mutableStateOf(false) }
    Chips(markets.indices.toList(), m, { markets[it].name }, pick)
    Panel("${markets[m].name}  ${price(g.price(m))}") {
        Chart(g, m, tf, average, 240)
        val needs = mapOf(1 to 1, 5 to 1, 15 to 2, 60 to 3, 240 to 5)
        Chips(needs.keys.toList(), tf, { if (g.level < needs.getValue(it)) "🔒 L${needs[it]}" else if (it < 60) "${it}m" else "${it / 60}H" }) {
            if (g.level >= needs.getValue(it)) tf = it
        }
        FilterChip(average, { average = !average }, { Text(if (g.level >= 4) "10-candle average" else "🔒 Average, level 4") }, enabled = g.level >= 4)
    }
    Panel("New order (100x, 1% fee)") {
        Text("Amount"); Chips(listOf(10.0, 25.0, 100.0, 500.0, 2500.0), stake, { "$${it.toInt()}" }) { stake = it }
        Text("Stop loss"); Chips(listOf(0.1, 0.3, 0.6), sl, { "$it%" }) { sl = it }
        Text("Take profit"); Chips(listOf(0.3, 0.6, 1.2), tp, { "$it%" }) { tp = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ g.trade(m, 1, stake, sl, tp) }, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(Green, Color.Black)) { Text("Buy") }
            Button({ g.trade(m, -1, stake, sl, tp) }, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(Red, Color.Black)) { Text("Sell") }
        }
    }
    Panel("Open trades") {
        if (g.open.isEmpty()) Text("No open trades.")
        g.open.forEach { x ->
            val v = g.pnl(x)
            Text("${if (x.dir > 0) "Buy" else "Sell"} ${markets[x.m].name} $${x.stake.toInt()} at ${price(x.entry)}\nSL ${price(x.sl)}  TP ${price(x.tp)}")
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(money(v), color = if (v >= 0) Green else Red, fontSize = 20.sp)
                OutlinedButton({ g.close(x) }) { Text("Close trade") }
            }
        }
    }
}

@Composable fun Empire(g: Game) {
    Panel("Businesses") {
        g.t // refresh income with the market clock
        Line("Waiting income ${money(g.income())}", "Collect", g.income() >= 0.01) { g.collect() }
        businesses.forEach { Store(g, it, "earns $${it.cost / 100}/hour") }
    }
    Panel("Lifestyle and equipment") { shop.forEach { Store(g, it, "+10% XP") } }
    Panel("Weekly cup") {
        (g.rivals() + ("You" to g.stat("weekProfit"))).sortedByDescending { it.second }
            .forEachIndexed { i, (n, v) -> Text("${i + 1}. $n  ${money(v)}", color = if (n == "You") Gold else Color.Unspecified) }
        Text("Finish first by week's end for $500 and 200 XP. Trophies: ${g.stat("trophies").toInt()}")
    }
}

@Composable fun Store(g: Game, item: Item, perk: String) {
    val own = item.name in g.owned
    Line("${item.name}\n$${"%,d".format(item.cost)}, $perk, level ${item.level}", if (own) "Owned" else "Buy",
        !own && g.cash >= item.cost && g.level >= item.level) { g.buy(item) }
}

@Composable fun Profile(g: Game) {
    Panel("Trader profile") {
        val title = listOf("Rookie", "Apprentice", "Trader", "Pro", "Mogul", "Tycoon")[minOf(5, g.level / 6)]
        Text("$title, level ${g.level}")
        Text("Closed trades ${g.stat("total").toInt()}, wins ${g.stat("wins").toInt()}")
    }
    Panel("Achievements") { g.achievements().forEach { (n, done) -> Text((if (done) "🏆 " else "🔒 ") + n) } }
    Panel("History") { if (g.log.isEmpty()) Text("No history yet.") else g.log.forEach { Text(it) } }
}
