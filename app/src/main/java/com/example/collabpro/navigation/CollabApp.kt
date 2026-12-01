package com.example.collabpro.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.*
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.collabpro.features.billing.presentation.sandbox.*
import com.example.collabpro.features.collaboration.presentation.workspace.CollaborationPage
import com.example.collabpro.features.collaboration.presentation.workspace.Destination
import java.util.UUID
import com.example.collabpro.features.campaign.presentation.*
import com.example.collabpro.features.collaboration.presentation.workspace.CollaborationWorkspace
import com.example.collabpro.features.collaboration.presentation.workspace.CollaborationWorkspaceViewModel
import com.example.collabpro.features.identity.presentation.*
import com.example.collabpro.features.identity.presentation.auth.*
import com.example.collabpro.features.identity.application.auth.SessionState
import com.example.collabpro.features.identity.presentation.profile.*
import com.example.collabpro.features.campaign.presentation.manage.*
import com.example.collabpro.features.campaign.presentation.applicants.*
import com.example.collabpro.features.campaign.presentation.discovery.*
import com.example.collabpro.features.campaign.presentation.applications.*
import com.example.collabpro.features.campaign.presentation.dashboard.*
import com.example.collabpro.features.campaign.application.drafts.PreparationGoal
import com.example.collabpro.features.performance.presentation.workspace.*
import com.example.collabpro.core.designsystem.AutoRefreshEffect

@Composable
fun CollabApp(authentication: AuthenticationViewModel, creatorIdentity: CreatorIdentityViewModel, brandCampaigns: BrandCampaignViewModel, campaignDiscovery: CampaignDiscoveryViewModel, ownApplications: OwnApplicationsViewModel, dashboard: ActivityDashboardViewModel, brandProfile: BrandProfileViewModel, applicants: ApplicantEvaluationViewModel, collaborations: CollaborationWorkspaceViewModel, billing: SandboxBillingViewModel, performance: PerformanceViewModel) {
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) { AuthenticationContent(authentication, creatorIdentity, brandCampaigns, campaignDiscovery, ownApplications, dashboard, brandProfile, applicants, collaborations, billing, performance) }
    }
}

@Composable
private fun AuthenticationContent(authentication: AuthenticationViewModel, creatorIdentity: CreatorIdentityViewModel, brandCampaigns: BrandCampaignViewModel, campaignDiscovery: CampaignDiscoveryViewModel, ownApplications: OwnApplicationsViewModel, dashboard: ActivityDashboardViewModel, brandProfile: BrandProfileViewModel, applicants: ApplicantEvaluationViewModel, collaborations: CollaborationWorkspaceViewModel, billing: SandboxBillingViewModel, performance: PerformanceViewModel) {
    val session by authentication.session.collectAsStateWithLifecycle()
    val ui by authentication.ui.collectAsStateWithLifecycle()
    val identityUi by creatorIdentity.ui.collectAsStateWithLifecycle()
    val campaignUi by brandCampaigns.ui.collectAsStateWithLifecycle()
    val discoveryUi by campaignDiscovery.ui.collectAsStateWithLifecycle()
    val applicationsUi by ownApplications.ui.collectAsStateWithLifecycle()
    val dashboardUi by dashboard.ui.collectAsStateWithLifecycle()
    val publicApp = rememberSaveable(saver = Saver<AppState, List<String>>(save = { it.snapshot() }, restore = { AppState().apply { restore(it) } })) { AppState() }
    LaunchedEffect(authentication) { authentication.events.collect { publicApp.resetToLogin() } }
    LaunchedEffect(session) {
        if (session is SessionState.SignedOut && (session as SessionState.SignedOut).notice != null) publicApp.resetToLogin()
    }
    LaunchedEffect(session, identityUi.awaitingLogin) {
        if (session is SessionState.SignedOut && identityUi.awaitingLogin) publicApp.resetToLogin()
    }
    if (ui.reset.isOpen) {
        BackHandler { authentication.dismissPasswordReset() }
        ResetPasswordScreen(ui.reset, authentication::newPassword, authentication::passwordConfirmation,
            authentication::resetPassword, authentication::finishReset,
            onRecovery = { authentication.dismissPasswordReset(); authentication.enterForm(AuthForm.RECOVERY); publicApp.go(Route.RECOVER) },
            onBack = authentication::dismissPasswordReset)
        return
    }
    when (val current = session) {
        SessionState.Restoring -> SessionGateScreen()
        is SessionState.VerificationFailed -> SessionGateScreen(current.failure, authentication::restoreSession, authentication::signOut)
        is SessionState.SignedOut -> PublicRoutes(publicApp, ui, identityUi.externalNotice ?: current.notice, authentication)
        is SessionState.Authenticated -> key(current.account.accountId, current.expiresAt) {
            // Not saveable: re-verification and account changes always get a clean private back stack.
            val app = remember { AppState(current.account) }
            LaunchedEffect(current.account) { app.updateAccount(current.account) }
            PrivateRoutes(app, authentication::signOut, creatorIdentity,
                identityUi.takeIf { it.ownerId == current.account.accountId && it.expiresAt == current.expiresAt } ?: CreatorIdentityUiState(), brandCampaigns,
                campaignUi.takeIf { it.ownerId == current.account.accountId && it.expiresAt == current.expiresAt } ?: BrandCampaignUiState(), campaignDiscovery,
                discoveryUi.takeIf { it.ownerId == current.account.accountId && it.expiresAt == current.expiresAt } ?: CampaignDiscoveryUiState(), ownApplications,
                applicationsUi.takeIf { it.ownerId == current.account.accountId && it.expiresAt == current.expiresAt } ?: OwnApplicationsUiState(), dashboard,
                dashboardUi.takeIf { it.ownerId == current.account.accountId && it.expiresAt == current.expiresAt } ?: ActivityDashboardUiState(), brandProfile, current, applicants, collaborations, billing, performance)
        }
    }
}

