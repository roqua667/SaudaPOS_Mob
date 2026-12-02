package kz.sauda.pos
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.widget.TextView
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object Ui {
    var INK: Int = 0xff16161d.toInt()
    var MUTED: Int = 0xff6b6b78.toInt()
    var BG: Int = 0xfff5f5f8.toInt()
    var SURFACE: Int = 0xffffffff.toInt()
    var SURFACE_ALT: Int = 0xfff0f0f4.toInt()
    var PHOTO_BG: Int = 0xfff1f1f5.toInt()
    var STROKE: Int = 0xffebebf0.toInt()
    var STROKE_STRONG: Int = 0xffdcdce3.toInt()
    var SCREEN_BG: Int = 0xfff5f5f8.toInt()
    var ACCENT: Int = 0xff4f2fb3.toInt()
    var ACCENT_DARK: Int = 0xff3d2391.toInt()
    var TINT: Int = 0xffefebfb.toInt()
    var SUCCESS: Int = 0xff15803d.toInt()
    var SUCCESS_TINT: Int = 0xffe7f5ec.toInt()
    var DANGER: Int = 0xffc62828.toInt()
    var DANGER_TINT: Int = 0xfffdecec.toInt()
    const val TOUCH: Int = 48
    var RIPPLE: Int = 0x1a16161d
    var RIPPLE_ACCENT: Int = 0x334f2fb3
    const val RIPPLE_ON_ACCENT: Int = 0x33ffffff
    var DARK: Boolean = false
    private var radiusScale: Float = 1f
    fun load(activity: android.app.Activity) {
        var res: android.content.res.Resources = activity.getResources()
        INK = res.getColor(R.color.ink, null)
        MUTED = res.getColor(R.color.muted, null)
        BG = res.getColor(R.color.bg, null)
        SURFACE = res.getColor(R.color.surface, null)
        SURFACE_ALT = res.getColor(R.color.surface_alt, null)
        PHOTO_BG = res.getColor(R.color.photo_bg, null)
        STROKE = res.getColor(R.color.stroke, null)
        STROKE_STRONG = res.getColor(R.color.stroke_strong, null)
        SUCCESS = res.getColor(R.color.success, null)
        SUCCESS_TINT = res.getColor(R.color.success_tint, null)
        DANGER = res.getColor(R.color.danger, null)
        DANGER_TINT = res.getColor(R.color.danger_tint, null)
        RIPPLE = res.getColor(R.color.ripple, null)
        ACCENT = themeColor(activity, R.attr.saudaAccent, ACCENT)
        ACCENT_DARK = themeColor(activity, R.attr.saudaAccentText, ACCENT_DARK)
        TINT = themeColor(activity, R.attr.saudaTint, TINT)
        RIPPLE_ACCENT = themeColor(activity, R.attr.saudaHighlight, RIPPLE_ACCENT)
        DARK = Appearance.isDark(activity)
        radiusScale = Appearance.radiusScale(activity)
        SCREEN_BG = (if (Appearance.hasWallpaper(activity)) Color.TRANSPARENT else BG)
    }
    private fun themeColor(context: Context, attr: Int, fallback: Int): Int {
        var value: android.util.TypedValue = android.util.TypedValue()
        if (!context.getTheme().resolveAttribute(attr, value, true)) {
            return fallback
        }
        if (((value.type >= android.util.TypedValue.TYPE_FIRST_COLOR_INT) && (value.type <= android.util.TypedValue.TYPE_LAST_COLOR_INT))) {
            return value.`data`
        }
        return fallback
    }
    private val MONEY: ThreadLocal<DecimalFormat> = ThreadLocal.withInitial(convertedLambda@ {         var symbols: DecimalFormatSymbols = DecimalFormatSymbols(Locale("ru"))
        symbols.setGroupingSeparator(' ')
        return@convertedLambda DecimalFormat("#,##0.##", symbols) })
    fun dp(context: Context, size: Float): Int {
        return Math.round((size * context.getResources().getDisplayMetrics().density))
    }
    fun wide(context: Context): Boolean {
        return (context.getResources().getConfiguration().screenWidthDp >= 580)
    }
    fun text(context: Context, label: String, size: Int, color: Int, bold: Boolean): TextView {
        var view: TextView = TextView(context)
        view.setText(label)
        view.setTextSize((size).toFloat())
        view.setTextColor(color)
        view.setIncludeFontPadding(false)
        if (bold) {
            view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        }
        return view
    }
    fun amount(context: Context, label: String, size: Int, color: Int): TextView {
        var view: TextView = text(context, label, size, color, true)
        view.setFontFeatureSettings("tnum")
        return view
    }
    fun button(context: Context, label: String, primary: Boolean): TextView {
        var button: TextView = text(context, label, 15, (if (primary) Color.WHITE else INK), true)
        button.setGravity(Gravity.CENTER)
        button.setPadding(dp(context, 16), dp(context, 8), dp(context, 16), dp(context, 8))
        button.setMinHeight(dp(context, TOUCH))
        button.setMinWidth(dp(context, TOUCH))
        button.setBackground((if (primary) ripple(context, ACCENT, 12, 0, RIPPLE_ON_ACCENT) else ripple(context, SURFACE, 12, STROKE_STRONG, RIPPLE)))
        button.setClickable(true)
        button.setFocusable(true)
        return button
    }
    fun ghostButton(context: Context, label: String, color: Int): TextView {
        var button: TextView = text(context, label, 14, color, true)
        button.setGravity(Gravity.CENTER_VERTICAL)
        button.setPadding(dp(context, 12), 0, dp(context, 12), 0)
        button.setMinHeight(dp(context, TOUCH))
        var mask: GradientDrawable = background(Color.WHITE, 12, context)
        button.setBackground(RippleDrawable(ColorStateList.valueOf(RIPPLE), null, mask))
        button.setClickable(true)
        button.setFocusable(true)
        return button
    }
    fun background(color: Int, radius: Int, context: Context): GradientDrawable {
        var background: GradientDrawable = GradientDrawable()
        background.setColor(color)
        background.setCornerRadius((dp(context, (radius * radiusScale))).toFloat())
        return background
    }
    fun card(context: Context, radius: Int): GradientDrawable {
        var card: GradientDrawable = background(SURFACE, radius, context)
        card.setStroke(Math.max(1, dp(context, 1)), STROKE)
        return card
    }
    fun ripple(context: Context, color: Int, radius: Int): RippleDrawable {
        return ripple(context, color, radius, 0, RIPPLE)
    }
    fun ripple(context: Context, color: Int, radius: Int, stroke: Int, rippleColor: Int): RippleDrawable {
        var shape: GradientDrawable = background(color, radius, context)
        if ((stroke != 0)) {
            shape.setStroke(Math.max(1, dp(context, 1)), stroke)
        }
        return RippleDrawable(ColorStateList.valueOf(rippleColor), shape, null)
    }
    fun money(minor: Long): String {
        return ((MONEY.`get`().format(BigDecimal.valueOf(minor, 2))).toString() + " ₸")
    }
    fun moneyInput(minor: Long): String {
        return BigDecimal.valueOf(minor, 2).stripTrailingZeros().toPlainString().replace('.', ',')
    }
    fun parseMoney(value: String): Long? {
        var normalized: String = value.trim().replace(" ", "").replace(" ", "").replace(" ", "").replace(',', '.')
        if (!normalized.matches(Regex("(?:[0-9]{1,15}(?:\\.[0-9]{0,2})?|\\.[0-9]{1,2})"))) {
            return null
        }
        try {
            return BigDecimal(normalized).movePointRight(2).longValueExact()
        } catch (e: ArithmeticException) {
            return null
        }
    }
    fun dp(context: Context, size: Int): Int = dp(context, size.toFloat())
}
