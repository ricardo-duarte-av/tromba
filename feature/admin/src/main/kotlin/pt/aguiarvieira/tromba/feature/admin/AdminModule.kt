package pt.aguiarvieira.tromba.feature.admin

import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.model.TrendKind

val adminModule = module {
    viewModel { (session: Session) -> ReportsViewModel(session) }
    viewModel { (session: Session, id: String) -> ReportViewModel(session, id) }
    viewModel { (session: Session) -> AccountsViewModel(session) }
    viewModel { (session: Session, id: String) -> ManagedAccountViewModel(session, id) }
    viewModel { (session: Session) -> FederationViewModel(session) }
    viewModel { (session: Session) -> EmailDomainsViewModel(session) }
    viewModel { (session: Session) -> IpRulesViewModel(session) }
    viewModel { (session: Session) -> HashtagsViewModel(session) }
    viewModel { (session: Session, kind: TrendKind) -> TrendsViewModel(session, kind) }
    viewModel { (session: Session) -> DashboardViewModel(session) }
    viewModel { (session: Session) -> HealthViewModel(session) }
}
