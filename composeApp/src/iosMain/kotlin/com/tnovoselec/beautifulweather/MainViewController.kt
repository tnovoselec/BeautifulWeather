package com.tnovoselec.beautifulweather

import androidx.compose.ui.window.ComposeUIViewController
import com.tnovoselec.beautifulweather.di.AppContainer
import com.tnovoselec.beautifulweather.platform.IosLocationProvider
import com.tnovoselec.beautifulweather.platform.IosSettingsRepository
import com.tnovoselec.beautifulweather.ui.BeautifulWeatherApp
import com.tnovoselec.beautifulweather.ui.theme.IosStatusBarBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIStatusBarStyle
import platform.UIKit.UIStatusBarStyleDarkContent
import platform.UIKit.UIStatusBarStyleLightContent
import platform.UIKit.UIViewController
import platform.UIKit.addChildViewController
import platform.UIKit.didMoveToParentViewController
import kotlin.time.ExperimentalTime

/**
 * Entry point invoked by SwiftUI `ContentView.swift` (`MainViewControllerKt.MainViewController()`).
 *
 * Wraps the Compose Multiplatform [ComposeUIViewController] inside a host [UIViewController]
 * that observes [IosStatusBarBridge] and updates [UIViewController.preferredStatusBarStyle]
 * dynamically based on the active top band's WCAG luminance (REQ-307).
 */
@OptIn(ExperimentalTime::class)
fun MainViewController(): UIViewController {
    val locationProvider = IosLocationProvider()
    val appContainer = AppContainer(
        locationProvider = locationProvider,
        settingsRepository = IosSettingsRepository(),
    )
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val viewModel = appContainer.createWeatherViewModel(scope = appScope)

    val composeController = ComposeUIViewController {
        BeautifulWeatherApp(
            viewModel = viewModel,
            onRequestLocationPermission = {
                locationProvider.requestWhenInUseAuthorization { granted, permanentlyDenied ->
                    viewModel.onPermissionResult(
                        granted = granted,
                        permanentlyDenied = permanentlyDenied,
                    )
                }
            },
            onOpenSettings = {
                locationProvider.openAppSettings()
            },
        )
    }

    return WeatherHostViewController(
        composeController = composeController,
        appScope = appScope,
        appContainer = appContainer,
    )
}

/**
 * Container [UIViewController] that embeds the Compose hierarchy edge-to-edge and controls
 * status bar appearance via [preferredStatusBarStyle] and [setNeedsStatusBarAppearanceUpdate].
 */
private class WeatherHostViewController(
    private val composeController: UIViewController,
    private val appScope: CoroutineScope,
    private val appContainer: AppContainer,
) : UIViewController(nibName = null, bundle = null) {

    // Initial state is Loading over LoaderBg (#E3BB88, L = 0.536 > 0.18) -> dark status bar icons.
    private var useDarkStatusBarIcons: Boolean = true
    private var isCleanedUp: Boolean = false

    private val statusBarStyleListener: (Boolean) -> Unit = { useDarkIcons ->
        updateStatusBarStyle(useDarkIcons)
    }

    init {
        IosStatusBarBridge.onStyleChange = statusBarStyleListener
    }

    override fun viewDidLoad() {
        super.viewDidLoad()

        addChildViewController(composeController)
        val childView = composeController.view
        childView.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(childView)

        NSLayoutConstraint.activateConstraints(
            listOf(
                childView.topAnchor.constraintEqualToAnchor(view.topAnchor),
                childView.bottomAnchor.constraintEqualToAnchor(view.bottomAnchor),
                childView.leadingAnchor.constraintEqualToAnchor(view.leadingAnchor),
                childView.trailingAnchor.constraintEqualToAnchor(view.trailingAnchor),
            ),
        )

        composeController.didMoveToParentViewController(this)
        setNeedsStatusBarAppearanceUpdate()
    }

    override fun viewWillAppear(animated: Boolean) {
        super.viewWillAppear(animated)
        IosStatusBarBridge.onStyleChange = statusBarStyleListener
        setNeedsStatusBarAppearanceUpdate()
    }

    override fun viewDidDisappear(animated: Boolean) {
        super.viewDidDisappear(animated)
        if ((isMovingFromParentViewController() || isBeingDismissed()) && !isCleanedUp) {
            isCleanedUp = true
            if (IosStatusBarBridge.onStyleChange === statusBarStyleListener) {
                IosStatusBarBridge.onStyleChange = null
            }
            appScope.cancel()
            appContainer.close()
        }
    }

    override fun preferredStatusBarStyle(): UIStatusBarStyle =
        if (useDarkStatusBarIcons) {
            UIStatusBarStyleDarkContent
        } else {
            UIStatusBarStyleLightContent
        }

    private fun updateStatusBarStyle(useDarkIcons: Boolean) {
        if (useDarkStatusBarIcons != useDarkIcons) {
            useDarkStatusBarIcons = useDarkIcons
            setNeedsStatusBarAppearanceUpdate()
            parentViewController?.setNeedsStatusBarAppearanceUpdate()
        }
    }
}
