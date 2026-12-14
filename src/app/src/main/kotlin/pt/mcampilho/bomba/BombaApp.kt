package pt.mcampilho.bomba

import android.app.Application
import android.content.Context
import pt.mcampilho.bomba.data.local.BombaDatabase
import pt.mcampilho.bomba.data.location.LocationProvider
import pt.mcampilho.bomba.data.prefs.SettingsStore
import pt.mcampilho.bomba.data.remote.DgegApi
import pt.mcampilho.bomba.data.remote.OkHttpFetcher
import pt.mcampilho.bomba.data.repo.DgegDetailSource
import pt.mcampilho.bomba.data.repo.DgegSnapshotSource
import pt.mcampilho.bomba.data.repo.FuelRepository
import pt.mcampilho.bomba.data.repo.RoomLocalStore

/** Manual dependency container (no DI framework, keeps the app light). */
class AppContainer(context: Context) {
    private val db = BombaDatabase.create(context)
    private val api = DgegApi(OkHttpFetcher())
    val repository = FuelRepository(DgegSnapshotSource(api), RoomLocalStore(db.fuelDao()), DgegDetailSource(api))
    val settings = SettingsStore(context)
    val location = LocationProvider(context)
}

class BombaApp : Application() {
    val container by lazy { AppContainer(this) }
}

