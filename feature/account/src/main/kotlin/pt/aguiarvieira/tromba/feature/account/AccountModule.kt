package pt.aguiarvieira.tromba.feature.account

import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pt.aguiarvieira.tromba.core.data.Session

val accountModule = module {
    factory { PictureReader(androidContext()) }
    viewModel { (session: Session) -> ProfileEditorViewModel(session, get(), get()) }
    viewModel { (session: Session) -> PostingDefaultsViewModel(session, get()) }
    viewModel { (session: Session) -> PrivacyViewModel(session) }
    viewModel { (session: Session) -> RelationshipsViewModel(session, get()) }
    viewModel { (session: Session) -> FeaturedViewModel(session) }
}
