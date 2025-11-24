package com.ninjatrading.compounding

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedAssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.max
import kotlin.math.pow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ProjectionScreen(applicationContext)
                }
            }
        }
    }
}

private val SupportedCurrencies = listOf("USD", "GBP", "EUR", "ZAR")
private val CurrencySymbols = mapOf("USD" to "$", "GBP" to "£", "EUR" to "€", "ZAR" to "R")

private const val CacheKey = "fx_rates_cache"
private const val CacheTsKey = "fx_rates_ts"
private const val CacheTtl = 12 * 60 * 60 * 1000L

private data class ProjectionResult(
    val balance: Double,
    val contributed: Double,
    val profit: Double
)

private data class ProjectionSeries(
    val labels: List<Int>,
    val balances: List<Double>,
    val contributions: List<Double>
)

private data class RateState(
    val rates: Map<String, Double>,
    val source: String,
    val timestamp: Long,
    val message: String? = null
)

@Composable
private fun ProjectionScreen(appContext: Context) {
    val prefs = remember { appContext.getSharedPreferences("compounding", Context.MODE_PRIVATE) }
    var apiKey by rememberSaveable { mutableStateOf(prefs.getString("apiKey", "") ?: "") }
    var baseCurrency by rememberSaveable { mutableStateOf("USD") }
    var internalUsdStart by rememberSaveable { mutableStateOf(100.0) }
    var internalUsdTopup by rememberSaveable { mutableStateOf(10.0) }
    var dailyReturn by rememberSaveable { mutableStateOf(0.15) }
    var durationDays by rememberSaveable { mutableStateOf(365) }
    var freqDays by rememberSaveable { mutableStateOf(7) }

    var rateState by remember { mutableStateOf(RateState(mapOf("USD" to 1.0), "initial", 0L, "Rates loading…")) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(apiKey) {
        coroutineScope.launch { rateState = loadRates(appContext, apiKey) }
    }

    val currencySymbol = CurrencySymbols[baseCurrency] ?: "$"
    val format = remember(baseCurrency, rateState) { currencyFormatter(currencySymbol) }

    val projection12 = remember(internalUsdStart, internalUsdTopup, dailyReturn, freqDays) {
        simulateProjection(internalUsdStart, dailyReturn, 365, internalUsdTopup, freqDays)
    }
    val projectionCustom = remember(internalUsdStart, internalUsdTopup, dailyReturn, durationDays, freqDays) {
        simulateProjection(internalUsdStart, dailyReturn, durationDays, internalUsdTopup, freqDays)
    }
    val series = remember(internalUsdStart, internalUsdTopup, dailyReturn, durationDays, freqDays) {
        simulateSeries(internalUsdStart, dailyReturn, durationDays, internalUsdTopup, freqDays)
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Header()

            CurrencySection(
                baseCurrency = baseCurrency,
                onCurrencyChange = { newCurrency ->
                    baseCurrency = newCurrency
                },
                apiKey = apiKey,
                onApiKeyChange = {
                    apiKey = it
                    prefs.edit().putString("apiKey", it).apply()
                },
                rateState = rateState,
                currencySymbol = currencySymbol,
                rates = rateState.rates
            )

            InputGrid(
                baseCurrency = baseCurrency,
                currencySymbol = currencySymbol,
                rates = rateState.rates,
                dailyReturn = dailyReturn,
                onDailyReturnChange = { dailyReturn = it },
                durationDays = durationDays,
                onDurationChange = { durationDays = it },
                freqDays = freqDays,
                onFreqChange = { freqDays = it },
                internalUsdStart = internalUsdStart,
                onStartChange = { internalUsdStart = it },
                internalUsdTopup = internalUsdTopup,
                onTopupChange = { internalUsdTopup = it }
            )

            Presets(
                onPreset = { durationDays = it },
                onReset = {
                    internalUsdStart = 100.0
                    internalUsdTopup = 10.0
                }
            )

            ActionButtons(
                onRun = { /* recomposition already recalculates */ },
                onRunBoth = { durationDays = 730 }
            )

            ProjectionCards(
                projection12 = projection12,
                projectionCustom = projectionCustom,
                durationDays = durationDays,
                formatter = { amount -> format(convertFromUsd(amount, baseCurrency, rateState.rates)) }
            )

            ChartCard(
                series = series,
                formatter = { amount -> format(convertFromUsd(amount, baseCurrency, rateState.rates)) },
                currencySymbol = currencySymbol,
                duration = durationDays,
                valueConverter = { convertFromUsd(it, baseCurrency, rateState.rates) }
            )
        }
    }
}

