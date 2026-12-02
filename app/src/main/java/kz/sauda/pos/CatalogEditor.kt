package kz.sauda.pos
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.text.InputType
import android.text.TextUtils
import android.text.method.DigitsKeyListener
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.io.IOException
import java.util.ArrayList
import java.util.Collections
import java.util.HashMap

class CatalogEditor {
    private lateinit var activity: MainActivity
    private var categories: MutableList<PosDatabase.Category> = mutableListOf()
    private var products: MutableList<PosDatabase.Product> = mutableListOf()
    private val categoryNames: MutableMap<Long, String> = HashMap()
    private var categoryFilter: Long = 0L
    private var loadVersion: Int = 0
    private var loaded: Boolean = false
    private var loadFailed: Boolean = false
    private lateinit var chips: LinearLayout
    private lateinit var summary: TextView
    private lateinit var editCategory: TextView
    private lateinit var emptyState: TextView
    private lateinit var productAdapter: ProductAdapter
    private var photoRequest: ProductForm? = null
    fun createView(): View {
        var wide: Boolean = Ui.wide(activity)
        var root: LinearLayout = column()
        root.setBackgroundColor(Ui.SCREEN_BG)
        var pad: Int = (if (wide) 24 else 16)
        root.setPadding(dp(pad), dp((if (wide) 20 else 12)), dp(pad), dp(pad))
        var header: LinearLayout = row()
        var titles: LinearLayout = column()
        var title: TextView = Ui.text(activity, "Каталог", (if (wide) 26 else 22), Ui.INK, true)
        title.setAccessibilityHeading(true)
        titles.addView(title)
        summary = Ui.text(activity, "", 13, Ui.MUTED, false)
        var summaryParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-2, -2)
        summaryParams.topMargin = dp(4)
        titles.addView(summary, summaryParams)
        header.addView(titles, LinearLayout.LayoutParams(0, -2, (1).toFloat()))
        var addCategory: TextView = Ui.button(activity, (if (wide) "Категория" else ""), false)
        withIcon(addCategory, R.drawable.ic_plus, Ui.INK)
        addCategory.setContentDescription("Добавить категорию")
        addCategory.setOnClickListener(convertedLambda@ { view ->
    showCategoryDialog(null) })
        header.addView(addCategory, spaced(dp(48), 8))
        var addProduct: TextView = Ui.button(activity, "Товар", true)
        withIcon(addProduct, R.drawable.ic_plus, Color.WHITE)
        addProduct.setContentDescription("Добавить товар")
        addProduct.setOnClickListener(convertedLambda@ { view ->
            if (!loaded) {
                return@convertedLambda
            }
            if (categories.isEmpty())         {
                toast("Сначала добавьте категорию")
                showCategoryDialog(null)
            } else         {
                showProductDialog(null)
            } })
        header.addView(addProduct, spaced(dp(48), 8))
        root.addView(header, LinearLayout.LayoutParams(-1, -2))
        var filterRow: LinearLayout = row()
        var scroller: HorizontalScrollView = HorizontalScrollView(activity)
        scroller.setHorizontalScrollBarEnabled(false)
        scroller.setHorizontalFadingEdgeEnabled(true)
        scroller.setFadingEdgeLength(dp(24))
        chips = LinearLayout(activity)
        chips.setGravity(Gravity.CENTER_VERTICAL)
        scroller.addView(chips, FrameLayout.LayoutParams(-2, -1))
        filterRow.addView(scroller, LinearLayout.LayoutParams(0, dp(52), (1).toFloat()))
        editCategory = Ui.button(activity, "Изменить", false)
        editCategory.setOnClickListener(convertedLambda@ { view ->
            var selected: PosDatabase.Category? = selectedCategory()
            if ((selected != null)) {
                showCategoryDialog(selected)
            } })
        filterRow.addView(editCategory, spaced(dp(44), 8))
        root.addView(filterRow, block((if (wide) 16 else 12)))
        var productPanel: LinearLayout = column()
        productPanel.setBackground(Ui.card(activity, 16))
        productPanel.setClipToOutline(true)
        if (wide)     {
            var columns: LinearLayout = row()
            columns.setPadding(dp(16), 0, dp(12), 0)
            columns.addView(columnTitle("Товар"), LinearLayout.LayoutParams(0, -2, (1).toFloat()))
            columns.addView(columnTitle("Категория"), LinearLayout.LayoutParams(dp(CATEGORY_COLUMN), -2))
            var priceTitle: TextView = columnTitle("Цена")
            priceTitle.setGravity(Gravity.END)
            columns.addView(priceTitle, LinearLayout.LayoutParams(dp(PRICE_COLUMN), -2))
            columns.addView(View(activity), LinearLayout.LayoutParams(dp(36), 1))
            productPanel.addView(columns, LinearLayout.LayoutParams(-1, dp(44)))
            var line: View = View(activity)
            line.setBackgroundColor(Ui.STROKE)
            productPanel.addView(line, LinearLayout.LayoutParams(-1, Math.max(1, dp(1))))
        }
        var listFrame: FrameLayout = FrameLayout(activity)
        var list: ListView = ListView(activity)
        list.setDivider(ColorDrawable(Ui.STROKE))
        list.setDividerHeight(Math.max(1, dp(1)))
        list.setSelector(Ui.ripple(activity, Color.TRANSPARENT, 0, 0, Ui.RIPPLE_ACCENT))
        productAdapter = ProductAdapter()
        list.setAdapter(productAdapter)
        list.setOnItemClickListener(convertedLambda@ { parent, view, position, id ->
    showProductDialog(productAdapter.getItem(position)) })
        listFrame.addView(list, FrameLayout.LayoutParams(-1, -1))
        emptyState = Ui.text(activity, "Загрузка каталога…", 15, Ui.MUTED, false)
        emptyState.setGravity(Gravity.CENTER)
        emptyState.setPadding(dp(16), dp(8), dp(16), dp(8))
        emptyState.setCompoundDrawablesRelativeWithIntrinsicBounds(0, R.drawable.ic_box, 0, 0)
        emptyState.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.STROKE_STRONG))
        emptyState.setCompoundDrawablePadding(dp(12))
        emptyState.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)
        listFrame.addView(emptyState, FrameLayout.LayoutParams(-1, -1))
        productPanel.addView(listFrame, LinearLayout.LayoutParams(-1, 0, (1).toFloat()))
        var productPanelSize: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, 0, (1).toFloat())
        productPanelSize.topMargin = dp((if (wide) 16 else 12))
        root.addView(productPanel, productPanelSize)
        bindCatalog()
        reload()
        return root
    }
    private fun columnTitle(value: String): TextView {
        var title: TextView = Ui.text(activity, value, 13, Ui.MUTED, true)
        title.setGravity(Gravity.CENTER_VERTICAL)
        return title
    }
    private fun withIcon(button: TextView, icon: Int, color: Int) {
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
        button.setCompoundDrawableTintList(ColorStateList.valueOf(color))
        var iconOnly: Boolean = (button.getText().length == 0)
        button.setCompoundDrawablePadding((if (iconOnly) 0 else dp(6)))
        if (iconOnly) {
            button.setPadding(dp(12), 0, dp(12), 0)
        }
    }
    private fun addChip(id: Long, title: String) {
        var selected: Boolean = (categoryFilter == id)
        var chip: TextView = Ui.text(activity, title, 15, (if (selected) Color.WHITE else Ui.INK), true)
        chip.setGravity(Gravity.CENTER)
        chip.setPadding(dp(18), 0, dp(18), 0)
        chip.setMinWidth(dp(56))
        chip.setSingleLine(true)
        chip.setEllipsize(TextUtils.TruncateAt.END)
        chip.setMaxWidth(dp(240))
        chip.setBackground((if (selected) Ui.ripple(activity, Ui.ACCENT, 12, 0, Ui.RIPPLE_ON_ACCENT) else Ui.ripple(activity, Ui.SURFACE, 12, Ui.STROKE, Ui.RIPPLE)))
        chip.setSelected(selected)
        chip.setClickable(true)
        chip.setFocusable(true)
        chip.setOnClickListener(convertedLambda@ { view ->
            if ((categoryFilter == id)) {
                return@convertedLambda
            }
            categoryFilter = id
            renderChips()
            renderProducts() })
        var params: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-2, dp(44))
        params.rightMargin = dp(8)
        chips.addView(chip, params)
    }
    private fun renderChips() {
        chips.removeAllViews()
        addChip(0, "Все")
        for (category in categories) {
            addChip(category.id, category.name)
        }
    }
    fun onActivityResult(requestCode: Int, resultCode: Int, `data`: Intent?): Boolean {
        if ((requestCode != PICK_PHOTO)) {
            return false
        }
        var form: ProductForm? = photoRequest
        photoRequest = null
        var selected: Uri? = (if ((`data` == null)) null else `data`.getData())
        if (((((form == null) || !form.dialog.isShowing()) || (resultCode != Activity.RESULT_OK)) || (selected == null)))     {
            return true
        }
        form.photoBusy = true
        form.refreshPhotoControls()
        showError(form.error, null)
        activity.images.runImport(convertedLambda@ {         try {
                var photo: String = activity.images.importPhoto(selected)
                activity.runOnUiThread(convertedLambda@ {         if ((activity.isDestroyed() || !form.dialog.isShowing()))         {
                discardDraft(photo)
                return@convertedLambda
            }
            discardDraft(form.draftPhoto)
            form.draftPhoto = photo
            form.selectedPhoto = photo
            form.photoBusy = false
            form.refreshPhoto() })
            } catch (failure: Exception) {
                activity.runOnUiThread(convertedLambda@ {         if ((activity.isDestroyed() || !form.dialog.isShowing())) {
                return@convertedLambda
            }
            form.photoBusy = false
            form.refreshPhotoControls()
            showError(form.error, "Не удалось открыть фото. Выберите другой файл.") })
            } })
        return true
    }
    private fun reload() {
        var version: Int = ++loadVersion
        loadFailed = false
        activity.io.execute(convertedLambda@ {         try {
                var loadedCategories: MutableList<PosDatabase.Category> = activity.db.categories()
                var loadedProducts: MutableList<PosDatabase.Product> = activity.db.products()
                activity.runOnUiThread(convertedLambda@ {         if (((version != loadVersion) || activity.isDestroyed())) {
                return@convertedLambda
            }
            categories = loadedCategories
            products = loadedProducts
            loaded = true
            bindCatalog() })
            } catch (failure: RuntimeException) {
                activity.runOnUiThread(convertedLambda@ {         if (((version != loadVersion) || activity.isDestroyed())) {
                return@convertedLambda
            }
            if (loaded)         {
                toast("Не удалось обновить каталог")
            } else         {
                loadFailed = true
                renderProducts()
                emptyState.setOnClickListener(convertedLambda@ { view ->
            emptyState.setOnClickListener(null)
            reload()
            renderProducts() })
            } })
            } })
    }
    private fun bindCatalog() {
        categoryNames.clear()
        var found: Boolean = false
        for (category in categories)     {
            categoryNames.put(category.id, category.name)
            if ((category.id == categoryFilter)) {
                found = true
            }
        }
        if (!found) {
            categoryFilter = 0
        }
        renderChips()
        emptyState.setOnClickListener(null)
        renderProducts()
    }
    private fun renderProducts() {
        editCategory.setEnabled((categoryFilter != 0L))
        editCategory.setAlpha(((if ((categoryFilter == 0L)) 0.52f else 1f)).toFloat())
        var visible: ArrayList<PosDatabase.Product> = ArrayList()
        for (product in products)     {
            if (((categoryFilter == 0L) || (product.categoryId == categoryFilter))) {
                visible.add(product)
            }
        }
        productAdapter.replace(visible)
        summary.setText((if (loaded) (((((((products.size).toString() + " ") + plural(products.size, "товар", "товара", "товаров")) + "  ·  ") + categories.size) + " ") + plural(categories.size, "категория", "категории", "категорий")) else "Загрузка…"))
        emptyState.setVisibility((if (visible.isEmpty()) View.VISIBLE else View.GONE))
        if (loadFailed)     {
            emptyState.setText("Не удалось загрузить каталог. Нажмите, чтобы повторить.")
        } else {
            if (!loaded)         {
                emptyState.setText("Загрузка каталога…")
            } else {
                if (visible.isEmpty())             {
                    emptyState.setText((if (categories.isEmpty()) "Добавьте первую категорию" else "Добавьте товар"))
                }
            }
        }
    }
    private fun selectedCategory(): PosDatabase.Category? {
        for (category in categories)     {
            if ((category.id == categoryFilter)) {
                return category
            }
        }
        return null
    }
    private fun showCategoryDialog(category: PosDatabase.Category?) {
        var content: LinearLayout = dialogContent()
        var name: EditText = `field`("Например, выпечка", (InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES))
        label(content, "Название категории", name)
        content.addView(name, LinearLayout.LayoutParams(-1, -2))
        if ((category != null)) {
            name.setText(category.name)
        }
        var error: TextView = addError(content)
        var builder: AlertDialog.Builder = AlertDialog.Builder(activity).setTitle((if ((category == null)) "Новая категория" else "Изменить категорию")).setView(scrollForm(content)).setNegativeButton("Отмена", null).setPositiveButton("Сохранить", null)
        if ((category != null)) {
            builder.setNeutralButton("Удалить", null)
        }
        var dialog: AlertDialog = builder.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(convertedLambda@ { view ->
            var value: String = name.getText().toString().trim()
            if (value.isEmpty())         {
                name.requestFocus()
                name.setError("Введите название категории")
                return@convertedLambda
            }
            write(dialog, error, convertedLambda@ { activity.db.saveCategory((if ((category == null)) 0 else category.id), value) }, convertedLambda@ { id ->
            categoryFilter = id
            catalogSaved(dialog) }, convertedLambda@ {  }) })
        if ((category != null))     {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(Ui.DANGER)
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(convertedLambda@ { view ->
    confirm("Удалить категорию?", (("«" + category.name) + "»"), "Удалить", convertedLambda@ { write(dialog, error, convertedLambda@ {         activity.db.deleteCategory(category.id)
            return@convertedLambda 0 }, convertedLambda@ { id ->
            categoryFilter = id
            catalogSaved(dialog) }, convertedLambda@ {  }) }) })
        }
    }
    private fun showProductDialog(product: PosDatabase.Product?) {
        ProductForm(product).show()
    }
    private fun confirm(title: String, message: String, action: String, confirmed: Runnable) {
        var dialog: AlertDialog = AlertDialog.Builder(activity).setTitle(title).setMessage(message).setNegativeButton("Отмена", null).setPositiveButton(action, convertedLambda@ { confirmation, button ->
    confirmed.run() }).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Ui.DANGER)
    }
    fun interface CatalogWrite {
        fun save(): Long
    }
    fun interface SaveResult {
        fun accept(id: Long)
    }
    private fun write(dialog: AlertDialog, error: TextView, action: CatalogWrite, success: SaveResult, failed: Runnable) {
        showError(error, null)
        setDialogBusy(dialog, true)
        activity.io.execute(convertedLambda@ {         try {
                var saved: Long = action.save()
                activity.runOnUiThread(convertedLambda@ {         if (!activity.isDestroyed()) {
                success.accept(saved)
            } })
            } catch (failure: RuntimeException) {
                var detail: String? = (if ((failure is IllegalArgumentException)) failure.message else null)
                var message: String = (if (TextUtils.isEmpty(detail)) "Не удалось сохранить изменения" else detail!!)
                activity.runOnUiThread(convertedLambda@ {         if (activity.isDestroyed()) {
                return@convertedLambda
            }
            failed.run()
            if (!dialog.isShowing()) {
                return@convertedLambda
            }
            setDialogBusy(dialog, false)
            showError(error, message) })
            } })
    }
    private fun catalogSaved(dialog: AlertDialog) {
        dialog.dismiss()
        reload()
        activity.catalogChanged()
    }
    private fun setDialogBusy(dialog: AlertDialog, busy: Boolean) {
        dialog.setCancelable(!busy)
        dialog.setCanceledOnTouchOutside(!busy)
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(!busy)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!busy)
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(!busy)
    }
    private fun discardDraft(photo: String?) {
        if (((photo != null) && !activity.io.isShutdown()))     {
            activity.io.execute(convertedLambda@ { activity.images.remove(photo) })
        }
    }
    inner class ProductForm {
        var product: PosDatabase.Product? = null
        val formCategories: MutableList<PosDatabase.Category> = ArrayList(categories)
        val name: EditText = `field`("Например, панини", (InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES))
        val price: EditText = `field`("0,00", (InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL))
        val category: Spinner = Spinner(activity, Spinner.MODE_DROPDOWN)
        val photo: ImageView = ImageView(activity)
        val choosePhoto: TextView = Ui.button(activity, "Выбрать фото", false)
        val removePhoto: TextView = Ui.button(activity, "Убрать фото", false)
        lateinit var dialog: AlertDialog
        lateinit var error: TextView
        var selectedPhoto: String? = null
        var draftPhoto: String? = null
        var photoBusy: Boolean = false
        var saving: Boolean = false
        fun show() {
            var content: LinearLayout = dialogContent()
            label(content, "Название товара", name)
            content.addView(name, LinearLayout.LayoutParams(-1, -2))
            label(content, "Цена, ₸", price)
            content.addView(price, LinearLayout.LayoutParams(-1, -2))
            if ((product != null))     {
                name.setText(product!!.name)
                price.setText(Ui.moneyInput(product!!.price))
            }
            label(content, "Категория", category)
            var choices: ArrayList<String> = ArrayList()
            var selected: Int = 0
            var categoryId: Long = (if ((product == null)) categoryFilter else product!!.categoryId)
                var i: Int = 0
            while ((i < formCategories.size)) {
                var item: PosDatabase.Category = formCategories.`get`(i)
                choices.add(item.name)
                if ((item.id == categoryId)) {
                    selected = i
                }
                i++
            }
            category.setAdapter(spinnerAdapter(choices))
            category.setSelection(selected, false)
            content.addView(category, LinearLayout.LayoutParams(-1, dp(52)))
            label(content, "Фото товара", photo)
            photo.setScaleType(ImageView.ScaleType.CENTER_CROP)
            photo.setBackground(Ui.background(Ui.PHOTO_BG, 12, activity))
            photo.setClipToOutline(true)
            photo.setContentDescription("Предпросмотр фото товара")
            var photoSize: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, dp(180))
            photoSize.topMargin = dp(6)
            content.addView(photo, photoSize)
            var photoButtons: LinearLayout = row()
            choosePhoto.setOnClickListener(convertedLambda@ { view ->
        openPhotoPicker() })
            removePhoto.setOnClickListener(convertedLambda@ { view ->
                if ((saving || photoBusy)) {
                    return@convertedLambda
                }
                discardDraft(draftPhoto)
                draftPhoto = null
                selectedPhoto = null
                refreshPhoto() })
            photoButtons.addView(choosePhoto, LinearLayout.LayoutParams(0, dp(48), (1).toFloat()))
            var removeSize: LinearLayout.LayoutParams = LinearLayout.LayoutParams(0, dp(48), (1).toFloat())
            removeSize.setMarginStart(dp(8))
            removePhoto.setTextColor(Ui.DANGER)
            photoButtons.addView(removePhoto, removeSize)
            content.addView(photoButtons, block(8))
            error = addError(content)
            var builder: AlertDialog.Builder = AlertDialog.Builder(activity).setTitle((if ((product == null)) "Новый товар" else "Изменить товар")).setView(scrollForm(content)).setNegativeButton("Отмена", null).setPositiveButton("Сохранить", null)
            if ((product != null)) {
                builder.setNeutralButton("Убрать", null)
            }
            dialog = builder.show()
            dialog.setOnDismissListener(convertedLambda@ { ignored ->
                if ((photoRequest == this)) {
                    photoRequest = null
                }
                if (!saving) {
                    discardDraft(draftPhoto)
                } })
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(convertedLambda@ { view ->
        save() })
            if ((product != null))     {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(Ui.DANGER)
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(convertedLambda@ { view ->
        confirm("Убрать товар из каталога?", (("«" + product!!.name) + "»"), "Убрать", this::archive) })
            }
            refreshPhoto()
        }
        fun openPhotoPicker() {
            if ((photoBusy || saving)) {
                return
            }
            var intent: Intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            intent.setType("image/*")
            intent.addCategory(Intent.CATEGORY_OPENABLE)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            photoRequest = this
            try {
                activity.startActivityForResult(intent, PICK_PHOTO)
            } catch (unavailable: ActivityNotFoundException) {
                photoRequest = null
                showError(error, "На устройстве недоступен выбор файлов")
            }
        }
        fun save() {
            if ((saving || photoBusy)) {
                return
            }
            var value: String = name.getText().toString().trim()
            var amount: Long? = Ui.parseMoney(price.getText().toString())
            var index: Int = category.getSelectedItemPosition()
            if (value.isEmpty())     {
                name.requestFocus()
                name.setError("Введите название товара")
                return
            }
            if ((((amount == null) || (amount < 0L)) || (amount > PosDatabase.MAX_PRICE)))     {
                price.requestFocus()
                price.setError(("Введите цену от 0 до " + Ui.money(PosDatabase.MAX_PRICE)))
                return
            }
            if (((index < 0) || (index >= formCategories.size)))     {
                showError(error, "Выберите категорию")
                return
            }
            var categoryId: Long = formCategories.`get`(index).id
            var committedPhoto: String? = selectedPhoto
            saving = true
            refreshPhotoControls()
            write(dialog, error, convertedLambda@ { activity.db.saveProduct((if ((product == null)) 0 else product!!.id), categoryId, value, amount, committedPhoto) }, convertedLambda@ { id ->
                draftPhoto = null
                saving = false
                catalogSaved(dialog) }, this::recoverWriteFailure)
        }
        fun archive() {
            saving = true
            refreshPhotoControls()
            write(dialog, error, convertedLambda@ {         activity.db.archiveProduct(product!!.id)
                return@convertedLambda 0 }, convertedLambda@ { id ->
                saving = false
                catalogSaved(dialog) }, this::recoverWriteFailure)
        }
        fun recoverWriteFailure() {
            saving = false
            if (!dialog.isShowing()) {
                discardDraft(draftPhoto)
            }
            refreshPhotoControls()
        }
        fun refreshPhoto() {
            photo.setVisibility((if (TextUtils.isEmpty(selectedPhoto)) View.GONE else View.VISIBLE))
            activity.images.show(photo, selectedPhoto)
            refreshPhotoControls()
        }
        fun refreshPhotoControls() {
            var hasPhoto: Boolean = !TextUtils.isEmpty(selectedPhoto)
            var ready: Boolean = (!photoBusy && !saving)
            choosePhoto.setText((if (photoBusy) "Загрузка фото…" else (if (hasPhoto) "Заменить фото" else "Выбрать фото")))
            choosePhoto.setEnabled(ready)
            removePhoto.setEnabled(ready)
            removePhoto.setVisibility((if (hasPhoto) View.VISIBLE else View.GONE))
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(ready)
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(ready)
        }
        constructor(product: PosDatabase.Product?) {
            this.product = product
            selectedPhoto = (if ((product == null)) null else product.photo)
            price.setKeyListener(DigitsKeyListener.getInstance("0123456789.,"))
            price.setRawInputType((InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL))
        }
    }
    inner class ProductAdapter : BaseAdapter() {
        var items: MutableList<PosDatabase.Product> = mutableListOf()
        fun replace(items: MutableList<PosDatabase.Product>) {
            this.items = items
            notifyDataSetChanged()
        }
        override fun getCount(): Int {
            return items.size
        }
        override fun getItem(position: Int): PosDatabase.Product {
            return items.`get`(position)
        }
        override fun getItemId(position: Int): Long {
            return getItem(position).id
        }
        override fun hasStableIds(): Boolean {
            return true
        }
        override fun getView(position: Int, reusable: View?, parent: ViewGroup): View {
            var row: ProductRow = (if ((reusable == null)) ProductRow() else (reusable as ProductRow))
            var product: PosDatabase.Product = getItem(position)
            row.name.setText(product!!.name)
            row.category.setText(categoryNames.`get`(product.categoryId))
            row.price.setText(Ui.money(product.price))
            activity.images.show(row.photo, product.photo)
            return row
        }
    }
    inner class ProductRow : LinearLayout {
        lateinit var photo: ImageView
        lateinit var name: TextView
        lateinit var category: TextView
        lateinit var price: TextView
        constructor() : super(activity) {
            var wide: Boolean = Ui.wide(activity)
            setOrientation(HORIZONTAL)
            setGravity(Gravity.CENTER_VERTICAL)
            setMinimumHeight(dp(76))
            setPadding(dp(16), dp(10), dp(12), dp(10))
            photo = ImageView(activity)
            photo.setScaleType(ImageView.ScaleType.CENTER_CROP)
            photo.setBackground(Ui.background(Ui.PHOTO_BG, 12, activity))
            photo.setClipToOutline(true)
            photo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
            addView(photo, LinearLayout.LayoutParams(dp(56), dp(56)))
            var labels: LinearLayout = column()
            name = Ui.text(activity, "", 16, Ui.INK, true)
            name.setMaxLines(2)
            name.setEllipsize(TextUtils.TruncateAt.END)
            labels.addView(name)
            category = Ui.text(activity, "", (if (wide) 14 else 13), Ui.MUTED, false)
            category.setSingleLine(true)
            category.setEllipsize(TextUtils.TruncateAt.END)
            if (wide)     {
                addView(labels, weighted(14))
                addView(category, LinearLayout.LayoutParams(dp(CATEGORY_COLUMN), -2))
            } else     {
                var categoryParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-2, -2)
                categoryParams.topMargin = dp(3)
                labels.addView(category, categoryParams)
                addView(labels, weighted(12))
            }
            price = Ui.amount(activity, "", 16, Ui.INK)
            price.setGravity(Gravity.END)
            addView(price, (if (wide) LinearLayout.LayoutParams(dp(PRICE_COLUMN), -2) else spaced(-2, 8)))
            var indicator: ImageView = ImageView(activity)
            indicator.setImageResource(R.drawable.ic_chevron_right)
            indicator.setColorFilter(Ui.MUTED)
            indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
            var indicatorParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
            indicatorParams.setMarginStart(dp(16))
            addView(indicator, indicatorParams)
        }
    }
    private fun dp(value: Float): Int {
        return Ui.dp(activity, value)
    }
    private fun column(): LinearLayout {
        var layout: LinearLayout = LinearLayout(activity)
        layout.setOrientation(LinearLayout.VERTICAL)
        return layout
    }
    private fun row(): LinearLayout {
        var layout: LinearLayout = LinearLayout(activity)
        layout.setOrientation(LinearLayout.HORIZONTAL)
        layout.setGravity(Gravity.CENTER_VERTICAL)
        return layout
    }
    private fun weighted(startMargin: Int): LinearLayout.LayoutParams {
        var params: LinearLayout.LayoutParams = LinearLayout.LayoutParams(0, -2, (1).toFloat())
        params.setMarginStart(dp(startMargin))
        return params
    }
    private fun spaced(height: Int, startMargin: Int): LinearLayout.LayoutParams {
        var params: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-2, height)
        params.setMarginStart(dp(startMargin))
        return params
    }
    private fun block(topMargin: Int): LinearLayout.LayoutParams {
        return block(topMargin, -2)
    }
    private fun block(topMarginInput: Int, height: Int): LinearLayout.LayoutParams {
        var topMargin: Int = topMarginInput
        var params: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, height)
        params.topMargin = dp(topMargin)
        return params
    }
    private fun dialogContent(): LinearLayout {
        var layout: LinearLayout = column()
        layout.setPadding(dp(24), dp(4), dp(24), dp(10))
        return layout
    }
    private fun scrollForm(content: LinearLayout): ScrollView {
        var scroll: ScrollView = ScrollView(activity)
        scroll.addView(content, FrameLayout.LayoutParams(-1, -2))
        return scroll
    }
    private fun `field`(hint: String, inputType: Int): EditText {
        var `field`: EditText = EditText(activity)
        `field`.setId(View.generateViewId())
        `field`.setTextColor(Ui.INK)
        `field`.setHintTextColor(Ui.MUTED)
        `field`.setTextSize((16).toFloat())
        `field`.setSingleLine(true)
        `field`.setInputType(inputType)
        `field`.setHint(hint)
        return `field`
    }
    private fun label(content: LinearLayout, value: String, `field`: View) {
        if ((`field`.getId() == View.NO_ID)) {
            `field`.setId(View.generateViewId())
        }
        var label: TextView = Ui.text(activity, value, 13, Ui.MUTED, true)
        label.setLabelFor(`field`.getId())
        content.addView(label, block(16))
    }
    private fun addError(content: LinearLayout): TextView {
        var error: TextView = Ui.text(activity, "", 14, Ui.DANGER, false)
        error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)
        error.setVisibility(View.GONE)
        content.addView(error, block(8))
        return error
    }
    private fun showError(error: TextView, message: String?) {
        error.setText(message)
        error.setVisibility((if ((message == null)) View.GONE else View.VISIBLE))
    }
    private fun spinnerAdapter(items: MutableList<String>): ArrayAdapter<String> {
        var adapter: ArrayAdapter<String> = ArrayAdapter(activity, android.R.layout.simple_spinner_item, items)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        return adapter
    }
    private fun toast(message: String) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
    }
    constructor(activity: MainActivity) {
        this.activity = activity
    }
    companion object {
        private const val PICK_PHOTO: Int = 7301
        private const val CATEGORY_COLUMN: Int = 220
        private const val PRICE_COLUMN: Int = 140
        private fun plural(count: Int, one: String, few: String, many: String): String {
            var lastTwo: Int = (count % 100)
            var last: Int = (count % 10)
            if (((lastTwo >= 11) && (lastTwo <= 14))) {
                return many
            }
            if ((last == 1)) {
                return one
            }
            return (if (((last >= 2) && (last <= 4))) few else many)
        }
    }
    private fun dp(value: Int): Int = dp(value.toFloat())
}
