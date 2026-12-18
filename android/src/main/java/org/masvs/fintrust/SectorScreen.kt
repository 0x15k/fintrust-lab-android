package org.masvs.fintrust

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.window.OnBackInvokedDispatcher
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

/** Shared navigation and native controls for the FinTrust product sections. */
internal abstract class SectorScreen : Activity() {
    protected abstract val sector: String
    protected abstract fun renderOverview()
    protected abstract fun renderPage(page: String)

    protected lateinit var state: Bundle
        private set
    protected lateinit var content: LinearLayout
        private set

    private lateinit var title: TextView
    private lateinit var scroll: ScrollView
    private var page = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = savedInstanceState?.getString("page").orEmpty()
        state = savedInstanceState?.getBundle("state") ?: Bundle()

        val root = column().apply {
            setBackgroundColor(canvas)
            setOnApplyWindowInsetsListener { view, insets ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars())
                    view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                } else {
                    @Suppress("DEPRECATION")
                    view.setPadding(
                        insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                        insets.systemWindowInsetRight, insets.systemWindowInsetBottom,
                    )
                }
                insets
            }
        }
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(20), dp(4))
        }
        header.addView(text("‹", 30, accent, bold = true).apply {
            gravity = Gravity.CENTER
            contentDescription = "Back"
            isFocusable = true
            background = touchSurface(canvas, canvas)
            setOnClickListener { goBack() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        title = text("", 22, ink, bold = true).apply { markHeading() }
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header)
        content = column().apply {
            isFocusableInTouchMode = true
            setPadding(dp(20), dp(8), dp(20), dp(24))
        }
        scroll = ScrollView(this).apply { addView(content) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        root.requestApplyInsets()
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
            ) { goBack() }
        }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        FinTrustSettings.applyScreenPrivacy(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("page", page)
        outState.putBundle("state", state)
        super.onSaveInstanceState(outState)
    }

    @Deprecated("Legacy Android back dispatch")
    override fun onBackPressed() = goBack()

    private fun goBack() {
        if (page.isEmpty()) finish() else open("")
    }

    protected fun open(page: String) {
        this.page = page
        refresh()
        scroll.scrollTo(0, 0)
    }

    protected fun refresh() {
        title.text = page.ifEmpty { sector }
        content.removeAllViews()
        content.requestFocus()
        if (page.isEmpty()) renderOverview() else renderPage(page)
    }

    /**
     * Resolves whether the hardened control for a given product capability is
     * active for this session. The per-capability default comes from the build;
     * an operator can override it at runtime through the control receiver.
     */
    protected fun secureModeOn(plantKey: String): Boolean =
        SecureModeFlags.isSecureModeOn(this, plantKey, BuildConfig.DEFAULT_SECURE)

    /**
     * Reads a query parameter from an inbound deep-link URI. An opaque
     * (non-hierarchical) URI carries no query component, so it resolves to null
     * instead of throwing UnsupportedOperationException — a malformed or opaque
     * link must not crash the screen.
     */
    protected fun linkParam(name: String): String? {
        val data = intent?.data ?: return null
        if (!data.isHierarchical) return null
        return data.getQueryParameter(name)
    }

    protected fun heading(title: String, detail: String) {
        add(text(title, 20, ink, bold = true).apply { markHeading() }, 14)
        if (detail.isNotEmpty()) copy(detail)
    }

    protected fun copy(message: String) = add(text(message, 14, muted), 8)

    protected fun row(title: String, detail: String) {
        add(rowContent(title, detail).apply { background = surface(card, stroke) }, 10)
    }

    protected enum class StatusTone { AUTHORIZED, BLOCKED, INFO }

    protected fun statusBanner(badge: String, message: String, tone: StatusTone = StatusTone.INFO) {
        val (fill, border, badgeColor) = when (tone) {
            StatusTone.AUTHORIZED -> Triple(authorizedFill, authorizedStroke, green)
            StatusTone.BLOCKED -> Triple(blockedFill, blockedStroke, red)
            StatusTone.INFO -> Triple(noticeFill, noticeStroke, accent)
        }
        add(column().apply {
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = surface(fill, border)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            addView(text(badge, 12, badgeColor, bold = true))
            addView(text(message, 14, ink).apply { setPadding(0, dp(5), 0, 0) })
        }, 14)
    }

    protected fun notice(message: String) {
        add(text(message, 14, ink).apply {
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = surface(noticeFill, noticeStroke)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }, 14)
    }

    protected fun link(page: String, title: String, detail: String) {
        destination(title, detail) { open(page) }
    }

    protected fun destination(title: String, detail: String, action: () -> Unit) {
        val hint = detail.takeIf { FinTrustSettings.showDescriptions(this) }.orEmpty()
        add(rowContent(title, hint).apply {
            minimumHeight = dp(56)
            gravity = Gravity.CENTER_VERTICAL
            background = touchSurface(card, stroke)
            isFocusable = true
            contentDescription = listOf(title, hint).filter(String::isNotEmpty).joinToString(". ")
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            getChildAt(0).importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            getChildAt(1)?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setOnClickListener { action() }
        }, 10)
    }

    protected fun button(title: String, primary: Boolean = true, action: () -> Unit) {
        add(Button(this).apply {
            text = title
            isAllCaps = false
            setTextColor(if (primary) canvas else ink)
            background = if (primary) touchSurface(accent, accent) else touchSurface(card, stroke)
            minHeight = dp(48)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener { action() }
        }, 14)
    }

    protected fun field(
        hint: String,
        value: String = "",
        inputType: Int = InputType.TYPE_CLASS_TEXT,
    ): EditText = EditText(this).apply {
        this.hint = hint
        this.inputType = inputType
        setText(value)
        setTextColor(ink)
        setHintTextColor(muted)
        setPadding(dp(14), dp(10), dp(14), dp(10))
        minHeight = dp(48)
        background = surface(card, stroke)
        add(this, 12)
    }

    protected fun launch(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun rowContent(title: String, detail: String) = column().apply {
        setPadding(dp(14), dp(12), dp(14), dp(12))
        addView(text(title, 15, ink, bold = true))
        if (detail.isNotEmpty()) addView(text(detail, 13, muted).apply { setPadding(0, dp(3), 0, 0) })
    }

    private fun add(view: View, top: Int) {
        content.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
    }

    private fun text(value: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun TextView.markHeading() {
        if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun surface(fill: Int, border: Int) = GradientDrawable().apply {
        setColor(fill)
        setStroke(dp(1), border)
        cornerRadius = dp(12).toFloat()
    }

    private fun touchSurface(fill: Int, border: Int) =
        RippleDrawable(ColorStateList.valueOf(0x337f8994), surface(fill, border), null)

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        val canvas = Color.rgb(14, 17, 20)
        val card = Color.rgb(24, 28, 34)
        val stroke = Color.rgb(42, 48, 57)
        val ink = Color.rgb(234, 237, 241)
        val muted = Color.rgb(153, 164, 178)
        val accent = Color.rgb(245, 204, 67)
        val noticeFill = Color.rgb(18, 32, 42)
        val noticeStroke = Color.rgb(41, 65, 83)
        val authorizedFill = Color.rgb(17, 37, 31)
        val authorizedStroke = Color.rgb(34, 69, 55)
        val blockedFill = Color.rgb(46, 22, 25)
        val blockedStroke = Color.rgb(110, 44, 51)
        val green = Color.rgb(53, 212, 154)
        val red = Color.rgb(248, 113, 113)
    }
}

internal class ProductsScreen : SectorScreen() {
    override val sector = "FinTrust"

    override fun renderOverview() {
        heading("Products & settings", "")
        destination("Payments & Transfers", "Send money, review payment requests, and manage bills") {
            startActivity(Intent(this, PaymentsScreen::class.java))
        }
        destination("Cards & Crypto", "Manage your card, payment tokens, and custody access") {
            startActivity(Intent(this, CardsScreen::class.java))
        }
        destination("Connectivity & IPC", "Check your connection, rates, and service updates") {
            startActivity(Intent(this, ConnectivityScreen::class.java))
        }
        destination("Privacy & Settings", "Manage your preferences, screen privacy, and support") {
            startActivity(Intent(this, PrivacyScreen::class.java))
        }
    }

    override fun renderPage(page: String) = renderOverview()
}