@Composable
private fun Header() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Trading Compounding Projection Lab", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            text = "Enter your bot assumptions and see 12 & 24 month projections with optional weekly/monthly top-ups.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF9CA3AF)
        )
    }
}

@Composable
private fun CurrencySection(
    baseCurrency: String,
    onCurrencyChange: (String) -> Unit,
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    rateState: RateState,
    currencySymbol: String,
    rates: Map<String, Double>
) {
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Currency", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SupportedCurrencies.forEach { code ->
                    ElevatedAssistChip(
                        onClick = { onCurrencyChange(code) },
                        label = { Text("$code (${CurrencySymbols[code]})") },
                        colors = androidx.compose.material3.AssistChipDefaults.elevatedAssistChipColors(
                            containerColor = if (baseCurrency == code) Color(0xFF22C55E) else Color(0xFF111827),
                            labelColor = if (baseCurrency == code) Color(0xFF022C22) else Color.White
                        )
                    )
                }
            }

            OutlinedTextField(
                value = apiKey,
                onValueChange = onApiKeyChange,
                label = { Text("exchangerate-api.com API key (optional)") },
                modifier = Modifier.fillMaxWidth()
            )

            val liveRate = rates[baseCurrency]?.takeIf { baseCurrency != "USD" }
            Text(rateState.message ?: "", color = Color(0xFF9CA3AF), fontSize = 12.sp)
            if (liveRate != null) {
                Text(
                    text = "1 USD = $currencySymbol${"%.4f".format(liveRate)}",
                    color = Color(0xFFBBF7D0),
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

@Composable
private fun InputGrid(
    baseCurrency: String,
    currencySymbol: String,
    rates: Map<String, Double>,
    dailyReturn: Double,
    onDailyReturnChange: (Double) -> Unit,
    durationDays: Int,
    onDurationChange: (Int) -> Unit,
    freqDays: Int,
    onFreqChange: (Int) -> Unit,
    internalUsdStart: Double,
    onStartChange: (Double) -> Unit,
    internalUsdTopup: Double,
    onTopupChange: (Double) -> Unit,
) {
    val startDisplay = convertFromUsd(internalUsdStart, baseCurrency, rates)
    val topupDisplay = convertFromUsd(internalUsdTopup, baseCurrency, rates)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Inputs", fontWeight = FontWeight.SemiBold)
        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    NumberField(
                        label = "Starting balance ($currencySymbol)",
                        value = startDisplay,
                        onValueChange = { onStartChange(convertToUsd(it, baseCurrency, rates)) },
                        modifier = Modifier.weight(1f)
                    )
                    NumberField(
                        label = "Daily return (90d avg %)",
                        value = dailyReturn,
                        onValueChange = { onDailyReturnChange(it) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    NumberField(
                        label = "Duration (days)",
                        value = durationDays.toDouble(),
                        onValueChange = { onDurationChange(it.toIntOrNull() ?: durationDays) },
                        modifier = Modifier.weight(1f)
                    )
                    NumberField(
                        label = "Top-up amount ($currencySymbol)",
                        value = topupDisplay,
                        onValueChange = { onTopupChange(convertToUsd(it, baseCurrency, rates)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    FrequencyField(freqDays = freqDays, onFreqChange = onFreqChange, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun NumberField(label: String, value: Double, onValueChange: (Double) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value.toString(),
        onValueChange = { newValue ->
            onValueChange(newValue.toDoubleOrNull() ?: value)
        },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

@Composable
private fun FrequencyField(freqDays: Int, onFreqChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Text("Top-up frequency")
        listOf(0 to "None", 1 to "Daily", 7 to "Weekly", 30 to "Every 30 days").forEach { (value, label) ->
            AssistChip(
                onClick = { onFreqChange(value) },
                label = { Text(label) },
                leadingIcon = if (freqDays == value) {
                    { Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else null,
                colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(
                    containerColor = if (freqDays == value) Color(0xFF22C55E) else Color(0xFF111827),
                    labelColor = if (freqDays == value) Color(0xFF022C22) else Color.White
                )
            )
        }
    }
}

@Composable
private fun Presets(onPreset: (Int) -> Unit, onReset: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Quick duration presets:", color = Color(0xFF9CA3AF))
        listOf(365 to "12 months", 730 to "24 months", 1825 to "5 years").forEach { (days, label) ->
            AssistChip(onClick = { onPreset(days) }, label = { Text(label) })
        }
        AssistChip(onClick = onReset, label = { Text("Reset to $100") }, leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) })
    }
}

@Composable
private fun ActionButtons(onRun: () -> Unit, onRunBoth: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onRun, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E))) {
            Text("Run Projection", color = Color(0xFF022C22))
        }
        OutlinedButton(onClick = onRunBoth) {
            Text("Show 12 & 24 months")
        }
    }
}

@Composable
private fun ProjectionCards(
    projection12: ProjectionResult,
    projectionCustom: ProjectionResult,
    durationDays: Int,
    formatter: (Double) -> String
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        ProjectionCard(
            title = "12-Month Snapshot",
            projection = projection12,
            duration = 365,
            formatter = formatter,
            cagrDays = 365
        )
        ProjectionCard(
            title = "Custom Duration",
            projection = projectionCustom,
            duration = durationDays,
            formatter = formatter,
            cagrDays = durationDays
        )
    }
}

@Composable
private fun ProjectionCard(
    title: String,
    projection: ProjectionResult,
    duration: Int,
    formatter: (Double) -> String,
    cagrDays: Int
) {
    Card(
        modifier = Modifier.weight(1f),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            StatRow("Days simulated", duration.toString())
            StatRow("Final balance", formatter(projection.balance), highlight = true)
            StatRow("Total contributed", formatter(projection.contributed))
            StatRow("Net profit", formatter(projection.profit))
            val cagr = ((projection.balance / projection.contributed).pow(365.0 / cagrDays) - 1) * 100
            StatRow("CAGR (approx)", "${"%.2f".format(cagr)} %")
            Note()
        }
    }
}

@Composable
private fun StatRow(label: String, value: String, highlight: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color(0xFF9CA3AF))
        Text(value, fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal, color = if (highlight) Color(0xFF22C55E) else Color.Unspecified)
    }
}