private fun Route.authForm() = when (this) {
    Route.REGISTER_BRAND -> AuthForm.REGISTER_BRAND
    Route.REGISTER_CREATOR -> AuthForm.REGISTER_CREATOR
    Route.LOGIN -> AuthForm.LOGIN
    Route.RECOVER -> AuthForm.RECOVERY
    else -> AuthForm.PUBLIC
}

@Composable
private fun PublicRoutes(app: AppState, ui: AuthenticationUiState, notice: String?, authentication: AuthenticationViewModel) {
    LaunchedEffect(app.route) { authentication.enterForm(app.route.authForm()) }
    fun go(route: Route) { authentication.enterForm(route.authForm()); app.go(route) }
    fun back() { app.back(); authentication.enterForm(app.route.authForm()) }
    BackHandler(enabled = app.route != Route.WELCOME) { back() }
    when (app.route) {
        Route.WELCOME -> WelcomeScreen(app)
        Route.ABOUT_BRAND -> AboutScreen(app, true)
        Route.ABOUT_CREATOR -> AboutScreen(app, false)
        Route.HOW_BRAND -> HowScreen(app, true)
        Route.HOW_CREATOR -> HowScreen(app, false)
        Route.ROLE_PICK -> RolePickerScreen(app)
        Route.REGISTER_BRAND, Route.REGISTER_CREATOR -> RegisterScreen(ui.registration,
            authentication::registrationName, authentication::registrationEmail, authentication::registrationPassword,
            authentication::register, onLogin = { go(Route.LOGIN) }, onBack = ::back)
        Route.LOGIN -> LoginScreen(ui.login.copy(notice = ui.login.notice ?: notice), authentication::loginEmail,
            authentication::loginPassword, authentication::signIn,
            onRecovery = { go(Route.RECOVER) }, onRegister = { go(Route.ROLE_PICK) }, onBack = ::back)
        Route.RECOVER -> RecoverScreen(ui.recovery, authentication::recoveryEmail, authentication::requestRecovery,
            onLogin = { go(Route.LOGIN) }, onBack = ::back)
        else -> WelcomeScreen(app) // A saved/private route cannot bypass verification.
    }
}

