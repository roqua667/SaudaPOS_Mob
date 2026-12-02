package kz.sauda.pos
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.lang.ref.WeakReference
import java.util.ArrayList
import java.util.HashMap
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class ImageStore {
    private lateinit var context: Context
    private lateinit var directory: File
    private val main: Handler = Handler(Looper.getMainLooper())
    private val workers: ExecutorService = Executors.newFixedThreadPool(2)
    private val importer: ExecutorService = Executors.newSingleThreadExecutor()
    private val pending: MutableMap<String, MutableList<WeakReference<ImageView>>> = HashMap()
    private val thumbnails: LruCache<String, Bitmap> = object : LruCache<String, Bitmap> (((14 * 1024) * 1024)) {
        protected override fun sizeOf(key: String, value: Bitmap): Int {
            return value.getByteCount()
        }
}
    fun show(view: ImageView, key: String?) {
        view.setTag(key)
        view.setImageDrawable(null)
        if (((key == null) || key.isEmpty())) {
            return
        }
        var cached: Bitmap? = thumbnails.`get`(key)
        if ((cached != null))     {
            view.setImageBitmap(cached)
            return
        }
        var waiting: MutableList<WeakReference<ImageView>>? = pending.`get`(key)
        if ((waiting != null))     {
            waiting.add(WeakReference(view))
            return
        }
        waiting = ArrayList()
        waiting.add(WeakReference(view))
        pending.put(key, waiting)
        workers.execute(convertedLambda@ {         var bitmap: Bitmap? = null
            try {
                bitmap = decode(convertedLambda@ { `open`(key) }, THUMB_SIZE)
            } catch (ignored: IOException) {
    
            }
            var result: Bitmap? = bitmap
            main.post(convertedLambda@ { deliver(key, result) }) })
    }
    private fun deliver(key: String, bitmap: Bitmap?) {
        var waiting: MutableList<WeakReference<ImageView>>? = pending.remove(key)
        if ((bitmap == null)) {
            return
        }
        thumbnails.put(key, bitmap)
        for (reference in waiting!!)     {
            var target: ImageView? = reference.`get`()
            if (((target != null) && key.equals(target.getTag()))) {
                target.setImageBitmap(bitmap)
            }
        }
    }
    private fun `open`(key: String): InputStream {
        if ((key.startsWith("demo_") && key.matches(Regex("[a-z_]+"))))     {
            return context.getAssets().`open`((("catalog/" + key) + ".jpg"))
        }
        if (!storedPhoto(key)) {
            throw IOException("Неизвестный файл фотографии")
        }
        return java.io.FileInputStream(File(directory, key))
    }
    fun runImport(action: Runnable) {
        importer.execute(action)
    }
    fun importPhoto(uri: Uri): String {
        var photo: Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(), uri), convertedLambda@ { decoder, info, source ->
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)
            var width: Int = info.getSize().getWidth()
            var height: Int = info.getSize().getHeight()
            var scale: Float = (PHOTO_SIZE / Math.max(width, height).toFloat())
            if ((scale < 1)) {
                decoder.setTargetSize(Math.max(1, Math.round((width * scale))), Math.max(1, Math.round((height * scale))))
            } })
        if ((!directory.isDirectory() && !directory.mkdirs()))     {
            photo.recycle()
            throw IOException("Не удалось создать папку фотографий")
        }
        var key: String = ((UUID.randomUUID()).toString() + ".jpg")
        var destination: File = File(directory, key)
        FileOutputStream(destination).use { output ->
            try {
            if (!photo.compress(Bitmap.CompressFormat.JPEG, 86, output))         {
                throw IOException("Не удалось сохранить фотографию")
            }
            output.getFD().sync()
        } catch (e: Exception) {
            remove(key)
            throw e
        } finally {
            photo.recycle()
        }
        }
        return key
    }
    fun remove(key: String) {
        if (storedPhoto(key)) {
            File(directory, key).delete()
        }
    }
    fun interface StreamSource {
        fun `open`(): InputStream
    }
    constructor(context: Context) {
        this.context = context
        directory = File(context.getFilesDir(), "photos")
    }
    companion object {
        private const val THUMB_SIZE: Int = 480
        private const val PHOTO_SIZE: Int = 1000
        private fun storedPhoto(key: String?): Boolean {
            return ((key != null) && key.matches(Regex("[0-9a-f-]{36}\\.jpg")))
        }
        private fun decode(source: StreamSource, limit: Int): Bitmap {
            var options: BitmapFactory.Options = BitmapFactory.Options()
            options.inJustDecodeBounds = true
            source.`open`().use { input ->
                        if ((input == null)) {
                    throw IOException("Фотография недоступна")
                }
                BitmapFactory.decodeStream(input, null, options)
            }
            var longest: Int = Math.max(options.outWidth, options.outHeight)
            if ((longest <= 0)) {
                throw IOException("Неподдерживаемый формат фотографии")
            }
            options.inSampleSize = 1
            while (((longest / options.inSampleSize) > (2 * limit))) {
                options.inSampleSize *= 2
            }
            options.inJustDecodeBounds = false
            source.`open`().use { input ->
                        var bitmap: Bitmap? = BitmapFactory.decodeStream(input, null, options)
                if ((bitmap == null)) {
                    throw IOException("Не удалось открыть фотографию")
                }
                var size: Int = Math.max(bitmap.getWidth(), bitmap.getHeight())
                if ((size <= limit)) {
                    return bitmap
                }
                var scale: Float = (limit / size.toFloat())
                var scaled: Bitmap = Bitmap.createScaledBitmap(bitmap, Math.max(1, Math.round((bitmap.getWidth() * scale))), Math.max(1, Math.round((bitmap.getHeight() * scale))), true)
                bitmap.recycle()
                return scaled
            }
        }
    }
}
