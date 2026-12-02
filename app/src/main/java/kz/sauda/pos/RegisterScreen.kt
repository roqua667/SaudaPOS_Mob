package kz.sauda.pos
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.util.ArrayList
import java.util.Locale
import kz.sauda.pos.Ui.dp

class RegisterScreen {
    lateinit var view: LinearLayout
    private lateinit var activity: MainActivity
    private var compact: Boolean = false
    private var singleRowLines: Boolean = false
    private var lineThumbs: Boolean = false
    private lateinit var filters: LinearLayout
    private lateinit var filterScroller: HorizontalScrollView
    private lateinit var catalogTitle: TextView
    private lateinit var availability: TextView
    private lateinit var gridEmpty: TextView
    private lateinit var clear: TextView
    private lateinit var totalCaption: TextView
    private lateinit var orderTotal: TextView
    private lateinit var payment: TextView
    private lateinit var payAmount: TextView
    private lateinit var orderCount: TextView
    private lateinit var grid: GridView
    private lateinit var productAdapter: ProductAdapter
    private lateinit var orderAdapter: OrderAdapter
    private var query: String = ""
    private var renderedCategory: Long = Long.MIN_VALUE
    fun renderCatalog() {
        var categoryChanged: Boolean = (renderedCategory != activity.categoryId)
        renderedCategory = activity.categoryId
        var oldOffset: Int = filterScroller.getScrollX()
        filters.removeAllViews()
        addFilter(0, "Все")
        var heading: String = "Продажи"
        for (category in activity.categories)     {
            addFilter(category.id, category.name)
            if ((category.id == activity.categoryId)) {
                heading = category.name
            }
        }
        filterScroller.post(convertedLambda@ { filterScroller.scrollTo(oldOffset, 0) })
        catalogTitle.setText(heading)
        var visible: MutableList<PosDatabase.Product> = ArrayList()
        if (activity.catalogReady)     {
            for (product in activity.products)         {
                if (((activity.categoryId != 0L) && (product.categoryId != activity.categoryId))) {
                    continue
                }
                if ((!query.isEmpty() && !product.name.lowercase(RU).contains(query))) {
                    continue
                }
                visible.add(product)
            }
        }
        availability.setText((if (activity.catalogReady) productCount(visible.size) else ""))
        if (activity.catalogFailed)     {
            gridEmpty.setText("Ошибка загрузки\nНажмите для повтора")
            gridEmpty.setOnClickListener(convertedLambda@ { clicked ->
    activity.catalogChanged() })
        } else     {
            var empty: String
            if (!activity.catalogReady) {
                empty = "Загрузка…"
            } else {
                if (!query.isEmpty()) {
                    empty = "Ничего не найдено\nПопробуйте другое название"
                } else {
                    if ((activity.categoryId == 0L)) {
                        empty = "Добавьте товары\nв разделе «Каталог»"
                    } else {
                        empty = "В категории пока\nнет товаров"
                    }
                }
            }
            gridEmpty.setText(empty)
            gridEmpty.setOnClickListener(null)
            gridEmpty.setClickable(false)
        }
        productAdapter.items = visible
        productAdapter.notifyDataSetChanged()
        if (categoryChanged) {
            grid.setSelection(0)
        }
    }
    fun renderOrder() {
        orderAdapter.items = ArrayList(activity.order.values)
        orderAdapter.notifyDataSetChanged()
        var quantity: Int = 0
        for (line in orderAdapter.items) {
            quantity += line.quantity
        }
        var positions: Int = orderAdapter.items.size
        orderCount.setText(((quantity).toString() + " шт."))
        orderCount.setContentDescription(("Количество товаров: " + quantity))
        var total: String = Ui.money(PosDatabase.total(orderAdapter.items))
        orderTotal.setText(total)
        var caption: SpannableStringBuilder = SpannableStringBuilder("Итого")
        if ((positions > 0))     {
            var start: Int = caption.length
            caption.append(" (").append(positions.toString()).append(' ').append(positionsWord(positions)).append(')')
            caption.setSpan(ForegroundColorSpan(Ui.MUTED), start, caption.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        totalCaption.setText(caption)
        payAmount.setText(total)
        payment.setContentDescription(("К оплате " + total))
        var ready: Boolean = ((quantity > 0) && !activity.checkingDraft)
        clear.setVisibility((if (ready) View.VISIBLE else View.GONE))
        payment.setEnabled(ready)
        payment.setAlpha(((if (ready) 1 else .45f)).toFloat())
        payAmount.setAlpha(((if (ready) 1 else .45f)).toFloat())
            var index: Int = 0
        while ((index < grid.getChildCount())) {
            var card: ProductCard = (grid.getChildAt(index) as ProductCard)
            card.updateQuantity()
            index++
        }
    }
    private fun addFilter(id: Long, title: String) {
        var selected: Boolean = (activity.categoryId == id)
        var filter: TextView = Ui.text(activity, title, (if (compact) 14 else 15), (if (selected) Color.WHITE else Ui.INK), true)
        filter.setGravity(Gravity.CENTER)
        filter.setPadding(d(18), 0, d(18), 0)
        filter.setMinWidth(d(56))
        filter.setBackground((if (selected) Ui.ripple(activity, Ui.ACCENT, 12, 0, Ui.RIPPLE_ON_ACCENT) else Ui.ripple(activity, Ui.SURFACE, 12, Ui.STROKE, Ui.RIPPLE)))
        filter.setSingleLine(true)
        filter.setEllipsize(TextUtils.TruncateAt.END)
        filter.setMaxWidth(d(240))
        filter.setSelected(selected)
        filter.setClickable(true)
        filter.setFocusable(true)
        var params: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-2, d(44))
        params.rightMargin = d(8)
        filters.addView(filter, params)
        filter.setOnClickListener(convertedLambda@ { clicked ->
            if ((activity.categoryId == id)) {
                return@convertedLambda
            }
            activity.categoryId = id
            renderCatalog() })
    }
    private fun productCount(count: Int): String {
        var lastTwo: Int = (count % 100)
        var last: Int = (count % 10)
        if (((lastTwo >= 11) && (lastTwo <= 14))) {
            return ((count).toString() + " товаров")
        }
        if ((last == 1)) {
            return ((count).toString() + " товар")
        }
        return ((count).toString() + (if (((last >= 2) && (last <= 4))) " товара" else " товаров"))
    }
    private fun positionsWord(count: Int): String {
        var lastTwo: Int = (count % 100)
        var last: Int = (count % 10)
        if (((lastTwo >= 11) && (lastTwo <= 14))) {
            return "позиций"
        }
        if ((last == 1)) {
            return "позиция"
        }
        return (if (((last >= 2) && (last <= 4))) "позиции" else "позиций")
    }
    private fun categoryName(categoryId: Long): String {
        for (category in activity.categories)     {
            if ((category.id == categoryId)) {
                return category.name
            }
        }
        return ""
    }
    private fun photoOf(productId: Long): String {
        for (product in activity.products)     {
            if ((product.id == productId)) {
                return product.photo
            }
        }
        return ""
    }
    private fun iconButton(icon: Int, color: Int, label: String): TextView {
        var button: TextView = TextView(activity)
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
        button.setCompoundDrawableTintList(ColorStateList.valueOf(color))
        button.setGravity(Gravity.CENTER)
        button.setPadding(d(10), 0, d(10), 0)
        var mask: GradientDrawable = Ui.background(Color.WHITE, 12, activity)
        button.setBackground(android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(Ui.RIPPLE), null, mask))
        button.setContentDescription(label)
        button.setTooltipText(label)
        button.setClickable(true)
        button.setFocusable(true)
        return button
    }
    private fun vertical(): LinearLayout {
        var layout: LinearLayout = LinearLayout(activity)
        layout.setOrientation(LinearLayout.VERTICAL)
        return layout
    }
    private fun divider(): View {
        var divider: View = View(activity)
        divider.setBackgroundColor(Ui.STROKE)
        divider.setLayoutParams(LinearLayout.LayoutParams(-1, Math.max(1, d(1))))
        return divider
    }
    private fun d(value: Float): Int {
        return dp(activity, value)
    }
    inner class ProductAdapter : BaseAdapter {
        var photoHeight: Int = 0
        var items: MutableList<PosDatabase.Product> = ArrayList()
        override fun getCount(): Int {
            return items.size
        }
        override fun getItem(index: Int): PosDatabase.Product {
            return items.`get`(index)
        }
        override fun getItemId(index: Int): Long {
            return getItem(index).id
        }
        override fun hasStableIds(): Boolean {
            return true
        }
        override fun getView(index: Int, recycled: View?, parent: ViewGroup): View {
            var card: ProductCard = (if ((recycled == null)) ProductCard(activity, photoHeight) else (recycled as ProductCard))
            card.bind(getItem(index))
            return card
        }
        constructor(photoHeight: Int) {
            this.photoHeight = photoHeight
        }
    }
    inner class ProductCard : LinearLayout {
        lateinit var image: ImageView
        lateinit var placeholder: ImageView
        lateinit var name: TextView
        lateinit var category: TextView
        lateinit var price: TextView
        lateinit var counter: TextView
        lateinit var product: PosDatabase.Product
        fun bind(item: PosDatabase.Product) {
            product = item
            name.setText(item.name)
            var categoryTitle: String = categoryName(item.categoryId)
            category.setText(categoryTitle)
            category.setVisibility((if (categoryTitle.isEmpty()) View.GONE else View.VISIBLE))
            price.setText(Ui.money(item.price))
            placeholder.setVisibility((if (item.photo.isEmpty()) View.VISIBLE else View.GONE))
            activity.images.show(image, item.photo)
            updateQuantity()
        }
        fun updateQuantity() {
            if ((product == null)) {
                return
            }
            var item: PosDatabase.Line? = activity.order.`get`(product.id)
            counter.setVisibility((if ((item == null)) View.GONE else View.VISIBLE))
            if ((item != null)) {
                counter.setText(("×" + item.quantity))
            }
            setContentDescription((((("Добавить " + product.name) + ", ") + Ui.money(product.price)) + (if ((item == null)) "" else (", в заказе " + item.quantity))))
        }
        constructor(context: Context, photoHeight: Int) : super(context) {
            setOrientation(VERTICAL)
            setBackground(Ui.ripple(context, Ui.SURFACE, 16, Ui.STROKE, Ui.RIPPLE_ACCENT))
            setClipToOutline(true)
            var photo: FrameLayout = FrameLayout(context)
            photo.setBackgroundColor(Ui.PHOTO_BG)
            addView(photo, LinearLayout.LayoutParams(-1, d(photoHeight)))
            image = ImageView(context)
            image.setScaleType(ImageView.ScaleType.CENTER_CROP)
            photo.addView(image, FrameLayout.LayoutParams(-1, -1))
            placeholder = ImageView(context)
            placeholder.setImageResource(R.drawable.ic_photo)
            placeholder.setColorFilter(Ui.STROKE_STRONG)
            photo.addView(placeholder, FrameLayout.LayoutParams(d(32), d(32), Gravity.CENTER))
            counter = Ui.amount(context, "", 14, Color.WHITE)
            var badge: GradientDrawable = Ui.background(Ui.ACCENT, 16, context)
            badge.setStroke(d(2), Color.WHITE)
            counter.setBackground(badge)
            counter.setMinWidth(d(32))
            counter.setPadding(d(10), 0, d(10), 0)
            counter.setGravity(Gravity.CENTER)
            var countParams: FrameLayout.LayoutParams = FrameLayout.LayoutParams(-2, d(32), (Gravity.TOP or Gravity.END))
            countParams.setMargins(d(8), d(8), d(8), 0)
            photo.addView(counter, countParams)
            var padding: Int = (if (compact) 10 else 14)
            var details: LinearLayout = vertical()
            details.setPadding(d(padding), d((padding - 2)), d(padding), d(padding))
            addView(details, LinearLayout.LayoutParams(-1, -2))
            name = Ui.text(context, "", (if (compact) 14 else 16), Ui.INK, true)
            if (compact) {
                name.setLines(2)
            } else {
                name.setSingleLine(true)
            }
            name.setEllipsize(TextUtils.TruncateAt.END)
            details.addView(name, LinearLayout.LayoutParams(-1, -2))
            category = Ui.text(context, "", 13, Ui.MUTED, false)
            category.setSingleLine(true)
            category.setEllipsize(TextUtils.TruncateAt.END)
            var categoryParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, -2)
            categoryParams.topMargin = d(4)
            details.addView(category, categoryParams)
            price = Ui.amount(context, "", (if (compact) 16 else 18), Ui.INK)
            price.setSingleLine(true)
            price.setAutoSizeTextTypeUniformWithConfiguration(10, (if (compact) 16 else 18), 1, TypedValue.COMPLEX_UNIT_SP)
            var priceParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, d(24))
            priceParams.topMargin = d((if (compact) 6 else 10))
            details.addView(price, priceParams)
            price.setGravity(Gravity.CENTER_VERTICAL)
        }
    }
    inner class OrderAdapter : BaseAdapter() {
        var items: MutableList<PosDatabase.Line> = ArrayList()
        override fun getCount(): Int {
            return items.size
        }
        override fun getItem(index: Int): PosDatabase.Line {
            return items.`get`(index)
        }
        override fun getItemId(index: Int): Long {
            return getItem(index).productId
        }
        override fun hasStableIds(): Boolean {
            return true
        }
        override fun getView(index: Int, recycled: View?, parent: ViewGroup): View {
            var row: OrderRow = (if ((recycled == null)) OrderRow(activity) else (recycled as OrderRow))
            row.bind(getItem(index))
            return row
        }
    }
    inner class OrderRow : LinearLayout {
        lateinit var thumb: ImageView
        lateinit var name: TextView
        lateinit var unitPrice: TextView
        lateinit var subtotal: TextView
        lateinit var quantity: TextView
        lateinit var minus: TextView
        lateinit var plus: TextView
        lateinit var remove: TextView
        var id: Long = 0L
        var count: Int = 0
        fun stepButton(context: Context, label: String, delta: Int): TextView {
            var button: TextView = Ui.text(context, label, 20, Ui.INK, false)
            button.setGravity(Gravity.CENTER)
            button.setBackground(Ui.ripple(context, Color.TRANSPARENT, 10, 0, Ui.RIPPLE_ACCENT))
            button.setClickable(true)
            button.setFocusable(true)
            button.setOnClickListener(convertedLambda@ { clicked ->
        activity.adjustOrder(id, delta) })
            return button
        }
        fun bind(line: PosDatabase.Line) {
            id = line.productId
            count = line.quantity
            name.setText(line.name)
            unitPrice.setText(Ui.money(line.price))
            quantity.setText(line.quantity.toString())
            subtotal.setText(Ui.money(line.subtotal()))
            if ((singleRowLines || lineThumbs)) {
                activity.images.show(thumb, photoOf(line.productId))
            }
            minus.setContentDescription(("Уменьшить количество: " + line.name))
            plus.setContentDescription(("Увеличить количество: " + line.name))
            remove.setContentDescription(("Удалить из заказа: " + line.name))
        }
        constructor(context: Context) : super(context) {
            setOrientation((if (singleRowLines) HORIZONTAL else VERTICAL))
            setGravity((if (singleRowLines) Gravity.CENTER_VERTICAL else Gravity.NO_GRAVITY))
            setPadding(0, d((if (compact) 10 else 12)), 0, d((if (compact) 10 else 12)))
            thumb = ImageView(context)
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP)
            thumb.setBackground(Ui.background(Ui.PHOTO_BG, 10, context))
            thumb.setClipToOutline(true)
            thumb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
            var texts: LinearLayout = vertical()
            name = Ui.text(context, "", (if (compact) 14 else 15), Ui.INK, true)
            name.setMaxLines(2)
            name.setEllipsize(TextUtils.TruncateAt.END)
            texts.addView(name, LinearLayout.LayoutParams(-1, -2))
            unitPrice = Ui.amount(context, "", 12, Ui.MUTED)
            unitPrice.setTypeface(android.graphics.Typeface.DEFAULT)
            var unitParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, -2)
            unitParams.topMargin = d(3)
            texts.addView(unitPrice, unitParams)
            var stepper: LinearLayout = LinearLayout(context)
            stepper.setGravity(Gravity.CENTER_VERTICAL)
            var pill: GradientDrawable = Ui.background(Ui.SURFACE, 12, context)
            pill.setStroke(Math.max(1, d(1)), Ui.STROKE_STRONG)
            stepper.setBackground(pill)
            minus = stepButton(context, "−", -1)
            stepper.addView(minus, LinearLayout.LayoutParams(d(40), -1))
            quantity = Ui.amount(context, "", 15, Ui.INK)
            quantity.setGravity(Gravity.CENTER)
            stepper.addView(quantity, LinearLayout.LayoutParams(d(28), -1))
            plus = stepButton(context, "+", 1)
            stepper.addView(plus, LinearLayout.LayoutParams(d(40), -1))
            subtotal = Ui.amount(context, "", (if (compact) 14 else 16), Ui.INK)
            subtotal.setSingleLine(true)
            subtotal.setAutoSizeTextTypeUniformWithConfiguration(10, (if (compact) 14 else 16), 1, TypedValue.COMPLEX_UNIT_SP)
            remove = iconButton(R.drawable.ic_close, Ui.MUTED, "Удалить")
            remove.setPadding(d(6), 0, d(6), 0)
            remove.setOnClickListener(convertedLambda@ { clicked ->
        activity.adjustOrder(id, -count) })
            var thumbSize: Int = (if (singleRowLines) 44 else (if (compact) 40 else 48))
            if (singleRowLines)     {
                addView(thumb, LinearLayout.LayoutParams(d(thumbSize), d(thumbSize)))
                var textParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(0, -2, (1).toFloat())
                textParams.leftMargin = d(12)
                textParams.rightMargin = d(8)
                addView(texts, textParams)
                addView(stepper, LinearLayout.LayoutParams(-2, d(40)))
                subtotal.setGravity((Gravity.END or Gravity.CENTER_VERTICAL))
                var subtotalParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(d(76), d(40))
                subtotalParams.leftMargin = d(8)
                addView(subtotal, subtotalParams)
                var removeParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(d(36), d(44))
                removeParams.leftMargin = d(2)
                removeParams.rightMargin = -d(6)
                addView(remove, removeParams)
            } else     {
                var top: LinearLayout = LinearLayout(context)
                top.setGravity(Gravity.CENTER_VERTICAL)
                addView(top, LinearLayout.LayoutParams(-1, -2))
                if (lineThumbs)         {
                    var thumbParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(d(thumbSize), d(thumbSize))
                    thumbParams.rightMargin = d(10)
                    top.addView(thumb, thumbParams)
                }
                top.addView(texts, LinearLayout.LayoutParams(0, -2, (1).toFloat()))
                var removeParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(d(36), d(44))
                removeParams.rightMargin = -d(6)
                top.addView(remove, removeParams)
                var bottom: LinearLayout = LinearLayout(context)
                bottom.setGravity(Gravity.CENTER_VERTICAL)
                var bottomParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, d(44))
                bottomParams.topMargin = d(8)
                addView(bottom, bottomParams)
                bottom.addView(stepper, LinearLayout.LayoutParams(-2, -1))
                if (lineThumbs)         {
                    subtotal.setGravity((Gravity.END or Gravity.CENTER_VERTICAL))
                    var subtotalParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(0, -1, (1).toFloat())
                    subtotalParams.leftMargin = d(8)
                    bottom.addView(subtotal, subtotalParams)
                } else         {
                    subtotal.setGravity((Gravity.START or Gravity.CENTER_VERTICAL))
                    var subtotalParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, d(22))
                    subtotalParams.topMargin = d(6)
                    addView(subtotal, subtotalParams)
                }
            }
        }
    }
    constructor(activity: MainActivity) {
        this.activity = activity
        var screenWidth: Int = activity.getResources().getConfiguration().screenWidthDp
        compact = (screenWidth < 580)
        var large: Boolean = (screenWidth >= 900)
        var width: Int = (screenWidth - (if ((screenWidth >= 600)) 81 else 0))
        var orderWidth: Int = (if (compact) Math.max(156, Math.round((width * .42f))) else Math.min((if (large) 400 else 340), Math.round((width * .38f))))
        var inset: Int = (if (compact) 12 else 20)
        var `inner`: Int = (orderWidth - (2 * inset))
        singleRowLines = (`inner` >= 356)
        lineThumbs = (`inner` >= 220)
        view = LinearLayout(activity)
        view.setOrientation(LinearLayout.HORIZONTAL)
        view.setBaselineAligned(false)
        view.setFocusableInTouchMode(true)
        var invoice: LinearLayout = vertical()
        invoice.setBackgroundColor(Ui.SURFACE)
        invoice.setPadding(d(inset), d((if (compact) 12 else 20)), d(inset), d(inset))
        view.addView(invoice, LinearLayout.LayoutParams(d(orderWidth), -1))
        var edge: View = View(activity)
        edge.setBackgroundColor(Ui.STROKE)
        view.addView(edge, LinearLayout.LayoutParams(Math.max(1, d(1)), -1))
        var invoiceHeader: LinearLayout = LinearLayout(activity)
        invoiceHeader.setGravity(Gravity.CENTER_VERTICAL)
        var invoiceTitle: TextView = Ui.text(activity, (if (compact) "Заказ" else "Текущий заказ"), (if (compact) 17 else 22), Ui.INK, true)
        invoiceTitle.setSingleLine(true)
        invoiceTitle.setEllipsize(TextUtils.TruncateAt.END)
        invoiceTitle.setAccessibilityHeading(true)
        invoiceHeader.addView(invoiceTitle, LinearLayout.LayoutParams(0, -2, (1).toFloat()))
        orderCount = Ui.amount(activity, "0", 13, Ui.MUTED)
        orderCount.setGravity(Gravity.CENTER)
        orderCount.setPadding(d(10), 0, d(10), 0)
        orderCount.setBackground(Ui.background(Ui.SURFACE_ALT, 10, activity))
        var countParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-2, d(32))
        countParams.leftMargin = d(8)
        invoiceHeader.addView(orderCount, countParams)
        clear = iconButton(R.drawable.ic_trash, Ui.DANGER, "Очистить заказ")
        clear.setOnClickListener(convertedLambda@ { clicked ->
    android.app.AlertDialog.Builder(activity).setTitle("Очистить заказ?").setNegativeButton("Назад", null).setPositiveButton("Очистить", convertedLambda@ { dialog, which ->
    activity.clearOrder() }).show() })
        var clearParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(d(44), d(44))
        clearParams.leftMargin = d(4)
        clearParams.rightMargin = -d(8)
        invoiceHeader.addView(clear, clearParams)
        var invoiceHeaderParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, d((if (compact) 44 else 52)))
        invoiceHeaderParams.bottomMargin = d((if (compact) 6 else 10))
        invoice.addView(invoiceHeader, invoiceHeaderParams)
        invoice.addView(divider())
        var lines: FrameLayout = FrameLayout(activity)
        invoice.addView(lines, LinearLayout.LayoutParams(-1, 0, (1).toFloat()))
        var orderList: ListView = ListView(activity)
        orderList.setDivider(null)
        orderList.setVerticalScrollBarEnabled(false)
        orderList.setSelector(ColorDrawable(Color.TRANSPARENT))
        orderList.setItemsCanFocus(true)
        lines.addView(orderList, FrameLayout.LayoutParams(-1, -1))
        var noOrder: TextView = Ui.text(activity, "Нажмите на товар,\nчтобы добавить его\nв заказ", (if (compact) 13 else 15), Ui.MUTED, false)
        noOrder.setGravity(Gravity.CENTER)
        noOrder.setLineSpacing((d(3)).toFloat(), (1).toFloat())
        noOrder.setCompoundDrawablesRelativeWithIntrinsicBounds(0, R.drawable.ic_bag, 0, 0)
        noOrder.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.STROKE_STRONG))
        noOrder.setCompoundDrawablePadding(d(12))
        noOrder.setPadding(d(8), d(8), d(8), d(8))
        lines.addView(noOrder, FrameLayout.LayoutParams(-1, -1))
        orderList.setEmptyView(noOrder)
        orderAdapter = OrderAdapter()
        orderList.setAdapter(orderAdapter)
        invoice.addView(divider())
        var totalRow: LinearLayout = LinearLayout(activity)
        totalRow.setOrientation((if (compact) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL))
        totalRow.setGravity((if (compact) Gravity.NO_GRAVITY else Gravity.CENTER_VERTICAL))
        var totalRowParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, -2)
        totalRowParams.topMargin = d((if (compact) 12 else 18))
        invoice.addView(totalRow, totalRowParams)
        totalCaption = Ui.text(activity, "Итого", (if (compact) 14 else 16), Ui.INK, true)
        totalRow.addView(totalCaption, (if (compact) LinearLayout.LayoutParams(-1, -2) else LinearLayout.LayoutParams(0, -2, (1).toFloat())))
        orderTotal = Ui.amount(activity, "", (if (compact) 22 else 28), Ui.INK)
        orderTotal.setSingleLine(true)
        orderTotal.setGravity((if (compact) (Gravity.START or Gravity.CENTER_VERTICAL) else (Gravity.END or Gravity.CENTER_VERTICAL)))
        orderTotal.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)
        orderTotal.setAutoSizeTextTypeUniformWithConfiguration(12, (if (compact) 22 else 28), 1, TypedValue.COMPLEX_UNIT_SP)
        var totalParams: LinearLayout.LayoutParams = (if (compact) LinearLayout.LayoutParams(-1, d(30)) else LinearLayout.LayoutParams(d(Math.max(120, (`inner` / 2))), d(36)))
        if (compact) {
            totalParams.topMargin = d(4)
        } else {
            totalParams.leftMargin = d(8)
        }
        totalRow.addView(orderTotal, totalParams)
        var payBox: FrameLayout = FrameLayout(activity)
        var payParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, d((if (compact) 56 else 64)))
        payParams.topMargin = d((if (compact) 12 else 18))
        invoice.addView(payBox, payParams)
        payment = Ui.button(activity, (if (compact) "Оплатить" else "К оплате"), true)
        payment.setTextSize(((if (compact) 17 else 18)).toFloat())
        payment.setOnClickListener(convertedLambda@ { clicked ->
    activity.checkout() })
        if (!compact)     {
            payment.setGravity((Gravity.START or Gravity.CENTER_VERTICAL))
            payment.setPadding(d(22), 0, d(20), 0)
            payment.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_arrow_right, 0)
            payment.setCompoundDrawableTintList(ColorStateList.valueOf(Color.WHITE))
        }
        payBox.addView(payment, FrameLayout.LayoutParams(-1, -1))
        payAmount = Ui.amount(activity, "", 18, Color.WHITE)
        payAmount.setSingleLine(true)
        payAmount.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
        var amountParams: FrameLayout.LayoutParams = FrameLayout.LayoutParams(-2, -2, (Gravity.END or Gravity.CENTER_VERTICAL))
        amountParams.rightMargin = d(((20 + 24) + 14))
        payBox.addView(payAmount, amountParams)
        payAmount.setVisibility((if (compact) View.GONE else View.VISIBLE))
        var pad: Int = (if (compact) 12 else 24)
        var catalog: LinearLayout = vertical()
        catalog.setBackgroundColor(Ui.SCREEN_BG)
        catalog.setPadding(d(pad), d((if (compact) 12 else 20)), d(pad), 0)
        view.addView(catalog, LinearLayout.LayoutParams(0, -1, (1).toFloat()))
        if (Appearance.orderOnRight(activity))     {
            view.removeView(invoice)
            view.removeView(edge)
            view.addView(edge)
            view.addView(invoice)
        }
        var heading: LinearLayout = LinearLayout(activity)
        heading.setGravity(Gravity.CENTER_VERTICAL)
        catalog.addView(heading, LinearLayout.LayoutParams(-1, d((if (compact) 36 else 44))))
        catalogTitle = Ui.text(activity, "Продажи", (if (compact) 20 else 26), Ui.INK, true)
        catalogTitle.setSingleLine(true)
        catalogTitle.setEllipsize(TextUtils.TruncateAt.END)
        catalogTitle.setAccessibilityHeading(true)
        heading.addView(catalogTitle, LinearLayout.LayoutParams(0, -2, (1).toFloat()))
        availability = Ui.text(activity, "", 13, Ui.MUTED, false)
        availability.setSingleLine(true)
        var availabilityParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-2, -2)
        availabilityParams.leftMargin = d(12)
        heading.addView(availability, availabilityParams)
        filterScroller = HorizontalScrollView(activity)
        filterScroller.setHorizontalScrollBarEnabled(false)
        filterScroller.setFillViewport(false)
        filterScroller.setHorizontalFadingEdgeEnabled(true)
        filterScroller.setFadingEdgeLength(d(24))
        filters = LinearLayout(activity)
        filters.setGravity(Gravity.CENTER_VERTICAL)
        filterScroller.addView(filters, FrameLayout.LayoutParams(-2, -1))
        var filterParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, d(52))
        filterParams.topMargin = d((if (compact) 6 else 10))
        catalog.addView(filterScroller, filterParams)
        var search: EditText = EditText(activity)
        search.setHint("Поиск товара…")
        search.setSingleLine(true)
        search.setTextSize((15).toFloat())
        search.setInputType((InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS))
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH)
        search.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0)
        search.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.MUTED))
        search.setCompoundDrawablePadding(d(10))
        search.setMinHeight(d(48))
        search.setPadding(d(14), 0, d(14), 0)
        search.setContentDescription("Поиск товара")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence, start: Int, count: Int, after: Int) {
            }
            override fun onTextChanged(text: CharSequence, start: Int, before: Int, count: Int) {
            }
            override fun afterTextChanged(text: Editable) {
                var next: String = text.toString().trim().lowercase(RU)
                if (next.equals(query)) {
                    return
                }
                query = next
                renderCatalog()
                grid.setSelection(0)
            }
    })
        var searchParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, d(48))
        searchParams.topMargin = d((if (compact) 6 else 10))
        catalog.addView(search, searchParams)
        var products: FrameLayout = FrameLayout(activity)
        var productsParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, 0, (1).toFloat())
        productsParams.topMargin = d((if (compact) 12 else 18))
        catalog.addView(products, productsParams)
        grid = GridView(activity)
        var spacing: Int = (if (compact) 10 else 16)
        var catalogWidth: Int = (((width - orderWidth) - 1) - (2 * pad))
        var minColumn: Int = Math.round(((if (compact) 124 else (if (large) 190 else 170)) * Appearance.cardScale(activity)))
        var columnCount: Int = Math.max(1, Math.min(6, (catalogWidth / minColumn)))
        grid.setNumColumns(columnCount)
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH)
        grid.setHorizontalSpacing(d(spacing))
        grid.setVerticalSpacing(d(spacing))
        grid.setPadding(0, 0, 0, d((if (compact) 12 else 24)))
        grid.setClipToPadding(false)
        grid.setVerticalScrollBarEnabled(false)
        grid.setSelector(ColorDrawable(Color.TRANSPARENT))
        products.addView(grid, FrameLayout.LayoutParams(-1, -1))
        gridEmpty = Ui.text(activity, "", 15, Ui.MUTED, false)
        gridEmpty.setGravity(Gravity.CENTER)
        gridEmpty.setLineSpacing((d(3)).toFloat(), (1).toFloat())
        gridEmpty.setPadding(d(8), d(10), d(8), d(10))
        products.addView(gridEmpty, FrameLayout.LayoutParams(-1, -1))
        grid.setEmptyView(gridEmpty)
        var columnWidth: Int = ((catalogWidth - ((columnCount - 1) * spacing)) / columnCount)
        var photoHeight: Int = Math.max((if (compact) 72 else 100), Math.min(Math.round((columnWidth * .66f)), 190))
        productAdapter = ProductAdapter(photoHeight)
        grid.setAdapter(productAdapter)
        grid.setOnItemClickListener(convertedLambda@ { parent, row, position, id ->
    activity.addProduct(productAdapter.getItem(position)) })
        renderCatalog()
        renderOrder()
    }
    companion object {
        private val RU: Locale = Locale("ru")
    }
    private fun d(value: Int): Int = d(value.toFloat())
}
