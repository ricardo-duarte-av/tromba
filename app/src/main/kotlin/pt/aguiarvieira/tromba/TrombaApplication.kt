package pt.aguiarvieira.tromba

import android.app.Application
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.gif.AnimatedImageDecoder
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.UserAgent
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.module
import pt.aguiarvieira.tromba.backend.api.BackendFactory
import pt.aguiarvieira.tromba.backend.api.LoginProvider
import pt.aguiarvieira.tromba.backend.mastodon.MastodonBackendFactory
import pt.aguiarvieira.tromba.backend.mastodon.MastodonLogin
import pt.aguiarvieira.tromba.core.data.dataModule
import pt.aguiarvieira.tromba.feature.about.aboutModule
import pt.aguiarvieira.tromba.feature.account.accountModule
import pt.aguiarvieira.tromba.feature.admin.adminModule
import pt.aguiarvieira.tromba.feature.auth.LoginRedirect
import pt.aguiarvieira.tromba.feature.auth.authModule
import pt.aguiarvieira.tromba.feature.composer.composerModule
import pt.aguiarvieira.tromba.feature.explore.exploreModule
import pt.aguiarvieira.tromba.feature.moderation.moderationModule
import pt.aguiarvieira.tromba.feature.notifications.notificationsModule
import pt.aguiarvieira.tromba.feature.post.postModule
import pt.aguiarvieira.tromba.feature.profile.profileModule
import pt.aguiarvieira.tromba.feature.settings.settingsModule
import pt.aguiarvieira.tromba.feature.timeline.timelineModule

open class TrombaApplication :
    Application(),
    SingletonImageLoader.Factory,
    Configuration.Provider {
    override val workManagerConfiguration = Configuration.Builder().build()

    /** Added last, so that tests can replace the network. */
    protected open val overrides: List<Module> = emptyList()

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@TrombaApplication)
            modules(
                listOf(appModule, dataModule, authModule, timelineModule, postModule) +
                    listOf(composerModule, profileModule, moderationModule) +
                    listOf(
                        notificationsModule,
                        exploreModule,
                        aboutModule,
                        settingsModule,
                        accountModule,
                        adminModule
                    ) +
                    overrides
            )
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(KtorNetworkFetcherFactory(httpClient = { get<HttpClient>() }))
            add(AnimatedImageDecoder.Factory())
            // For videos that are about to be posted.
            add(VideoFrameDecoder.Factory())
        }
        .crossfade(true)
        .build()
}

private val appModule = module {
    // One engine for everything, so that API calls and images share connections.
    single { HttpClient(OkHttp) { install(UserAgent) { agent = "Tromba" } } }
    single<LoginProvider> { MastodonLogin(get(), appName = "Tromba", appWebsite = WEBSITE) }
    single<BackendFactory> { MastodonBackendFactory(get()) }
    single { LoginRedirect("${androidContext().packageName}://oauth") }
}

private const val WEBSITE = "https://github.com/ricardo-duarte-av/tromba"