@Composable
private fun Note() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("⚠", modifier = Modifier.padding(end = 8.dp))
        Text(
            "This is a toy projection tool: assumes constant daily %, no fees.",
            color = Color(0xFF9CA3AF),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun ChartCard(
    series: ProjectionSeries,
    formatter: (Double) -> String,
    currencySymbol: String,
    duration: Int,
    valueConverter: (Double) -> Double
) {
    val localized = remember(series, currencySymbol) {
        ProjectionSeries(
            labels = series.labels,
            balances = series.balances.map(valueConverter),
            contributions = series.contributions.map(valueConverter)
        )
    }
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Balance vs Contributions Over Time", fontWeight = FontWeight.SemiBold)
                Text("Simulated for $duration days", color = Color(0xFF9CA3AF), fontSize = 12.sp)
            }
            ProjectionChart(localized, currencySymbol)
            val lastBalance = localized.balances.lastOrNull()
            if (lastBalance != null) {
                Text(
                    "Final balance: ${formatter(lastBalance)}",
                    modifier = Modifier.align(Alignment.End),
                    color = Color(0xFFBBF7D0),
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun ProjectionChart(series: ProjectionSeries, currencySymbol: String) {
    if (series.balances.isEmpty()) {
        Text("Add inputs to see the chart")
        return
    }
    val maxValue = max(series.balances.maxOrNull() ?: 0.0, series.contributions.maxOrNull() ?: 0.0).takeIf { it > 0 } ?: 1.0

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(Color(0xFF020617), RoundedCornerShape(12.dp))
    ) {
        androidx.compose.foundation.Canvas(modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)) {
            if (series.balances.size > 1) {
                val balancePath = toCanvasPath(series.balances, maxValue, size.width, size.height)
                val contribPath = toCanvasPath(series.contributions, maxValue, size.width, size.height)
                drawPath(balancePath, color = Color(0xFF22C55E), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f))
                drawPath(contribPath, color = Color(0xFF94A3B8), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
            }
        }
        Text("Balance", color = Color(0xFF22C55E), fontSize = 12.sp, modifier = Modifier.padding(12.dp))
        Text("Contributed", color = Color(0xFF94A3B8), fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
        Text("Values shown in $currencySymbol", color = Color(0xFF9CA3AF), fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp))
    }
}

private fun toCanvasPath(values: List<Double>, maxValue: Double, width: Float, height: Float): androidx.compose.ui.graphics.Path {
    val path = androidx.compose.ui.graphics.Path()
    if (values.isEmpty()) return path
    val lastIndex = max(values.lastIndex, 1)
    values.forEachIndexed { index, value ->
        val x = (index.toFloat() / lastIndex) * width
        val y = height - ((value / maxValue).toFloat() * height)
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    return path
}

private fun simulateProjection(
    baseStart: Double,
    dailyPct: Double,
    days: Int,
    baseTopup: Double,
    freqDays: Int
): ProjectionResult {
    val dailyRate = 1 + dailyPct / 100
    var balance = baseStart
    var contributed = baseStart
    repeat(days) { day ->
        balance *= dailyRate
        val d = day + 1
        if (freqDays > 0 && baseTopup > 0 && d % freqDays == 0) {
            balance += baseTopup
            contributed += baseTopup
        }
    }
    return ProjectionResult(balance, contributed, balance - contributed)
}

private fun simulateSeries(
    baseStart: Double,
    dailyPct: Double,
    days: Int,
    baseTopup: Double,
    freqDays: Int
): ProjectionSeries {
    val labels = mutableListOf<Int>()
    val balances = mutableListOf<Double>()
    val contributions = mutableListOf<Double>()
    val dailyRate = 1 + dailyPct / 100
    var balance = baseStart
    var contributed = baseStart
    repeat(days) { index ->
        balance *= dailyRate
        val day = index + 1
        if (freqDays > 0 && baseTopup > 0 && day % freqDays == 0) {
            balance += baseTopup
            contributed += baseTopup
        }
        labels += day
        balances += balance
        contributions += contributed
    }
    return ProjectionSeries(labels, balances, contributions)
}

private suspend fun loadRates(context: Context, apiKey: String?): RateState = withContext(Dispatchers.IO) {
    val prefs = context.getSharedPreferences("compounding", Context.MODE_PRIVATE)
    val cachedRates = prefs.getString(CacheKey, null)
    val cachedTs = prefs.getLong(CacheTsKey, 0L)
    val now = System.currentTimeMillis()

    if (cachedRates != null && now - cachedTs < CacheTtl) {
        return@withContext RateState(parseRates(cachedRates), "cache", cachedTs, "Rates cached ${(now - cachedTs) / 3600000}h ago")
    }

    return@withContext try {
        val url = URL("https://open.er-api.com/v6/latest/USD")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 5000
        conn.readTimeout = 5000

        val response = conn.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(response)
        if (json.optString("result") != "success") throw IllegalStateException(json.optString("error-type"))
        val rates = json.getJSONObject("rates").toMap()
        prefs.edit().putString(CacheKey, JSONObject(rates).toString()).putLong(CacheTsKey, now).apply()
        RateState(rates + ("USD" to 1.0), "live", now, "Live rates @ ${java.util.Date(now)}")
    } catch (e: Exception) {
        if (cachedRates != null) {
            RateState(parseRates(cachedRates), "cache", cachedTs, "API error – using cached rates")
        } else {
            RateState(mapOf("USD" to 1.0), "error", now, "API error: ${e.message}")
        }
    }
}

private fun JSONObject.toMap(): Map<String, Double> = keys().asSequence().associateWith { getDouble(it) }

private fun parseRates(raw: String): Map<String, Double> {
    val obj = JSONObject(raw)
    return obj.keys().asSequence().associateWith { obj.getDouble(it) }
}

private fun currencyFormatter(symbol: String): (Double) -> String {
    val formatter = NumberFormat.getCurrencyInstance(Locale.getDefault())
    return { value ->
        formatter.currency = java.util.Currency.getInstance("USD")
        "$symbol${String.format(Locale.US, "%,.2f", value)}"
    }
}

private fun convertToUsd(amount: Double, currency: String, rates: Map<String, Double>): Double {
    val rate = rates[currency] ?: 1.0
    return amount / rate
}

private fun convertFromUsd(amount: Double, currency: String, rates: Map<String, Double>): Double {
    val rate = rates[currency] ?: 1.0
    return amount * rate
}
