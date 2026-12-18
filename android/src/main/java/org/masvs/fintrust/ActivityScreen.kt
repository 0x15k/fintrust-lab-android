package org.masvs.fintrust

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/** Offline activity, account records, receipts, and local search. */
class ActivityScreen : Activity() {
    private lateinit var content: LinearLayout
    private lateinit var scroll: ScrollView
    private var account: AccountActivity? = null
    private var page = Page.ACTIVITY
    private var receiptReference: String? = null

    private enum class Page(val title: String, val description: String) {
        ACTIVITY("Activity", "fintrust_activity"),
        RECORDS("Records", "fintrust_account_records"),
        RECEIPT("Receipt", "fintrust_receipt"),
        PREVIEW("Preview", "fintrust_receipt_preview"),
        NOTES("Notes", "fintrust_notes"),
        MOVEMENTS("Find movements", "fintrust_find_movements"),
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val savedPage = savedInstanceState?.getString("page")
        page = Page.entries.firstOrNull { it.name == savedPage } ?: Page.ACTIVITY
        receiptReference = savedInstanceState?.getString("receipt_reference")

        val root = column().apply {
            setBackgroundColor(backgroundColor)
            setOnApplyWindowInsetsListener { view, insets ->
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars())
                    view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                } else {
                    view.setPadding(
                        insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                        insets.systemWindowInsetRight, insets.systemWindowInsetBottom,
                    )
                }
                insets
            }
        }
        content = column().apply { setPadding(dp(20), dp(18), dp(20), dp(24)) }
        scroll = ScrollView(this).apply { addView(content) }
        root.addView(scroll)
        setContentView(root)
        root.requestApplyInsets()
        render("Loading account activity…")

        val store = OfflineActivityStore(applicationContext)
        cacheExecutor.execute {
            val result = runCatching { AccountActivity.parse(store.load { AccountActivity.sample() }) }
            runOnUiThread {
                if (!isDestroyed) {
                    account = result.getOrNull()
                    render("Offline activity is unavailable.")
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        FinTrustSettings.applyScreenPrivacy(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("page", page.name)
        outState.putString("receipt_reference", receiptReference)
        super.onSaveInstanceState(outState)
    }

    private fun show(destination: Page) {
        page = destination
        render()
        scroll.scrollTo(0, 0)
    }

    private fun render(emptyMessage: String = "Offline activity is unavailable.") {
        content.removeAllViews()
        content.contentDescription = page.description
        content.addView(label(page.title, 24, ink, bold = true))
        if (page == Page.ACTIVITY) {
            content.addSpaced(action("Explore FinTrust", primary = false) {
                startActivity(Intent(this, ProductsScreen::class.java))
            }, 14)
        }
        val snapshot = account
        if (snapshot == null) {
            content.addSpaced(label(emptyMessage, 15, muted), 24)
            return
        }

        when (page) {
            Page.ACTIVITY, Page.RECORDS -> renderHistory(snapshot)
            Page.RECEIPT -> renderReceipt(snapshot.movements.firstOrNull())
            Page.PREVIEW -> renderPreview(snapshot.movements.firstOrNull(), receiptReference)
            Page.NOTES -> renderSearch(listOf(
                SearchEntry("Rent — March", "Movement note"),
                SearchEntry("Rent deposit", "Movement note"),
                SearchEntry("Grocery run", "Movement note"),
            ))
            Page.MOVEMENTS -> renderSearch(snapshot.movements.map {
                SearchEntry(it.name, it.date, it.amount)
            })
        }
    }

    private fun renderHistory(snapshot: AccountActivity) {
        if (page == Page.RECORDS) {
            content.addSpaced(label("Account records", 20, ink, bold = true), 28)
            content.addSpaced(label("Statements and movement history", 14, muted), 8)
        } else {
            content.addSpaced(label("Cached offline balance", 14, muted, centered = true), 28)
            content.addSpaced(label(snapshot.balance, 36, ink, bold = true, centered = true), 4)
        }

        snapshot.movements.forEach { content.addSpaced(movementCard(it), 12) }
        content.addSpaced(protection("Offline activity is encrypted at rest"), 20)
        if (page == Page.ACTIVITY) {
            content.addSpaced(action("View account records") { show(Page.RECORDS) }, 18)
        } else {
            content.addSpaced(action("Find movements") { show(Page.MOVEMENTS) }, 18)
            content.addSpaced(action("Search notes", primary = false) { show(Page.NOTES) }, 8)
            content.addSpaced(action("View latest receipt", primary = false) {
                receiptReference = null
                show(Page.RECEIPT)
            }, 8)
            content.addSpaced(action("Back to activity", primary = false) { show(Page.ACTIVITY) }, 8)
        }
    }

    private fun renderReceipt(movement: Movement?) {
        content.addSpaced(label("Generate receipt", 20, ink, bold = true), 28)
        content.addSpaced(label("For your latest transaction", 14, muted), 8)
        if (movement == null) {
            content.addSpaced(label("No transaction available.", 15, muted), 16)
        } else {
            content.addSpaced(movementCard(movement), 16)
            val reference = receiptReference
            if (reference == null) {
                content.addSpaced(action("Create receipt") {
                    receiptReference = "RC-" + UUID.randomUUID().toString().uppercase()
                    render()
                }, 18)
            } else {
                content.addSpaced(label("Reference", 14, muted), 18)
                content.addSpaced(label(reference, 14, ink, bold = true), 4)
                content.addSpaced(action("Preview receipt") { show(Page.PREVIEW) }, 18)
            }
        }
        content.addSpaced(action("Back to records", primary = false) { show(Page.RECORDS) }, 18)
    }

    private fun renderPreview(movement: Movement?, reference: String?) {
        if (movement == null || reference == null) {
            content.addSpaced(label("No receipt available.", 15, muted), 18)
        } else {
            val document = column().apply {
                setPadding(dp(16), dp(18), dp(16), dp(18))
                background = surface(card, divider)
                addView(label("FinTrust receipt", 20, ink, bold = true))
                addSpaced(label(reference, 13, muted), 8)
                addSpaced(label(movement.name, 16, ink, bold = true), 16)
                addSpaced(label(movement.date, 13, muted), 4)
                addSpaced(label(movement.amount, 20, ink, bold = true), 8)
            }
            content.addSpaced(document, 20)
            content.addSpaced(protection("Sharing grants temporary read access to this receipt"), 18)
            val message = label("", 14, muted).apply { visibility = View.GONE }
            val share = action("Share receipt")
            share.setOnClickListener {
                share.isEnabled = false
                message.visibility = View.GONE
                cacheExecutor.execute {
                    val result = runCatching {
                        ReceiptExport.createShareIntent(
                            applicationContext, reference, movement.name, movement.date, movement.amount,
                        )
                    }
                    runOnUiThread {
                        if (!isDestroyed && share.isAttachedToWindow) {
                            share.isEnabled = true
                            try {
                                startActivity(Intent.createChooser(result.getOrThrow(), "Share receipt"))
                            } catch (_: Exception) {
                                message.text = "Could not share the receipt."
                                message.visibility = View.VISIBLE
                            }
                        }
                    }
                }
            }
            content.addSpaced(share, 16)
            content.addSpaced(message, 8)
        }
        content.addSpaced(action("Back to receipt", primary = false) { show(Page.RECEIPT) }, 16)
    }

    private data class SearchEntry(val title: String, val detail: String, val amount: String = "")

    private fun renderSearch(entries: List<SearchEntry>) {
        val isNotes = page == Page.NOTES
        content.addSpaced(label(if (isNotes) "Search notes" else "Search transaction history", 20, ink, bold = true), 26)
        val search = EditText(this).apply {
            hint = if (isNotes) "Note title" else "Movement name"
            setHintTextColor(muted)
            setTextColor(ink)
            inputType = InputType.TYPE_CLASS_TEXT
            isSingleLine = true
            filters = arrayOf(InputFilter.LengthFilter(100))
        }
        val results = column()
        fun showResults(query: String) {
            results.removeAllViews()
            val matches = entries.filter { it.title.contains(query, ignoreCase = true) }
            if (matches.isEmpty()) {
                results.addSpaced(label("No matches", 15, muted), 12)
            }
            matches.forEach {
                if (isNotes) {
                    results.addSpaced(column().apply {
                        background = surface(card, divider)
                        setPadding(dp(14), dp(12), dp(14), dp(12))
                        addView(label(it.title, 15, ink, bold = true))
                        addSpaced(label(it.detail, 12, muted), 3)
                    }, 10)
                } else {
                    results.addSpaced(movementCard(Movement(it.title, it.detail, it.amount)), 10)
                }
            }
        }
        content.addSpaced(search, 12)
        content.addSpaced(action("Search") {
            val keyboard = getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            keyboard?.hideSoftInputFromWindow(search.windowToken, 0)
            showResults(search.text.toString().trim())
        }, 8)
        content.addSpaced(results, 12)
        showResults("")
        content.addSpaced(protection("Search matches the text you enter"), 18)
        content.addSpaced(action("Back to records", primary = false) { show(Page.RECORDS) }, 16)
    }

    private fun protection(message: String) = column().apply {
        background = surface(0xff11251f.toInt(), 0xff224537.toInt())
        setPadding(dp(14), dp(12), dp(14), dp(12))
        addView(label("SECURE MODE ON", 12, green, bold = true))
        addSpaced(label(message, 14, ink), 5)
    }

    private fun action(title: String, primary: Boolean = true, onClick: (() -> Unit)? = null) =
        Button(this).apply {
            text = title
            isAllCaps = false
            setTextColor(if (primary) backgroundColor else ink)
            background = if (primary) surface(yellow, yellow) else surface(card, divider)
            minHeight = dp(48)
            onClick?.let { listener -> setOnClickListener { listener() } }
        }

    private fun movementCard(movement: Movement): View =
        LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = surface(card, divider)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            val positive = movement.amount.startsWith("+")
            addView(label(if (positive) "↙" else "↗", 19, if (positive) green else muted))
            addView(
                column().apply {
                    setPadding(dp(12), 0, dp(8), 0)
                    addView(label(movement.name, 15, ink, bold = true))
                    addSpaced(label(movement.date, 12, muted), 2)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(label(movement.amount, 14, if (positive) green else ink, bold = true))
        }

    private fun label(
        value: String,
        size: Int,
        color: Int,
        bold: Boolean = false,
        centered: Boolean = false,
    ): TextView = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        if (centered) gravity = Gravity.CENTER
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun LinearLayout.addSpaced(view: View, top: Int) {
        addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
    }

    private fun surface(fill: Int, border: Int) =
        GradientDrawable().apply {
            setColor(fill)
            setStroke(dp(1), border)
            cornerRadius = dp(12).toFloat()
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    private data class Movement(val name: String, val date: String, val amount: String)

    private data class AccountActivity(val balance: String, val movements: List<Movement>) {
        companion object {
            fun sample(): String = JSONObject()
                .put("balance", "₿ 1.284 00")
                .put(
                    "movements",
                    JSONArray()
                        .put(movement("Deposit", "Today · 09:12", "+0.0120 BTC"))
                        .put(movement("Card payment", "Yesterday", "−42.80 USD"))
                        .put(movement("Transfer", "Mon", "−0.0050 BTC")),
                )
                .toString()

            fun parse(value: String): AccountActivity {
                val data = JSONObject(value)
                val entries = data.getJSONArray("movements")
                val movements = List(entries.length()) { index ->
                    val entry = entries.getJSONObject(index)
                    Movement(entry.getString("name"), entry.getString("date"), entry.getString("amount"))
                }
                return AccountActivity(data.getString("balance"), movements)
            }

            private fun movement(name: String, date: String, amount: String) =
                JSONObject().put("name", name).put("date", date).put("amount", amount)
        }
    }

    private companion object {
        val cacheExecutor = Executors.newSingleThreadExecutor()
        val card = Color.rgb(24, 28, 34)
        val divider = Color.rgb(42, 48, 57)
        val backgroundColor = Color.rgb(14, 17, 20)
        val ink = Color.rgb(234, 237, 241)
        val muted = Color.rgb(153, 164, 178)
        val green = Color.rgb(53, 212, 154)
        val yellow = Color.rgb(245, 204, 67)
    }
}
