package kz.sauda.pos
import android.net.Uri
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.URI
import java.net.URISyntaxException
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import org.json.JSONException
import org.json.JSONObject

class KaspiPosClient {
    private lateinit var endpoint: URI
    private var localIp: ByteArray? = null
    fun register(name: String): Tokens {
        return tokens(request(("/v2/register?name=" + Uri.encode(name)), null, null, PAIR_TIMEOUT))
    }
    fun refresh(name: String, refreshToken: String): Tokens {
        return tokens(request(((("/v2/revoke?name=" + Uri.encode(name)) + "&refreshToken=") + Uri.encode(refreshToken)), null, null, CALL_TIMEOUT))
    }
    fun terminalId(accessToken: String): String {
        return required(request("/v2/deviceinfo", accessToken, null, CALL_TIMEOUT), "terminalId")
    }
    fun startPayment(accessToken: String, wholeTenge: Int): String {
        if ((wholeTenge <= 0)) {
            throw IllegalArgumentException("Сумма Smart POS должна быть больше нуля.")
        }
        var answer: JSONObject = request(("/v2/payment?amount=" + wholeTenge), accessToken, null, CALL_TIMEOUT)
        return required(answer, "processId")
    }
    fun status(accessToken: String, terminalId: String, processId: String): PaymentStatus {
        return paymentStatus(request(("/v2/status?processId=" + Uri.encode(processId)), accessToken, terminalId, CALL_TIMEOUT), processId)
    }
    fun actualize(accessToken: String, processId: String): PaymentStatus {
        return paymentStatus(request(("/v2/actualize?processId=" + Uri.encode(processId)), accessToken, null, CALL_TIMEOUT), processId)
    }
    private fun request(path: String, accessToken: String?, terminalId: String?, timeout: Int): JSONObject {
        var host: String = endpoint.getHost()
        if (host.startsWith("[")) {
            host = host.substring(1, (host.length - 1))
        }
        var port: Int = endpoint.getPort()
        Socket(Proxy.NO_PROXY).use { tcp ->
            try {
            var address: InetSocketAddress = (if ((localIp == null)) InetSocketAddress(host, port) else InetSocketAddress(InetAddress.getByAddress(localIp), port))
            tcp.connect(address, CALL_TIMEOUT)
            var factory: SSLSocketFactory = (SSLSocketFactory.getDefault() as SSLSocketFactory)
            (factory.createSocket(tcp, host, port, true) as SSLSocket).use { socket ->
                            socket.setSoTimeout(timeout)
                var parameters: SSLParameters = socket.getSSLParameters()
                parameters.setEndpointIdentificationAlgorithm("HTTPS")
                socket.setSSLParameters(parameters)
                socket.startHandshake()
                var headers: StringBuilder = StringBuilder("GET ").append(path).append(" HTTP/1.1\r\nHost: ").append(endpoint.getRawAuthority()).append("\r\nAccept: application/json\r\nConnection: close\r\n")
                appendHeader(headers, "accesstoken", accessToken)
                appendHeader(headers, "terminalId", terminalId)
                socket.getOutputStream().write(headers.append("\r\n").toString().toByteArray(StandardCharsets.US_ASCII))
                socket.getOutputStream().flush()
                return response(BufferedInputStream(socket.getInputStream()))
            }
        } catch (e: ApiException) {
            throw e
        } catch (e: SSLHandshakeException) {
            throw IOException("Не удалось проверить сертификат Smart POS. Проверьте HTTPS-имя терминала.")
        } catch (e: IOException) {
            throw IOException("Не удалось получить ответ Smart POS. Проверьте сеть и терминал.")
        }
        }
    }
    class Tokens {
        lateinit var accessToken: String
        lateinit var refreshToken: String
        constructor(accessToken: String, refreshToken: String) {
            this.accessToken = accessToken
            this.refreshToken = refreshToken
        }
    }
    class PaymentStatus {
        lateinit var status: String
        lateinit var processId: String
        lateinit var terminalId: String
        lateinit var method: String
        lateinit var transactionId: String
        var paidMinor: Long = 0L
        constructor(status: String, processId: String, terminalId: String, method: String, transactionId: String, paidMinor: Long) {
            this.status = status
            this.processId = processId
            this.terminalId = terminalId
            this.method = method
            this.transactionId = transactionId
            this.paidMinor = paidMinor
        }
    }
    class ApiException : IOException {
        var httpStatus: Int = 0
        var statusCode: Int = 0
        constructor(httpStatus: Int, statusCode: Int) : super(explain(httpStatus, statusCode)) {
            this.httpStatus = httpStatus
            this.statusCode = statusCode
        }
        companion object {
            fun explain(httpStatus: Int, statusCode: Int): String {
                when (statusCode) {
                    101 -> {
                        return "Терминал больше не хранит статус этой операции. Сверьте его историю."
                    }
                    106 -> {
                        return "Smart POS заблокировал запуск оплаты. Проверьте настройки точки с Kaspi Pay."
                    }
                    107 -> {
                        return "На Smart POS уже есть незавершённая операция."
                    }
                    else -> {
                        if (((httpStatus == 401) || (httpStatus == 403))) {
                            return "Smart POS отклонил доступ кассы. Проверьте подключение."
                        }
                        return (("Smart POS отклонил запрос. Код " + (if ((statusCode < 0)) httpStatus else statusCode)) + ".")
                    }
                }
            }
        }
    }
    constructor(endpoint: String, localIp: String) {
        this.endpoint = URI.create(normalizeEndpoint(endpoint))
        this.localIp = localIpv4(localIp)
    }
    companion object {
        private const val MAX_BODY_BYTES: Int = 65_536
        private const val MAX_HEADER_LINE: Int = 4096
        private const val CALL_TIMEOUT: Int = 8000
        private const val PAIR_TIMEOUT: Int = 90_000
        private fun localIpv4(input: String): ByteArray? {
            if (input.isEmpty()) {
                return null
            }
            if (!input.matches(Regex("[0-9]{1,3}(?:\\.[0-9]{1,3}){3}"))) {
                throw invalidIpv4()
            }
            var parts: Array<String> = input.split(Regex("\\.")).toTypedArray()
            var octets: ByteArray = ByteArray(4)
                var index: Int = 0
            while ((index < parts.length)) {
                var value: Int = Integer.parseInt(parts[index])
                if ((value > 255)) {
                    throw invalidIpv4()
                }
                octets[index] = value.toByte()
                index++
            }
            return octets
        }
        private fun invalidIpv4(): IllegalArgumentException {
            return IllegalArgumentException("Укажите IPv4-адрес Smart POS, например 192.168.1.25.")
        }
        fun normalizeEndpoint(input: String?): String {
            var text: String = (if ((input == null)) "" else input.trim())
            try {
                var uri: URI = URI((if (text.contains("://")) text else ("https://" + text)))
                var port: Int = (if ((uri.getPort() == -1)) 8080 else uri.getPort())
                if ((((((((!"https".equals(uri.getScheme(), ignoreCase = true) || (uri.getHost() == null)) || (uri.getRawUserInfo() != null)) || (uri.getRawQuery() != null)) || (uri.getRawFragment() != null)) || (!uri.getRawPath().isEmpty() && !"/".equals(uri.getRawPath()))) || (port < 1)) || (port > 65535)))         {
                    throw URISyntaxException("", "Invalid terminal location")
                }
                return URI("https", null, uri.getHost().lowercase(Locale.ROOT), port, null, null, null).toASCIIString()
            } catch (e: URISyntaxException) {
                throw IllegalArgumentException("Укажите имя Smart POS для HTTPS. Например, имя терминала с портом 8080.")
            }
        }
        private fun appendHeader(request: StringBuilder, name: String, value: String?) {
            if ((value == null)) {
                return
            }
            if ((value.isEmpty() || !value.matches(Regex("[!-~]{1,512}")))) {
                throw invalidResponse()
            }
            request.append(name).append(": ").append(value).append("\r\n")
        }
        private fun response(`in`: InputStream): JSONObject {
            var status: Array<String> = line(`in`).split(Regex(" "), limit = 3).toTypedArray()
            if ((((status.length < 2) || !status[0].startsWith("HTTP/1.")) || !status[1].matches(Regex("[1-5][0-9]{2}"))))     {
                throw invalidResponse()
            }
            var httpStatus: Int = Integer.parseInt(status[1])
            var length: Int = -1
            var chunked: Boolean = false
                var index: Int = 0
            while (true) {
                var header: String = line(`in`)
                if (header.isEmpty()) {
                    break
                }
                var separator: Int = header.indexOf(':')
                if (((index >= 48) || (separator <= 0))) {
                    throw invalidResponse()
                }
                var name: String = header.substring(0, separator).trim()
                var value: String = header.substring((separator + 1)).trim()
                if ("content-length".equals(name, ignoreCase = true)) {
                    length = bodyLength(value, 10)
                }
                if ("transfer-encoding".equals(name, ignoreCase = true))         {
                    if (!"chunked".equals(value, ignoreCase = true)) {
                        throw invalidResponse()
                    }
                    chunked = true
                }
                index++
            }
            if (((httpStatus == 401) || (httpStatus == 403))) {
                throw ApiException(httpStatus, -1)
            }
            var body: ByteArrayOutputStream = ByteArrayOutputStream()
            if (chunked)     {
                while (true)         {
                    var size: Int = bodyLength(line(`in`).split(Regex(";"), limit = 2)[0].trim(), 16)
                    if ((size == 0)) {
                        break
                    }
                    read(`in`, body, size)
                    if (!line(`in`).isEmpty()) {
                        throw invalidResponse()
                    }
                }
            } else     {
                read(`in`, body, length)
            }
            try {
                var root: JSONObject = JSONObject(String(body.toByteArray(), StandardCharsets.UTF_8))
                var code: Int = root.optInt("statusCode", -1)
                if (((httpStatus != 200) || (code != 0))) {
                    throw ApiException(httpStatus, code)
                }
                return root.getJSONObject("data")
            } catch (e: JSONException) {
                if ((httpStatus != 200)) {
                    throw ApiException(httpStatus, -1)
                }
                throw invalidResponse()
            }
        }
        private fun bodyLength(text: String, radix: Int): Int {
            try {
                var size: Int = Integer.parseInt(text, radix)
                if (((size < 0) || (size > MAX_BODY_BYTES))) {
                    throw invalidResponse()
                }
                return size
            } catch (e: NumberFormatException) {
                throw invalidResponse()
            }
        }
        private fun line(input: InputStream): String {
            var `out`: ByteArrayOutputStream = ByteArrayOutputStream()
            while ((`out`.size() < MAX_HEADER_LINE))     {
                var value: Int = input.read()
                if ((value < 0)) {
                    throw invalidResponse()
                }
                if ((value == '\r'.code))         {
                    if ((input.read() != '\n'.code)) {
                        throw invalidResponse()
                    }
                    return String(`out`.toByteArray(), StandardCharsets.ISO_8859_1)
                }
                `out`.write(value)
            }
            throw invalidResponse()
        }
        private fun read(input: InputStream, `out`: ByteArrayOutputStream, length: Int) {
            var buffer: ByteArray = ByteArray(4096)
            var remaining: Int = length
            while ((remaining != 0))     {
                var count: Int = input.read(buffer, 0, (if ((remaining < 0)) buffer.length else Math.min(buffer.length, remaining)))
                if ((count == -1))         {
                    if ((remaining < 0)) {
                        return
                    }
                    throw invalidResponse()
                }
                if (((`out`.size() + count) > MAX_BODY_BYTES)) {
                    throw invalidResponse()
                }
                `out`.write(buffer, 0, count)
                if ((remaining > 0)) {
                    remaining -= count
                }
            }
        }
        private fun tokens(`data`: JSONObject): Tokens {
            return Tokens(required(`data`, "accessToken"), required(`data`, "refreshToken"))
        }
        private fun paymentStatus(`data`: JSONObject, expectedId: String): PaymentStatus {
            var id: String = required(`data`, "processId")
            if (!expectedId.equals(id)) {
                throw invalidResponse()
            }
            var state: String = required(`data`, "status")
            when (state) {
                "wait", "unknown", "fail" -> {
                    return PaymentStatus(state, id, "", "", "", 0)
                }
                "success" -> {
                    var cheque: JSONObject? = `data`.optJSONObject("chequeInfo")
                    if (((cheque == null) || !"payment".equals(cheque.optString("type")))) {
                        throw invalidResponse()
                    }
                    var method: String = required(cheque, "method")
                    if (((!"qr".equals(method) && !"card".equals(method)) && !"alaqan".equals(method))) {
                        throw invalidResponse()
                    }
                    var reference: String = required(cheque, (if ("card".equals(method)) "rrn" else "orderNumber"))
                    return PaymentStatus(state, id, required(cheque, "terminalId"), method, reference, amountMinor(required(cheque, "amount")))
                }
                else -> {
                    throw invalidResponse()
                }
            }
        }
        private fun amountMinor(raw: String): Long {
            var amount: String = raw.trim().replaceFirst(Regex("(?iu)\\s*(?:₸|т|t|тенге|KZT)$"), "").replace(Regex("[ \\u00a0\\u202f]"), "")
            if (!amount.matches(Regex("[0-9]{1,10}(?:[.,]00)?"))) {
                throw invalidResponse()
            }
            var tenge: Long = amount.replaceFirst(Regex("[.,]00$"), "").toLong()
            if (((tenge <= 0L) || (tenge > Integer.MAX_VALUE))) {
                throw invalidResponse()
            }
            return (tenge * 100)
        }
        private fun required(`object`: JSONObject, `field`: String): String {
            var value: String = `object`.optString(`field`, "").trim()
            if ((value.isEmpty() || (value.length > 512))) {
                throw invalidResponse()
            }
            return value
        }
        private fun invalidResponse(): IOException {
            return IOException("Получен неожиданный ответ Smart POS. Проверьте результат на терминале.")
        }
    }
}
