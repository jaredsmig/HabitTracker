package com.breakingbadhabits.app.data.budget

import com.breakingbadhabits.app.util.GameClock
import com.breakingbadhabits.app.data.db.BbhDatabase
import com.breakingbadhabits.app.data.db.BudgetDayEntity
import com.breakingbadhabits.app.data.settings.SettingsRepository
import com.breakingbadhabits.core.BudgetAccount
import com.breakingbadhabits.core.BudgetCheck
import com.breakingbadhabits.core.CleanDay
import com.breakingbadhabits.core.YnabRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Serializable private data class PlansEnvelope(val data: PlansData = PlansData())
@Serializable private data class PlansData(
    // YNAB renamed budgets to plans; older API hosts answer with the old key.
    val plans: List<PlanDto> = emptyList(),
    val budgets: List<PlanDto> = emptyList(),
)
@Serializable data class PlanDto(val id: String = "", val name: String = "")

@Serializable private data class AccountsEnvelope(val data: AccountsData = AccountsData())
@Serializable private data class AccountsData(val accounts: List<AccountDto> = emptyList())
@Serializable private data class AccountDto(
    val id: String = "",
    val name: String = "",
    @SerialName("on_budget") val onBudget: Boolean = true,
    val closed: Boolean = false,
    val deleted: Boolean = false,
    @SerialName("last_reconciled_at") val lastReconciledAt: String? = null,
)

@Serializable private data class MonthEnvelope(val data: MonthData = MonthData())
@Serializable private data class MonthData(val month: MonthDto = MonthDto())
@Serializable private data class MonthDto(val categories: List<CategoryDto> = emptyList())
@Serializable private data class CategoryDto(
    val name: String = "",
    @SerialName("category_group_name") val groupName: String? = null,
    /** Milliunits; below zero means overspent. */
    val balance: Long = 0,
    val hidden: Boolean = false,
    val deleted: Boolean = false,
)

@Serializable private data class TransactionsEnvelope(val data: TransactionsData = TransactionsData())
@Serializable private data class TransactionsData(val transactions: List<TransactionDto> = emptyList())
@Serializable private data class TransactionDto(
    val date: String = "",
    /** Milliunits; negative is money out. */
    val amount: Long = 0,
    @SerialName("payee_name") val payeeName: String? = null,
    @SerialName("account_id") val accountId: String = "",
    @SerialName("account_name") val accountName: String = "",
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("transfer_account_id") val transferAccountId: String? = null,
    val deleted: Boolean = false,
    val subtransactions: List<SubTransactionDto> = emptyList(),
)
@Serializable private data class SubTransactionDto(
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("transfer_account_id") val transferAccountId: String? = null,
    val deleted: Boolean = false,
)

/** One budget account as Settings lists it. Shown on the phone only; never stored. */
data class YnabAccount(val id: String, val name: String, val lastReconciled: LocalDate?)

/** What Settings shows about the YNAB link. */
data class YnabState(
    val connected: Boolean = false,
    val planName: String = "",
    val plans: List<PlanDto> = emptyList(),
    /** Every open budget account, for choosing which ones a reconcile quest watches. */
    val accounts: List<YnabAccount> = emptyList(),
    val lastCheck: BudgetCheck? = null,
    /**
     * What the counts are made of, one line each ("Nov 28 · Corner Store · -$12.40 · Checking"),
     * so the sync panel can show exactly what YNAB reported. Held in memory only.
     */
    val uncategorizedItems: List<String> = emptyList(),
    val unapprovedItems: List<String> = emptyList(),
    val overspentItems: List<String> = emptyList(),
    val checkedAt: Long? = null,
    val error: String? = null,
    val busy: Boolean = false,
)

/**
 * Reads four things from YNAB and nothing else: how many transactions are uncategorized, how
 * many are unapproved, how many categories are overspent this month, and when each budget
 * account was last reconciled. It never writes to YNAB. Each check is four small requests;
 * YNAB allows 200 an hour, and checks are spaced out.
 *
 * The result is folded into one row per day (see core BudgetCheck), which is what lets a quest
 * complete itself and stay complete in the history.
 */
