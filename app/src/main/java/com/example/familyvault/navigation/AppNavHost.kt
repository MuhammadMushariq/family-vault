package com.example.familyvault.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.familyvault.core.session.SessionStore
import com.example.familyvault.feature.auth.AuthScreen
import com.example.familyvault.feature.family.CreateFamilyScreen
import com.example.familyvault.feature.family.FamilyCreatedScreen
import com.example.familyvault.feature.family.FamilySetupScreen
import com.example.familyvault.feature.family.JoinFamilyScreen
import com.example.familyvault.feature.home.MainScreen
import com.example.familyvault.feature.memory.MemoryDetailScreen
import com.example.familyvault.feature.memory.UploadMemoryScreen
import com.example.familyvault.feature.tree.AddRelativeScreen
import com.example.familyvault.feature.stories.RecordStoryScreen
import com.example.familyvault.feature.stories.SaveStoryScreen
import com.example.familyvault.feature.stories.StoryPlayerScreen
import com.example.familyvault.feature.people.PersonEditScreen
import com.example.familyvault.feature.people.PersonProfileScreen
import com.example.familyvault.feature.splash.SplashScreen
import com.example.familyvault.feature.recipes.AddRecipeScreen
import com.example.familyvault.feature.documents.DocumentCategoryScreen
import com.example.familyvault.feature.family.MembersScreen
import com.example.familyvault.feature.family.FamilySettingsScreen
import com.example.familyvault.feature.activity.ActivityScreen
import com.example.familyvault.feature.activity.ActivityTarget
import com.example.familyvault.feature.activity.SearchScreen
import com.example.familyvault.feature.account.MyAccountScreen
import com.example.familyvault.feature.account.HelpScreen
import com.example.familyvault.feature.documents.DocumentDetailScreen
import com.example.familyvault.feature.documents.DocumentViewerScreen
import com.example.familyvault.feature.documents.UploadDocumentScreen
import com.example.familyvault.feature.recipes.CookingModeScreen
import com.example.familyvault.feature.recipes.RecipeDetailScreen

/** Navigate and wipe the back stack (e.g. after login, so Back doesn't return to the login form). */
fun NavController.navigateClearing(route: Any) = navigate(route) {
    popUpTo(graph.id) { inclusive = true }
    launchSingleTop = true
}

/** Opens whatever an Activity or Search result points at. */
private fun NavController.open(target: ActivityTarget) = when (target) {
    is ActivityTarget.Memory -> navigate(MemoryDetailRoute(target.id))
    is ActivityTarget.Story -> navigate(StoryPlayerRoute(target.id))
    is ActivityTarget.Recipe -> navigate(RecipeDetailRoute(target.id))
    is ActivityTarget.Document -> navigate(DocumentDetailRoute(target.id))
    is ActivityTarget.Person -> navigate(PersonProfileRoute(target.id))
    ActivityTarget.Members -> navigate(MembersRoute)
}

