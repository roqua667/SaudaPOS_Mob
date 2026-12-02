package kz.sauda.pos
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import java.io.File

object Appearance {
    private const val PREFS: String = "appearance"
    const val THEME_SYSTEM: Int = 0
    const val THEME_LIGHT: Int = 1
    const val THEME_DARK: Int = 2
    val THEME_NAMES: Array<String> = arrayOf("Как в системе", "Светлая", "Тёмная")
    val ACCENT_NAMES: Array<String> = arrayOf("Фиолетовый", "Индиго", "Синий", "Бирюзовый", "Зелёный", "Оранжевый", "Красный", "Розовый", "Кофейный", "Графит")
    val ACCENT_STYLES: IntArray = intArrayOf(R.style.Accent_Violet, R.style.Accent_Indigo, R.style.Accent_Blue, R.style.Accent_Teal, R.style.Accent_Green, R.style.Accent_Orange, R.style.Accent_Red, R.style.Accent_Pink, R.style.Accent_Coffee, R.style.Accent_Graphite)
    val ACCENT_SWATCHES: IntArray = intArrayOf(0xff4f2fb3.toInt(), 0xff4338ca.toInt(), 0xff1d5fd1.toInt(), 0xff0f766e.toInt(), 0xff15803d.toInt(), 0xffc2410c.toInt(), 0xffc62828.toInt(), 0xffbe185d.toInt(), 0xff92400e.toInt(), 0xff334155.toInt())
    val RADIUS_NAMES: Array<String> = arrayOf("Острые", "Обычные", "Круглые")
    private val RADIUS_SCALES: FloatArray = floatArrayOf(0.45f, 1f, 1.6f)
    val TEXT_NAMES: Array<String> = arrayOf("Мелкий", "Обычный", "Крупный", "Очень крупный")
    private val TEXT_SCALES: FloatArray = floatArrayOf(0.9f, 1f, 1.1f, 1.2f)
    val CARD_NAMES: Array<String> = arrayOf("Компактные", "Обычные", "Крупные")
    private val CARD_SCALES: FloatArray = floatArrayOf(0.82f, 1f, 1.25f)
    const val WALLPAPER_NONE: String = "none"
    const val WALLPAPER_PHOTO: String = "photo"
    val GRADIENT_KEYS: Array<String> = arrayOf("lavender", "dawn", "ocean", "mint", "sunset", "night")
    val GRADIENT_NAMES: Array<String> = arrayOf("Лаванда", "Рассвет", "Океан", "Мята", "Закат", "Ночь")
    private val GRADIENT_COLORS: Array<IntArray> = arrayOf(intArrayOf(0xffe9e4ff.toInt(), 0xfffdf2f8.toInt()), intArrayOf(0xfffde68a.toInt(), 0xfffca5a5.toInt(), 0xffc4b5fd.toInt()), intArrayOf(0xffbae6fd.toInt(), 0xffa5b4fc.toInt()), intArrayOf(0xffccfbf1.toInt(), 0xffd9f99d.toInt()), intArrayOf(0xfff97316.toInt(), 0xffdb2777.toInt()), intArrayOf(0xff1e1b4b.toInt(), 0xff0f172a.toInt(), 0xff312e81.toInt()))
    private fun prefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }
    fun theme(context: Context): Int {
        return clamp(prefs(context).getInt("theme", THEME_SYSTEM), THEME_NAMES.length)
    }
    fun setTheme(context: Context, value: Int) {
        prefs(context).edit().putInt("theme", value).apply()
    }
    fun isDark(context: Context): Boolean {
        var mode: Int = (context.getResources().getConfiguration().uiMode and Configuration.UI_MODE_NIGHT_MASK)
        return (mode == Configuration.UI_MODE_NIGHT_YES)
    }
    fun `override`(base: Context): Configuration {
        var system: Configuration = base.getResources().getConfiguration()
        var `override`: Configuration = Configuration()
        `override`.fontScale = (system.fontScale * TEXT_SCALES[textSize(base)])
        var theme: Int = theme(base)
        if ((theme != THEME_SYSTEM))     {
            var night: Int = (if ((theme == THEME_DARK)) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            `override`.uiMode = ((system.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night)
        }
        return `override`
    }
    fun accent(context: Context): Int {
        return clamp(prefs(context).getInt("accent", 0), ACCENT_STYLES.length)
    }
    fun setAccent(context: Context, value: Int) {
        prefs(context).edit().putInt("accent", value).apply()
    }
    fun accentStyle(context: Context): Int {
        return ACCENT_STYLES[accent(context)]
    }
    fun radius(context: Context): Int {
        return clamp(prefs(context).getInt("radius", 1), RADIUS_SCALES.length)
    }
    fun setRadius(context: Context, value: Int) {
        prefs(context).edit().putInt("radius", value).apply()
    }
    fun radiusScale(context: Context): Float {
        return RADIUS_SCALES[radius(context)]
    }
    fun textSize(context: Context): Int {
        return clamp(prefs(context).getInt("text", 1), TEXT_SCALES.length)
    }
    fun setTextSize(context: Context, value: Int) {
        prefs(context).edit().putInt("text", value).apply()
    }
    fun cardSize(context: Context): Int {
        return clamp(prefs(context).getInt("cards", 1), CARD_SCALES.length)
    }
    fun setCardSize(context: Context, value: Int) {
        prefs(context).edit().putInt("cards", value).apply()
    }
    fun cardScale(context: Context): Float {
        return CARD_SCALES[cardSize(context)]
    }
    fun orderOnRight(context: Context): Boolean {
        return prefs(context).getBoolean("order_right", false)
    }
    fun setOrderOnRight(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("order_right", value).apply()
    }
    fun storeName(context: Context): String {
        var name: String? = prefs(context).getString("store_name", "")
        return (if (((name == null) || name.trim().isEmpty())) "Сауда Касса" else name.trim())
    }
    fun storeNameRaw(context: Context): String {
        var name: String? = prefs(context).getString("store_name", "")
        return (if ((name == null)) "" else name)
    }
    fun setStoreName(context: Context, value: String?) {
        var name: String = (if ((value == null)) "" else value.trim())
        if ((name.length > 40)) {
            name = name.substring(0, 40)
        }
        prefs(context).edit().putString("store_name", name).apply()
    }
    fun wallpaper(context: Context): String {
        var key: String? = prefs(context).getString("wallpaper", WALLPAPER_NONE)
        if ((WALLPAPER_PHOTO.equals(key) && !wallpaperFile(context).isFile())) {
            return WALLPAPER_NONE
        }
        return (if ((key == null)) WALLPAPER_NONE else key)
    }
    fun setWallpaper(context: Context, key: String) {
        prefs(context).edit().putString("wallpaper", key).apply()
    }
    fun hasWallpaper(context: Context): Boolean {
        return !WALLPAPER_NONE.equals(wallpaper(context))
    }
    fun wallpaperDim(context: Context): Int {
        return Math.max(20, Math.min(85, prefs(context).getInt("wallpaper_dim", 45)))
    }
    fun setWallpaperDim(context: Context, value: Int) {
        prefs(context).edit().putInt("wallpaper_dim", value).apply()
    }
    fun wallpaperFile(context: Context): File {
        return File(context.getFilesDir(), "wallpaper.jpg")
    }
    fun gradient(key: String): GradientDrawable? {
            var index: Int = 0
        while ((index < GRADIENT_KEYS.length)) {
            if (GRADIENT_KEYS[index].equals(key))         {
                return GradientDrawable(GradientDrawable.Orientation.TL_BR, GRADIENT_COLORS[index])
            }
            index++
        }
        return null
    }
    fun reset(context: Context) {
        prefs(context).edit().remove("theme").remove("accent").remove("radius").remove("text").remove("cards").remove("order_right").remove("wallpaper").remove("wallpaper_dim").apply()
    }
    private fun clamp(value: Int, size: Int): Int {
        return (if (((value < 0) || (value >= size))) 0 else value)
    }
}
