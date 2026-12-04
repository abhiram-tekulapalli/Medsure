package com.example.ui.navigation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppContainer
import com.example.R
import com.example.localization.LocalLocalizedResources
import com.example.localization.tr
import com.example.ui.dashboard.TodayScreen
import com.example.ui.dashboard.TodayViewModel
import com.example.ui.history.HistoryScreen
import com.example.ui.history.HistoryViewModel
import com.example.ui.medicines.AddEditMedicineScreen
import com.example.ui.medicines.MedicineDetailScreen
import com.example.ui.medicines.MedicinesScreen
import com.example.ui.medicines.MedicinesViewModel
import com.example.ui.settings.AboutScreen
import com.example.ui.settings.PrivacyScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.water.WaterScreen
import com.example.ui.water.WaterViewModel
import kotlinx.coroutines.launch

object MedSureRoutes {
    const val ROUTE_TODAY = "today"
    const val ROUTE_MEDICINES = "medicines"
    const val ROUTE_WATER = "water"
    const val ROUTE_SETTINGS = "settings"
    const val ROUTE_ADD_MEDICINE = "add_medicine"
    const val ROUTE_EDIT_MEDICINE = "edit_medicine/{medicineId}"
    const val ROUTE_MEDICINE_DETAIL = "medicine_detail/{medicineId}"
    const val ROUTE_HISTORY = "history"
    const val ROUTE_PRIVACY = "privacy"
    const val ROUTE_ABOUT = "about"

    fun editMedicine(id: Long) = "edit_medicine/$id"
    fun medicineDetail(id: Long) = "medicine_detail/$id"
}

private data class TopLevelDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TOP_LEVEL_DESTINATIONS = listOf(
    TopLevelDestination(
        route = MedSureRoutes.ROUTE_TODAY,
        labelRes = R.string.nav_today,
        selectedIcon = Icons.Filled.Today,
        unselectedIcon = Icons.Outlined.Today,
        testTag = "nav_today"
    ),
    TopLevelDestination(
        route = MedSureRoutes.ROUTE_MEDICINES,
        labelRes = R.string.nav_medicines,
        selectedIcon = Icons.Filled.Medication,
        unselectedIcon = Icons.Outlined.Medication,
        testTag = "nav_medicines"
    ),
    TopLevelDestination(
        route = MedSureRoutes.ROUTE_WATER,
        labelRes = R.string.nav_water,
        selectedIcon = Icons.Filled.WaterDrop,
        unselectedIcon = Icons.Outlined.WaterDrop,
        testTag = "nav_water"
    ),
    TopLevelDestination(
        route = MedSureRoutes.ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings"
    )
)

