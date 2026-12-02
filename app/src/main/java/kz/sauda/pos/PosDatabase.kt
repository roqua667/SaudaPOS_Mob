package kz.sauda.pos
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.ArrayList
import java.util.Collections

class PosDatabase : SQLiteOpenHelper {
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE app_meta (name TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)")
        db.execSQL((((("CREATE TABLE categories (" + "id INTEGER PRIMARY KEY AUTOINCREMENT, ") + "name TEXT NOT NULL CHECK(length(name) BETWEEN 1 AND ") + MAX_NAME_LENGTH) + "))"))
        db.execSQL(((((((((((("CREATE TABLE products (" + "id INTEGER PRIMARY KEY AUTOINCREMENT, ") + "category_id INTEGER REFERENCES categories(id) ON DELETE SET NULL, ") + "name TEXT NOT NULL CHECK(length(name) BETWEEN 1 AND ") + MAX_NAME_LENGTH) + "), ") + "price INTEGER NOT NULL CHECK(price BETWEEN 0 AND ") + MAX_PRICE) + "), ") + "photo TEXT NOT NULL DEFAULT '', ") + "archived INTEGER NOT NULL DEFAULT 0 CHECK(archived IN (0, 1)), ") + "CHECK(archived = 1 OR category_id IS NOT NULL))"))
        db.execSQL("CREATE INDEX products_category ON products(category_id, archived)")
        db.execSQL("CREATE INDEX products_active ON products(id) WHERE archived = 0")
        db.execSQL((((((((("CREATE TABLE receipts (" + "id INTEGER PRIMARY KEY AUTOINCREMENT, token TEXT NOT NULL UNIQUE, ") + "created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, ") + "total INTEGER NOT NULL CHECK(total >= 0), tendered INTEGER NOT NULL, ") + "method TEXT NOT NULL CHECK(method IN ('CASH', 'CARD')), ") + "canceled INTEGER NOT NULL DEFAULT 0 CHECK(canceled IN (0, 1)), ") + "version INTEGER NOT NULL DEFAULT 1 CHECK(version >= 1), ") + "CHECK((method = 'CARD' AND tendered = total) OR ") + "(method = 'CASH' AND tendered >= total)))"))
        db.execSQL(((("CREATE TABLE receipt_lines (" + "receipt_id INTEGER NOT NULL REFERENCES receipts(id) ON DELETE CASCADE, ") + lineColumns()) + "PRIMARY KEY(receipt_id, position))"))
        createKaspiTables(db)
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if ((newVersion == 3))     {
            if ((oldVersion == 1))         {
                createKaspiTables(db)
                return
            }
            if ((oldVersion == 2))         {
                if (!kaspiAttemptHasTerminalId(db))             {
                    db.execSQL("ALTER TABLE kaspi_attempt ADD COLUMN terminal_id TEXT NOT NULL DEFAULT ''")
                }
                return
            }
        }
        throw IllegalStateException((((("Обновление базы данных с версии " + oldVersion) + " до версии ") + newVersion) + " не предусмотрено."))
    }
    fun seedIfEmpty() {
        var db: SQLiteDatabase = getWritableDatabase()
        db.beginTransactionNonExclusive()
        try {
            if (!hasRow(db, "SELECT 1 FROM app_meta WHERE name = 'demo_seeded'", null))         {
                if (!hasRow(db, "SELECT 1 FROM categories LIMIT 1", null))             {
                    var bakery: Long = insertCategory(db, "Выпечка")
                    var drinks: Long = insertCategory(db, "Напитки")
                    var desserts: Long = insertCategory(db, "Десерты")
                    db.insertOrThrow("products", null, productValues(bakery, "Панини с курицей", 165_000L, "demo_panini"))
                    db.insertOrThrow("products", null, productValues(bakery, "Круассан", 85_000L, "demo_croissant"))
                    db.insertOrThrow("products", null, productValues(bakery, "Булочка с корицей", 95_000L, "demo_bun"))
                    db.insertOrThrow("products", null, productValues(drinks, "Капучино", 99_000L, "demo_cappuccino"))
                    db.insertOrThrow("products", null, productValues(drinks, "Лимонад", 105_000L, "demo_lemonade"))
                    db.insertOrThrow("products", null, productValues(desserts, "Чизкейк", 145_000L, "demo_cheesecake"))
                    db.insertOrThrow("products", null, productValues(desserts, "Шоколадный брауни", 119_000L, "demo_brownie"))
                }
                var marker: ContentValues = ContentValues()
                marker.put("name", "demo_seeded")
                marker.put("value", "1")
                db.insertOrThrow("app_meta", null, marker)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
    fun categories(): MutableList<Category> {
        var result: MutableList<Category> = ArrayList()
        getReadableDatabase().rawQuery("SELECT id, name FROM categories ORDER BY id", null).use { cursor ->
                    while (cursor.moveToNext())         {
                result.add(Category(cursor.getLong(0), cursor.getString(1)))
            }
        }
        return result
    }
    fun products(): MutableList<Product> {
        var result: MutableList<Product> = ArrayList()
        getReadableDatabase().rawQuery("SELECT id, category_id, name, price, photo FROM products WHERE archived = 0 ORDER BY id", null).use { cursor ->
                    while (cursor.moveToNext())         {
                result.add(Product(cursor.getLong(0), cursor.getLong(1), cursor.getString(2), cursor.getLong(3), cursor.getString(4)))
            }
        }
        return result
    }
    fun saveCategory(id: Long, name: String): Long {
        var validName: String = validName(name, "категории")
        var db: SQLiteDatabase = getWritableDatabase()
        if ((id == 0L))     {
            return insertCategory(db, validName)
        }
        var values: ContentValues = ContentValues()
        values.put("name", validName)
        if ((db.update("categories", values, "id = ?", idArg(id)) == 0))     {
            throw IllegalArgumentException("Категория уже удалена.")
        }
        return id
    }
    fun deleteCategory(id: Long) {
        var db: SQLiteDatabase = getWritableDatabase()
        var args: Array<String> = idArg(id)
        db.beginTransactionNonExclusive()
        try {
            if (hasRow(db, "SELECT 1 FROM products WHERE category_id = ? AND archived = 0 LIMIT 1", args))         {
                throw IllegalArgumentException("Сначала перенесите или удалите товары из категории.")
            }
            db.delete("categories", "id = ?", args)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
    fun saveProduct(id: Long, categoryId: Long, name: String, price: Long, photo: String?): Long {
        var validName: String = validName(name, "товара")
        validatePrice(price)
        var values: ContentValues = productValues(categoryId, validName, price, photo)
        var db: SQLiteDatabase = getWritableDatabase()
        db.beginTransactionNonExclusive()
        try {
            if (!hasRow(db, "SELECT 1 FROM categories WHERE id = ?", idArg(categoryId)))         {
                throw IllegalArgumentException("Выберите существующую категорию.")
            }
            var savedId: Long = id
            if ((id == 0L))         {
                savedId = db.insertOrThrow("products", null, values)
            } else {
                if ((db.update("products", values, "id = ? AND archived = 0", idArg(id)) == 0))             {
                    throw IllegalArgumentException("Товар уже удалён.")
                }
            }
            db.setTransactionSuccessful()
            return savedId
        } finally {
            db.endTransaction()
        }
    }
    fun archiveProduct(id: Long) {
        var values: ContentValues = ContentValues()
        values.put("archived", 1)
        values.put("photo", "")
        getWritableDatabase().update("products", values, "id = ? AND archived = 0", idArg(id))
    }
    fun receipts(beforeId: Long, limit: Int): MutableList<Receipt> {
        if (((beforeId < 0L) || (limit <= 0)))     {
            throw IllegalArgumentException("Недопустимые параметры списка чеков.")
        }
        var filter: String = (if ((beforeId == 0L)) "" else " WHERE r.id < ?")
        var args: Array<String> = (if ((beforeId == 0L)) arrayOf(limit.toString()) else arrayOf(beforeId.toString(), limit.toString()))
        var result: MutableList<Receipt> = ArrayList()
        getReadableDatabase().rawQuery((((("SELECT " + RECEIPT_COLUMNS) + RECEIPTS_WITH_KASPI) + filter) + " ORDER BY r.id DESC LIMIT ?"), args).use { cursor ->
                    while (cursor.moveToNext())         {
                result.add(readReceipt(cursor, mutableListOf()))
            }
        }
        return result
    }
    fun receipt(id: Long): Receipt {
        getReadableDatabase().rawQuery((((("SELECT " + RECEIPT_COLUMNS) + ", l.product_id, l.name, l.price, l.quantity") + RECEIPTS_WITH_KASPI) + " JOIN receipt_lines l ON l.receipt_id = r.id WHERE r.id = ? ORDER BY l.position"), idArg(id)).use { cursor ->
                    if (!cursor.moveToFirst())         {
                throw IllegalArgumentException("Чек не найден.")
            }
            var lines: MutableList<Line> = readLines(cursor, 10)
            cursor.moveToFirst()
            return readReceipt(cursor, lines)
        }
    }
    fun receiptIdForToken(token: String?): Long {
        return (if (((token == null) || token.isEmpty())) 0 else findReceiptId(getReadableDatabase(), token))
    }
    fun createReceipt(token: String, lines: MutableList<Line>, method: String, tendered: Long): Long {
        validateToken(token)
        var db: SQLiteDatabase = getWritableDatabase()
        db.beginTransactionNonExclusive()
        try {
            if (hasRow(db, "SELECT 1 FROM kaspi_attempt WHERE token = ?", arrayOf(token)))         {
                throw IllegalArgumentException("Сначала завершите проверку оплаты Kaspi POS.")
            }
            var existingId: Long = findReceiptId(db, token)
            if ((existingId != 0L))         {
                db.setTransactionSuccessful()
                return existingId
            }
            var snapshot: MutableList<Line> = validatedSnapshot(lines)
            var id: Long = insertReceipt(db, token, snapshot, method, tendered)
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }
    fun pendingKaspiPayment(): KaspiAttempt? {
        return readKaspiAttempt(getReadableDatabase())
    }
    fun beginKaspiPayment(token: String, lines: MutableList<Line>, endpoint: String, terminalId: String): KaspiAttempt {
        validateToken(token)
        var address: String = requiredText(endpoint, 2048, "Не указан адрес терминала Kaspi POS.")
        var terminal: String = requiredText(terminalId, 256, "Не указан номер терминала Kaspi POS.")
        var snapshot: MutableList<Line> = validatedSnapshot(lines)
        var total: Long = total(snapshot)
        if ((((total < 100L) || (total > MAX_KASPI_TOTAL)) || ((total % 100) != 0L)))     {
            throw IllegalArgumentException("Для Kaspi POS сумма должна быть от 1 до 2 147 483 647 целых тенге.")
        }
        var db: SQLiteDatabase = getWritableDatabase()
        db.beginTransactionNonExclusive()
        try {
            if (hasRow(db, "SELECT 1 FROM kaspi_attempt", null))         {
                throw IllegalArgumentException("Сначала завершите проверку предыдущей оплаты Kaspi POS.")
            }
            if ((findReceiptId(db, token) != 0L))         {
                throw IllegalArgumentException("Этот заказ уже оплачен.")
            }
            var now: Long = System.currentTimeMillis()
            var values: ContentValues = ContentValues()
            values.put("slot", KASPI_SLOT)
            values.put("token", token)
            values.put("endpoint", address)
            values.put("terminal_id", terminal)
            values.put("total", total)
            values.put("created_at", now)
            db.insertOrThrow("kaspi_attempt", null, values)
            writeLines(db, "kaspi_attempt_lines", "attempt_slot", (KASPI_SLOT).toLong(), snapshot)
            db.setTransactionSuccessful()
            return KaspiAttempt(token, address, terminal, null, Collections.unmodifiableList(snapshot), total, now)
        } finally {
            db.endTransaction()
        }
    }
    fun setKaspiProcess(token: String, processId: String) {
        validateToken(token)
        var process: String = requiredText(processId, 256, "Некорректный номер процесса Kaspi POS.")
        var values: ContentValues = ContentValues()
        values.put("process_id", process)
        var updated: Int = getWritableDatabase().update("kaspi_attempt", values, "token = ? AND (process_id IS NULL OR process_id = ?)", arrayOf(token, process))
        if ((updated == 0)) {
            throw IllegalArgumentException("Попытка или номер процесса Kaspi POS изменились.")
        }
    }
    fun clearKaspiPayment(token: String) {
        validateToken(token)
        getWritableDatabase().delete("kaspi_attempt", "token = ?", arrayOf(token))
    }
    fun completeKaspiPayment(token: String, processId: String, terminalId: String, method: String, transactionId: String, paidMinor: Long): Long {
        validateToken(token)
        var process: String = requiredText(processId, 256, "Некорректный номер процесса Kaspi POS.")
        var terminal: String = requiredText(terminalId, 256, "В ответе Kaspi POS отсутствует номер терминала.")
        var paymentMethod: String = requiredText(method, 256, "В ответе Kaspi POS отсутствует способ оплаты.")
        var reference: String = requiredText(transactionId, 256, "В ответе Kaspi POS отсутствует номер операции.")
        var db: SQLiteDatabase = getWritableDatabase()
        db.beginTransactionNonExclusive()
        try {
            var existingId: Long = matchingKaspiReceipt(db, token, process, terminal, paymentMethod, reference, paidMinor)
            if ((existingId != 0L))         {
                db.setTransactionSuccessful()
                return existingId
            }
            var attempt: KaspiAttempt? = readKaspiAttempt(db)
            if (((((attempt == null) || !token.equals(attempt.token)) || !process.equals(attempt.processId)) || !terminal.equals(attempt.terminalId)))         {
                throw IllegalArgumentException("Оплата не соответствует ожидающей операции Kaspi POS.")
            }
            if ((paidMinor != attempt.total))         {
                throw IllegalArgumentException("Сумма операции Kaspi POS отличается от суммы заказа.")
            }
            if (hasRow(db, "SELECT 1 FROM kaspi_receipts WHERE terminal_id = ? AND method = ? AND transaction_id = ?", arrayOf(terminal, paymentMethod, reference)))         {
                throw IllegalArgumentException("Операция Kaspi POS уже привязана к другому чеку.")
            }
            var id: Long = insertReceipt(db, token, attempt.lines, CARD, paidMinor)
            var values: ContentValues = ContentValues()
            values.put("receipt_id", id)
            values.put("process_id", process)
            values.put("terminal_id", terminal)
            values.put("method", paymentMethod)
            values.put("transaction_id", reference)
            db.insertOrThrow("kaspi_receipts", null, values)
            db.delete("kaspi_attempt", "token = ?", arrayOf(token))
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }
    fun updateReceipt(id: Long, expectedVersion: Int, lines: MutableList<Line>, method: String, tendered: Long) {
        var snapshot: MutableList<Line> = validatedSnapshot(lines)
        var db: SQLiteDatabase = getWritableDatabase()
        db.beginTransactionNonExclusive()
        try {
            var updatedAt: Long = nextUpdatedAt(db, id, expectedVersion)
            var values: ContentValues = receiptValues(snapshot, method, tendered, updatedAt)
            values.put("version", (expectedVersion + 1))
            db.update("receipts", values, "id = ?", idArg(id))
            db.delete("receipt_lines", "receipt_id = ?", idArg(id))
            writeLines(db, "receipt_lines", "receipt_id", (id).toLong(), snapshot)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
    fun cancelReceipt(id: Long, expectedVersion: Int) {
        var db: SQLiteDatabase = getWritableDatabase()
        db.beginTransactionNonExclusive()
        try {
            var updatedAt: Long = nextUpdatedAt(db, id, expectedVersion)
            var values: ContentValues = ContentValues()
            values.put("canceled", 1)
            values.put("updated_at", updatedAt)
            values.put("version", (expectedVersion + 1))
            db.update("receipts", values, "id = ?", idArg(id))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
    class Category {
        var id: Long = 0L
        lateinit var name: String
        constructor(id: Long, name: String) {
            this.id = id
            this.name = name
        }
    }
    class Product {
        var id: Long = 0L
        var categoryId: Long = 0L
        lateinit var name: String
        var price: Long = 0L
        lateinit var photo: String
        constructor(id: Long, categoryId: Long, name: String, price: Long, photo: String?) {
            this.id = id
            this.categoryId = categoryId
            this.name = name
            this.price = price
            this.photo = (if ((photo == null)) "" else photo)
        }
    }
    class Line {
        var productId: Long = 0L
        lateinit var name: String
        var price: Long = 0L
        var quantity: Int = 0
        fun subtotal(): Long {
            return (price * quantity)
        }
        constructor(productId: Long, name: String, price: Long, quantity: Int) {
            this.productId = productId
            this.name = name
            this.price = price
            this.quantity = quantity
        }
    }
    class KaspiAttempt {
        lateinit var token: String
        lateinit var endpoint: String
        lateinit var terminalId: String
        var processId: String? = null
        lateinit var lines: MutableList<Line>
        var total: Long = 0L
        var createdAt: Long = 0L
        constructor(token: String, endpoint: String, terminalId: String, processId: String?, lines: MutableList<Line>, total: Long, createdAt: Long) {
            this.token = token
            this.endpoint = endpoint
            this.terminalId = terminalId
            this.processId = processId
            this.lines = lines
            this.total = total
            this.createdAt = createdAt
        }
    }
    class Receipt {
        var id: Long = 0L
        var createdAt: Long = 0L
        var updatedAt: Long = 0L
        var total: Long = 0L
        var tendered: Long = 0L
        lateinit var method: String
        var canceled: Boolean = false
        var version: Int = 0
        lateinit var lines: MutableList<Line>
        var kaspiMethod: String? = null
        var kaspiReference: String? = null
        constructor(id: Long, createdAt: Long, updatedAt: Long, total: Long, tendered: Long, method: String, canceled: Boolean, version: Int, lines: MutableList<Line>, kaspiMethod: String?, kaspiReference: String?) {
            this.id = id
            this.createdAt = createdAt
            this.updatedAt = updatedAt
            this.total = total
            this.tendered = tendered
            this.method = method
            this.canceled = canceled
            this.version = version
            this.lines = lines
            this.kaspiMethod = kaspiMethod
            this.kaspiReference = kaspiReference
        }
    }
    constructor(context: Context) : super(context.getApplicationContext(), "sauda_pos.db", null, SCHEMA_VERSION) {
        setWriteAheadLoggingEnabled(true)
    }
    companion object {
        const val CASH: String = "CASH"
        const val CARD: String = "CARD"
        const val MAX_PRICE: Long = 9_999_999_999L
        const val MAX_QUANTITY: Int = 999
        const val MAX_LINES: Int = 300
        private const val SCHEMA_VERSION: Int = 3
        private const val MAX_NAME_LENGTH: Int = 160
        private val MAX_KASPI_TOTAL: Long = (Integer.MAX_VALUE.toLong() * 100)
        private const val KASPI_SLOT: Int = 1
        private val RECEIPT_COLUMNS: String = ("r.id, r.created_at, r.updated_at, r.total, " + "r.tendered, r.method, r.canceled, r.version, k.method, k.transaction_id")
        private val RECEIPTS_WITH_KASPI: String = (" FROM receipts r " + "LEFT JOIN kaspi_receipts k ON k.receipt_id = r.id")
        private fun kaspiAttemptHasTerminalId(db: SQLiteDatabase): Boolean {
            db.rawQuery("PRAGMA table_info(kaspi_attempt)", null).use { columns ->
                        var name: Int = columns.getColumnIndexOrThrow("name")
                while (columns.moveToNext())         {
                    if ("terminal_id".equals(columns.getString(name), ignoreCase = true)) {
                        return true
                    }
                }
                return false
            }
        }
        private fun createKaspiTables(db: SQLiteDatabase) {
            db.execSQL((((((((("CREATE TABLE kaspi_attempt (" + "slot INTEGER PRIMARY KEY CHECK(slot = ") + KASPI_SLOT) + "), ") + "token TEXT NOT NULL, endpoint TEXT NOT NULL, terminal_id TEXT NOT NULL, process_id TEXT, ") + "total INTEGER NOT NULL CHECK(total BETWEEN 100 AND ") + MAX_KASPI_TOTAL) + " AND total % 100 = 0), ") + "created_at INTEGER NOT NULL)"))
            db.execSQL(((("CREATE TABLE kaspi_attempt_lines (" + "attempt_slot INTEGER NOT NULL REFERENCES kaspi_attempt(slot) ON DELETE CASCADE, ") + lineColumns()) + "PRIMARY KEY(attempt_slot, position))"))
            db.execSQL(((("CREATE TABLE kaspi_receipts (" + "receipt_id INTEGER PRIMARY KEY REFERENCES receipts(id), ") + "process_id TEXT NOT NULL, terminal_id TEXT NOT NULL, method TEXT NOT NULL, ") + "transaction_id TEXT NOT NULL, UNIQUE(terminal_id, method, transaction_id))"))
        }
        private fun lineColumns(): String {
            return (((((((((((("position INTEGER NOT NULL CHECK(position BETWEEN 0 AND " + (MAX_LINES - 1)) + "), ") + "product_id INTEGER NOT NULL CHECK(product_id >= 0), ") + "name TEXT NOT NULL CHECK(length(name) BETWEEN 1 AND ") + MAX_NAME_LENGTH) + "), ") + "price INTEGER NOT NULL CHECK(price BETWEEN 0 AND ") + MAX_PRICE) + "), ") + "quantity INTEGER NOT NULL CHECK(quantity BETWEEN 1 AND ") + MAX_QUANTITY) + "), ")
        }
        fun total(lines: MutableList<Line>?): Long {
            if (((lines == null) || (lines.size > MAX_LINES)))     {
                throw IllegalArgumentException((("В чеке может быть до " + MAX_LINES) + " позиций."))
            }
            var sum: Long = 0
            for (line in lines)     {
                if ((((line == null) || (line.quantity < 1)) || (line.quantity > MAX_QUANTITY)))         {
                    throw IllegalArgumentException((("Количество должно быть от 1 до " + MAX_QUANTITY) + "."))
                }
                validatePrice(line.price)
                sum += line.subtotal()
            }
            return sum
        }
        private fun validatedSnapshot(lines: MutableList<Line>?): MutableList<Line> {
            if (((lines == null) || lines.isEmpty()))     {
                throw IllegalArgumentException("Добавьте в чек хотя бы одну позицию.")
            }
            var snapshot: MutableList<Line> = ArrayList(lines)
            total(snapshot)
                var position: Int = 0
            while ((position < snapshot.size)) {
                var line: Line = snapshot.`get`(position)
                if ((line.productId < 0L))         {
                    throw IllegalArgumentException("Недопустимый идентификатор товара.")
                }
                var name: String = validName(line.name, "товара")
                if (!name.equals(line.name))         {
                    snapshot.`set`(position, Line(line.productId, name, line.price, line.quantity))
                }
                position++
            }
            return snapshot
        }
        private fun receiptValues(lines: MutableList<Line>, method: String, tenderedInput: Long, updatedAt: Long): ContentValues {
            var tendered: Long = tenderedInput
            var total: Long = total(lines)
            if (CARD.equals(method))     {
                tendered = total
            } else {
                if (!CASH.equals(method))         {
                    throw IllegalArgumentException("Выберите способ оплаты.")
                } else {
                    if ((tendered < total))             {
                        throw IllegalArgumentException("Внесённая сумма меньше итога чека.")
                    }
                }
            }
            var values: ContentValues = ContentValues()
            values.put("updated_at", updatedAt)
            values.put("total", total)
            values.put("tendered", tendered)
            values.put("method", method)
            return values
        }
        private fun insertReceipt(db: SQLiteDatabase, token: String, lines: MutableList<Line>, method: String, tendered: Long): Long {
            var now: Long = System.currentTimeMillis()
            var values: ContentValues = receiptValues(lines, method, tendered, now)
            values.put("created_at", now)
            values.put("token", token)
            var id: Long = db.insertOrThrow("receipts", null, values)
            writeLines(db, "receipt_lines", "receipt_id", (id).toLong(), lines)
            return id
        }
        private fun writeLines(db: SQLiteDatabase, table: String, parentColumn: String, parentId: Long, lines: MutableList<Line>) {
                var position: Int = 0
            while ((position < lines.size)) {
                var line: Line = lines.`get`(position)
                var values: ContentValues = ContentValues()
                values.put(parentColumn, parentId)
                values.put("position", position)
                values.put("product_id", line.productId)
                values.put("name", line.name)
                values.put("price", line.price)
                values.put("quantity", line.quantity)
                db.insertOrThrow(table, null, values)
                position++
            }
        }
        private fun readLines(cursor: Cursor, offset: Int): MutableList<Line> {
            var lines: MutableList<Line> = ArrayList()
            do     {
                lines.add(Line(cursor.getLong(offset), cursor.getString((offset + 1)), cursor.getLong((offset + 2)), cursor.getInt((offset + 3))))
            } while (cursor.moveToNext())
            return Collections.unmodifiableList(lines)
        }
        private fun readKaspiAttempt(db: SQLiteDatabase): KaspiAttempt? {
            db.rawQuery((("SELECT a.token, a.endpoint, a.terminal_id, a.process_id, a.total, a.created_at, " + "l.product_id, l.name, l.price, l.quantity FROM kaspi_attempt a ") + "JOIN kaspi_attempt_lines l ON l.attempt_slot = a.slot ORDER BY l.position"), null).use { cursor ->
                        if (!cursor.moveToFirst()) {
                    return null
                }
                var token: String? = cursor.getString(0)
                var endpoint: String? = cursor.getString(1)
                var terminal: String? = cursor.getString(2)
                var process: String? = cursor.getString(3)
                var total: Long = cursor.getLong(4)
                var createdAt: Long = cursor.getLong(5)
                return KaspiAttempt(token!!, endpoint!!, terminal!!, process, readLines(cursor, 6), total, createdAt)
            }
        }
        private fun matchingKaspiReceipt(db: SQLiteDatabase, token: String, process: String, terminal: String, method: String, reference: String, paidMinor: Long): Long {
            db.rawQuery((("SELECT r.id, r.total, k.process_id, k.terminal_id, k.method, k.transaction_id" + RECEIPTS_WITH_KASPI) + " WHERE r.token = ?"), arrayOf(token)).use { cursor ->
                        if (!cursor.moveToFirst()) {
                    return 0
                }
                if ((((((cursor.getLong(1) != paidMinor) || !process.equals(cursor.getString(2))) || !terminal.equals(cursor.getString(3))) || !method.equals(cursor.getString(4))) || !reference.equals(cursor.getString(5))))         {
                    throw IllegalArgumentException("Этот заказ уже связан с другой оплатой.")
                }
                return cursor.getLong(0)
            }
        }
        private fun nextUpdatedAt(db: SQLiteDatabase, id: Long, expectedVersion: Int): Long {
            db.rawQuery((("SELECT r.updated_at, r.canceled, r.version, k.receipt_id" + RECEIPTS_WITH_KASPI) + " WHERE r.id = ?"), idArg(id)).use { cursor ->
                        if (!cursor.moveToFirst())         {
                    throw IllegalArgumentException("Чек не найден.")
                }
                if ((cursor.getInt(1) != 0))         {
                    throw IllegalArgumentException("Чек уже отменён.")
                }
                if (!cursor.isNull(3))         {
                    throw IllegalArgumentException("Чеки Kaspi POS нельзя редактировать или отменять в приложении.")
                }
                if (((cursor.getInt(2) != expectedVersion) || (expectedVersion == Integer.MAX_VALUE)))         {
                    throw IllegalArgumentException("Чек изменился. Откройте его заново.")
                }
                return Math.max(System.currentTimeMillis(), cursor.getLong(0))
            }
        }
        private fun readReceipt(cursor: Cursor, lines: MutableList<Line>): Receipt {
            return Receipt(cursor.getLong(0), cursor.getLong(1), cursor.getLong(2), cursor.getLong(3), cursor.getLong(4), cursor.getString(5), (cursor.getInt(6) != 0), cursor.getInt(7), lines, cursor.getString(8), cursor.getString(9))
        }
        private fun findReceiptId(db: SQLiteDatabase, token: String): Long {
            db.rawQuery("SELECT id FROM receipts WHERE token = ?", arrayOf(token)).use { cursor ->
                        return (if (cursor.moveToFirst()) cursor.getLong(0) else 0)
            }
        }
        private fun insertCategory(db: SQLiteDatabase, name: String): Long {
            var values: ContentValues = ContentValues()
            values.put("name", name)
            return db.insertOrThrow("categories", null, values)
        }
        private fun productValues(categoryId: Long, name: String, price: Long, photo: String?): ContentValues {
            var values: ContentValues = ContentValues()
            values.put("category_id", categoryId)
            values.put("name", name)
            values.put("price", price)
            values.put("photo", (if ((photo == null)) "" else photo))
            return values
        }
        private fun validName(name: String, kind: String): String {
            return requiredText(name, MAX_NAME_LENGTH, (((("Введите название " + kind) + " длиной до ") + MAX_NAME_LENGTH) + " символов."))
        }
        private fun requiredText(value: String?, maxLength: Int, error: String): String {
            var trimmed: String = (if ((value == null)) "" else value.trim())
            if ((trimmed.isEmpty() || (trimmed.length > maxLength))) {
                throw IllegalArgumentException(error)
            }
            return trimmed
        }
        private fun validateToken(token: String?) {
            if ((((token == null) || token.trim().isEmpty()) || (token.length > 128)))     {
                throw IllegalArgumentException("Недопустимый идентификатор оплаты.")
            }
        }
        private fun validatePrice(price: Long) {
            if (((price < 0L) || (price > MAX_PRICE)))     {
                throw IllegalArgumentException("Цена выходит за допустимый диапазон.")
            }
        }
        private fun hasRow(db: SQLiteDatabase, sql: String, args: Array<String>?): Boolean {
            db.rawQuery(sql, args).use { cursor ->
                        return cursor.moveToFirst()
            }
        }
        private fun idArg(id: Long): Array<String> {
            return arrayOf(id.toString())
        }
    }
}
