package pt.mcampilho.atestar

import android.app.Application
import android.content.Context
import pt.mcampilho.atestar.data.local.AtestarDatabase
import pt.mcampilho.atestar.data.location.LocationProvider
import pt.mcampilho.atestar.data.prefs.SettingsStore
import pt.mcampilho.atestar.data.remote.DgegApi
import pt.mcampilho.atestar.data.remote.OkHttpFetcher
import pt.mcampilho.atestar.data.repo.DgegDetailSource
import pt.mcampilho.atestar.data.repo.DgegSnapshotSource
import pt.mcampilho.atestar.data.repo.FuelRepository
import pt.mcampilho.atestar.data.repo.RoomLocalStore

/** Manual dependency container (no DI framework, keeps the app light). */
class AppContainer(context: Context) {
    private val db = AtestarDatabase.create(context)
    private val api = DgegApi(OkHttpFetcher())
    val repository = FuelRepository(DgegSnapshotSource(api), RoomLocalStore(db.fuelDao()), DgegDetailSource(api))
    val settings = SettingsStore(context)
    val location = LocationProvider(context)
}

class AtestarApp : Application() {
    val container by lazy { AppContainer(this) }
}

