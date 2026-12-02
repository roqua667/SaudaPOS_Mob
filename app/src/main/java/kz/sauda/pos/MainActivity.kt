package kz.sauda.pos
import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Insets
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedHashMap
import java.util.UUID
import java.util.concurrent.ExecutorService
import kz.sauda.pos.Ui.dp

class MainActivity : Activity() {
    lateinit var db: PosDatabase
    lateinit var io: ExecutorService
    lateinit var images: ImageStore
    lateinit var kaspiScreens: KaspiScreens
    val order: LinkedHashMap<Long, PosDatabase.Line> = LinkedHashMap()
    var categories: MutableList<PosDatabase.Category> = mutableListOf()
    var products: MutableList<PosDatabase.Product> = mutableListOf()
    var categoryId: Long = 0
    var catalogReady: Boolean = false
    var catalogFailed: Boolean = false
    var checkingDraft: Boolean = false
    private lateinit var catalogEditor: CatalogEditor
    private lateinit var receipts: ReceiptScreens
    private lateinit var settings: SettingsScreen
    private var register: RegisterScreen? = null
    private lateinit var wallpaper: ImageView
    private lateinit var wallpaperScrim: View
    private lateinit var statusBar: View
    private lateinit var content: LinearLayout
    private lateinit var header: LinearLayout
    private lateinit var headerLine: View
    private lateinit var body: FrameLayout
    private var page: Int = REGISTER
    private var token: String = UUID.randomUUID().toString()
    private var protectedKaspiDraft: String? = null
    private lateinit var kaspiPayments: KaspiPayments
    protected override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        applyOverrideConfiguration(Appearance.`override`(base))
    }
    protected override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        getTheme().applyStyle(Appearance.accentStyle(this), true)
        Ui.load(this)
        var app: SaudaApplication = (getApplication() as SaudaApplication)
        db = app.db
        io = app.io
        images = app.images
        catalogEditor = CatalogEditor(this)
        receipts = ReceiptScreens(this)
        settings = SettingsScreen(this)
        kaspiPayments = app.kaspiPayments
        kaspiScreens = KaspiScreens(this, kaspiPayments)
        restoreDraft(state)
        createShell()
        catalogChanged()
        selectPage(page)
    }
    private fun createShell() {
        var root: FrameLayout = FrameLayout(this)
        root.setBackgroundColor(Ui.BG)
        wallpaper = ImageView(this)
        wallpaper.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
        root.addView(wallpaper, FrameLayout.LayoutParams(-1, -1))
        wallpaperScrim = View(this)
        root.addView(wallpaperScrim, FrameLayout.LayoutParams(-1, -1))
        var shell: LinearLayout = LinearLayout(this)
        shell.setOrientation(LinearLayout.VERTICAL)
        root.addView(shell, FrameLayout.LayoutParams(-1, -1))
        statusBar = View(this)
        statusBar.setBackgroundColor(Ui.SURFACE)
        shell.addView(statusBar, LinearLayout.LayoutParams(-1, 0))
        content = LinearLayout(this)
        shell.addView(content, LinearLayout.LayoutParams(-1, 0, (1).toFloat()))
        header = LinearLayout(this)
        header.setBackgroundColor(Ui.SURFACE)
        content.addView(header)
        headerLine = View(this)
        headerLine.setBackgroundColor(Ui.STROKE)
        content.addView(headerLine)
        body = FrameLayout(this)
        content.addView(body)
        if ((Build.VERSION.SDK_INT >= 30))     {
            getWindow().setDecorFitsSystemWindows(false)
            shell.setOnApplyWindowInsetsListener(convertedLambda@ { view, windowInsets ->
            var bars: Insets = windowInsets.getInsets((WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()))
            statusBar.getLayoutParams().height = bars.top
            statusBar.requestLayout()
            view.setPadding(bars.left, 0, bars.right, bars.bottom)
            return@convertedLambda windowInsets })
        }
        if ((Build.VERSION.SDK_INT >= 26))     {
            getWindow().getDecorView().setSystemUiVisibility((if (Ui.DARK) 0 else (View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR)))
        }
        getWindow().setNavigationBarColor(Ui.BG)
        getWindow().setStatusBarColor(Ui.SURFACE)
        if ((Build.VERSION.SDK_INT >= 29)) {
            getWindow().setNavigationBarContrastEnforced(false)
        }
        setContentView(root)
        shell.requestApplyInsets()
        applyWallpaper()
    }
    fun applyWallpaper() {
        var key: String = Appearance.wallpaper(this)
        var dim: Int = Appearance.wallpaperDim(this)
        wallpaperScrim.setBackgroundColor(Color.argb(Math.round((dim * 2.55f)), Color.red(Ui.BG), Color.green(Ui.BG), Color.blue(Ui.BG)))
        if (Appearance.WALLPAPER_NONE.equals(key))     {
            wallpaper.setImageDrawable(null)
            wallpaper.setVisibility(View.GONE)
            wallpaperScrim.setVisibility(View.GONE)
            return
        }
        wallpaper.setVisibility(View.VISIBLE)
        wallpaperScrim.setVisibility(View.VISIBLE)
        var gradient: android.graphics.drawable.GradientDrawable? = Appearance.gradient(key)
        if ((gradient != null))     {
            wallpaper.setScaleType(ImageView.ScaleType.FIT_XY)
            wallpaper.setImageDrawable(gradient)
            return
        }
        wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP)
        var `file`: java.io.File = Appearance.wallpaperFile(this)
        var metrics: android.util.DisplayMetrics = getResources().getDisplayMetrics()
        var target: Int = Math.max(metrics.widthPixels, metrics.heightPixels)
        io.execute(convertedLambda@ {         var bitmap: android.graphics.Bitmap? = SettingsScreen.decodeSampled(`file`, target)
            runOnUiThread(convertedLambda@ {         if ((isDestroyed() || !Appearance.WALLPAPER_PHOTO.equals(Appearance.wallpaper(this)))) {
                return@convertedLambda
            }
            wallpaper.setImageBitmap(bitmap) }) })
    }
    fun appearanceChanged(recreateNeeded: Boolean) {
        if (recreateNeeded)     {
            recreate()
            return
        }
        Ui.load(this)
        applyWallpaper()
        selectPage(page)
    }
    private fun drawHeader() {
        header.removeAllViews()
        var wide: Boolean = (getResources().getConfiguration().screenWidthDp >= 600)
        var line: Int = Math.max(1, dp(this, 1))
        if (wide)     {
            content.setOrientation(LinearLayout.HORIZONTAL)
            header.setLayoutParams(LinearLayout.LayoutParams(dp(this, 80), -1))
            headerLine.setLayoutParams(LinearLayout.LayoutParams(line, -1))
            body.setLayoutParams(LinearLayout.LayoutParams(0, -1, (1).toFloat()))
            drawRail()
        } else     {
            content.setOrientation(LinearLayout.VERTICAL)
            header.setLayoutParams(LinearLayout.LayoutParams(-1, -2))
            headerLine.setLayoutParams(LinearLayout.LayoutParams(-1, line))
            body.setLayoutParams(LinearLayout.LayoutParams(-1, 0, (1).toFloat()))
            drawTopBar()
        }
    }
    private fun drawRail() {
        header.setOrientation(LinearLayout.VERTICAL)
        header.setGravity(Gravity.CENTER_HORIZONTAL)
        header.setPadding(0, dp(this, 16), 0, dp(this, 16))
        var mark: ImageView = ImageView(this)
        mark.setImageResource(R.drawable.sauda_mark)
        mark.setContentDescription(Appearance.storeName(this))
        mark.setTooltipText(Appearance.storeName(this))
        var markParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(dp(this, 36), dp(this, 36))
        markParams.bottomMargin = dp(this, 20)
        header.addView(mark, markParams)
            var index: Int = 0
        while ((index < SECTION_LABELS.length)) {
            var destination: Int = index
            var selected: Boolean = (page == index)
            var tab: ImageView = ImageView(this)
            tab.setImageResource(SECTION_ICONS[index])
            tab.setScaleType(ImageView.ScaleType.CENTER)
            tab.setColorFilter((if (selected) Color.WHITE else Ui.MUTED))
            tab.setBackground((if (selected) Ui.ripple(this, Ui.ACCENT, 14, 0, Ui.RIPPLE_ON_ACCENT) else Ui.ripple(this, Color.TRANSPARENT, 14)))
            tab.setContentDescription(SECTION_LABELS[index])
            tab.setTooltipText(SECTION_LABELS[index])
            tab.setSelected(selected)
            tab.setClickable(true)
            tab.setFocusable(true)
            tab.setOnClickListener(convertedLambda@ { view ->
    openSection(destination) })
            var params: LinearLayout.LayoutParams = LinearLayout.LayoutParams(dp(this, 52), dp(this, 52))
            params.bottomMargin = dp(this, 10)
            header.addView(tab, params)
            index++
        }
    }
    private fun drawTopBar() {
        header.setOrientation(LinearLayout.VERTICAL)
        header.setGravity(Gravity.NO_GRAVITY)
        header.setPadding(dp(this, 12), 0, dp(this, 12), dp(this, 10))
        var brand: LinearLayout = LinearLayout(this)
        brand.setGravity(Gravity.CENTER_VERTICAL)
        var mark: ImageView = ImageView(this)
        mark.setImageResource(R.drawable.sauda_mark)
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
        brand.addView(mark, LinearLayout.LayoutParams(dp(this, 32), dp(this, 32)))
        var name: TextView = Ui.text(this, Appearance.storeName(this), 19, Ui.INK, true)
        name.setSingleLine(true)
        name.setEllipsize(android.text.TextUtils.TruncateAt.END)
        var nameParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-2, -2)
        nameParams.leftMargin = dp(this, 10)
        brand.addView(name, nameParams)
        header.addView(brand, LinearLayout.LayoutParams(-1, dp(this, 52)))
        var navigation: LinearLayout = LinearLayout(this)
        navigation.setGravity(Gravity.CENTER_VERTICAL)
        navigation.setPadding(dp(this, 4), dp(this, 4), dp(this, 4), dp(this, 4))
        navigation.setBackground(Ui.background(Ui.SURFACE_ALT, 14, this))
        header.addView(navigation, LinearLayout.LayoutParams(-1, -2))
            var index: Int = 0
        while ((index < SECTION_LABELS.length)) {
            var destination: Int = index
            var selected: Boolean = (page == index)
            var tab: TextView = Ui.text(this, SECTION_LABELS[index], 14, (if (selected) Color.WHITE else Ui.MUTED), true)
            tab.setGravity(Gravity.CENTER)
            tab.setSingleLine(true)
            tab.setEllipsize(android.text.TextUtils.TruncateAt.END)
            tab.setBackground((if (selected) Ui.ripple(this, Ui.ACCENT, 10, 0, Ui.RIPPLE_ON_ACCENT) else Ui.ripple(this, Color.TRANSPARENT, 10)))
            tab.setSelected(selected)
            tab.setClickable(true)
            tab.setFocusable(true)
            tab.setOnClickListener(convertedLambda@ { view ->
    openSection(destination) })
            var params: LinearLayout.LayoutParams = LinearLayout.LayoutParams(0, dp(this, 44), (1).toFloat())
            if ((index > 0)) {
                params.leftMargin = dp(this, 4)
            }
            navigation.addView(tab, params)
            index++
        }
    }
    private fun openSection(destination: Int) {
        if ((page != destination)) {
            selectPage(destination)
        }
    }
    fun showRegister() {
        if ((page != REGISTER)) {
            selectPage(REGISTER)
        }
    }
    private fun selectPage(destination: Int) {
        page = destination
        drawHeader()
        body.removeAllViews()
        register = null
        var view: View
        if ((page == CATALOG))     {
            view = catalogEditor.createView()
        } else {
            if ((page == HISTORY))         {
                view = receipts.createHistoryView()
            } else {
                if ((page == SETTINGS))             {
                    view = settings.createView()
                } else             {
                    register = RegisterScreen(this)
                    view = register!!.view
                }
            }
        }
        body.addView(view, FrameLayout.LayoutParams(-1, -1))
    }
    fun catalogChanged() {
        var draftToken: String? = (if (checkingDraft) token else null)
        catalogReady = false
        catalogFailed = false
        if ((register != null)) {
            register!!.renderCatalog()
        }
        io.execute(convertedLambda@ {         try {
                db.seedIfEmpty()
                var loadedCategories: MutableList<PosDatabase.Category> = db.categories()
                var loadedProducts: MutableList<PosDatabase.Product> = db.products()
                var savedDraft: Boolean = ((draftToken != null) && (db.receiptIdForToken(draftToken) > 0L))
                var pending: PosDatabase.KaspiAttempt? = (if ((draftToken == null)) null else db.pendingKaspiPayment())
                runOnUiThread(convertedLambda@ {         if (isDestroyed()) {
                return@convertedLambda
            }
            if (token.equals(draftToken))         {
                if (savedDraft) {
                    kaspiReceiptSaved(draftToken!!)
                } else {
                    if ((((pending != null) && draftToken.equals(pending.token)) || draftToken.equals(kaspiPayments.activeDraftToken))) {
                        protectKaspiDraft(draftToken!!)
                    }
                }
            }
            checkingDraft = false
            catalogReady = true
            catalogFailed = false
            categories = loadedCategories
            products = loadedProducts
            if (categories.stream().noneMatch(convertedLambda@ { category ->
    (category.id == categoryId) })) {
                categoryId = 0
            }
            if ((register != null)) {
                register!!.renderCatalog()
            }
            updateCart() })
            } catch (e: RuntimeException) {
                Log.e("Sauda", "Error loading catalog", e)
                runOnUiThread(convertedLambda@ {         if (isDestroyed()) {
                return@convertedLambda
            }
            catalogFailed = true
            if ((register != null)) {
                register!!.renderCatalog()
            } })
            } })
    }
    fun addProduct(product: PosDatabase.Product) {
        if (((checkingDraft || !catalogReady) || kaspiDraftIsLocked())) {
            return
        }
        var item: PosDatabase.Line? = order.`get`(product.id)
        if ((item != null))     {
            if ((item.price != product.price))         {
                Toast.makeText(this, "Цена изменилась. Удалите товар из заказа и добавьте снова.", Toast.LENGTH_LONG).show()
            } else         {
                adjustOrder(product.id, 1)
            }
            return
        }
        if ((order.size >= PosDatabase.MAX_LINES))     {
            Toast.makeText(this, "Достигнут лимит позиций в заказе", Toast.LENGTH_SHORT).show()
            return
        }
        order.put(product.id, PosDatabase.Line(product.id, product.name, product.price, 1))
        draftChanged()
    }
    fun adjustOrder(productId: Long, delta: Int) {
        if ((checkingDraft || kaspiDraftIsLocked())) {
            return
        }
        var line: PosDatabase.Line? = order.`get`(productId)
        if ((line == null)) {
            return
        }
        var quantity: Int = (line.quantity + delta)
        if ((quantity > PosDatabase.MAX_QUANTITY)) {
            return
        }
        if ((quantity == 0)) {
            order.remove(productId)
        } else {
            order.put(productId, PosDatabase.Line(line.productId, line.name, line.price, quantity))
        }
        draftChanged()
    }
    fun clearOrder() {
        if (kaspiDraftIsLocked()) {
            return
        }
        order.clear()
        draftChanged()
    }
    fun protectKaspiDraft(draftToken: String) {
        if (token.equals(draftToken)) {
            protectedKaspiDraft = draftToken
        }
    }
    fun releaseKaspiDraft(draftToken: String) {
        if (draftToken.equals(protectedKaspiDraft)) {
            protectedKaspiDraft = null
        }
    }
    private fun kaspiDraftIsLocked(): Boolean {
        if (!token.equals(protectedKaspiDraft)) {
            return false
        }
        Toast.makeText(this, "Сначала проверьте результат оплаты Kaspi", Toast.LENGTH_SHORT).show()
        return true
    }
    fun checkout() {
        if ((order.isEmpty() || checkingDraft)) {
            return
        }
        kaspiScreens.routeCheckout(convertedLambda@ {         if ((!order.isEmpty() && !checkingDraft)) {
                receipts.checkout(ArrayList(order.values), this::clearOrder)
            } })
    }
    fun kaspiReceiptSaved(paidToken: String) {
        releaseKaspiDraft(paidToken)
        if (paidToken.equals(token)) {
            clearOrder()
        }
        if ((page == HISTORY)) {
            selectPage(HISTORY)
        }
    }
    fun checkoutToken(): String {
        return token
    }
    private fun draftChanged() {
        token = UUID.randomUUID().toString()
        updateCart()
    }
    private fun updateCart() {
        if ((register != null)) {
            register!!.renderOrder()
        }
    }
    private fun restoreDraft(state: Bundle?) {
        if ((state == null)) {
            return
        }
        page = state.getInt("page", REGISTER)
        categoryId = state.getLong("category")
        token = state.getString("token", token)
        var ids: LongArray? = state.getLongArray("ids")
        if ((ids == null)) {
            return
        }
        var prices: LongArray? = state.getLongArray("prices")
        var quantities: IntArray? = state.getIntArray("quantities")
        var names: Array<String>? = state.getStringArray("names")
        if (prices == null || quantities == null || names == null) return
        var index: Int = 0
        while ((index < ids.length)) {
            order.put(ids[index], PosDatabase.Line(ids[index], names[index], prices[index], quantities[index]))
            index++
        }
        checkingDraft = !order.isEmpty()
    }
    protected override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        state.putInt("page", page)
        state.putLong("category", categoryId)
        state.putString("token", token)
        var size: Int = order.size
        var ids: LongArray = LongArray(size)
        var prices: LongArray = LongArray(size)
        var quantities: IntArray = IntArray(size)
        var names: Array<String> = Array(size) { "" }
        var index: Int = 0
        for (line in order.values)     {
            ids[index] = line.productId
            prices[index] = line.price
            quantities[index] = line.quantity
            names[index] = line.name
            index++
        }
        state.putLongArray("ids", ids)
        state.putLongArray("prices", prices)
        state.putIntArray("quantities", quantities)
        state.putStringArray("names", names)
    }
    override fun onConfigurationChanged(configuration: Configuration) {
        super.onConfigurationChanged(configuration)
        if ((page == REGISTER)) {
            selectPage(REGISTER)
        } else {
            drawHeader()
        }
    }
    protected override fun onActivityResult(requestCode: Int, resultCode: Int, `data`: Intent) {
        super.onActivityResult(requestCode, resultCode, `data`)
        if (!catalogEditor.onActivityResult(requestCode, resultCode, `data`))     {
            settings.onActivityResult(requestCode, resultCode, `data`)
        }
    }
    override fun onBackPressed() {
        if ((page == REGISTER)) {
            super.onBackPressed()
        } else {
            showRegister()
        }
    }
    companion object {
        private const val REGISTER: Int = 0
        private const val CATALOG: Int = 1
        private const val HISTORY: Int = 2
        private const val SETTINGS: Int = 3
        private val SECTION_LABELS: Array<String> = arrayOf("Касса", "Каталог", "Чеки", "Настройки")
        private val SECTION_ICONS: IntArray = intArrayOf(R.drawable.ic_cart, R.drawable.ic_box, R.drawable.ic_receipt, R.drawable.ic_settings)
    }
}
