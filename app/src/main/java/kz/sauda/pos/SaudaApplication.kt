package kz.sauda.pos
import android.app.Application
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class SaudaApplication : Application() {
    val io: ExecutorService = Executors.newSingleThreadExecutor()
    lateinit var db: PosDatabase
    lateinit var images: ImageStore
    lateinit var kaspiPayments: KaspiPayments
    override fun onCreate() {
        super.onCreate()
        db = PosDatabase(this)
        images = ImageStore(this)
        kaspiPayments = KaspiPayments(this, db)
    }
}
