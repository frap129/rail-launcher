package feature.launcher

import android.app.Application
import android.content.Context
import android.content.pm.LauncherApps
import core.data.launchables.model.Launchable
import io.mockk.mockk
import org.robolectric.Shadows.shadowOf

/** The mocked launcher and launch-path effects shared by launch-path tests. */
abstract class LauncherLaunchPathTestBase {
    protected val mockContext: Context = mockk(relaxed = true)
    protected val mockViewModel: LauncherViewModel = mockk(relaxed = true)

    protected fun launch(
        launchable: Launchable,
        context: Context = mockContext,
        onDisabledLaunch: () -> Unit = {},
        onLaunchFailed: (Launchable) -> Unit = {},
        finishHomeInteractions: () -> Unit = {}
    ) {
        launchLauncherItem(
            launchable = launchable,
            context = context,
            viewModel = mockViewModel,
            effects = LaunchItemEffects(
                onHideKeyboard = {},
                onDisabledLaunch = onDisabledLaunch,
                onPopupLaunched = {},
                onLaunchFailed = onLaunchFailed,
                finishHomeInteractions = finishHomeInteractions
            )
        )
    }

    protected fun installLauncherApps(context: Application): LauncherApps {
        val mockLauncherApps: LauncherApps = mockk(relaxed = true)
        shadowOf(context).setSystemService(Context.LAUNCHER_APPS_SERVICE, mockLauncherApps)
        return mockLauncherApps
    }
}