@Composable
fun MedSureAppShell(
    container: AppContainer,
    pendingTabRoute: String? = null,
    onPendingTabConsumed: () -> Unit = {},
    permissionRefreshTick: Int = 0
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalLocalizedResources.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val todayViewModel: TodayViewModel = viewModel(factory = TodayViewModel.factory(container))
    val medicinesViewModel: MedicinesViewModel = viewModel(factory = MedicinesViewModel.factory(container))
    val waterViewModel: WaterViewModel = viewModel(factory = WaterViewModel.factory(container))
    val historyViewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.factory(container))
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container))

    var showNotificationRationale by remember { mutableStateOf(false) }
    var showExactAlarmRationale by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        todayViewModel.refreshState(force = true)
        waterViewModel.refreshState()
        settingsViewModel.refreshPermissions()
    }

    // Refresh permission states and lazily sweep statuses whenever user returns to app
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                todayViewModel.refreshState(force = false)
                waterViewModel.refreshState()
                settingsViewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun showSnackbar(message: String) {
        scope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    fun requestNotificationsWithExplanation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            showNotificationRationale = true
        } else {
            openAppNotificationSettings(context)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showTopLevelNav = currentRoute in setOf(
        MedSureRoutes.ROUTE_TODAY,
        MedSureRoutes.ROUTE_MEDICINES,
        MedSureRoutes.ROUTE_WATER,
        MedSureRoutes.ROUTE_SETTINGS
    )

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(pendingTabRoute) {
        val target = pendingTabRoute ?: return@LaunchedEffect
        navigateTopLevel(target)
        onPendingTabConsumed()
    }

    LaunchedEffect(permissionRefreshTick) {
        if (permissionRefreshTick > 0) {
            todayViewModel.refreshState(force = true)
            waterViewModel.refreshState()
            settingsViewModel.refreshPermissions()
        }
    }

    val topLevelRoutes = remember {
        setOf(
            MedSureRoutes.ROUTE_TODAY,
            MedSureRoutes.ROUTE_MEDICINES,
            MedSureRoutes.ROUTE_WATER,
            MedSureRoutes.ROUTE_SETTINGS
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = if (!showTopLevelNav) {
                            Modifier
                                .navigationBarsPadding()
                                .imePadding()
                        } else {
                            Modifier
                        }
                    )
                },
                bottomBar = {
                    if (showTopLevelNav && !useNavigationRail) {
                        Column {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                tonalElevation = 0.dp
                            ) {
                                TOP_LEVEL_DESTINATIONS.forEach { dest ->
                                    val selected = currentRoute == dest.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTopLevel(dest.route) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = tr(dest.labelRes)
                                            )
                                        },
                                        label = { Text(tr(dest.labelRes)) },
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                val topLevelContentModifier = if (useNavigationRail) {
                    Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.End + WindowInsetsSides.Bottom
                        )
                    )
                } else {
                    Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                        )
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                ) {
                    if (showTopLevelNav && useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ) {
                            TOP_LEVEL_DESTINATIONS.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = tr(dest.labelRes)
                                        )
                                    },
                                    label = { Text(tr(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                        VerticalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = MedSureRoutes.ROUTE_TODAY,
                            enterTransition = {
                                if (initialState.destination.route in topLevelRoutes &&
                                    targetState.destination.route in topLevelRoutes
                                ) {
                                    fadeIn(animationSpec = tween(120))
                                } else {
                                    fadeIn(animationSpec = tween(180)) +
                                        slideInHorizontally(animationSpec = tween(180)) { it / 12 }
                                }
                            },
                            exitTransition = {
                                if (initialState.destination.route in topLevelRoutes &&
                                    targetState.destination.route in topLevelRoutes
                                ) {
                                    fadeOut(animationSpec = tween(100))
                                } else {
                                    fadeOut(animationSpec = tween(140))
                                }
                            },
                            popEnterTransition = {
                                fadeIn(animationSpec = tween(140))
                            },
                            popExitTransition = {
                                fadeOut(animationSpec = tween(160)) +
                                    slideOutHorizontally(animationSpec = tween(160)) { it / 12 }
                            }
                        ) {
                            composable(MedSureRoutes.ROUTE_TODAY) {
                                TodayScreen(
                                    viewModel = todayViewModel,
                                    onAddMedicine = {
                                        navController.navigate(MedSureRoutes.ROUTE_ADD_MEDICINE)
                                    },
                                    onOpenHistory = {
                                        navController.navigate(MedSureRoutes.ROUTE_HISTORY)
                                    },
                                    onRequestNotificationPermission = {
                                        requestNotificationsWithExplanation()
                                    },
                                    onOpenExactAlarmSettings = {
                                        showExactAlarmRationale = true
                                    },
                                    onShowSnackbar = ::showSnackbar,
                                    modifier = topLevelContentModifier
                                )
                            }

                            composable(MedSureRoutes.ROUTE_MEDICINES) {
                                MedicinesScreen(
                                    viewModel = medicinesViewModel,
                                    onAddMedicine = {
                                        navController.navigate(MedSureRoutes.ROUTE_ADD_MEDICINE)
                                    },
                                    onOpenDetail = { id ->
                                        navController.navigate(MedSureRoutes.medicineDetail(id))
                                    },
                                    modifier = topLevelContentModifier
                                )
                            }

                            composable(MedSureRoutes.ROUTE_WATER) {
                                WaterScreen(
                                    viewModel = waterViewModel,
                                    onRequestNotificationPermission = {
                                        requestNotificationsWithExplanation()
                                    },
                                    onShowSnackbar = ::showSnackbar,
                                    modifier = topLevelContentModifier
                                )
                            }

                            composable(MedSureRoutes.ROUTE_SETTINGS) {
                                SettingsScreen(
                                    viewModel = settingsViewModel,
                                    onRequestNotificationPermission = {
                                        requestNotificationsWithExplanation()
                                    },
                                    onOpenNotificationSettings = {
                                        openAppNotificationSettings(context)
                                    },
                                    onOpenExactAlarmSettings = {
                                        showExactAlarmRationale = true
                                    },
                                    onOpenFullScreenIntentSettings = {
                                        openFullScreenIntentSettings(context)
                                    },
                                    onOpenPrivacy = {
                                        navController.navigate(MedSureRoutes.ROUTE_PRIVACY)
                                    },
                                    onOpenAbout = {
                                        navController.navigate(MedSureRoutes.ROUTE_ABOUT)
                                    },
                                    onShowSnackbar = ::showSnackbar,
                                    modifier = topLevelContentModifier
                                )
                            }

                            composable(MedSureRoutes.ROUTE_ADD_MEDICINE) {
                                AddEditMedicineScreen(
                                    medicineId = null,
                                    viewModel = medicinesViewModel,
                                    onBack = { navController.popBackStack() },
                                    onSaved = {
                                        showSnackbar(resources.getString(R.string.medicine_saved_feedback))
                                        navController.popBackStack()
                                        if (!container.notificationClient.hasNotificationPermission()) {
                                            requestNotificationsWithExplanation()
                                        }
                                    }
                                )
                            }

                        composable(
                            route = MedSureRoutes.ROUTE_EDIT_MEDICINE,
                            arguments = listOf(navArgument("medicineId") { type = NavType.LongType })
                        ) { entry ->
                            val id = entry.arguments?.getLong("medicineId") ?: return@composable
                            AddEditMedicineScreen(
                                medicineId = id,
                                viewModel = medicinesViewModel,
                                onBack = { navController.popBackStack() },
                                onSaved = {
                                    showSnackbar(resources.getString(R.string.medicine_updated_feedback))
                                    navController.popBackStack()
                                }
                            )
                        }

                        composable(
                            route = MedSureRoutes.ROUTE_MEDICINE_DETAIL,
                            arguments = listOf(navArgument("medicineId") { type = NavType.LongType })
                        ) { entry ->
                            val id = entry.arguments?.getLong("medicineId") ?: return@composable
                            MedicineDetailScreen(
                                medicineId = id,
                                viewModel = medicinesViewModel,
                                onBack = { navController.popBackStack() },
                                onEdit = { editId ->
                                    navController.navigate(MedSureRoutes.editMedicine(editId))
                                },
                                onShowSnackbar = ::showSnackbar
                            )
                        }

                        composable(MedSureRoutes.ROUTE_HISTORY) {
                            HistoryScreen(
                                viewModel = historyViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(MedSureRoutes.ROUTE_PRIVACY) {
                            PrivacyScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(MedSureRoutes.ROUTE_ABOUT) {
                            AboutScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
    }

    // Localized Notification Permission Explanation Dialog
    if (showNotificationRationale) {
        AlertDialog(
            onDismissRequest = { showNotificationRationale = false },
            title = { Text(tr(R.string.permission_rationale_title)) },
            text = { Text(tr(R.string.permission_rationale_body)) },
            dismissButton = {
                TextButton(onClick = { showNotificationRationale = false }) {
                    Text(tr(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNotificationRationale = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            openAppNotificationSettings(context)
                        }
                    }
                ) {
                    Text(tr(R.string.permission_notifications_grant))
                }
            }
        )
    }

    // Localized Exact Alarm Permission Explanation Dialog
    if (showExactAlarmRationale) {
        AlertDialog(
            onDismissRequest = { showExactAlarmRationale = false },
            title = { Text(tr(R.string.permission_exact_rationale_title)) },
            text = { Text(tr(R.string.permission_exact_rationale_body)) },
            dismissButton = {
                TextButton(onClick = { showExactAlarmRationale = false }) {
                    Text(tr(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExactAlarmRationale = false
                        openExactAlarmSettings(context)
                    }
                ) {
                    Text(tr(R.string.permission_exact_alarm_open_settings))
                }
            }
        )
    }
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = "package:${context.packageName}".toUri()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    } else {
        openAppNotificationSettings(context)
    }
}

private fun openFullScreenIntentSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
            data = "package:${context.packageName}".toUri()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            openAppNotificationSettings(context)
        }
    } else {
        openAppNotificationSettings(context)
    }
}
