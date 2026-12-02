package kz.sauda.pos
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.text.method.DigitsKeyListener
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.ArrayList
import java.util.Date
import java.util.Locale
import java.util.concurrent.Callable
import kz.sauda.pos.PosDatabase.Line
import kz.sauda.pos.PosDatabase.Product
import kz.sauda.pos.PosDatabase.Receipt

class ReceiptScreens {
    private lateinit var activity: MainActivity
    private val dateFormat: SimpleDateFormat = SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale("ru", "KZ"))
    fun checkout(lines: MutableList<Line>, onPaid: Runnable) {
        if (lines.isEmpty())     {
            return
        }
        var snapshot: MutableList<Line> = ArrayList(lines)
        var token: String = activity.checkoutToken()
        var body: LinearLayout = dialogBody()
        var payment: PaymentForm = PaymentForm(body, PosDatabase.CASH, null)
        payment.updateTotal(PosDatabase.total(snapshot))
        body.addView(rule())
        addLines(body, snapshot)
        var dialog: AlertDialog = AlertDialog.Builder(activity).setTitle("Оплата заказа").setView(scroll(body)).setNegativeButton("Назад", null).setNeutralButton("Kaspi POS", convertedLambda@ { dismissed, which ->
    activity.kaspiScreens.showPayment(snapshot, token) }).setPositiveButton("Оплатить", null).create()
        show(dialog)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(convertedLambda@ { view ->
            var tendered: Long? = payment.validTender()
            if ((tendered == null))         {
                return@convertedLambda
            }
            var method: String = payment.method()
            setSaving(dialog, true)
            payment.setEditingEnabled(false)
            run(convertedLambda@ { activity.db.createReceipt(token, snapshot, method, tendered) }, convertedLambda@ { id ->
            dialog.dismiss()
            onPaid.run()
            toast((("Чек №" + id) + " сохранён")) }, convertedLambda@ { error ->
            setSaving(dialog, false)
            payment.setEditingEnabled(true)
            toast(errorMessage(error)) }) })
    }
    fun createHistoryView(): View {
        return History().root
    }
    private fun showReceipt(receipt: Receipt, refresh: Runnable) {
        var body: LinearLayout = dialogBody()
        var integrated: Boolean = isKaspi(receipt)
        body.addView(label((((date(receipt.createdAt)).toString() + "  ·  ") + paymentName(receipt)), 14, Ui.MUTED, false))
        var stateView: TextView = label("", 14, Ui.SUCCESS, true)
        stateView.setPadding(dp(10), dp(5), dp(10), dp(5))
        stateBadge(stateView, receipt.canceled)
        var stateParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-2, -2)
        stateParams.topMargin = dp(8)
        stateParams.bottomMargin = dp(4)
        body.addView(stateView, stateParams)
        if (((receipt.version > 1) && (receipt.updatedAt >= receipt.createdAt)))     {
            body.addView(label(("Последнее изменение  " + date(receipt.updatedAt)), 13, Ui.MUTED, false))
        }
        if ((integrated && (receipt.kaspiReference != null)))     {
            body.addView(label(("Номер операции Kaspi  " + receipt.kaspiReference), 13, Ui.MUTED, false))
        }
        addLines(body, receipt.lines)
        body.addView(amountRow("Итого", receipt.total))
        if (PosDatabase.CASH.equals(receipt.method))     {
            body.addView(amountRow("Получено", receipt.tendered))
            body.addView(amountRow("Сдача", (receipt.tendered - receipt.total)))
        }
        if (integrated)     {
            var refund: TextView = label("Возврат оформляется через терминал Kaspi POS.", 13, Ui.MUTED, false)
            refund.setPadding(0, dp(8), 0, 0)
            body.addView(refund)
        }
        var builder: AlertDialog.Builder = AlertDialog.Builder(activity).setTitle(("Чек №" + receipt.id)).setView(scroll(body)).setNegativeButton("Закрыть", null)
        if ((!receipt.canceled && !integrated))     {
            builder.setNeutralButton("Отменить чек", convertedLambda@ { dialog, which ->
    confirmCancel(receipt, refresh) })
            builder.setPositiveButton("Изменить", convertedLambda@ { dialog, which ->
    ReceiptEditor(receipt, refresh).`open`() })
        }
        show(builder.create())
    }
    private fun confirmCancel(receipt: Receipt, refresh: Runnable) {
        var dialog: AlertDialog = AlertDialog.Builder(activity).setTitle((("Отменить чек №" + receipt.id) + "?")).setMessage("Чек останется в истории со статусом «Отменён».").setNegativeButton("Назад", convertedLambda@ { dismissed, which ->
    showReceipt(receipt, refresh) }).setPositiveButton("Отменить чек", null).create()
        show(dialog)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Ui.DANGER)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(convertedLambda@ { view ->
            setSaving(dialog, true)
            run(convertedLambda@ {         activity.db.cancelReceipt(receipt.id, receipt.version)
            return@convertedLambda null }, convertedLambda@ { ignored ->
            dialog.dismiss()
            refresh.run()
            toast((("Чек №" + receipt.id) + " отменён")) }, convertedLambda@ { error ->
            setSaving(dialog, false)
            refresh.run()
            toast(errorMessage(error)) }) })
    }
    inner class History {
        val root: LinearLayout = column()
        val receipts: MutableList<Receipt> = ArrayList()
        val status: TextView = label("", 15, Ui.MUTED, false)
        val more: TextView = Ui.button(activity, "Показать ещё", false)
        val adapter: BaseAdapter = object : BaseAdapter () {
        override fun getCount(): Int {
            return receipts.size
        }
        override fun getItem(position: Int): Receipt {
            return receipts.`get`(position)
        }
        override fun getItemId(position: Int): Long {
            return getItem(position).id
        }
        override fun hasStableIds(): Boolean {
            return true
        }
        override fun getView(position: Int, recycledView: View?, parent: ViewGroup): View {
            var row: HistoryRow = (if ((recycledView is HistoryRow)) (recycledView as HistoryRow) else HistoryRow())
            row.bind(getItem(position))
            return row
        }
}
        var beforeId: Long = 0L
        var loading: Boolean = false
        var opening: Boolean = false
        var hasMore: Boolean = true
        fun columnTitle(value: String): TextView {
            var title: TextView = label(value, 13, Ui.MUTED, true)
            title.setGravity(Gravity.CENTER_VERTICAL)
            return title
        }
        fun refresh() {
            beforeId = 0
            hasMore = true
            receipts.clear()
            adapter.notifyDataSetChanged()
            load()
        }
        fun load() {
            if ((loading || !hasMore))     {
                return
            }
            loading = true
            status.setText("Загружаем чеки…")
            more.setVisibility(View.GONE)
            var cursor: Long = beforeId
            run(convertedLambda@ { activity.db.receipts(cursor, (PAGE_SIZE + 1)) }, convertedLambda@ { page ->
                loading = false
                hasMore = (page.size > PAGE_SIZE)
                var visible: MutableList<Receipt> = page.subList(0, Math.min(page.size, PAGE_SIZE))
                if (!visible.isEmpty())         {
                    receipts.addAll(visible)
                    beforeId = visible.`get`((visible.size - 1)).id
                }
                adapter.notifyDataSetChanged()
                status.setText("Здесь появятся оплаченные заказы")
                more.setText("Показать ещё")
                more.setVisibility((if (hasMore) View.VISIBLE else View.GONE)) }, convertedLambda@ { error ->
                loading = false
                status.setText("Не удалось загрузить чеки")
                if (!receipts.isEmpty())         {
                    toast(errorMessage(error))
                }
                more.setText("Повторить")
                more.setVisibility(View.VISIBLE) })
        }
        fun openReceipt(id: Long) {
            if (opening)     {
                return
            }
            opening = true
            run(convertedLambda@ { activity.db.receipt(id) }, convertedLambda@ { receipt ->
                opening = false
                if (!root.isAttachedToWindow())         {
                    return@convertedLambda
                }
                if ((receipt == null))         {
                    refresh()
                    toast("Чек не найден")
                    return@convertedLambda
                }
                showReceipt(receipt, this::refresh) }, convertedLambda@ { error ->
                opening = false
                toast(errorMessage(error)) })
        }
        constructor() {
            var wide: Boolean = Ui.wide(activity)
            root.setBackgroundColor(Ui.SCREEN_BG)
            var pad: Int = (if (wide) 24 else 16)
            root.setPadding(dp(pad), dp((if (wide) 20 else 12)), dp(pad), dp((if (wide) 20 else 12)))
            var title: TextView = label("Чеки", (if (wide) 26 else 22), Ui.INK, true)
            title.setAccessibilityHeading(true)
            root.addView(title)
            var subtitle: TextView = label("История продаж. Нажмите на чек, чтобы открыть его.", 13, Ui.MUTED, false)
            subtitle.setPadding(0, dp(4), 0, 0)
            root.addView(subtitle)
            status.setGravity(Gravity.CENTER)
            status.setVisibility(View.GONE)
            status.setCompoundDrawablesRelativeWithIntrinsicBounds(0, R.drawable.ic_receipt, 0, 0)
            status.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.STROKE_STRONG))
            status.setCompoundDrawablePadding(dp(12))
            var list: ListView = ListView(activity)
            list.setAdapter(adapter)
            list.setEmptyView(status)
            list.setOnItemClickListener(convertedLambda@ { parent, row, position, id ->
        openReceipt(id) })
            var panelParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, 0, (1).toFloat())
            panelParams.topMargin = dp((if (wide) 16 else 12))
            if (wide)     {
                var panel: LinearLayout = column()
                panel.setBackground(Ui.card(activity, 16))
                panel.setClipToOutline(true)
                var columns: LinearLayout = row()
                columns.setPadding(dp(20), 0, dp(16), 0)
                columns.addView(columnTitle("Чек"), LinearLayout.LayoutParams(dp(NUMBER_COLUMN), -2))
                columns.addView(columnTitle("Дата и оплата"), LinearLayout.LayoutParams(0, -2, (1).toFloat()))
                columns.addView(columnTitle("Статус"), LinearLayout.LayoutParams(dp(STATE_COLUMN), -2))
                var amountTitle: TextView = columnTitle("Сумма")
                amountTitle.setGravity(Gravity.END)
                columns.addView(amountTitle, LinearLayout.LayoutParams(dp(AMOUNT_COLUMN), -2))
                columns.addView(View(activity), LinearLayout.LayoutParams(dp(36), 1))
                panel.addView(columns, LinearLayout.LayoutParams(-1, dp(44)))
                panel.addView(rule())
                list.setDivider(ColorDrawable(Ui.STROKE))
                list.setDividerHeight(Math.max(1, dp(1)))
                list.setSelector(Ui.ripple(activity, Color.TRANSPARENT, 0, 0, Ui.RIPPLE_ACCENT))
                var frame: android.widget.FrameLayout = android.widget.FrameLayout(activity)
                frame.addView(list, android.widget.FrameLayout.LayoutParams(-1, -1))
                frame.addView(status, android.widget.FrameLayout.LayoutParams(-1, -1))
                panel.addView(frame, LinearLayout.LayoutParams(-1, 0, (1).toFloat()))
                root.addView(panel, panelParams)
            } else     {
                list.setDivider(ColorDrawable(Color.TRANSPARENT))
                list.setDividerHeight(dp(8))
                list.setClipToPadding(false)
                list.setSelector(ColorDrawable(Color.TRANSPARENT))
                var frame: android.widget.FrameLayout = android.widget.FrameLayout(activity)
                frame.addView(list, android.widget.FrameLayout.LayoutParams(-1, -1))
                frame.addView(status, android.widget.FrameLayout.LayoutParams(-1, -1))
                root.addView(frame, panelParams)
            }
            more.setOnClickListener(convertedLambda@ { view ->
        load() })
            var moreParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, -2)
            moreParams.topMargin = dp(12)
            root.addView(more, moreParams)
            load()
        }
    }
    inner class HistoryRow : LinearLayout {
        val number: TextView = label("", 16, Ui.INK, true)
        val amount: TextView = Ui.amount(activity, "", 16, Ui.INK)
        val meta: TextView = label("", 14, Ui.MUTED, false)
        val state: TextView = label("", 13, Ui.MUTED, true)
        fun bind(receipt: Receipt) {
            number.setText(("№" + receipt.id))
            number.setContentDescription(("Чек номер " + receipt.id))
            amount.setText(Ui.money(receipt.total))
            meta.setText((((date(receipt.createdAt)).toString() + "  ·  ") + paymentName(receipt)))
            stateBadge(state, receipt.canceled)
        }
        constructor() : super(this@ReceiptScreens.activity) {
            var wide: Boolean = Ui.wide(activity)
            state.setGravity(Gravity.CENTER)
            state.setPadding(dp(10), dp(5), dp(10), dp(5))
            amount.setGravity(Gravity.END)
            if (wide)     {
                setOrientation(HORIZONTAL)
                setGravity(Gravity.CENTER_VERTICAL)
                setMinimumHeight(dp(64))
                setPadding(dp(20), dp(10), dp(16), dp(10))
                addView(number, LinearLayout.LayoutParams(dp(NUMBER_COLUMN), -2))
                meta.setSingleLine(true)
                meta.setEllipsize(TextUtils.TruncateAt.END)
                addView(meta, LinearLayout.LayoutParams(0, -2, (1).toFloat()))
                var stateCell: LinearLayout = row()
                stateCell.addView(state, LinearLayout.LayoutParams(-2, -2))
                addView(stateCell, LinearLayout.LayoutParams(dp(STATE_COLUMN), -2))
                addView(amount, LinearLayout.LayoutParams(dp(AMOUNT_COLUMN), -2))
                var chevron: android.widget.ImageView = android.widget.ImageView(activity)
                chevron.setImageResource(R.drawable.ic_chevron_right)
                chevron.setColorFilter(Ui.MUTED)
                chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
                var chevronParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
                chevronParams.setMarginStart(dp(16))
                addView(chevron, chevronParams)
            } else     {
                setOrientation(VERTICAL)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                setBackground(Ui.ripple(activity, Ui.SURFACE, 14, Ui.STROKE, Ui.RIPPLE_ACCENT))
                var top: LinearLayout = row()
                top.addView(number, LinearLayout.LayoutParams(0, -2, (1).toFloat()))
                top.addView(amount)
                addView(top)
                var bottom: LinearLayout = row()
                bottom.setPadding(0, dp(6), 0, 0)
                meta.setMaxLines(2)
                bottom.addView(meta, LinearLayout.LayoutParams(0, -2, (1).toFloat()))
                bottom.addView(state)
                addView(bottom)
            }
        }
    }
    private fun stateBadge(state: TextView, canceled: Boolean) {
        state.setText((if (canceled) "Отменён" else "Оплачен"))
        state.setTextColor((if (canceled) Ui.DANGER else Ui.SUCCESS))
        state.setBackground(Ui.background((if (canceled) Ui.DANGER_TINT else Ui.SUCCESS_TINT), 8, activity))
    }
    inner class ReceiptEditor {
        lateinit var receipt: Receipt
        lateinit var refresh: Runnable
        lateinit var lines: MutableList<Line>
        val body: LinearLayout = dialogBody()
        val itemList: LinearLayout = column()
        val add: TextView = Ui.button(activity, "+ Добавить товар", false)
        lateinit var payment: PaymentForm
        lateinit var dialog: AlertDialog
        var choosing: Boolean = false
        var saving: Boolean = false
        fun `open`() {
            dialog = AlertDialog.Builder(activity).setTitle(("Изменение чека №" + receipt.id)).setView(scroll(body)).setNegativeButton("Назад", convertedLambda@ { dismissed, which ->
        showReceipt(receipt, refresh) }).setPositiveButton("Сохранить", null).create()
            show(dialog)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(convertedLambda@ { view ->
        save() })
        }
        fun rebuild() {
            itemList.removeAllViews()
            if (lines.isEmpty())     {
                itemList.addView(label("Добавьте товар в чек", 15, Ui.MUTED, false))
            }
                var index: Int = 0
            while ((index < lines.size)) {
                itemList.addView(editorLine(index))
                index++
            }
            updateTotal()
        }
        fun updateTotal() {
            payment.updateTotal(PosDatabase.total(lines))
        }
        fun editorLine(index: Int): View {
            var line: Line = lines.`get`(index)
            var item: LinearLayout = column()
            item.setPadding(0, dp(6), 0, dp(8))
            var name: TextView = label(line.name, 16, Ui.INK, true)
            name.setMaxLines(2)
            name.setEllipsize(TextUtils.TruncateAt.END)
            item.addView(name)
            var controls: LinearLayout = row()
            var price: TextView = label(Ui.money(line.price), 13, Ui.MUTED, false)
            controls.addView(price, LinearLayout.LayoutParams(0, -2, (1).toFloat()))
            var minus: TextView = Ui.button(activity, "−", false)
            minus.setContentDescription(("Уменьшить количество: " + line.name))
            controls.addView(minus)
            var quantity: TextView = Ui.button(activity, Integer.toString(line.quantity), false)
            quantity.setContentDescription(("Изменить количество: " + line.name))
            controls.addView(quantity)
            var plus: TextView = Ui.button(activity, "+", false)
            plus.setContentDescription(("Увеличить количество: " + line.name))
            controls.addView(plus)
            var remove: TextView = Ui.button(activity, "×", false)
            remove.setContentDescription(("Удалить товар: " + line.name))
            remove.setTextColor(Ui.DANGER)
            controls.addView(remove)
            minus.setOnClickListener(convertedLambda@ { view ->
        changeQuantity(index, (lines.`get`(index).quantity - 1), quantity) })
            plus.setOnClickListener(convertedLambda@ { view ->
        changeQuantity(index, (lines.`get`(index).quantity + 1), quantity) })
            quantity.setOnClickListener(convertedLambda@ { view ->
        askQuantity(index, quantity) })
            remove.setOnClickListener(convertedLambda@ { view ->
                lines.removeAt(index)
                rebuild() })
            item.addView(controls)
            item.addView(rule())
            return item
        }
        fun askQuantity(index: Int, button: TextView) {
            var line: Line = lines.`get`(index)
            var `field`: EditText = EditText(activity)
            `field`.setInputType(InputType.TYPE_CLASS_NUMBER)
            `field`.setText(Integer.toString(line.quantity))
            `field`.setSelectAllOnFocus(true)
            var body: LinearLayout = dialogBody()
            body.addView(`field`)
            var prompt: AlertDialog = AlertDialog.Builder(activity).setTitle("Количество").setView(body).setNegativeButton("Назад", null).setPositiveButton("Применить", null).create()
            show(prompt)
            prompt.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(convertedLambda@ { view ->
                try {
                    var value: Int = Integer.parseInt(`field`.getText().toString())
                    if (((value > 0) && (value <= PosDatabase.MAX_QUANTITY)))             {
                        changeQuantity(index, value, button)
                        prompt.dismiss()
                        return@convertedLambda
                    }
                } catch (ignored: NumberFormatException) {
        
                }
                `field`.setError(("Введите количество от 1 до " + PosDatabase.MAX_QUANTITY)) })
        }
        fun changeQuantity(index: Int, quantity: Int, button: TextView) {
            if ((quantity < 1))     {
                return
            }
            if ((quantity > PosDatabase.MAX_QUANTITY))     {
                toast(("Максимальное количество  " + PosDatabase.MAX_QUANTITY))
                return
            }
            var line: Line = lines.`get`(index)
            lines.`set`(index, Line(line.productId, line.name, line.price, quantity))
            button.setText(Integer.toString(quantity))
            updateTotal()
        }
        fun chooseProduct() {
            if (choosing)     {
                return
            }
            choosing = true
            run(convertedLambda@ { activity.db.products() }, convertedLambda@ { products ->
                choosing = false
                if ((saving || !dialog.isShowing()))         {
                    return@convertedLambda
                }
                if (products.isEmpty())         {
                    toast("Каталог пуст")
                    return@convertedLambda
                }
                var options: Array<CharSequence> = Array(products.size) { "" }
                    var index: Int = 0
                while ((index < products.size)) {
                    var product: Product = products.`get`(index)
                    options[index] = (((product.name).toString() + "  ·  ") + Ui.money(product.price))
                    index++
                }
                AlertDialog.Builder(activity).setTitle("Добавить товар").setItems(options, convertedLambda@ { picker, index ->
        addProduct(products.`get`(index)) }).setNegativeButton("Назад", null).show() }, convertedLambda@ { error ->
                choosing = false
                toast(errorMessage(error)) })
        }
        fun addProduct(product: Product) {
                var index: Int = 0
            while ((index < lines.size)) {
                var line: Line = lines.`get`(index)
                if ((((line.productId == product.id) && (line.price == product.price)) && line.name.equals(product.name)))         {
                    if ((line.quantity >= PosDatabase.MAX_QUANTITY))             {
                        toast(("Максимальное количество  " + PosDatabase.MAX_QUANTITY))
                        return
                    }
                    lines.`set`(index, Line(line.productId, line.name, line.price, (line.quantity + 1)))
                    rebuild()
                    return
                }
                index++
            }
            if ((lines.size >= PosDatabase.MAX_LINES))     {
                toast("В чеке достигнуто максимальное число позиций")
                return
            }
            lines.add(Line(product.id, product.name, product.price, 1))
            rebuild()
        }
        fun save() {
            if (lines.isEmpty())     {
                toast("Добавьте хотя бы один товар в чек")
                return
            }
            var tendered: Long? = payment.validTender()
            if ((tendered == null))     {
                return
            }
            var snapshot: MutableList<Line> = ArrayList(lines)
            var method: String = payment.method()
            saving = true
            setSaving(dialog, true)
            setEditorEnabled(false)
            run(convertedLambda@ {         activity.db.updateReceipt(receipt.id, receipt.version, snapshot, method, tendered)
                return@convertedLambda null }, convertedLambda@ { ignored ->
                dialog.dismiss()
                refresh.run()
                toast((("Чек №" + receipt.id) + " обновлён")) }, convertedLambda@ { error ->
                saving = false
                setSaving(dialog, false)
                setEditorEnabled(true)
                refresh.run()
                toast(errorMessage(error)) })
        }
        fun setEditorEnabled(enabled: Boolean) {
            add.setEnabled(enabled)
            payment.setEditingEnabled(enabled)
            setButtonsEnabled(itemList, enabled)
        }
        constructor(receipt: Receipt, refresh: Runnable) {
            this.receipt = receipt
            this.refresh = refresh
            lines = ArrayList(receipt.lines)
            body.addView(itemList)
            body.addView(add)
            add.setOnClickListener(convertedLambda@ { view ->
        chooseProduct() })
            payment = PaymentForm(body, receipt.method, (if (PosDatabase.CASH.equals(receipt.method)) receipt.tendered else null))
            rebuild()
        }
    }
    inner class PaymentForm {
        val methods: RadioGroup = RadioGroup(activity)
        val cash: RadioButton = radio("Наличными")
        val card: RadioButton = radio("Картой")
        val tender: EditText = EditText(activity)
        val total: TextView = label("", 20, Ui.INK, true)
        val note: TextView = label("", 14, Ui.MUTED, false)
        val cashFields: LinearLayout = column()
        var amount: Long = 0L
        fun method(): String {
            return (if ((methods.getCheckedRadioButtonId() == card.getId())) PosDatabase.CARD else PosDatabase.CASH)
        }
        fun updateTotal(amount: Long) {
            this.amount = amount
            total.setText(Ui.money(amount))
            updateNote()
        }
        fun setEditingEnabled(enabled: Boolean) {
            cash.setEnabled(enabled)
            card.setEnabled(enabled)
            tender.setEnabled(enabled)
        }
        fun tenderValue(): Long? {
            var value: String = tender.getText().toString().trim()
            return (if (value.isEmpty()) amount.toLong() else Ui.parseMoney(value))
        }
        fun validTender(): Long? {
            if (PosDatabase.CARD.equals(method()))     {
                return amount
            }
            var value: Long? = tenderValue()
            if (((value == null) || (value < amount)))     {
                tender.setError((if ((value == null)) "Введите сумму в тенге" else "Полученная сумма меньше итога"))
                tender.requestFocus()
                return null
            }
            return value
        }
        fun updateNote() {
            if (PosDatabase.CARD.equals(method()))     {
                cashFields.setVisibility(View.GONE)
                note.setText("Подтвердите после оплаты на терминале.")
                note.setTextColor(Ui.MUTED)
                return
            }
            cashFields.setVisibility(View.VISIBLE)
            var value: Long? = tenderValue()
            if ((value == null))     {
                note.setText("Введите сумму в тенге")
                note.setTextColor(Ui.DANGER)
            } else {
                if ((value < amount))         {
                    note.setText(("Не хватает  " + Ui.money((amount - value))))
                    note.setTextColor(Ui.DANGER)
                } else         {
                    note.setText(("Сдача  " + Ui.money((value - amount))))
                    note.setTextColor(Ui.SUCCESS)
                }
            }
        }
        fun radio(title: String): RadioButton {
            var button: RadioButton = RadioButton(activity)
            button.setId(View.generateViewId())
            button.setText(title)
            button.setMinHeight(dp(56))
            return button
        }
        constructor(body: LinearLayout, method: String, tendered: Long?) {
            var totalRow: LinearLayout = row()
            totalRow.setPadding(0, dp(12), 0, dp(16))
            totalRow.addView(label("Итого", 17, Ui.MUTED, true), LinearLayout.LayoutParams(0, -2, (1).toFloat()))
            total.setTextSize((28).toFloat())
            total.setFontFeatureSettings("tnum")
            totalRow.addView(total)
            body.addView(totalRow)
            var methodsLabel: TextView = label("Способ оплаты", 13, Ui.MUTED, true)
            methodsLabel.setPadding(0, 0, 0, dp(8))
            body.addView(methodsLabel)
            methods.setOrientation(RadioGroup.HORIZONTAL)
            methods.addView(cash, RadioGroup.LayoutParams(0, -2, (1).toFloat()))
            var cardParams: RadioGroup.LayoutParams = RadioGroup.LayoutParams(0, -2, (1).toFloat())
            cardParams.leftMargin = dp(10)
            methods.addView(card, cardParams)
            var methodsParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, -2)
            methodsParams.bottomMargin = dp(12)
            body.addView(methods, methodsParams)
            var tenderLabel: TextView = label("Получено от покупателя, ₸", 13, Ui.MUTED, true)
            tenderLabel.setPadding(0, dp(4), 0, dp(6))
            cashFields.addView(tenderLabel)
            tender.setSingleLine()
            tender.setTextSize((22).toFloat())
            tender.setFontFeatureSettings("tnum")
            tender.setMinHeight(dp(56))
            tender.setKeyListener(DigitsKeyListener.getInstance("0123456789,."))
            tender.setRawInputType((InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL))
            tender.setHint("Точная сумма")
            if ((tendered != null))     {
                tender.setText(Ui.moneyInput(tendered))
            }
            cashFields.addView(tender, LinearLayout.LayoutParams(-1, -2))
            body.addView(cashFields, LinearLayout.LayoutParams(-1, -2))
            note.setPadding(0, dp(10), 0, dp(10))
            note.setTextSize((16).toFloat())
            note.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL))
            note.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)
            body.addView(note)
            methods.setOnCheckedChangeListener(convertedLambda@ { group, selectedId ->
        updateNote() })
            methods.check((if (PosDatabase.CARD.equals(method)) card.getId() else cash.getId()))
            tender.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(text: CharSequence, start: Int, count: Int, after: Int) {
                }
                override fun onTextChanged(text: CharSequence, start: Int, before: Int, count: Int) {
                    updateNote()
                }
                override fun afterTextChanged(text: Editable) {
                }
        })
        }
    }
    private fun addLines(body: LinearLayout, lines: MutableList<Line>) {
        for (line in lines)     {
            var item: LinearLayout = row()
            item.setPadding(0, dp(7), 0, dp(8))
            var description: LinearLayout = column()
            var title: TextView = label(line.name, 16, Ui.INK, true)
            title.setMaxLines(2)
            title.setEllipsize(TextUtils.TruncateAt.END)
            description.addView(title)
            description.addView(label((((line.quantity).toString() + " × ") + Ui.money(line.price)), 13, Ui.MUTED, false))
            item.addView(description, LinearLayout.LayoutParams(0, -2, (1).toFloat()))
            var subtotal: TextView = label(Ui.money(line.subtotal()), 15, Ui.INK, true)
            subtotal.setPadding(dp(10), 0, 0, 0)
            item.addView(subtotal)
            body.addView(item)
            body.addView(rule())
        }
    }
    private fun amountRow(title: String, amount: Long): View {
        var row: LinearLayout = row()
        row.setPadding(0, dp(8), 0, 0)
        row.addView(label(title, 15, Ui.INK, true), LinearLayout.LayoutParams(0, -2, (1).toFloat()))
        row.addView(label(Ui.money(amount), 15, Ui.INK, true))
        return row
    }
    private fun column(): LinearLayout {
        var layout: LinearLayout = LinearLayout(activity)
        layout.setOrientation(LinearLayout.VERTICAL)
        return layout
    }
    private fun row(): LinearLayout {
        var layout: LinearLayout = LinearLayout(activity)
        layout.setGravity(Gravity.CENTER_VERTICAL)
        return layout
    }
    private fun dialogBody(): LinearLayout {
        var layout: LinearLayout = column()
        layout.setPadding(dp(22), dp(8), dp(22), dp(5))
        layout.setFocusableInTouchMode(true)
        return layout
    }
    private fun scroll(content: View): ScrollView {
        var scroll: ScrollView = ScrollView(activity)
        scroll.addView(content)
        return scroll
    }
    private fun rule(): View {
        var view: View = View(activity)
        view.setBackgroundColor(Ui.STROKE)
        view.setLayoutParams(LinearLayout.LayoutParams(-1, dp(1)))
        return view
    }
    private fun label(text: String, size: Int, color: Int, bold: Boolean): TextView {
        return Ui.text(activity, text, size, color, bold)
    }
    private fun dp(number: Int): Int {
        return Ui.dp(activity, number)
    }
    private fun date(time: Long): String {
        return dateFormat.format(Date(time))
    }
    private fun isKaspi(receipt: Receipt): Boolean {
        return ((receipt.kaspiMethod != null) || (receipt.kaspiReference != null))
    }
    private fun paymentName(receipt: Receipt): String {
        if ("qr".equals(receipt.kaspiMethod)) {
            return "Kaspi QR"
        }
        if ("card".equals(receipt.kaspiMethod)) {
            return "Карта через Kaspi POS"
        }
        if ("alaqan".equals(receipt.kaspiMethod)) {
            return "Kaspi Alaqan"
        }
        if (isKaspi(receipt)) {
            return "Kaspi POS"
        }
        return (if (PosDatabase.CARD.equals(receipt.method)) "Картой" else "Наличными")
    }
    private fun show(dialog: AlertDialog) {
        dialog.show()
        if ((dialog.getWindow() != null))     {
            dialog.getWindow()!!.setSoftInputMode((WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN))
        }
    }
    private fun setSaving(dialog: AlertDialog, saving: Boolean) {
        dialog.setCancelable(!saving)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!saving)
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(!saving)
        var neutral: TextView = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
        if ((neutral != null)) {
            neutral.setEnabled(!saving)
        }
    }
    private fun setButtonsEnabled(view: View, enabled: Boolean) {
        if (view.isClickable())     {
            view.setEnabled(enabled)
        }
        if ((view is ViewGroup))     {
            var group: ViewGroup = (view as ViewGroup)
                var index: Int = 0
            while ((index < group.getChildCount())) {
                setButtonsEnabled(group.getChildAt(index), enabled)
                index++
            }
        }
    }
    fun interface Result<T> {
        fun accept(result: T)
    }
    private fun <T> run(call: Callable<T>, success: Result<T>, failure: Result<Exception>) {
        activity.io.execute(convertedLambda@ {         try {
                var result: T = call.call()
                activity.runOnUiThread(convertedLambda@ {         if (active())         {
                success.accept(result)
            } })
            } catch (error: Exception) {
                activity.runOnUiThread(convertedLambda@ {         if (active())         {
                failure.accept(error)
            } })
            } })
    }
    private fun active(): Boolean {
        return (!activity.isFinishing() && !activity.isDestroyed())
    }
    private fun toast(message: String) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
    }
    private fun errorMessage(error: Exception): String {
        if ((((error is IllegalArgumentException) || (error is IllegalStateException)) && (error.message != null)))     {
            return error.message!!
        }
        return "Не удалось выполнить операцию"
    }
    constructor(activity: MainActivity) {
        this.activity = activity
    }
    companion object {
        private const val PAGE_SIZE: Int = 40
        private const val NUMBER_COLUMN: Int = 140
        private const val STATE_COLUMN: Int = 150
        private const val AMOUNT_COLUMN: Int = 150
    }
}
