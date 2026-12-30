package pt.aguiarvieira.tromba.core.data

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

/** Needs a `LoginProvider` and a `BackendFactory` from the app. */
val dataModule = module {
    single {
        Room.databaseBuilder<TrombaDatabase>(androidContext(), "tromba.db")
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
    }
    single<SecretBox> { KeystoreSecretBox() }
    single { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    single {
        AccountRepository(
            dao = get<TrombaDatabase>().accounts(),
            secrets = get(),
            login = get(),
            backends = get(),
            scope = get()
        )
    }
    single { DraftRepository(get<TrombaDatabase>().drafts(), get()) }
    single { TimelineRepository(get<TrombaDatabase>().home(), get(), get()) }
    single { NotificationRepository(get(), get<TrombaDatabase>().delivery()) }
    single { SettingsRepository(androidContext(), get()) }
}
