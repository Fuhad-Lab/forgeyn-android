package com.forgeyn.studio

import android.app.Application
import com.forgeyn.studio.core.AppBuildConfig
import com.forgeyn.studio.core.DeviceIdentity
import com.forgeyn.studio.core.EdgeClient
import com.forgeyn.studio.core.SessionManager
import com.forgeyn.studio.core.SecureStore
import com.forgeyn.studio.data.AuthRepository
import com.forgeyn.studio.data.ChatRepository
import com.forgeyn.studio.data.OtaRepository
import com.forgeyn.studio.data.SettingsRepository
import com.forgeyn.studio.data.SuggestionsRepository
import com.forgeyn.studio.data.TiersRepository

/**
 * THE APP CONTAINER — hand-rolled dependency injection (one object, one
 * owner, no framework): the composition root where every repository is
 * built exactly once. Nothing here reads secrets from anywhere but the
 * BuildConfig surface the Gradle environment injected at build time.
 */
class AppContainer(app: Application) {
    val config: AppBuildConfig = AppBuildConfig()
    val secureStore: SecureStore = SecureStore(app)
    val edge: EdgeClient = EdgeClient(config)
    val session: SessionManager = SessionManager(secureStore, edge)
    val auth: AuthRepository = AuthRepository(edge, session, config)
    val chat: ChatRepository = ChatRepository(edge, session)
    val tiers: TiersRepository = TiersRepository(edge, session)
    val settings: SettingsRepository = SettingsRepository(edge, session)
    val suggestions: SuggestionsRepository = SuggestionsRepository(edge, session)
    val ota: OtaRepository = OtaRepository(config, edge)

    /** THE DEVICE FINGERPRINT (One-Account-Per-Device): stable per install, computed once. */
    val deviceHash: String by lazy { DeviceIdentity.deviceHash(app, secureStore) }
}

/** The production container (the single source for repositories). */
class ForgeynApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
