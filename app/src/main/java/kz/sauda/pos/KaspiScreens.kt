package kz.sauda.pos
import android.app.AlertDialog
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.Callable
import java.util.function.Consumer

class KaspiScreens {
    private lateinit var activity: MainActivity
    private lateinit var payments: KaspiPayments
    private var busy: Boolean = false
    fun routeCheckout(openNormal: Runnable) {
        var token: String = activity.checkoutToken()
        run(convertedLambda@ { CheckoutState(payments.pending(), activity.db.receiptIdForToken(token)) }, convertedLambda@ { state ->
            if ((state.receiptId > 0L)) {
                activity.kaspiReceiptSaved(token)
            } else {
                if ((state.pending != null)) {
                    showPending(state.pending!!)
                } else             {
                    activity.releaseKaspiDraft(token)
                    openNormal.run()
                }
            } }, this::showError)
    }
    fun showSettings() {
        run(convertedLambda@ {         var pending: PosDatabase.KaspiAttempt? = payments.pending()
            try {
                return@convertedLambda Settings(payments.info(), pending, null)
            } catch (e: IOException) {
                var endpoint: String = (if ((pending == null)) "" else pending.endpoint)
                return@convertedLambda Settings(KaspiPayments.Info(endpoint, "", "SaudaPOS", ""), pending, e.message)
            } }, this::renderSettings, this::showError)
    }
    private fun renderSettings(settings: Settings) {
        var fields: LinearLayout = LinearLayout(activity)
        fields.setOrientation(LinearLayout.VERTICAL)
        var padding: Int = Ui.dp(activity, 22)
        fields.setPadding(padding, Ui.dp(activity, 6), padding, Ui.dp(activity, 10))
        if ((settings.error != null)) {
            fields.addView(Ui.text(activity, settings.error!!, 14, Ui.DANGER, false))
        }
        var state: String = (if (settings.info.terminalId.isEmpty()) "Терминал не подключён" else ("Подключён терминал " + settings.info.terminalId))
        fields.addView(Ui.text(activity, state, 15, Ui.INK, true))
        fields.addView(Ui.text(activity, "Откройте на Smart POS настройку доступа для интеграции и подтвердите запрос SaudaPOS.", 14, Ui.MUTED, false))
        var address: EditText = EditText(activity)
        address.setHint("HTTPS-имя, например terminal.kaspipos.kz")
        address.setText(settings.info.endpoint)
        address.setSingleLine(true)
        address.setInputType((InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI))
        fields.addView(address)
        var localIp: EditText = EditText(activity)
        localIp.setHint("Локальный IP, если нет DNS")
        localIp.setText(settings.info.localIp)
        localIp.setSingleLine(true)
        localIp.setInputType((InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI))
        fields.addView(localIp)
        var name: EditText = EditText(activity)
        name.setHint("Имя кассы")
        name.setText(settings.info.name)
        name.setSingleLine(true)
        fields.addView(name)
        var builder: AlertDialog.Builder = AlertDialog.Builder(activity).setTitle("Подключение Kaspi Smart POS").setView(fields).setNegativeButton("Закрыть", null).setPositiveButton("Подключить", null)
        if ((settings.pending != null))     {
            builder.setNeutralButton("Проверить оплату", convertedLambda@ { dialog, which ->
    showPending(settings.pending!!) })
        }
        var dialog: AlertDialog = builder.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(convertedLambda@ { view ->
            var host: String = address.getText().toString()
            var ip: String = localIp.getText().toString()
            var cashierName: String = name.getText().toString()
            dialog.dismiss()
            var waiting: AlertDialog = loading("Подтвердите доступ на Smart POS", "Касса ожидает разрешение на терминале.")
            run(convertedLambda@ { payments.pair(host, ip, cashierName) }, convertedLambda@ { info ->
            waiting.dismiss()
            toast("Smart POS подключён") }, convertedLambda@ { error ->
            waiting.dismiss()
            showError(error) }) })
    }
    fun showPayment(lines: MutableList<PosDatabase.Line>, token: String) {
        var total: Long = PosDatabase.total(lines)
        try {
            KaspiPayments.wholeTenge(total)
        } catch (e: IllegalArgumentException) {
            showError(e)
            return
        }
        run(payments::info, convertedLambda@ { info ->
            if (info.terminalId.isEmpty())         {
                showSettings()
                return@convertedLambda
            }
            AlertDialog.Builder(activity).setTitle("Оплата на Smart POS").setMessage((("Сумма " + Ui.money(total)) + "\nПокупатель сканирует QR на экране терминала.")).setNegativeButton("Назад", null).setPositiveButton("Отправить сумму", convertedLambda@ { dialog, which ->
            if (!token.equals(activity.checkoutToken()))         {
                toast("Заказ изменился. Откройте оплату заново.")
                return@convertedLambda
            }
            track(token, convertedLambda@ { waiting ->
            var active: PosDatabase.KaspiAttempt? = payments.start(token, lines)
            activity.runOnUiThread(convertedLambda@ {         if (waiting.isShowing()) {
                waiting.setMessage("Покупатель может сканировать QR на терминале.")
            } })
            return@convertedLambda payments.waitForResult(active!!) }) }).show() }, this::showError)
    }
    private fun showPending(pending: PosDatabase.KaspiAttempt) {
        var summary: String = (((("Сумма " + Ui.money(pending.total)) + "\nНачало ") + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(pending.createdAt))) + "\n\n")
        var dialog: AlertDialog.Builder = AlertDialog.Builder(activity).setTitle("Незавершённая оплата Kaspi").setNegativeButton("Закрыть", null)
        if (((pending.terminalId == null) || pending.terminalId.isEmpty()))     {
            var operation: String = (if ((pending.processId == null)) "" else (("Операция " + pending.processId) + "\n"))
            dialog.setMessage((((summary + operation)).toString() + "Оплата начата в прежней версии приложения. Сверьте её в истории Smart POS."))
            dialog.setPositiveButton("Сверить вручную", convertedLambda@ { view, action ->
    acknowledgeNoCharge(pending) })
        } else {
            if ((pending.processId != null))         {
                dialog.setMessage(((((summary).toString() + "Операция ") + pending.processId) + "\nЗапросите результат на терминале."))
                dialog.setPositiveButton("Проверить", convertedLambda@ { view, action ->
    track(pending.token, convertedLambda@ { waiting ->
    payments.waitForResult(pending) }) })
                dialog.setNeutralButton("Сверить вручную", convertedLambda@ { view, action ->
    acknowledgeNoCharge(pending) })
            } else         {
                dialog.setMessage(((summary).toString() + "Связь прервалась до получения номера операции. Сверьте сумму и время в истории Smart POS."))
                dialog.setPositiveButton("Сверить вручную", convertedLambda@ { view, action ->
    acknowledgeNoCharge(pending) })
            }
        }
        dialog.show()
    }
    private fun acknowledgeNoCharge(pending: PosDatabase.KaspiAttempt) {
        AlertDialog.Builder(activity).setTitle("Платёж точно отсутствует?").setMessage("Проверьте сумму и время в истории Smart POS. Подтвердите после закрытия QR, если платежа не было или деньги полностью возвращены.").setNegativeButton("Назад", null).setPositiveButton("Подтверждаю", convertedLambda@ { dialog, which ->
    run(convertedLambda@ {         payments.acknowledgeNoCharge(pending.token)
            return@convertedLambda null }, convertedLambda@ { ignored ->
            activity.releaseKaspiDraft(pending.token)
            toast("Ожидание платежа завершено") }, this::showError) }).show()
    }
    private fun track(token: String, action: Track) {
        if (busy)     {
            toast("Smart POS уже обрабатывает запрос")
            return
        }
        activity.protectKaspiDraft(token)
        payments.activeDraftToken = token
        var waiting: AlertDialog = loading("Оплата Kaspi POS", "Ожидаем ответ терминала.")
        run(convertedLambda@ {         try {
                return@convertedLambda action.run(waiting)
            } finally {
                payments.activeDraftToken = null
            } }, convertedLambda@ { answer ->
            waiting.dismiss()
            if ((answer.receiptId > 0L))         {
                activity.kaspiReceiptSaved(token)
                toast((("Чек №" + answer.receiptId) + " сохранён"))
            } else {
                if (answer.declined)             {
                    activity.releaseKaspiDraft(token)
                    toast("Терминал сообщил, что оплата не прошла")
                } else             {
                    toast("Оплата ещё обрабатывается. Проверьте её в разделе Kaspi.")
                }
            } }, convertedLambda@ { failure ->
            waiting.dismiss()
            run(payments::pending, convertedLambda@ { pending ->
            if ((pending == null)) {
                activity.releaseKaspiDraft(token)
            }
            showError(failure) }, convertedLambda@ { ignored ->
    showError(failure) }) })
    }
    private fun loading(title: String, message: String): AlertDialog {
        return AlertDialog.Builder(activity).setTitle(title).setMessage(message).setNegativeButton("Свернуть", null).show()
    }
    private fun showError(error: Exception) {
        var detail: String? = (if ((((error is IOException) || (error is IllegalArgumentException)) || (error is IllegalStateException))) error.message else null)
        AlertDialog.Builder(activity).setTitle("Kaspi POS").setMessage((if (((detail == null) || detail.isEmpty())) "Не удалось выполнить операцию." else detail)).setPositiveButton("Закрыть", null).show()
    }
    private fun toast(message: String) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
    }
    private fun <T> run(action: Callable<T>, success: Consumer<T>, failure: Consumer<Exception>) {
        if (busy)     {
            toast("Smart POS уже обрабатывает запрос")
            return
        }
        busy = true
        payments.worker.execute(convertedLambda@ {         try {
                var result: T = action.call()
                report(convertedLambda@ { success.accept(result) })
            } catch (e: Exception) {
                report(convertedLambda@ { failure.accept(e) })
            } })
    }
    private fun report(action: Runnable) {
        activity.runOnUiThread(convertedLambda@ {         busy = false
            if ((!activity.isFinishing() && !activity.isDestroyed())) {
                action.run()
            } })
    }
    fun interface Track {
        fun run(waiting: AlertDialog): KaspiPayments.Result
    }
    class Settings {
        lateinit var info: KaspiPayments.Info
        var pending: PosDatabase.KaspiAttempt? = null
        var error: String? = null
        constructor(info: KaspiPayments.Info, pending: PosDatabase.KaspiAttempt?, error: String?) {
            this.info = info
            this.pending = pending
            this.error = error
        }
    }
    class CheckoutState {
        var pending: PosDatabase.KaspiAttempt? = null
        var receiptId: Long = 0L
        constructor(pending: PosDatabase.KaspiAttempt?, receiptId: Long) {
            this.pending = pending
            this.receiptId = receiptId
        }
    }
    constructor(activity: MainActivity, payments: KaspiPayments) {
        this.activity = activity
        this.payments = payments
    }
}