@Singleton
class YnabRepository @Inject constructor(
    private val vault: TokenVault,
    private val client: OkHttpClient,
    private val json: Json,
    private val db: BbhDatabase,
    private val settings: SettingsRepository,
) {
    private val _state = MutableStateFlow(YnabState(connected = vault.hasToken))
    val state: StateFlow<YnabState> = _state.asStateFlow()

    private var lastSync = 0L

    private class Unauthorized : Exception("YNAB rejected the token. Create a new one and paste it again.")

    private suspend fun get(token: String, path: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("https://api.ynab.com/v1/$path")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            when {
                response.code == 401 -> throw Unauthorized()
                response.code == 429 -> error("YNAB is rate-limiting; try again in a while")
                !response.isSuccessful -> throw HttpFailure(response.code)
                else -> response.body?.string() ?: error("Empty response from YNAB")
            }
        }
    }

    private class HttpFailure(val code: Int) : Exception("YNAB answered $code")

    /** "plans" is YNAB's current name for budgets; fall back to the old path if it's unknown. */
    private suspend fun getPlanPath(token: String, suffix: String): String =
        try {
            get(token, "plans$suffix")
        } catch (e: HttpFailure) {
            if (e.code == 404) get(token, "budgets$suffix") else throw e
        }

    /** Save a token and confirm it works by listing the budgets it can see. */
    suspend fun connect(token: String): Boolean {
        _state.value = _state.value.copy(busy = true, error = null)
        return runCatching {
            val body = getPlanPath(token.trim(), "")
            val data = json.decodeFromString(PlansEnvelope.serializer(), body).data
            val plans = (data.plans + data.budgets).filter { it.id.isNotBlank() }
            require(plans.isNotEmpty()) { "That token can't see any budgets" }
            vault.save(token)
            val chosen = settings.ynabPlan.first()?.takeIf { saved -> plans.any { it.id == saved.first } }
            if (chosen == null) settings.setYnabPlan(plans.first().id, plans.first().name)
            _state.value = _state.value.copy(connected = true, plans = plans,
                planName = chosen?.second ?: plans.first().name, busy = false, error = null)
            sync(force = true)
            true
        }.getOrElse {
            _state.value = _state.value.copy(busy = false, error = it.message ?: "Couldn't reach YNAB")
            false
        }
    }

    suspend fun choosePlan(plan: PlanDto) {
        settings.setYnabPlan(plan.id, plan.name)
        _state.value = _state.value.copy(planName = plan.name)
        sync(force = true)
    }

    suspend fun disconnect() {
        vault.clear()
        settings.setYnabPlan(null)
        _state.value = YnabState(connected = false)
    }

    /** Look at YNAB and record today's result. Quiet unless [force]: at most every 10 minutes. */
    suspend fun sync(force: Boolean = false): Boolean {
        val token = vault.read() ?: run {
            if (_state.value.connected) _state.value = YnabState(connected = false)
            return false
        }
        val now = System.currentTimeMillis()
        if (!force && now - lastSync < 10 * 60_000) return false
        lastSync = now
        _state.value = _state.value.copy(busy = true, error = null)

        return runCatching {
            val plan = settings.ynabPlan.first()
            val planId = plan?.first ?: "last-used"
            val zone = ZoneId.systemDefault()
            val today = GameClock.today()

            val allOpen = json.decodeFromString(AccountsEnvelope.serializer(), getPlanPath(token, "/$planId/accounts"))
                .data.accounts.filter { !it.closed && !it.deleted }
            val all = allOpen
                // Budget accounts only: tracking accounts (a house, a 401k) are rarely reconciled.
                .filter { it.onBudget }
                .map { a ->
                    YnabAccount(a.id, a.name, a.lastReconciledAt?.let {
                        runCatching { OffsetDateTime.parse(it).atZoneSameInstant(zone).toLocalDate() }.getOrNull()
                    })
                }
            // Every budget account's reconcile date is recorded; each reconcile quest picks the
            // accounts it watches (one, a group, or all).
            val accounts = all.map { BudgetAccount(it.name, it.lastReconciled) }
            val reconciledNow = all.associate { it.id to it.lastReconciled }

            // Overspent: a category of yours below zero this month, the way YNAB's app shows it red.
            // YNAB's built-in categories (Uncategorized, Ready to Assign) can dip below zero too,
            // but the app never shows them as overspent.
            val overspentCats = json.decodeFromString(MonthEnvelope.serializer(), getPlanPath(token, "/$planId/months/current"))
                .data.month.categories.filter { YnabRules.overspent(it.balance, it.hidden, it.deleted, it.groupName) }
            val overspent = overspentCats.size

            suspend fun transactions(type: String): List<TransactionDto> =
                json.decodeFromString(
                    TransactionsEnvelope.serializer(),
                    getPlanPath(token, "/$planId/transactions?type=$type"),
                ).data.transactions.filterNot { it.deleted }

            // The API's "uncategorized" also returns transfers between budget accounts, splits and
            // tracking-account entries; keep only what YNAB's app would ask you to categorize.
            val onBudget = all.map { it.id }.toSet()
            val uncategorized = transactions("uncategorized").filter { t ->
                YnabRules.needsCategory(
                    YnabRules.Tx(t.accountId, t.categoryId, t.transferAccountId, t.deleted,
                        t.subtransactions.map { YnabRules.Sub(it.categoryId, it.transferAccountId, it.deleted) }),
                    onBudget,
                )
            }
            // Unapproved: only in accounts that are still open, as the app shows them.
            val openIds = allOpen.map { it.id }.toSet()
            val unapproved = transactions("unapproved").filter { it.accountId in openIds }

            val check = BudgetCheck(uncategorized.size, unapproved.size, accounts, overspent)
            settings.setYnabOverspent(today, overspent)

            val key = today.toString()
            val before = db.budgetDays().get(key)
            // A row from before hadWork was kept reads true, so today keeps scoring as it did.
            val day = CleanDay(before?.clean == true, before?.reopened == true, before?.hadWork == true)
                .fold(check.clean)
            db.budgetDays().upsert(
                BudgetDayEntity(
                    date = key,
                    clean = day.clean,
                    reconcileAgeDays = BudgetCheck.mergeAge(before?.reconcileAgeDays, check.reconcileAgeDays(today)),
                    uncategorized = check.uncategorized,
                    unapproved = check.unapproved,
                    checkedAt = now,
                    reconciled = BudgetCheck.encodeReconciled(
                        BudgetCheck.mergeReconciled(BudgetCheck.decodeReconciled(before?.reconciled), reconciledNow)
                    ),
                    reopened = day.reopened,
                    hadWork = day.hadWork,
                )
            )
            _state.value = _state.value.copy(connected = true, planName = plan?.second.orEmpty().ifBlank { _state.value.planName },
                accounts = all,
                lastCheck = check, checkedAt = now, busy = false, error = null,
                uncategorizedItems = uncategorized.map(::describe),
                unapprovedItems = unapproved.map(::describe),
                overspentItems = overspentCats.map { "${it.name} ${money(it.balance)}" })
            true
        }.getOrElse {
            if (it is Unauthorized) vault.clear()
            _state.value = _state.value.copy(connected = it !is Unauthorized, busy = false,
                error = it.message ?: "Couldn't reach YNAB")
            false
        }
    }

    private fun describe(t: TransactionDto): String {
        val date = runCatching { LocalDate.parse(t.date).format(DateTimeFormatter.ofPattern("MMM d")) }.getOrDefault(t.date)
        return listOf(date, t.payeeName ?: "(no payee)", money(t.amount), t.accountName)
            .filter { it.isNotBlank() }.joinToString(" · ")
    }

    private fun money(milli: Long): String =
        (if (milli < 0) "-" else "") + "$" + "%,.2f".format(kotlin.math.abs(milli) / 1000.0)
}
