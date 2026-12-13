package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.navigation.ProductsRoute
import com.example.ui.navigation.ReceiptDetailRoute
import com.example.ui.navigation.ReceiptsRoute
import com.example.ui.navigation.ScanReceiptRoute
import com.example.ui.navigation.ShoppingListRoute
import com.example.ui.screens.ProductsScreen
import com.example.ui.screens.ReceiptDetailScreen
import com.example.ui.screens.ReceiptsScreen
import com.example.ui.screens.ScanReceiptScreen
import com.example.ui.screens.ShoppingListScreen
import com.example.ui.theme.ReceiptLedgerTheme
import com.example.ui.viewmodel.AppViewModelFactory
import com.example.ui.viewmodel.ReceiptsViewModel
import com.example.ui.viewmodel.ScanReceiptViewModel
import com.example.ui.viewmodel.ShoppingListViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            ReceiptLedgerTheme {
                ReceiptLedgerApp()
            }
        }
    }
}

private data class TopLevelDestination(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val testTag: String
)

@Composable
fun ReceiptLedgerApp() {
    val context = LocalContext.current
    val factory = remember(context) { AppViewModelFactory(context) }

    val shoppingListViewModel: ShoppingListViewModel = viewModel(factory = factory)
    val receiptsViewModel: ReceiptsViewModel = viewModel(factory = factory)
    val scanReceiptViewModel: ScanReceiptViewModel = viewModel(factory = factory)

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val topDestinations = remember {
        listOf(
            TopLevelDestination(
                route = ShoppingListRoute,
                labelRes = R.string.nav_shopping_list,
                selectedIcon = Icons.Filled.Checklist,
                unselectedIcon = Icons.Outlined.Checklist,
                testTag = "nav_shopping_list"
            ),
            TopLevelDestination(
                route = ReceiptsRoute,
                labelRes = R.string.nav_receipts,
                selectedIcon = Icons.Filled.ReceiptLong,
                unselectedIcon = Icons.Outlined.ReceiptLong,
                testTag = "nav_receipts"
            ),
            TopLevelDestination(
                route = ProductsRoute,
                labelRes = R.string.nav_products,
                selectedIcon = Icons.Filled.Inventory2,
                unselectedIcon = Icons.Outlined.Inventory2,
                testTag = "nav_products"
            )
        )
    }

    val isTopLevelRoute = currentDestination?.hierarchy?.any { dest ->
        dest.hasRoute<ShoppingListRoute>() ||
            dest.hasRoute<ReceiptsRoute>() ||
            dest.hasRoute<ProductsRoute>()
    } ?: true

    val navigateTopLevel: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp && isTopLevelRoute

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    topDestinations.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.hasRoute(dest.route::class)
                        } == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(dest.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes)
                                )
                            },
                            label = { Text(stringResource(dest.labelRes)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                floatingActionButton = {
                    if (isTopLevelRoute) {
                        ExtendedFloatingActionButton(
                            onClick = { navController.navigate(ScanReceiptRoute) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_scan_receipt"),
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.DocumentScanner,
                                    contentDescription = null
                                )
                            },
                            text = { Text(stringResource(R.string.action_scan_receipt)) }
                        )
                    }
                },
                bottomBar = {
                    if (isTopLevelRoute && !useNavRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            topDestinations.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any {
                                    it.hasRoute(dest.route::class)
                                } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primary,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = ShoppingListRoute,
                    modifier = if (isTopLevelRoute) {
                        Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    } else {
                        Modifier.fillMaxSize()
                    }
                ) {
                    composable<ShoppingListRoute> {
                        val uiState by shoppingListViewModel.uiState.collectAsStateWithLifecycle()
                        ShoppingListScreen(
                            uiState = uiState,
                            onSearchQueryChange = shoppingListViewModel::updateSearchQuery,
                            onAddProduct = { product ->
                                shoppingListViewModel.addProduct(product)
                                scope.launch {
                                    snackbarHostState.showSnackbar("Added ${product.friendlyName} to list")
                                }
                            },
                            onToggleChecked = shoppingListViewModel::toggleChecked,
                            onIncrement = shoppingListViewModel::incrementQuantity,
                            onDecrement = shoppingListViewModel::decrementQuantity,
                            onRemoveEntry = shoppingListViewModel::removeEntry,
                            onClearChecked = shoppingListViewModel::clearChecked,
                            onClearAll = shoppingListViewModel::clearAll,
                            onNavigateToScan = { navController.navigate(ScanReceiptRoute) }
                        )
                    }

                    composable<ReceiptsRoute> {
                        val receipts by receiptsViewModel.receipts.collectAsStateWithLifecycle()
                        ReceiptsScreen(
                            receipts = receipts,
                            onReceiptClick = { receiptId ->
                                navController.navigate(ReceiptDetailRoute(receiptId))
                            },
                            onScanClick = { navController.navigate(ScanReceiptRoute) }
                        )
                    }

                    composable<ProductsRoute> {
                        val products by receiptsViewModel.products.collectAsStateWithLifecycle()
                        val searchQuery by receiptsViewModel.productSearchQuery.collectAsStateWithLifecycle()
                        ProductsScreen(
                            products = products,
                            searchQuery = searchQuery,
                            onSearchQueryChange = receiptsViewModel::updateProductSearch,
                            onAddToShoppingList = { product ->
                                receiptsViewModel.addProductToShoppingList(product)
                                scope.launch {
                                    snackbarHostState.showSnackbar("Added ${product.friendlyName} to list")
                                }
                            }
                        )
                    }

                    composable<ScanReceiptRoute> {
                        val scanUiState by scanReceiptViewModel.uiState.collectAsStateWithLifecycle()
                        val nanoAvailability by scanReceiptViewModel.nanoAvailability.collectAsStateWithLifecycle()
                        val nanoDownloadBytes by scanReceiptViewModel.nanoDownloadBytes.collectAsStateWithLifecycle()
                        ScanReceiptScreen(
                            uiState = scanUiState,
                            nanoAvailability = nanoAvailability,
                            nanoDownloadBytes = nanoDownloadBytes,
                            onDownloadNano = scanReceiptViewModel::downloadNanoModel,
                            onImageSelected = scanReceiptViewModel::processImageUri,
                            onStartManualEntry = scanReceiptViewModel::startManualEntry,
                            onReturnToCapture = scanReceiptViewModel::returnToCapture,
                            onUpdateStoreName = scanReceiptViewModel::updateStoreName,
                            onUpdatePurchaseDate = scanReceiptViewModel::updatePurchaseDate,
                            onUpdateTotalInput = scanReceiptViewModel::updateTotalAmountInput,
                            onSyncTotalWithItems = scanReceiptViewModel::syncTotalWithItemsSum,
                            onUpdateItemFriendlyName = scanReceiptViewModel::updateItemFriendlyName,
                            onUpdateItemRawText = scanReceiptViewModel::updateItemRawText,
                            onUpdateItemPrice = scanReceiptViewModel::updateItemPriceInput,
                            onAddEmptyItem = scanReceiptViewModel::addEmptyItem,
                            onRemoveItem = scanReceiptViewModel::removeItem,
                            onSaveReceipt = {
                                scanReceiptViewModel.saveReceipt { savedReceiptId ->
                                    navController.navigate(ReceiptDetailRoute(savedReceiptId)) {
                                        popUpTo<ScanReceiptRoute> { inclusive = true }
                                    }
                                }
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<ReceiptDetailRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<ReceiptDetailRoute>()
                        val receiptWithItems by receiptsViewModel
                            .observeReceipt(route.receiptId)
                            .collectAsStateWithLifecycle(initialValue = null)

                        ReceiptDetailScreen(
                            receiptWithItems = receiptWithItems,
                            onBack = { navController.popBackStack() },
                            onUpdateMetadata = receiptsViewModel::updateReceiptMetadata,
                            onUpdateItem = receiptsViewModel::updateReceiptItem,
                            onAddItem = receiptsViewModel::addItemToReceipt,
                            onDeleteItem = receiptsViewModel::deleteReceiptItem,
                            onDeleteReceipt = { id ->
                                receiptsViewModel.deleteReceipt(id) {
                                    navController.popBackStack()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