@Composable
fun AppNavHost(session: SessionStore) {
    val nav = rememberNavController()

    // If the session can't be refreshed anymore, send the user back to the login screen.
    LaunchedEffect(Unit) {
        session.sessionExpired.collect { nav.navigateClearing(AuthRoute()) }
    }

    // After login: people without a family set one up first; everyone else goes to the archive.
    val afterLogin: (hasFamily: Boolean) -> Unit = { hasFamily ->
        nav.navigateClearing(if (hasFamily) MainRoute else FamilySetupRoute)
    }

    NavHost(navController = nav, startDestination = SplashRoute) {
        composable<SplashRoute> {
            SplashScreen(
                onLoggedOut = { nav.navigateClearing(AuthRoute()) },
                onReady = afterLogin,
            )
        }
        composable<AuthRoute> { entry ->
            AuthScreen(startWithRegister = entry.toRoute<AuthRoute>().startWithRegister, onAuthenticated = afterLogin)
        }
        composable<FamilySetupRoute> {
            FamilySetupScreen(
                onCreate = { nav.navigate(CreateFamilyRoute) },
                onJoin = { nav.navigate(JoinFamilyRoute) },
                onLoggedOut = { nav.navigateClearing(AuthRoute()) },
            )
        }
        composable<CreateFamilyRoute> {
            CreateFamilyScreen(
                onBack = { nav.popBackStack() },
                onCreated = { familyId -> nav.navigateClearing(FamilyCreatedRoute(familyId)) },
            )
        }
        composable<FamilyCreatedRoute> {
            FamilyCreatedScreen(onContinue = { nav.navigateClearing(MainRoute) })
        }
        composable<JoinFamilyRoute> {
            JoinFamilyScreen(
                onBack = { nav.popBackStack() },
                onJoined = { nav.navigateClearing(MainRoute) },
                onCreateInstead = {
                    nav.navigate(CreateFamilyRoute) { popUpTo<JoinFamilyRoute> { inclusive = true } }
                },
            )
        }
        composable<MainRoute> {
            MainScreen(
                onAddPhoto = { nav.navigate(UploadMemoryRoute()) },
                onAddPerson = { nav.navigate(PersonEditRoute()) },
                onOpenPerson = { id -> nav.navigate(PersonProfileRoute(id)) },
                onOpenMemory = { id -> nav.navigate(MemoryDetailRoute(id)) },
                onAddRelative = { id, relation -> nav.navigate(AddRelativeRoute(id, relation.name)) },
                onRecordStory = { nav.navigate(RecordStoryRoute()) },
                onOpenStory = { id -> nav.navigate(StoryPlayerRoute(id)) },
                onImportedStory = { route -> nav.navigate(route) },
                onAddRecipe = { nav.navigate(AddRecipeRoute()) },
                onOpenRecipe = { id -> nav.navigate(RecipeDetailRoute(id)) },
                onUploadDocument = { nav.navigate(UploadDocumentRoute()) },
                onOpenDocumentCategory = { c -> nav.navigate(DocumentCategoryRoute(c.name)) },
                onOpenDocument = { id -> nav.navigate(DocumentDetailRoute(id)) },
                onSearch = { nav.navigate(SearchRoute) },
                onOpenActivity = { nav.navigate(ActivityRoute) },
                onOpenMembers = { nav.navigate(MembersRoute) },
                onOpenFamilySettings = { nav.navigate(FamilySettingsRoute) },
                onOpenAccount = { nav.navigate(MyAccountRoute) },
                onOpenHelp = { nav.navigate(HelpRoute) },
                // Rebuild the main screen so every tab loads the newly opened family.
                onSwitchedFamily = { nav.navigateClearing(MainRoute) },
                onCreateFamily = { nav.navigate(CreateFamilyRoute) },
                onJoinFamily = { nav.navigate(JoinFamilyRoute) },
                onLoggedOut = { nav.navigateClearing(AuthRoute()) },
            )
        }
        composable<RecordStoryRoute> {
            RecordStoryScreen(
                onClose = { nav.popBackStack() },
                // The recorder screen is replaced by the save form, so Back doesn't return to an empty recorder.
                onFinished = { route -> nav.navigate(route) { popUpTo<RecordStoryRoute> { inclusive = true } } },
            )
        }
        composable<SaveStoryRoute> {
            SaveStoryScreen(
                onSaved = { id ->
                    val editing = nav.currentBackStackEntry?.toRoute<SaveStoryRoute>()?.recordingId != null
                    if (editing) nav.popBackStack()
                    else nav.navigate(StoryPlayerRoute(id)) { popUpTo<SaveStoryRoute> { inclusive = true } }
                },
                onClose = { nav.popBackStack() },
            )
        }
        composable<StoryPlayerRoute> {
            StoryPlayerScreen(
                onBack = { nav.popBackStack() },
                onEdit = { id -> nav.navigate(SaveStoryRoute(recordingId = id)) },
                onOpenPerson = { id -> nav.navigate(PersonProfileRoute(id)) },
            )
        }
        composable<UploadMemoryRoute> {
            UploadMemoryScreen(onClose = { nav.popBackStack() })
        }
        composable<MemoryDetailRoute> {
            MemoryDetailScreen(
                onBack = { nav.popBackStack() },
                onEdit = { id -> nav.navigate(UploadMemoryRoute(memoryId = id)) },
                onOpenPerson = { id -> nav.navigate(PersonProfileRoute(id)) },
            )
        }
        composable<AddRelativeRoute> {
            AddRelativeScreen(onDone = { nav.popBackStack() })
        }
        composable<PersonEditRoute> {
            PersonEditScreen(onDone = { nav.popBackStack() })
        }
        composable<PersonProfileRoute> {
            PersonProfileScreen(
                onBack = { nav.popBackStack() },
                onEdit = { id -> nav.navigate(PersonEditRoute(id)) },
                onOpenPerson = { id -> nav.navigate(PersonProfileRoute(id)) },
                onOpenMemory = { id -> nav.navigate(MemoryDetailRoute(id)) },
                onAddRelative = { id, relation -> nav.navigate(AddRelativeRoute(id, relation.name)) },
                onOpenStory = { id -> nav.navigate(StoryPlayerRoute(id)) },
                onRecordWith = { id -> nav.navigate(RecordStoryRoute(speakerId = id)) },
                onOpenRecipe = { id -> nav.navigate(RecipeDetailRoute(id)) },
                onAddRecipeFor = { id -> nav.navigate(AddRecipeRoute(contributorId = id)) },
                onOpenDocument = { id -> nav.navigate(DocumentDetailRoute(id)) },
                onAddDocumentFor = { id -> nav.navigate(UploadDocumentRoute(personId = id)) },
            )
        }
        composable<RecipeDetailRoute> {
            RecipeDetailScreen(
                onBack = { nav.popBackStack() },
                onEdit = { id -> nav.navigate(AddRecipeRoute(recipeId = id)) },
                onStartCooking = { id -> nav.navigate(CookingModeRoute(id)) },
                onOpenPerson = { id -> nav.navigate(PersonProfileRoute(id)) },
            )
        }
        composable<AddRecipeRoute> {
            AddRecipeScreen(
                onSaved = { id ->
                    val editing = nav.currentBackStackEntry?.toRoute<AddRecipeRoute>()?.recipeId != null
                    if (editing) nav.popBackStack()
                    else nav.navigate(RecipeDetailRoute(id)) { popUpTo<AddRecipeRoute> { inclusive = true } }
                },
                onClose = { nav.popBackStack() },
            )
        }
        composable<DocumentCategoryRoute> {
            DocumentCategoryScreen(
                onBack = { nav.popBackStack() },
                onOpenDocument = { id -> nav.navigate(DocumentDetailRoute(id)) },
                onUpload = { c -> nav.navigate(UploadDocumentRoute(category = c.name)) },
            )
        }
        composable<DocumentDetailRoute> {
            DocumentDetailScreen(
                onBack = { nav.popBackStack() },
                onEdit = { id -> nav.navigate(UploadDocumentRoute(documentId = id)) },
                onOpenPerson = { id -> nav.navigate(PersonProfileRoute(id)) },
                onViewFull = { id, version -> nav.navigate(DocumentViewerRoute(id, version)) },
            )
        }
        composable<UploadDocumentRoute> {
            UploadDocumentScreen(
                onSaved = { id ->
                    val editing = nav.currentBackStackEntry?.toRoute<UploadDocumentRoute>()?.documentId != null
                    if (editing) nav.popBackStack()
                    else nav.navigate(DocumentDetailRoute(id)) { popUpTo<UploadDocumentRoute> { inclusive = true } }
                },
                onClose = { nav.popBackStack() },
            )
        }
        composable<DocumentViewerRoute> {
            DocumentViewerScreen(onClose = { nav.popBackStack() })
        }
        composable<MembersRoute> {
            MembersScreen(onBack = { nav.popBackStack() }, onOpenPerson = { id -> nav.navigate(PersonProfileRoute(id)) })
        }
        composable<FamilySettingsRoute> {
            FamilySettingsScreen(
                onBack = { nav.popBackStack() },
                // After leaving or deleting: open your next family, or set one up if none is left.
                onLeftFamily = { next -> nav.navigateClearing(if (next != null) MainRoute else FamilySetupRoute) },
            )
        }
        composable<ActivityRoute> {
            ActivityScreen(onBack = { nav.popBackStack() }, onOpen = { nav.open(it) })
        }
        composable<SearchRoute> {
            SearchScreen(onBack = { nav.popBackStack() }, onOpen = { nav.open(it) })
        }
        composable<MyAccountRoute> {
            MyAccountScreen(
                onBack = { nav.popBackStack() },
                onOpenPerson = { id -> nav.navigate(PersonProfileRoute(id)) },
                onLoggedOut = { nav.navigateClearing(AuthRoute()) },
            )
        }
        composable<HelpRoute> { HelpScreen(onBack = { nav.popBackStack() }) }
        composable<CookingModeRoute> {
            CookingModeScreen(onClose = { nav.popBackStack() })
        }
    }
}
