package com.twoverse.app.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twoverse.app.data.sync.Item
import com.twoverse.app.domain.Money
import com.twoverse.app.domain.file
import com.twoverse.app.domain.live
import com.twoverse.app.domain.long
import com.twoverse.app.domain.text
import java.io.File
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val monthName = DateTimeFormatter.ofPattern("MMMM yyyy")
private val shortMonth = DateTimeFormatter.ofPattern("MMM")
private val incomeColor: Color get() = Success
private val expenseColor: Color get() = Pink

private val categoryIcons = mapOf(
    "Groceries" to "🛒", "Rent" to "🏠", "Bills" to "🧾", "Food" to "🍽️", "Travel" to "✈️", "Health" to "💊",
    "Shopping" to "🛍️", "Fun" to "🎉", "Salary" to "💼", "Business" to "📈", "Interest" to "🏦", "Gift" to "🎁",
)

@Composable
fun MonthSwitcher(month: YearMonth, onChange: (YearMonth) -> Unit) {
    Row(
        Modifier.fillMaxWidth(0.8f).royalGlass(40).padding(horizontal = 6.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        TextButton(onClick = { onChange(month.minusMonths(1)) }) { Text("‹", fontSize = 26.sp, color = Gold) }
        Text(month.format(monthName), color = Cream, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        TextButton(onClick = { onChange(month.plusMonths(1)) }) { Text("›", fontSize = 26.sp, color = Gold) }
    }
}

@Composable
private fun Flow(label: String, arrow: String, value: String, color: Color, modifier: Modifier) {
    Row(modifier.royalGlass(18, strong = true).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(arrow, color = color, fontSize = 30.sp, fontWeight = FontWeight.Black)
        Column(Modifier.padding(start = 8.dp)) {
            Text(label, color = Cream, fontSize = 13.sp)
            Text(value, color = Cream, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
        }
    }
}

@Composable
fun MoneyScreen(space: Space) {
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val month = YearMonth.parse(monthText)
    var section by rememberSaveable { mutableStateOf("overview") }
    var adding by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<Item?>(null) }

    val monthly = Money.month(space.items, month)
    val summary = Money.summary(monthly)
    fun money(value: Long) = Money.format(value, space.currency)

    Title("Money 💰", "Our royal treasure vault")
    MonthSwitcher(month) { monthText = it.toString() }

    Box(Modifier.fillMaxWidth().royalGlass(24, strong = true).padding(14.dp)) {
        GoldCoins(Modifier.align(Alignment.BottomStart).size(78.dp, 52.dp))
        GoldCoins(Modifier.align(Alignment.BottomEnd).size(78.dp, 60.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Balance", fontFamily = Script, fontSize = 26.sp, color = Gold)
            Text(money(summary.balance), color = Cream, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Ornament()
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Flow("Income", "↑", money(summary.income), incomeColor, Modifier.weight(1f))
        Flow("Expense", "↓", money(summary.expense), expenseColor, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tile("➕", "Income", Modifier.weight(1f)) { adding = "income" }
        Tile("➖", "Expense", Modifier.weight(1f)) { adding = "expense" }
        Tile("🥧", "Budgets", Modifier.weight(1f)) { section = "budgets" }
        Tile("📊", "Reports", Modifier.weight(1f)) { section = "reports" }
    }
    Chips(listOf("overview" to "Overview", "history" to "Transactions", "recurring" to "Recurring", "budgets" to "Budgets", "reports" to "Reports"), section) { section = it }

    when (section) {
        "recurring" -> RecurringSection(space, month, summary.balance, summary.expense)
        "budgets" -> Budgets(space, month, { adding = it }, { editing = it })
        "reports" -> Reports(space, month, monthly)
        "history" -> Transactions(space, monthly) { editing = it }
        else -> {
            RoyalOutlined(onClick = { section = "recurring" }) { Text("🔁 Recurring expenses") }
            RecurringStatus(space, month, actions = true) { section = "recurring" }
            Panel("This month overview") {
                if (summary.expense == 0L) {
                    Hint("No spending recorded for this month yet.")
                } else {
                    val top = summary.byCategory.take(5)
                    val rest = summary.expense - top.sumOf { it.second }
                    val parts = if (rest > 0) top + ("Others" to rest) else top
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Donut(parts, money(summary.balance), "Remaining", Modifier.size(136.dp))
                        Column(Modifier.padding(start = 10.dp)) {
                            parts.forEachIndexed { index, (name, amount) ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(chartColors[index % chartColors.size]))
                                    Text("  $name", Modifier.weight(1f), fontSize = 13.sp, maxLines = 1)
                                    Text("${amount * 100 / summary.expense}%", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            Panel("Income against expense") {
                val most = maxOf(summary.income, summary.expense, 1)
                Text("Income ${money(summary.income)}")
                Bar((summary.income * 100 / most).toInt(), incomeColor)
                Text("Expenses ${money(summary.expense)}")
                Bar((summary.expense * 100 / most).toInt(), expenseColor)
            }
            Panel("Who spent") {
                val spent = monthly.filter { it.text("type") == "expense" }
                space.people.forEach { (slot, name) ->
                    val value = spent.filter { it.long("owner").toString() == slot }.sumOf { it.long("amount") }
                    Text("${if (slot == "0") "Shared" else name} · ${money(value)}")
                    Bar((value * 100 / summary.expense.coerceAtLeast(1)).toInt())
                }
            }
            if (monthly.isNotEmpty()) {
                Panel("Recent treasure moves") {
                    monthly.take(3).forEach { TransactionRow(space, it) { editing = it } }
                    TextButton(onClick = { section = "history" }) { Text("See all transactions") }
                }
            }
        }
    }

    when (adding) {
        "expense", "income" -> TxnEditor(space, adding) { adding = "" }
        "budget" -> BudgetEditor(space) { adding = "" }
        "category" -> CategoryEditor(space) { adding = "" }
    }
    editing?.let { item ->
        when (item.kind) {
            "txn" -> TxnEditor(space, item.text("type"), item) { editing = null }
            "budget" -> BudgetEditor(space, item) { editing = null }
            else -> CategoryEditor(space, item) { editing = null }
        }
    }
}

@Composable
private fun TransactionRow(space: Space, txn: Item, onClick: () -> Unit) {
    val income = txn.text("type") == "income"
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Text(categoryIcons[txn.text("category")] ?: "💎", fontSize = 26.sp)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(txn.text("category"), fontWeight = FontWeight.SemiBold)
            Hint(
                listOf(
                    formatDay(txn.text("date")), txn.text("method"),
                    if (txn.long("owner") == 0L) "Shared" else space.nameOf(txn.long("owner")),
                    "by ${space.nameOf(txn.slot.toLong())}", txn.text("note"),
                ).filter { it.isNotEmpty() }.joinToString(" · "),
            )
        }
        Text(
            (if (income) "+" else "−") + Money.format(txn.long("amount"), space.currency),
            color = if (income) incomeColor else expenseColor, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun Transactions(space: Space, monthly: List<Item>, onEdit: (Item) -> Unit) {
    var kind by rememberSaveable { mutableStateOf("all") }
    var owner by rememberSaveable { mutableStateOf("all") }
    var query by rememberSaveable { mutableStateOf("") }
    var allMonths by rememberSaveable { mutableStateOf(false) }
    Field(query, { query = it }, "Search category or note")
    Chips(listOf("all" to "All", "expense" to "Expenses", "income" to "Income"), kind) { kind = it }
    Chips(listOf("all" to "Everyone") + space.people.map { if (it.first == "0") "0" to "Shared" else it }, owner) { owner = it }
    Chips(listOf("false" to "This month", "true" to "All history"), allMonths.toString()) { allMonths = it.toBoolean() }
    val source = if (allMonths) space.items.live("txn").sortedByDescending { it.text("date") } else monthly
    val shown = source.filter {
        (kind == "all" || it.text("type") == kind) &&
            (owner == "all" || it.long("owner").toString() == owner) &&
            (query.isBlank() || (it.text("category") + " " + it.text("note")).contains(query.trim(), ignoreCase = true))
    }
    if (shown.isEmpty()) Panel { Hint("No transactions match.") }
    shown.take(200).forEach { txn ->
        Panel {
            TransactionRow(space, txn) { onEdit(txn) }
            txn.file()?.let { SharedMedia(space, it) }
        }
    }
}

@Composable
private fun Budgets(space: Space, month: YearMonth, onAdd: (String) -> Unit, onEdit: (Item) -> Unit) {
    val budgets = Money.budgets(space.items, month)
    if (budgets.isEmpty()) Panel { Hint("Set a monthly limit to be warned before you pass it.") }
    budgets.forEach { budget ->
        Panel(onClick = { onEdit(budget.item) }) {
            Text("${categoryIcons[budget.category] ?: "👑"} ${budget.category}", fontWeight = FontWeight.Bold)
            Hint("${Money.format(budget.spent, space.currency)} of ${Money.format(budget.limit, space.currency)}" + when {
                budget.over -> "  ⚠️ over the limit"
                budget.near -> "  almost used"
                else -> ""
            })
            Bar((budget.spent * 100 / budget.limit.coerceAtLeast(1)).toInt(), if (budget.over) Danger else null)
        }
    }
    RoyalButton(onClick = { onAdd("budget") }) { Text("➕ Set budget") }
    RoyalOutlined(onClick = { onAdd("category") }) { Text("New category") }
    val own = space.items.live("category")
    if (own.isNotEmpty()) {
        Panel("Our categories") { own.forEach { c -> TextButton(onClick = { onEdit(c) }) { Text("✏️ ${c.text("name")} (${c.text("type")})") } } }
    }
}

@Composable
private fun Reports(space: Space, month: YearMonth, monthly: List<Item>) {
    val context = LocalContext.current
    val months = (5 downTo 0).map { month.minusMonths(it.toLong()) }.map { it to Money.summary(Money.month(space.items, it)) }
    val most = months.maxOf { maxOf(it.second.income, it.second.expense) }.coerceAtLeast(1)
    Panel("Six-month report") {
        Row(Modifier.fillMaxWidth().height(130.dp), Arrangement.SpaceEvenly, Alignment.Bottom) {
            months.forEach { (m, s) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Box(Modifier.width(12.dp).height((4 + 100 * s.income / most).toInt().dp).background(incomeColor))
                        Box(Modifier.width(12.dp).height((4 + 100 * s.expense / most).toInt().dp).background(expenseColor))
                    }
                    Text(m.format(shortMonth), fontSize = 11.sp)
                }
            }
        }
        months.forEach { (m, s) ->
            Hint("${m.format(shortMonth)}: in ${Money.format(s.income, space.currency)} · out ${Money.format(s.expense, space.currency)} · net ${Money.format(s.balance, space.currency)}")
        }
    }
    val summary = Money.summary(monthly)
    if (summary.byCategory.isNotEmpty()) {
        Panel("Where it went") {
            summary.byCategory.forEach { (name, amount) ->
                Text("${categoryIcons[name] ?: "💎"} $name · ${Money.format(amount, space.currency)}")
                Bar((amount * 100 / summary.expense.coerceAtLeast(1)).toInt())
            }
        }
    }
    RoyalOutlined(onClick = {
        val file = File(context.cacheDir, "report.csv").apply { writeText(Money.csv(monthly)) }
        val uri = exportUri(context, file, "amoria-$month.csv")
        val send = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share report"))
    }) { Text("Export this month (CSV)") }
}
