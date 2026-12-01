package com.rexity.mobilestudio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rexity.mobilestudio.core.designsystem.MobileStudioTheme
import com.rexity.mobilestudio.core.model.StudioProject
import com.rexity.mobilestudio.core.model.StudioSettings
import com.rexity.mobilestudio.core.storage.ProjectRepository
import com.rexity.mobilestudio.core.storage.SettingsRepository
import com.rexity.mobilestudio.feature.dashboard.DashboardScreen
import com.rexity.mobilestudio.feature.settings.SettingsScreen
import com.rexity.mobilestudio.feature.studio.StudioViewModel
import com.rexity.mobilestudio.feature.studio.StudioWorkspaceScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val projectRepo = ProjectRepository(applicationContext)
        val settingsRepo = SettingsRepository(applicationContext)

        setContent {
            val scope = rememberCoroutineScope()
            var settings by remember {
                mutableStateOf(
                    runCatching { settingsRepo.loadSettings() }.getOrDefault(StudioSettings())
                )
            }
            var projects by remember { mutableStateOf<List<StudioProject>>(emptyList()) }
            var storageMb by remember {
                mutableDoubleStateOf(
                    runCatching { settingsRepo.computeStorageUsageMb() }.getOrDefault(0.0)
                )
            }

            fun refreshProjects() {
                scope.launch {
                    projects = runCatching { projectRepo.listProjects() }.getOrDefault(emptyList())
                    storageMb = runCatching { settingsRepo.computeStorageUsageMb() }.getOrDefault(0.0)
                }
            }

            LaunchedEffect(Unit) {
                refreshProjects()
            }

            val navController = rememberNavController()
            val studioViewModel: StudioViewModel = viewModel(
                factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        return StudioViewModel(projectRepo) as T
                    }
                }
            )

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_STOP) {
                        studioViewModel.saveNow()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            MobileStudioTheme(
                mode = settings.themeMode,
                accentColor = settings.accentColor()
            ) {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = "dashboard",
                        modifier = Modifier.padding(innerPadding)
                    ) {
                        composable("dashboard") {
                            DashboardScreen(
                                projects = projects,
                                onOpenProject = { proj ->
                                    studioViewModel.openProject(proj)
                                    navController.navigate("studio")
                                },
                                onCreateProject = { name, template ->
                                    scope.launch {
                                        val created = projectRepo.createProject(name, template)
                                        refreshProjects()
                                        studioViewModel.openProject(created)
                                        navController.navigate("studio")
                                    }
                                },
                                onImportProject = { uri ->
                                    scope.launch {
                                        projectRepo.importFromUri(uri, "Imported Place")
                                        refreshProjects()
                                    }
                                },
                                onRenameProject = { id, newName ->
                                    scope.launch {
                                        projectRepo.renameProject(id, newName)
                                        refreshProjects()
                                    }
                                },
                                onDuplicateProject = { id ->
                                    scope.launch {
                                        projectRepo.duplicateProject(id)
                                        refreshProjects()
                                    }
                                },
                                onDeleteProject = { id ->
                                    scope.launch {
                                        projectRepo.deleteProject(id)
                                        refreshProjects()
                                    }
                                },
                                onBackupProject = { proj ->
                                    scope.launch {
                                        projectRepo.createBackup(proj)
                                        refreshProjects()
                                    }
                                },
                                onOpenSettings = { navController.navigate("settings") }
                            )
                        }

                        composable("studio") {
                            StudioWorkspaceScreen(
                                viewModel = studioViewModel,
                                onNavigateBack = {
                                    refreshProjects()
                                    navController.popBackStack("dashboard", inclusive = false)
                                }
                            )
                        }

                        composable("settings") {
                            SettingsScreen(
                                settings = settings,
                                storageUsageMb = storageMb,
                                onUpdateSettings = { updated ->
                                    settings = updated
                                    settingsRepo.saveSettings(updated)
                                },
                                onBackupAllProjects = {
                                    scope.launch {
                                        projects.forEach { projectRepo.createBackup(it) }
                                        storageMb = settingsRepo.computeStorageUsageMb()
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
