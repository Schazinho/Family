package com.example.ui.components

import com.example.data.FinanceEntry
import com.example.data.FinanceEntryType
import com.example.data.FinancePillar
import com.example.data.MonthlyGoal
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

private val ptBrLocale = Locale.forLanguageTag("pt-BR")

object FormatUtils {
    private val monthNamesShort = listOf(
        "Jan", "Fev", "Mar", "Abr", "Mai", "Jun",
        "Jul", "Ago", "Set", "Out", "Nov", "Dez"
    )

    fun formatBrl(cents: Long): String {
        val nf = NumberFormat.getCurrencyInstance(ptBrLocale)
        return nf.format(cents / 100.0)
    }

    fun parseBrlToCents(input: String): Long? {
        val cleaned = input.trim()
            .replace("R$", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        val normalized = if (cleaned.contains(",") && cleaned.contains(".")) {
            cleaned.replace(".", "").replace(",", ".")
        } else if (cleaned.contains(",")) {
            cleaned.replace(",", ".")
        } else {
            cleaned
        }
        val value = normalized.toDoubleOrNull() ?: return null
        if (value <= 0.0) return null
        return (value * 100.0).roundToLong()
    }

    fun todayDateKey(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date())
    }

    fun formatDateKeyShort(dateKey: String): String {
        if (dateKey == todayDateKey()) return "Hoje"
        val parts = dateKey.split("-")
        if (parts.size != 3) return dateKey
        val monthIdx = (parts[1].toIntOrNull() ?: 1).coerceIn(1, 12) - 1
        return "${parts[2]} ${monthNamesShort[monthIdx]}"
    }

    fun currentMonthKey(): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        return sdf.format(Date())
    }

    fun shiftMonthKey(monthKey: String, deltaMonths: Int): String {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: (Calendar.getInstance().get(Calendar.MONTH) + 1)) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            add(Calendar.MONTH, deltaMonths)
        }
        val outYear = cal.get(Calendar.YEAR)
        val outMonth = cal.get(Calendar.MONTH) + 1
        return String.format(Locale.US, "%04d-%02d", outYear, outMonth)
    }

    fun formatMonthLabelPt(monthKey: String): String {
        val parts = monthKey.split("-")
        if (parts.size != 2) return monthKey
        val year = parts[0]
        val monthIdx = (parts[1].toIntOrNull() ?: 1).coerceIn(1, 12) - 1
        return "${monthNamesShort[monthIdx]} $year"
    }
}

data class BudgetBreakdown(
    val incomeCents: Long,
    val expenseCents: Long,
    val savingCents: Long,
    val essentialCents: Long,
    val leisureCents: Long,
    val futureCents: Long,
    val totalOutflowCents: Long,
    val balanceCents: Long,
    val essentialPct: Int,
    val leisurePct: Int,
    val futurePct: Int,
    val educationTip: String
)

fun computeBudgetBreakdown(
    entries: List<FinanceEntry>,
    goals: List<MonthlyGoal>
): BudgetBreakdown {
    var income = 0L
    var expenses = 0L
    var savings = 0L
    var essential = 0L
    var leisure = 0L
    var future = 0L

    entries.forEach { entry ->
        when (entry.parsedType) {
            FinanceEntryType.INCOME -> income += entry.amountCents
            FinanceEntryType.EXPENSE -> {
                expenses += entry.amountCents
                when (entry.parsedPillar) {
                    FinancePillar.ESSENTIAL -> essential += entry.amountCents
                    FinancePillar.LEISURE -> leisure += entry.amountCents
                    FinancePillar.SAVE, FinancePillar.STUDY -> future += entry.amountCents
                }
            }
            FinanceEntryType.SAVING -> {
                savings += entry.amountCents
                future += entry.amountCents
            }
        }
    }

    val totalOut = essential + leisure + future
    val baseForPct = if (income > 0L) income else totalOut
    val essentialPct = if (baseForPct > 0L) ((essential * 100.0) / baseForPct).roundToLong().toInt() else 0
    val leisurePct = if (baseForPct > 0L) ((leisure * 100.0) / baseForPct).roundToLong().toInt() else 0
    val futurePct = if (baseForPct > 0L) ((future * 100.0) / baseForPct).roundToLong().toInt() else 0
    val balance = income - expenses - savings

    val completedGoals = goals.count { it.targetAmountCents > 0L && it.savedAmountCents >= it.targetAmountCents }
    val tip = when {
        entries.isEmpty() && goals.isEmpty() ->
            "Comece registrando a receita do mês e uma meta de poupança. A regra 50/30/20 separa 50% essenciais, 30% lazer e 20% futuro."
        income == 0L ->
            "Adicione uma receita do mês para acompanhar com precisão a proporção real entre necessidades, lazer e poupança."
        futurePct >= 20 && leisurePct <= 30 && essentialPct <= 55 ->
            if (completedGoals > 0) {
                "Excelente disciplina! ${completedGoals} meta(s) batida(s) e mais de 20% direcionado ao futuro."
            } else {
                "Equilíbrio exemplar na regra 50/30/20! Continue fazendo pequenos aportes constantes nas metas da família."
            }
        leisurePct > 30 ->
            "Os gastos com lazer chegaram a $leisurePct% da renda (referência: 30%). Revisem juntos um desejo para adiar e reforçar uma meta."
        essentialPct > 55 ->
            "Despesas essenciais somam $essentialPct% da renda (referência: 50%). Que tal criar uma tarefa diária para revisar contas fixas?"
        futurePct < 20 ->
            "Apenas $futurePct% foi para poupança ou educação (meta: 20%). Mesmo aportes pequenos toda semana criam o hábito de poupar."
        goals.isEmpty() ->
            "Crie pelo menos uma meta mensal (ex.: reserva, curso ou passeio) para dar propósito a cada real economizado."
        else ->
            "Vocês estão construindo consciência financeira em família. Registrem cada gasto logo ao acontecer para manter o controle."
    }

    return BudgetBreakdown(
        incomeCents = income,
        expenseCents = expenses,
        savingCents = savings,
        essentialCents = essential,
        leisureCents = leisure,
        futureCents = future,
        totalOutflowCents = totalOut,
        balanceCents = balance,
        essentialPct = essentialPct,
        leisurePct = leisurePct,
        futurePct = futurePct,
        educationTip = tip
    )
}
