package kz.sauda.pos
import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONException
import org.json.JSONObject

class KaspiPayments {
    val worker: ExecutorService = Executors.newSingleThreadExecutor()
    @Volatile
    var activeDraftToken: String? = null
    private lateinit var preferences: SharedPreferences
    private lateinit var db: PosDatabase
    fun info(): Info {
        var binding: Binding? = storedBinding()
        return (if ((binding == null)) Info("", "", "SaudaPOS", "") else binding.info())
    }
    fun pair(address: String, localIp: String, name: String): Info {
        var endpoint: String = KaspiPosClient.normalizeEndpoint(address)
        var route: String = localIp.trim()
        var clientName: String = name.trim()
        if ((clientName.isEmpty() || (clientName.length > 60)))     {
            throw IllegalArgumentException("Укажите имя кассы длиной от 1 до 60 символов.")
        }
        var pending: PosDatabase.KaspiAttempt? = db.pendingKaspiPayment()
        if (((pending != null) && !pending.endpoint.equals(endpoint)))     {
            throw IllegalStateException("Сначала проверьте незавершённую оплату на прежнем терминале.")
        }
        var client: KaspiPosClient = KaspiPosClient(endpoint, route)
        var tokens: KaspiPosClient.Tokens = client.register(clientName)
        var terminalId: String = client.terminalId(tokens.accessToken)
        if (((pending != null) && !pending.terminalId.equals(terminalId)))     {
            throw IllegalStateException("Незавершённая оплата относится к другому терминалу.")
        }
        var binding: Binding = Binding(endpoint, route, clientName, terminalId, tokens.accessToken, tokens.refreshToken)
        saveBinding(binding)
        return binding.info()
    }
    fun pending(): PosDatabase.KaspiAttempt? {
        return db.pendingKaspiPayment()
    }
    fun start(token: String, lines: MutableList<PosDatabase.Line>): PosDatabase.KaspiAttempt? {
        var amount: Int = wholeTenge(PosDatabase.total(lines))
        var binding: Binding = validatedBinding(requireBinding())
        db.beginKaspiPayment(token, lines, binding.endpoint, binding.terminalId)
        var client: KaspiPosClient = binding.client()
        try {
            var processId: String = client.startPayment(binding.accessToken, amount)
            db.setKaspiProcess(token, processId)
        } catch (failure: KaspiPosClient.ApiException) {
            if (notStarted(failure)) {
                db.clearKaspiPayment(token)
            }
            throw failure
        }
        return db.pendingKaspiPayment()
    }
    fun waitForResult(attempt: PosDatabase.KaspiAttempt): Result {
        val processId = attempt.processId ?: throw IllegalStateException("Проверьте результат в истории Smart POS. Номер операции не получен.")
        var binding: Binding = requireBinding()
        if ((!attempt.endpoint.equals(binding.endpoint) || !attempt.terminalId.equals(binding.terminalId)))     {
            throw IllegalStateException("Для проверки оплаты подключите прежний терминал.")
        }
        var active: Binding = validatedBinding(binding)
        var client: KaspiPosClient = active.client()
        var deadline: Long = (System.nanoTime() + TimeUnit.MINUTES.toNanos(4))
        while ((System.nanoTime() < deadline))     {
            var answer: KaspiPosClient.PaymentStatus
            try {
                answer = client.status(active.accessToken, active.terminalId, processId)
            } catch (e: KaspiPosClient.ApiException) {
                if (!isAuthError(e)) {
                    throw e
                }
                active = validatedBinding(refresh(active))
                answer = client.status(active.accessToken, active.terminalId, processId)
            }
            if ("unknown".equals(answer.status))         {
                if (((deadline - System.nanoTime()) < TimeUnit.SECONDS.toNanos(10))) {
                    break
                }
                pause(10_000)
                try {
                    answer = client.actualize(active.accessToken, processId)
                } catch (e: KaspiPosClient.ApiException) {
                    if ((e.statusCode != 103)) {
                        throw e
                    }
                    pause(1_000)
                    continue
                }
            }
            if ("success".equals(answer.status))         {
                var id: Long = db.completeKaspiPayment(attempt.token, answer.processId, answer.terminalId, answer.method, answer.transactionId, answer.paidMinor)
                return Result(id, false)
            }
            if ("fail".equals(answer.status))         {
                db.clearKaspiPayment(attempt.token)
                return Result(0, true)
            }
            pause(1_000)
        }
        return Result(0, false)
    }
    fun acknowledgeNoCharge(token: String) {
        var attempt: PosDatabase.KaspiAttempt? = db.pendingKaspiPayment()
        if (((attempt == null) || !token.equals(attempt.token)))     {
            throw IllegalStateException("Эта оплата уже обработана.")
        }
        db.clearKaspiPayment(token)
    }
    private fun requireBinding(): Binding {
        var binding: Binding? = storedBinding()
        if ((binding == null)) {
            throw IllegalStateException("Сначала подключите терминал: «Настройки → Kaspi Smart POS».")
        }
        return binding
    }
    private fun validatedBinding(initial: Binding): Binding {
        var binding: Binding = initial
        var client: KaspiPosClient = binding.client()
        var terminalId: String
        try {
            terminalId = client.terminalId(binding.accessToken)
        } catch (e: KaspiPosClient.ApiException) {
            if (!isAuthError(e)) {
                throw e
            }
            binding = refresh(binding)
            terminalId = client.terminalId(binding.accessToken)
        }
        if (!binding.terminalId.equals(terminalId))     {
            throw IllegalStateException("По этому адресу ответил другой Smart POS. Проверьте подключение.")
        }
        return binding
    }
    private fun refresh(binding: Binding): Binding {
        var tokens: KaspiPosClient.Tokens = binding.client().refresh(binding.name, binding.refreshToken)
        var updated: Binding = Binding(binding.endpoint, binding.localIp, binding.name, binding.terminalId, tokens.accessToken, tokens.refreshToken)
        saveBinding(updated)
        return updated
    }
    private fun storedBinding(): Binding? {
        var encrypted: String? = preferences.getString(CONNECTION, null)
        if ((encrypted == null)) {
            return null
        }
        try {
            var cipher: Cipher = Cipher.getInstance("AES/GCM/NoPadding")
            var iv: String? = preferences.getString(IV, "")
            cipher.`init`(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            var plain: ByteArray = cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP))
            var `data`: JSONObject = JSONObject(String(plain, StandardCharsets.UTF_8))
            return Binding(`data`.getString("endpoint"), `data`.optString("localIp", ""), `data`.getString("name"), `data`.getString("terminalId"), `data`.getString("accessToken"), `data`.getString("refreshToken"))
        } catch (e: Exception) {
            throw IOException("Не удалось прочитать подключение. Подключите терминал заново.")
        }
    }
    private fun saveBinding(binding: Binding) {
        try {
            var `data`: JSONObject = JSONObject().put("endpoint", binding.endpoint).put("localIp", binding.localIp).put("name", binding.name).put("terminalId", binding.terminalId).put("accessToken", binding.accessToken).put("refreshToken", binding.refreshToken)
            var cipher: Cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.`init`(Cipher.ENCRYPT_MODE, key(true))
            var encrypted: ByteArray = cipher.doFinal(`data`.toString().toByteArray(StandardCharsets.UTF_8))
            var saved: Boolean = preferences.edit().putString(CONNECTION, Base64.encodeToString(encrypted, Base64.NO_WRAP)).putString(IV, Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP)).commit()
            if (!saved) {
                throw IOException("Не удалось сохранить подключение Smart POS на планшете.")
            }
        } catch (e: Exception) {
            throw IOException("Не удалось защитить данные подключения на планшете.")
        }
    }
    private fun key(create: Boolean): SecretKey {
        var store: KeyStore = KeyStore.getInstance("AndroidKeyStore")
        store.load(null)
        var entry: KeyStore.Entry = store.getEntry(KEY_ALIAS, null)
        if ((entry is KeyStore.SecretKeyEntry)) {
            return (entry as KeyStore.SecretKeyEntry).getSecretKey()
        }
        if (!create) {
            throw GeneralSecurityException("Missing key for Smart POS settings")
        }
        var generator: KeyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.`init`(KeyGenParameterSpec.Builder(KEY_ALIAS, (KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return generator.generateKey()
    }
    class Info {
        lateinit var endpoint: String
        lateinit var localIp: String
        lateinit var name: String
        lateinit var terminalId: String
        constructor(endpoint: String, localIp: String, name: String, terminalId: String) {
            this.endpoint = endpoint
            this.localIp = localIp
            this.name = name
            this.terminalId = terminalId
        }
    }
    class Result {
        var receiptId: Long = 0L
        var declined: Boolean = false
        constructor(receiptId: Long, declined: Boolean) {
            this.receiptId = receiptId
            this.declined = declined
        }
    }
    class Binding {
        lateinit var endpoint: String
        lateinit var localIp: String
        lateinit var name: String
        lateinit var terminalId: String
        lateinit var accessToken: String
        lateinit var refreshToken: String
        fun info(): Info {
            return Info(endpoint, localIp, name, terminalId)
        }
        fun client(): KaspiPosClient {
            return KaspiPosClient(endpoint, localIp)
        }
        constructor(endpoint: String, localIp: String, name: String, terminalId: String, accessToken: String, refreshToken: String) {
            this.endpoint = endpoint
            this.localIp = localIp
            this.name = name
            this.terminalId = terminalId
            this.accessToken = accessToken
            this.refreshToken = refreshToken
        }
    }
    constructor(context: Context, db: PosDatabase) {
        preferences = context.getSharedPreferences("kaspi_pos", Context.MODE_PRIVATE)
        this.db = db
    }
    companion object {
        private const val KEY_ALIAS: String = "sauda_kaspi_connection"
        private const val CONNECTION: String = "connection"
        private const val IV: String = "connection_iv"
        fun wholeTenge(minor: Long): Int {
            if ((((minor <= 0L) || ((minor % 100) != 0L)) || ((minor / 100) > Integer.MAX_VALUE)))     {
                throw IllegalArgumentException("Для Smart POS нужна положительная сумма в целых тенге.")
            }
            return (minor / 100).toInt()
        }
        private fun isAuthError(error: KaspiPosClient.ApiException): Boolean {
            return ((error.httpStatus == 401) || (error.httpStatus == 403))
        }
        private fun notStarted(error: KaspiPosClient.ApiException): Boolean {
            return (isAuthError(error) || ((error.httpStatus < 500) && ((error.statusCode == 106) || (error.statusCode == 107))))
        }
        private fun pause(milliseconds: Long) {
            try {
                Thread.sleep(milliseconds)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Опрос терминала остановлен. Проверьте результат в «Настройки → Kaspi Smart POS».")
            }
        }
    }
}