@Composable
private fun PrivateRoutes(app: AppState, onSignOut: () -> Unit, creatorIdentity: CreatorIdentityViewModel, identityUi: CreatorIdentityUiState,
    brandCampaigns: BrandCampaignViewModel, campaignUi: BrandCampaignUiState,
    campaignDiscovery: CampaignDiscoveryViewModel, discoveryUi: CampaignDiscoveryUiState,
    ownApplications: OwnApplicationsViewModel, applicationsUi: OwnApplicationsUiState,
    dashboard: ActivityDashboardViewModel, dashboardUi: ActivityDashboardUiState,
    brandProfile: BrandProfileViewModel, session: SessionState.Authenticated, applicants: ApplicantEvaluationViewModel, collaborations: CollaborationWorkspaceViewModel, billing: SandboxBillingViewModel, performance: PerformanceViewModel) {
    val account = app.authenticatedAccount ?: return
    AutoRefreshEffect(app.route, account.accountId, session.expiresAt) {
        when (app.route) {
            Route.BRAND_HOME, Route.CREATOR_HOME -> {
                if (!dashboard.ui.value.loading) dashboard.refresh()
                if (app.role == UserRole.CREATOR && creatorIdentity.ui.value.profile.accountRefreshFailed)
                    creatorIdentity.refreshAccountName()
                if (app.role == UserRole.BRAND && brandProfile.ui.value.accountRefreshFailure != null)
                    brandProfile.refreshAccount()
                if (app.role == UserRole.CREATOR && !campaignDiscovery.ui.value.opportunities.loading)
                    campaignDiscovery.loadOpportunities(force = true)
            }
            Route.BRAND_CAMPAIGNS -> if (!brandCampaigns.ui.value.campaigns.loading)
                brandCampaigns.loadCampaigns(brandCampaigns.ui.value.campaigns.page?.page ?: 0)
            Route.CAMPAIGN_SEARCH -> if (!campaignDiscovery.ui.value.results.loading && !campaignDiscovery.ui.value.pendingFilters)
                campaignDiscovery.refreshSearch()
            Route.CAMPAIGN_DETAIL -> if (app.role == UserRole.BRAND) brandCampaigns.refreshSelected()
                else if (!campaignDiscovery.ui.value.detail.loading) campaignDiscovery.refreshDetail(force = true)
            Route.MY_APPLICATIONS -> if (!ownApplications.ui.value.list.loading) ownApplications.retryList()
            Route.APPLICATION_DETAIL -> if (!ownApplications.ui.value.detail.loading && !ownApplications.ui.value.detail.busy)
                ownApplications.verifySelected()
            Route.APPLICATION_FORM -> ownApplications.verifyAutomatically()
            Route.CAMPAIGN_FORM, Route.CAMPAIGN_TERMS -> brandCampaigns.checkAutomatically()
            Route.APPLICANTS -> if (!applicants.ui.value.busy) applicants.refreshList()
            Route.APPLICANT_DETAIL -> if (!applicants.ui.value.busy) applicants.refreshDetail()
            Route.CREATOR_PROFILE -> creatorIdentity.refreshProfileAutomatically()
            Route.BRAND_PROFILE -> brandProfile.refreshAutomatically()
            Route.SOCIAL_ACCOUNTS -> {
                creatorIdentity.loadSocialAccounts()
                if (creatorIdentity.ui.value.social.link?.status == com.example.collabpro.features.identity.domain.model.AuthorizationStatus.PENDING)
                    creatorIdentity.checkAuthorization()
            }
            else -> Unit
        }
    }
    val billingState by billing.ui.collectAsStateWithLifecycle()
    LaunchedEffect(billingState.navigation, billingState.owner, billingState.expiresAt) {
        if (billingState.owner == account.accountId && billingState.expiresAt == session.expiresAt) {
            billingState.navigation?.let { target ->
                when (target.tab) {
                    BillingTab.METHODS -> app.go(Route.PAYMENT_METHODS)
                    BillingTab.SUBSCRIPTION -> app.go(Route.SUBSCRIPTION)
                    BillingTab.COMPENSATION -> target.collaborationId?.let(app::openCompensation)
                }
                billing.consumeNavigation()
            }
        }
    }
    val applicantState by applicants.ui.collectAsStateWithLifecycle()
    val evaluation = applicantState.takeIf { it.ownerId == account.accountId && it.expiry == session.expiresAt }
        ?: ApplicantEvaluationState()
    LaunchedEffect(app.route, evaluation.candidate?.application?.version) {
        if (app.route == Route.APPLICANTS && app.role == UserRole.BRAND) applicants.refreshList()
    }
    DisposableEffect(dashboard) { onDispose { dashboard.onShown(false) } }
    LaunchedEffect(app.route, dashboardUi.ownerId, dashboardUi.expiresAt) {
        dashboard.onShown(app.route in listOf(Route.BRAND_HOME, Route.CREATOR_HOME))
    }
    DisposableEffect(ownApplications) { onDispose { ownApplications.onShown(null) } }
    LaunchedEffect(app.route, applicationsUi.ownerId, applicationsUi.expiresAt) {
        ownApplications.onShown(if (app.role != UserRole.CREATOR) null else when (app.route) {
            Route.MY_APPLICATIONS -> OwnApplicationView.LIST
            Route.APPLICATION_FORM -> OwnApplicationView.FORM
            Route.APPLICATION_DETAIL -> OwnApplicationView.DETAIL
            else -> null
        })
    }
    LaunchedEffect(applicationsUi.navigate) {
        if (app.role == UserRole.CREATOR) applicationsUi.navigate?.let { target ->
            app.go(when (target) { OwnApplicationView.LIST -> Route.MY_APPLICATIONS; OwnApplicationView.FORM -> Route.APPLICATION_FORM; OwnApplicationView.DETAIL -> Route.APPLICATION_DETAIL })
            ownApplications.consumeNavigation()
        }
    }
    DisposableEffect(campaignDiscovery) { onDispose { campaignDiscovery.onShown(null) } }
    LaunchedEffect(app.route, discoveryUi.ownerId, discoveryUi.expiresAt) {
        campaignDiscovery.onShown(if (app.role != UserRole.CREATOR) null else when (app.route) {
            Route.CREATOR_HOME -> DiscoveryView.HOME
            Route.CAMPAIGN_SEARCH -> DiscoveryView.SEARCH
            Route.CAMPAIGN_DETAIL -> DiscoveryView.DETAIL
            else -> null
        })
    }
    LaunchedEffect(discoveryUi.navigateToDetail) {
        if (app.role == UserRole.CREATOR && discoveryUi.navigateToDetail) { app.go(Route.CAMPAIGN_DETAIL); campaignDiscovery.consumeNavigation() }
    }
    LaunchedEffect(campaignUi.navigate) {
        if (app.role == UserRole.BRAND) campaignUi.navigate?.let { destination ->
            when (destination) {
                CampaignView.LIST -> app.go(Route.BRAND_CAMPAIGNS)
                CampaignView.BASICS -> { if (app.route == Route.CAMPAIGN_TERMS) app.back(); if (app.route != Route.CAMPAIGN_FORM) app.go(Route.CAMPAIGN_FORM) }
                CampaignView.TERMS -> app.go(Route.CAMPAIGN_TERMS)
                CampaignView.DETAIL -> app.go(Route.CAMPAIGN_DETAIL)
            }
            brandCampaigns.consumeNavigation()
        }
    }
    LaunchedEffect(identityUi.showSocial) {
        if (identityUi.showSocial && app.role == UserRole.CREATOR) { app.go(Route.SOCIAL_ACCOUNTS); creatorIdentity.consumeSocialNavigation() }
    }
    LaunchedEffect(app.route, identityUi.ownerId, identityUi.expiresAt) {
        when (app.route) {
            Route.CREATOR_PROFILE -> if (app.role == UserRole.CREATOR) creatorIdentity.loadProfile()
            Route.SOCIAL_ACCOUNTS -> if (app.role == UserRole.CREATOR) creatorIdentity.loadSocialAccounts()
            else -> Unit
        }
    }
    LaunchedEffect(app.route, campaignUi.ownerId, campaignUi.expiresAt) {
        if (app.route == Route.BRAND_CAMPAIGNS && app.role == UserRole.BRAND) brandCampaigns.loadCampaigns(campaignUi.campaigns.page?.page ?: 0)
    }
    val home = if (app.role == UserRole.BRAND) Route.BRAND_HOME else Route.CREATOR_HOME
    BackHandler(enabled = app.route != home) {
        if (app.role == UserRole.BRAND && app.route == Route.CAMPAIGN_TERMS) brandCampaigns.backToBasics() else app.back()
    }
    val tabs = if (app.role == UserRole.BRAND) listOf(
        Triple("Inicio", "⌂", Route.BRAND_HOME), Triple("Campañas", "▣", Route.BRAND_CAMPAIGNS), Triple("Colaborar", "◇", Route.COLLABORATIONS), Triple("Perfil", "○", Route.BRAND_PROFILE)
    ) else listOf(
        Triple("Inicio", "⌂", Route.CREATOR_HOME), Triple("Explorar", "⌕", Route.CAMPAIGN_SEARCH), Triple("Colaborar", "◇", Route.COLLABORATIONS), Triple("Perfil", "○", Route.CREATOR_PROFILE)
    )
    Scaffold(topBar = {
        Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${app.authenticatedAccount?.name} • ${if (app.role == UserRole.BRAND) "Empresa" else "Creador"}",
                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = onSignOut) { Text("Cerrar sesión") }
            }
            identityUi.externalNotice?.let { Text(it, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelSmall) }
        }
    }, bottomBar = {
        NavigationBar {
            tabs.forEach { (label, icon, destination) ->
                NavigationBarItem(selected = app.route == destination, onClick = { app.go(destination) }, icon = { Text(icon) }, label = { Text(label) })
            }
        }
    }) { padding ->
        androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
            when (app.route) {
                Route.BRAND_HOME -> HomeScreen(account, onCampaigns = { app.go(Route.BRAND_CAMPAIGNS) },
                    onProfile = { app.go(Route.BRAND_PROFILE) }, summary = { ActivityDashboardPanel(dashboardUi, dashboard::refresh) }, onBilling = { app.go(Route.PAYMENT_METHODS) })
                Route.CREATOR_HOME -> HomeScreen(account, onCampaigns = { app.go(Route.CAMPAIGN_SEARCH) },
                    onProfile = { app.go(Route.CREATOR_PROFILE) }, onApplications = { app.go(Route.MY_APPLICATIONS) },
                    summary = { ActivityDashboardPanel(dashboardUi, dashboard::refresh) }, onBilling = { app.go(Route.PAYMENT_METHODS) }) {
                    CreatorOpportunitiesPanel(discoveryUi.opportunities, discoveryUi.now, campaignDiscovery::openDetails,
                        onRetry = { campaignDiscovery.loadOpportunities(force = true) }, onExplore = { app.go(Route.CAMPAIGN_SEARCH) })
                }
                Route.BRAND_PROFILE -> BrandProfileRoute(session, brandProfile, app::back)
                Route.CREATOR_PROFILE -> CreatorProfileScreen(identityUi.profile, creatorIdentity::editProfile,
                    creatorIdentity::saveProfile, onReload = { creatorIdentity.loadProfile(force = true) },
                    onDiscard = creatorIdentity::discardChanges, onRefreshAccount = creatorIdentity::refreshAccountName,
                    onSocial = { app.go(Route.SOCIAL_ACCOUNTS) }, onBack = app::back)
                Route.SOCIAL_ACCOUNTS -> LinkedSocialAccountsScreen(identityUi.social, creatorIdentity::startAuthorization,
                    creatorIdentity::loadSocialAccounts, creatorIdentity::checkAuthorization, creatorIdentity::reopenBrowser,
                    creatorIdentity::forgetAttempt, app::back)
                Route.CAMPAIGN_SEARCH -> CampaignExploreScreen(discoveryUi, campaignDiscovery::editFilters, campaignDiscovery::applyFilters,
                    campaignDiscovery::clearFilters, campaignDiscovery::retrySearch, campaignDiscovery::refreshSearch,
                    campaignDiscovery::nextPage, campaignDiscovery::previousPage, campaignDiscovery::openDetails, app::back)
                Route.CAMPAIGN_DETAIL -> if (app.role == UserRole.BRAND) OwnedCampaignDetailScreen(campaignUi.detail,
                    onRetry = { campaignUi.detail.id?.let(brandCampaigns::openDetails) }, onEdit = brandCampaigns::editSelected,
                    onDiscard = { brandCampaigns.discardOrClose(true) }, onClose = { brandCampaigns.discardOrClose(false) }, onBack = app::back,
                    onApplicants = { campaignUi.detail.details?.let { if (applicants.openCampaign(it)) app.go(Route.APPLICANTS) } })
                    else CreatorCampaignDetailScreen(discoveryUi.detail, discoveryUi.now,
                        onRefresh = { campaignDiscovery.refreshDetail(force = true) }, onBack = app::back,
                        onProposal = ownApplications::beginProposal, onApplications = { app.go(Route.MY_APPLICATIONS) })
                Route.APPLICATION_FORM -> OwnApplicationFormScreen(applicationsUi.form, applicationsUi.now, ownApplications::editMessage,
                    ownApplications::confirmRequirement, ownApplications::submit, ownApplications::saveMessage, ownApplications::verifyForm,
                    ownApplications::useLatest, onList = { app.go(Route.MY_APPLICATIONS) }, onBack = app::back)
                Route.MY_APPLICATIONS -> OwnApplicationsScreen(applicationsUi.list, ownApplications::openDetails, ownApplications::retryList,
                    ownApplications::nextPage, ownApplications::previousPage, onExplore = { app.go(Route.CAMPAIGN_SEARCH) }, onBack = app::back)
                Route.APPLICATION_DETAIL -> OwnApplicationDetailScreen(applicationsUi.detail, ownApplications::editSelected, ownApplications::cancelSelected,
                    ownApplications::verifySelected, campaignDiscovery::openDetails, onList = { app.go(Route.MY_APPLICATIONS) }, onBack = app::back,
                    onAgreement = { if (collaborations.propose(it)) app.go(Route.COLLABORATIONS) })
                Route.BRAND_CAMPAIGNS -> OwnCampaignsScreen(campaignUi.campaigns, campaignUi.editor, brandCampaigns::openEditor,
                    brandCampaigns::newDraft, brandCampaigns::openDetails, brandCampaigns::loadCampaigns, app::back)
                Route.CAMPAIGN_FORM -> CampaignBasicsScreen(campaignUi.editor, brandCampaigns::editBasics, brandCampaigns::continueToConditions,
                    onSave = { brandCampaigns.prepare(PreparationGoal.BASIC_DRAFT) }, onCheck = brandCampaigns::checkServer, onBack = app::back, onReload = brandCampaigns::reloadEditor)
                Route.CAMPAIGN_TERMS -> CampaignConditionsScreen(campaignUi.editor, brandCampaigns::editConditions,
                    brandCampaigns::addRequirement, brandCampaigns::addDeliverable,
                    onSave = { brandCampaigns.prepare(PreparationGoal.CONDITIONS) }, onPublish = { brandCampaigns.prepare(PreparationGoal.PUBLICATION) },
                    onCheck = brandCampaigns::checkServer, onReload = brandCampaigns::reloadEditor,
                    onList = { app.go(Route.BRAND_CAMPAIGNS) }, onBack = brandCampaigns::backToBasics)
                Route.APPLICANTS -> EvaluationListScreen(evaluation, applicants::loadPage, applicants::filter,
                    onOpen = { if (applicants.openApplicant(it)) app.go(Route.APPLICANT_DETAIL) }, onBack = app::back)
                Route.APPLICANT_DETAIL -> EvaluationDetailScreen(evaluation, applicants::refreshDetail,
                    applicants::decide, app::back,
                    onAgreement = { if (collaborations.propose(it)) app.go(Route.COLLABORATIONS) })
                Route.COLLABORATIONS, Route.AGREEMENT, Route.COLLABORATION_DETAIL, Route.EVIDENCE_FORM,
                Route.REVIEW_DELIVERABLE, Route.INCIDENTS, Route.INCIDENT_FORM, Route.HISTORY, Route.HISTORY_DETAIL ->
                    CollaborationWorkspace(session, collaborations, app::back, app::openCompensation, app::openResults)
                Route.PAYMENT_METHODS, Route.PAYMENT_FORM, Route.PLANS, Route.SUBSCRIPTION, Route.COMPENSATION -> {
                    val destination = when (app.route) {
                        Route.PAYMENT_METHODS, Route.PAYMENT_FORM -> BillingDestination(BillingTab.METHODS)
                        Route.PLANS, Route.SUBSCRIPTION -> BillingDestination(BillingTab.SUBSCRIPTION)
                        else -> app.compensationCollaborationId?.let { BillingDestination(BillingTab.COMPENSATION, it) }
                    }
                    if (destination != null) BillingWorkspace(session, billing, destination, app::back,
                        onMethods = { app.go(Route.PAYMENT_METHODS) }, onSubscription = { app.go(Route.SUBSCRIPTION) },
                        onIncidents = { id ->
                            collaborations.open(Destination(CollaborationPage.INCIDENTS, id))
                            app.go(Route.COLLABORATIONS)
                        })
                }
                Route.RESULTS -> app.resultsCollaborationId?.let { PerformanceWorkspace(session, it, performance, app::back) }
                else -> HomeScreen(account, onCampaigns = { app.go(if (app.role == UserRole.BRAND) Route.BRAND_CAMPAIGNS else Route.CAMPAIGN_SEARCH) },
                    onProfile = { app.go(if (app.role == UserRole.BRAND) Route.BRAND_PROFILE else Route.CREATOR_PROFILE) },
                    onApplications = { app.go(Route.MY_APPLICATIONS) }, summary = { ActivityDashboardPanel(dashboardUi, dashboard::refresh) },
                    onBilling = { app.go(Route.PAYMENT_METHODS) })
            }
        }
    }
}
