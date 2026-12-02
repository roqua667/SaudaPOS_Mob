package kz.sauda.pos
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class SettingsScreen {
    private lateinit var activity: MainActivity
    private var importing: Boolean = false
    fun createView(): View {
        var wide: Boolean = Ui.wide(activity)
        var scroll: ScrollView = ScrollView(activity)
        scroll.setBackgroundColor(Ui.SCREEN_BG)
        scroll.setFillViewport(true)
        scroll.setClipToPadding(false)
        var root: LinearLayout = column()
        var pad: Int = (if (wide) 24 else 16)
        root.setPadding(d(pad), d((if (wide) 20 else 12)), d(pad), d((pad + 8)))
        scroll.addView(root, FrameLayout.LayoutParams(-1, -2))
        var title: TextView = Ui.text(activity, "Настройки", (if (wide) 26 else 22), Ui.INK, true)
        title.setAccessibilityHeading(true)
        root.addView(title)
        var subtitle: TextView = Ui.text(activity, "Оформление, обои и параметры кассы. Изменения сохраняются сразу.", 13, Ui.MUTED, false)
        subtitle.setPadding(0, d(4), 0, 0)
        root.addView(subtitle)
        var columns: LinearLayout = LinearLayout(activity)
        columns.setOrientation((if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL))
        columns.setBaselineAligned(false)
        var columnsParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, -2)
        columnsParams.topMargin = d((if (wide) 20 else 14))
        root.addView(columns, columnsParams)
        var left: LinearLayout = column()
        var right: LinearLayout = column()
        if (wide)     {
            columns.addView(left, LinearLayout.LayoutParams(0, -2, (1).toFloat()))
            var rightParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(0, -2, (1).toFloat())
            rightParams.leftMargin = d(20)
            columns.addView(right, rightParams)
        } else     {
            columns.addView(left, LinearLayout.LayoutParams(-1, -2))
            columns.addView(right, LinearLayout.LayoutParams(-1, -2))
        }
        left.addView(appearanceSection())
        right.addView(wallpaperSection(), (if (wide) sectionParams(0) else sectionParams(16)))
        right.addView(registerSection(), sectionParams(16))
        right.addView(kaspiSection(), sectionParams(16))
        var reset: TextView = Ui.ghostButton(activity, "Сбросить оформление", Ui.DANGER)
        reset.setOnClickListener(convertedLambda@ { view ->
    AlertDialog.Builder(activity).setTitle("Сбросить оформление?").setMessage(("Тема, цвет, скругления, размер текста, обои и раскладка кассы вернутся к исходным. " + "Название точки останется.")).setNegativeButton("Отмена", null).setPositiveButton("Сбросить", convertedLambda@ { dialog, which ->
            Appearance.reset(activity)
            activity.appearanceChanged(true) }).show() })
        var resetParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-2, -2)
        resetParams.topMargin = d(16)
        resetParams.leftMargin = -d(12)
        left.addView(reset, resetParams)
        scroll.post(convertedLambda@ { scroll.scrollTo(0, savedScroll) })
        scroll.setOnScrollChangeListener(convertedLambda@ { view, x, y, oldX, oldY ->
    savedScroll = y })
        return scroll
    }
    private fun appearanceSection(): View {
        var card: LinearLayout = section("Оформление", "Тема, цвет акцента и размеры элементов")
        addLabel(card, "Тема", null)
        card.addView(segmented(Appearance.THEME_NAMES, Appearance.theme(activity), convertedLambda@ { index ->
            Appearance.setTheme(activity, index)
            activity.appearanceChanged(true) }))
        addLabel(card, "Цвет акцента", Appearance.ACCENT_NAMES[Appearance.accent(activity)])
        card.addView(swatches())
        addLabel(card, "Скругление углов", null)
        card.addView(segmented(Appearance.RADIUS_NAMES, Appearance.radius(activity), convertedLambda@ { index ->
            Appearance.setRadius(activity, index)
            activity.appearanceChanged(false) }))
        addLabel(card, "Размер текста", null)
        card.addView(segmented(Appearance.TEXT_NAMES, Appearance.textSize(activity), convertedLambda@ { index ->
            Appearance.setTextSize(activity, index)
            activity.appearanceChanged(true) }))
        return card
    }
    private fun swatches(): View {
        var grid: LinearLayout = column()
        var selected: Int = Appearance.accent(activity)
        var perRow: Int = 5
        var row: LinearLayout? = null
            var index: Int = 0
        while ((index < Appearance.ACCENT_SWATCHES.length)) {
            if (((index % perRow) == 0))         {
                row = LinearLayout(activity)
                var rowParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, d(56))
                if ((index > 0)) {
                    rowParams.topMargin = d(6)
                }
                grid.addView(row, rowParams)
            }
            var choice: Int = index
            var cell: FrameLayout = FrameLayout(activity)
            var swatch: FrameLayout = FrameLayout(activity)
            var circle: GradientDrawable = GradientDrawable()
            circle.setShape(GradientDrawable.OVAL)
            circle.setColor(Appearance.ACCENT_SWATCHES[index])
            if ((index == selected)) {
                circle.setStroke(d(3), Ui.INK)
            }
            swatch.setBackground(android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(Ui.RIPPLE_ON_ACCENT), circle, null))
            swatch.setClickable(true)
            swatch.setFocusable(true)
            swatch.setSelected((index == selected))
            swatch.setContentDescription(((Appearance.ACCENT_NAMES[index]).toString() + (if ((index == selected)) ", выбран" else "")))
            swatch.setTooltipText(Appearance.ACCENT_NAMES[index])
            swatch.setOnClickListener(convertedLambda@ { view ->
            if ((choice == Appearance.accent(activity))) {
                return@convertedLambda
            }
            Appearance.setAccent(activity, choice)
            activity.appearanceChanged(true) })
            if ((index == selected))         {
                var check: ImageView = ImageView(activity)
                check.setImageResource(R.drawable.ic_check)
                check.setColorFilter(Color.WHITE)
                check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
                swatch.addView(check, FrameLayout.LayoutParams(d(22), d(22), Gravity.CENTER))
            }
            cell.addView(swatch, FrameLayout.LayoutParams(d(48), d(48), Gravity.CENTER))
            row!!.addView(cell, LinearLayout.LayoutParams(0, -1, (1).toFloat()))
            index++
        }
        return grid
    }
    private fun wallpaperSection(): View {
        var card: LinearLayout = section("Обои", "Фон за экранами кассы, каталога и чеков")
        var current: String = Appearance.wallpaper(activity)
        var wide: Boolean = Ui.wide(activity)
        var perRow: Int = (if (wide) 4 else 3)
        var total: Int = (2 + Appearance.GRADIENT_KEYS.length)
        var grid: LinearLayout = column()
        var gridParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, -2)
        gridParams.topMargin = d(4)
        card.addView(grid, gridParams)
        var row: LinearLayout? = null
            var index: Int = 0
        while ((index < total)) {
            if (((index % perRow) == 0))         {
                row = LinearLayout(activity)
                var rowParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, d((if (wide) 84 else 76)))
                if ((index > 0)) {
                    rowParams.topMargin = d(10)
                }
                grid.addView(row, rowParams)
            }
            var tile: View
            if ((index == 0))         {
                tile = wallpaperTile(Appearance.WALLPAPER_NONE, "Нет", null, current)
            } else {
                if ((index == (total - 1)))             {
                    tile = photoTile(current)
                } else             {
                    var gradient: Int = (index - 1)
                    tile = wallpaperTile(Appearance.GRADIENT_KEYS[gradient], Appearance.GRADIENT_NAMES[gradient], Appearance.gradient(Appearance.GRADIENT_KEYS[gradient]), current)
                }
            }
            var tileParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(0, -1, (1).toFloat())
            if (((index % perRow) != 0)) {
                tileParams.leftMargin = d(10)
            }
            row!!.addView(tile, tileParams)
            index++
        }
        var remainder: Int = (total % perRow)
        if (((remainder != 0) && (row != null)))     {
                var index: Int = remainder
            while ((index < perRow)) {
                var spacer: LinearLayout.LayoutParams = LinearLayout.LayoutParams(0, -1, (1).toFloat())
                spacer.leftMargin = d(10)
                row!!.addView(View(activity), spacer)
                index++
            }
        }
        var dim: Int = Appearance.wallpaperDim(activity)
        var dimLabel: TextView = addLabel(card, "Затемнение обоев", ((dim).toString() + "%"))
        var slider: SeekBar = SeekBar(activity)
        slider.setMax(65)
        slider.setProgress((dim - 20))
        slider.setEnabled(Appearance.hasWallpaper(activity))
        slider.setContentDescription("Затемнение обоев")
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) {
                    return
                }
                Appearance.setWallpaperDim(activity, (progress + 20))
                dimLabel.setText((((progress + 20)).toString() + "%"))
                activity.applyWallpaper()
            }
            override fun onStartTrackingTouch(bar: SeekBar) {
            }
            override fun onStopTrackingTouch(bar: SeekBar) {
            }
    })
        card.addView(slider, LinearLayout.LayoutParams(-1, d(48)))
        if (!Appearance.hasWallpaper(activity))     {
            card.addView(hint("Выберите обои, чтобы настроить затемнение."))
        }
        return card
    }
    private fun wallpaperTile(key: String, name: String, preview: GradientDrawable?, current: String): View {
        var selected: Boolean = key.equals(current)
        var tile: FrameLayout = FrameLayout(activity)
        var shape: GradientDrawable = (if ((preview != null)) preview else GradientDrawable())
        if ((preview == null)) {
            shape.setColor(Ui.SURFACE_ALT)
        }
        shape.setCornerRadius((d(12)).toFloat())
        if (selected) {
            shape.setStroke(d(3), Ui.ACCENT)
        } else {
            shape.setStroke(Math.max(1, d(1)), Ui.STROKE_STRONG)
        }
        tile.setBackground(android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(Ui.RIPPLE_ACCENT), shape, null))
        tile.setClickable(true)
        tile.setFocusable(true)
        tile.setSelected(selected)
        tile.setContentDescription((("Обои: " + name) + (if (selected) ", выбраны" else "")))
        tile.setOnClickListener(convertedLambda@ { view ->
            if (selected) {
                return@convertedLambda
            }
            Appearance.setWallpaper(activity, key)
            activity.appearanceChanged(false) })
        tile.addView(tileLabel(name, (preview == null)), FrameLayout.LayoutParams(-2, -2, (Gravity.BOTTOM or Gravity.START)))
        if (selected) {
            tile.addView(tileCheck(), FrameLayout.LayoutParams(d(26), d(26), (Gravity.TOP or Gravity.END)))
        }
        return tile
    }
    private fun photoTile(current: String): View {
        var selected: Boolean = Appearance.WALLPAPER_PHOTO.equals(current)
        var `file`: File = Appearance.wallpaperFile(activity)
        var tile: FrameLayout = FrameLayout(activity)
        var frame: GradientDrawable = GradientDrawable()
        frame.setCornerRadius((d(12)).toFloat())
        frame.setColor(Ui.SURFACE_ALT)
        frame.setStroke((if (selected) d(3) else Math.max(1, d(1))), (if (selected) Ui.ACCENT else Ui.STROKE_STRONG))
        tile.setBackground(android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(Ui.RIPPLE_ACCENT), frame, null))
        tile.setClipToOutline(true)
        tile.setClickable(true)
        tile.setFocusable(true)
        tile.setContentDescription((if (`file`.isFile()) ("Обои: своё фото" + (if (selected) ", выбраны" else "")) else "Выбрать своё фото для обоев"))
        if (`file`.isFile())     {
            var preview: ImageView = ImageView(activity)
            preview.setScaleType(ImageView.ScaleType.CENTER_CROP)
            preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
            var previewParams: FrameLayout.LayoutParams = FrameLayout.LayoutParams(-1, -1)
            var inset: Int = (if (selected) d(3) else Math.max(1, d(1)))
            previewParams.setMargins(inset, inset, inset, inset)
            tile.addView(preview, previewParams)
            activity.io.execute(convertedLambda@ {         var bitmap: Bitmap? = decodeSampled(`file`, d(200))
            activity.runOnUiThread(convertedLambda@ { preview.setImageBitmap(bitmap) }) })
            tile.addView(tileLabel("Своё фото", false), FrameLayout.LayoutParams(-2, -2, (Gravity.BOTTOM or Gravity.START)))
            if (selected) {
                tile.addView(tileCheck(), FrameLayout.LayoutParams(d(26), d(26), (Gravity.TOP or Gravity.END)))
            }
            tile.setOnClickListener(convertedLambda@ { view ->
            if (!selected)         {
                Appearance.setWallpaper(activity, Appearance.WALLPAPER_PHOTO)
                activity.appearanceChanged(false)
                return@convertedLambda
            }
            AlertDialog.Builder(activity).setTitle("Своё фото").setItems(arrayOf("Выбрать другое фото", "Убрать фото"), convertedLambda@ { dialog, which ->
            if ((which == 0)) {
                pickWallpaper()
            } else {
                removePhoto()
            } }).setNegativeButton("Отмена", null).show() })
        } else     {
            var empty: LinearLayout = column()
            empty.setGravity(Gravity.CENTER)
            var plus: ImageView = ImageView(activity)
            plus.setImageResource(R.drawable.ic_photo)
            plus.setColorFilter(Ui.MUTED)
            plus.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
            empty.addView(plus, LinearLayout.LayoutParams(d(24), d(24)))
            var label: TextView = Ui.text(activity, (if (importing) "Загрузка…" else "Своё фото"), 13, Ui.INK, true)
            label.setPadding(0, d(6), 0, 0)
            empty.addView(label)
            tile.addView(empty, FrameLayout.LayoutParams(-1, -1))
            tile.setOnClickListener(convertedLambda@ { view ->
    pickWallpaper() })
        }
        return tile
    }
    private fun tileLabel(name: String, plain: Boolean): TextView {
        var label: TextView = Ui.text(activity, name, 12, (if (plain) Ui.INK else Color.WHITE), true)
        label.setPadding(d(8), d(3), d(8), d(3))
        if (!plain) {
            label.setBackground(Ui.background(0x66000000, 8, activity))
        }
        var params: FrameLayout.LayoutParams = FrameLayout.LayoutParams(-2, -2)
        label.setLayoutParams(params)
        label.setTranslationX((d(6)).toFloat())
        label.setTranslationY((-d(6)).toFloat())
        return label
    }
    private fun tileCheck(): View {
        var check: ImageView = ImageView(activity)
        check.setImageResource(R.drawable.ic_check)
        check.setColorFilter(Color.WHITE)
        check.setPadding(d(5), d(5), d(5), d(5))
        var dot: GradientDrawable = GradientDrawable()
        dot.setShape(GradientDrawable.OVAL)
        dot.setColor(Ui.ACCENT)
        check.setBackground(dot)
        check.setTranslationX((-d(6)).toFloat())
        check.setTranslationY((d(6)).toFloat())
        check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
        return check
    }
    private fun pickWallpaper() {
        if (importing) {
            return
        }
        var intent: Intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        intent.setType("image/*")
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        try {
            activity.startActivityForResult(intent, PICK_WALLPAPER)
        } catch (unavailable: ActivityNotFoundException) {
            toast("На устройстве недоступен выбор файлов")
        }
    }
    private fun removePhoto() {
        var `file`: File = Appearance.wallpaperFile(activity)
        activity.io.execute(convertedLambda@ {         `file`.delete()
            activity.runOnUiThread(convertedLambda@ {         Appearance.setWallpaper(activity, Appearance.WALLPAPER_NONE)
            activity.appearanceChanged(false) }) })
    }
    fun onActivityResult(requestCode: Int, resultCode: Int, `data`: Intent?): Boolean {
        if ((requestCode != PICK_WALLPAPER)) {
            return false
        }
        var uri: Uri? = (if ((`data` == null)) null else `data`.getData())
        if (((resultCode != Activity.RESULT_OK) || (uri == null))) {
            return true
        }
        importing = true
        activity.appearanceChanged(false)
        var target: File = Appearance.wallpaperFile(activity)
        activity.io.execute(convertedLambda@ {         var ok: Boolean
            try {
                importWallpaper(uri, target)
                ok = true
            } catch (failure: Exception) {
                ok = false
            }
            var success: Boolean = ok
            activity.runOnUiThread(convertedLambda@ {         importing = false
            if (activity.isDestroyed()) {
                return@convertedLambda
            }
            if (success) {
                Appearance.setWallpaper(activity, Appearance.WALLPAPER_PHOTO)
            } else {
                toast("Не удалось открыть фото. Выберите другой файл.")
            }
            activity.appearanceChanged(false) }) })
        return true
    }
    private fun importWallpaper(uri: Uri, target: File) {
        var bounds: BitmapFactory.Options = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        activity.getContentResolver().openInputStream(uri).use { input ->
                    if ((input == null)) {
                throw IOException("empty")
            }
            BitmapFactory.decodeStream(input, null, bounds)
        }
        if (((bounds.outWidth <= 0) || (bounds.outHeight <= 0))) {
            throw IOException("not an image")
        }
        var options: BitmapFactory.Options = BitmapFactory.Options()
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, 2400)
        var bitmap: Bitmap
        activity.getContentResolver().openInputStream(uri).use { input ->
                    bitmap = BitmapFactory.decodeStream(input, null, options) ?: throw IOException("decode failed") ?: throw IOException("decode failed")
        }
        if ((bitmap == null)) {
            throw IOException("decode failed")
        }
        var temp: File = File(target.getParentFile(), "wallpaper.tmp")
        FileOutputStream(temp).use { output ->
            try {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)) {
                throw IOException("encode failed")
            }
        } finally {
            bitmap.recycle()
        }
        }
        if (!temp.renameTo(target))     {
            target.delete()
            if (!temp.renameTo(target)) {
                throw IOException("save failed")
            }
        }
    }
    private fun registerSection(): View {
        var card: LinearLayout = section("Касса", "Название точки и раскладка экрана продаж")
        addLabel(card, "Название точки", "Показывается в шапке")
        var nameRow: LinearLayout = LinearLayout(activity)
        nameRow.setGravity(Gravity.CENTER_VERTICAL)
        var name: EditText = EditText(activity)
        name.setSingleLine(true)
        name.setHint("Сауда Касса")
        name.setText(Appearance.storeNameRaw(activity))
        name.setInputType((InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES))
        name.setImeOptions(EditorInfo.IME_ACTION_DONE)
        name.setFilters(arrayOf(android.text.InputFilter.LengthFilter(40)))
        name.setContentDescription("Название точки")
        nameRow.addView(name, LinearLayout.LayoutParams(0, -2, (1).toFloat()))
        var save: TextView = Ui.button(activity, "Сохранить", false)
        var saveName: Runnable = Runnable(convertedLambda@ {         var value: String = name.getText().toString()
            if (value.trim().equals(Appearance.storeNameRaw(activity).trim())) {
                return@convertedLambda
            }
            Appearance.setStoreName(activity, value)
            toast("Название сохранено")
            activity.appearanceChanged(false) })
        save.setOnClickListener(convertedLambda@ { view ->
    saveName.run() })
        name.setOnEditorActionListener(convertedLambda@ { view, action, event ->
            if ((action == EditorInfo.IME_ACTION_DONE)) {
                saveName.run()
            }
            return@convertedLambda false })
        var saveParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-2, d(52))
        saveParams.leftMargin = d(8)
        nameRow.addView(save, saveParams)
        card.addView(nameRow)
        addLabel(card, "Панель заказа", null)
        card.addView(segmented(arrayOf("Слева", "Справа"), (if (Appearance.orderOnRight(activity)) 1 else 0), convertedLambda@ { index ->
            Appearance.setOrderOnRight(activity, (index == 1))
            activity.appearanceChanged(false) }))
        addLabel(card, "Карточки товаров", null)
        card.addView(segmented(Appearance.CARD_NAMES, Appearance.cardSize(activity), convertedLambda@ { index ->
            Appearance.setCardSize(activity, index)
            activity.appearanceChanged(false) }))
        return card
    }
    private fun kaspiSection(): View {
        var card: LinearLayout = section("Kaspi Smart POS", "Подключение терминала и проверка незавершённых оплат")
        var `open`: TextView = Ui.button(activity, "Открыть настройки Kaspi", false)
        `open`.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_card, 0, 0, 0)
        `open`.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.INK))
        `open`.setCompoundDrawablePadding(d(8))
        `open`.setOnClickListener(convertedLambda@ { view ->
    activity.kaspiScreens.showSettings() })
        var params: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, d(52))
        params.topMargin = d(14)
        card.addView(`open`, params)
        return card
    }
    fun interface Choice {
        fun select(index: Int)
    }
    private fun segmented(options: Array<String>, selected: Int, choice: Choice): View {
        var group: LinearLayout = LinearLayout(activity)
        group.setPadding(d(4), d(4), d(4), d(4))
        group.setBackground(Ui.background(Ui.SURFACE_ALT, 12, activity))
            var index: Int = 0
        while ((index < options.length)) {
            var option: Int = index
            var active: Boolean = (index == selected)
            var item: TextView = Ui.text(activity, options[index], 14, (if (active) Color.WHITE else Ui.INK), true)
            item.setGravity(Gravity.CENTER)
            item.setSingleLine(true)
            item.setEllipsize(TextUtils.TruncateAt.END)
            item.setPadding(d(6), 0, d(6), 0)
            item.setBackground((if (active) Ui.ripple(activity, Ui.ACCENT, 9, 0, Ui.RIPPLE_ON_ACCENT) else Ui.ripple(activity, Color.TRANSPARENT, 9)))
            item.setSelected(active)
            item.setClickable(true)
            item.setFocusable(true)
            item.setContentDescription(((options[index]).toString() + (if (active) ", выбрано" else "")))
            item.setOnClickListener(convertedLambda@ { view ->
            if ((option != selected)) {
                choice.select(option)
            } })
            var params: LinearLayout.LayoutParams = LinearLayout.LayoutParams(0, d(44), (1).toFloat())
            if ((index > 0)) {
                params.leftMargin = d(4)
            }
            group.addView(item, params)
            index++
        }
        return group
    }
    private fun section(title: String, subtitle: String): LinearLayout {
        var card: LinearLayout = column()
        card.setBackground(Ui.card(activity, 16))
        card.setPadding(d(20), d(18), d(20), d(20))
        var heading: TextView = Ui.text(activity, title, 18, Ui.INK, true)
        heading.setAccessibilityHeading(true)
        card.addView(heading)
        var description: TextView = Ui.text(activity, subtitle, 13, Ui.MUTED, false)
        description.setPadding(0, d(4), 0, 0)
        card.addView(description)
        return card
    }
    private fun addLabel(card: LinearLayout, title: String, value: String?): TextView {
        var row: LinearLayout = LinearLayout(activity)
        row.setGravity(Gravity.CENTER_VERTICAL)
        var label: TextView = Ui.text(activity, title, 15, Ui.INK, true)
        row.addView(label, LinearLayout.LayoutParams(0, -2, (1).toFloat()))
        var current: TextView = Ui.text(activity, (if ((value == null)) "" else value), 13, Ui.MUTED, false)
        row.addView(current)
        var params: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, -2)
        params.topMargin = d(18)
        params.bottomMargin = d(8)
        card.addView(row, params)
        return current
    }
    private fun hint(value: String): TextView {
        var hint: TextView = Ui.text(activity, value, 13, Ui.MUTED, false)
        hint.setPadding(0, d(2), 0, 0)
        return hint
    }
    private fun sectionParams(top: Int): LinearLayout.LayoutParams {
        var params: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, -2)
        params.topMargin = d(top)
        return params
    }
    private fun column(): LinearLayout {
        var layout: LinearLayout = LinearLayout(activity)
        layout.setOrientation(LinearLayout.VERTICAL)
        return layout
    }
    private fun d(value: Float): Int {
        return Ui.dp(activity, value)
    }
    private fun toast(message: String) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
    }
    constructor(activity: MainActivity) {
        this.activity = activity
    }
    companion object {
        private const val PICK_WALLPAPER: Int = 7401
        private var savedScroll: Int = 0
        fun decodeSampled(`file`: File, targetSize: Int): Bitmap? {
            if (!`file`.isFile()) {
                return null
            }
            var bounds: BitmapFactory.Options = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            BitmapFactory.decodeFile(`file`.getPath(), bounds)
            if ((bounds.outWidth <= 0)) {
                return null
            }
            var options: BitmapFactory.Options = BitmapFactory.Options()
            options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, targetSize)
            return BitmapFactory.decodeFile(`file`.getPath(), options)
        }
        private fun sampleSize(width: Int, height: Int, target: Int): Int {
            var sample: Int = 1
            while (((Math.max(width, height) / (sample * 2)) >= target)) {
                sample *= 2
            }
            return sample
        }
    }
    private fun d(value: Int): Int = d(value.toFloat())
}
