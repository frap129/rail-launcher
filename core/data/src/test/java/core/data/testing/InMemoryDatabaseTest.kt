package core.data.testing

import android.graphics.Bitmap
import androidx.room.RoomDatabase
import core.data.appearance.AccentColor
import core.data.appearance.IAppearanceSettingsRepositoryImpl
import core.data.favorites.FavoriteRecord
import core.data.icons.IIconImageStore
import core.data.icons.IIconImageStoreImpl
import core.data.icons.IIconPackSource
import core.data.icons.IIconRepositoryImpl
import core.data.icons.model.CustomIcon
import core.data.icons.model.DotColor
import core.data.icons.model.IconShape
import core.data.icons.model.IconStyle
import core.data.launchables.LaunchableReadiness
import core.data.launchables.LaunchableState
import core.data.prefs.IPreferencesRepository
import core.data.prefs.IPreferencesRepositoryImpl
import core.data.prefs.LaunchableCustomization
import core.data.prefs.LaunchableCustomizations
import core.data.profiles.IProfileSource
import core.data.room.AppDatabase
import core.data.room.dao.LaunchableCustomizationDao
import core.data.room.dao.LaunchablePackCustomIconDao
import core.data.room.dao.PackIconDao
import core.data.room.dao.SettingsDao
import core.data.room.dao.WidgetAreaDao
import core.data.testing.finishPendingWork as finishAllPendingWork
import core.data.widgets.IAppWidgetHostSource
import core.data.widgets.IPendingAppWidgetIds
import core.data.widgets.IPendingAppWidgetIdsImpl
import core.data.widgets.IWidgetLifecycleReconcilerImpl
import core.data.widgets.WidgetPlaceRecord
import core.data.widgets.WidgetRecord
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Runs against a fresh in-memory Room database, so DAOs behave as they do in the app. Its query
 * and transaction work runs on [databaseDispatcher], so Room advances with the test scheduler;
 * run test bodies through [databaseTest].
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
abstract class InMemoryDatabaseTest {
    protected val databaseDispatcher: TestDispatcher = StandardTestDispatcher()

    lateinit var database: AppDatabase
        private set

    private var databaseAppearanceSettingsRepository: IAppearanceSettingsRepositoryImpl? = null

    /** Whether [databaseTest] seeds Reshape old icons off; tests of the absent settings row turn it off. */
    protected open val seedsReshapeOldIconsOff: Boolean = true

    /**
     * Runs [testBody] with Room work on [databaseDispatcher] so it advances with the scheduler,
     * after seeding Reshape old icons off: tests that exercise it opt in with
     * [setReshapeOldIcons] instead of repeating the opt-out everywhere.
     */
    protected fun databaseTest(testBody: suspend TestScope.() -> Unit): TestResult = runTest(context = databaseDispatcher) {
        if (seedsReshapeOldIconsOff) {
            database.getSettingsDao().update { settings -> settings.copy(reshapeOldIcons = false) }
        }
        testBody()
    }

    @Before
    fun createDatabase() {
        databaseAppearanceSettingsRepository = null
        database = createInMemoryDatabase(
            context = RuntimeEnvironment.getApplication(),
            queryContext = databaseDispatcher,
            configure = { builder -> configureDatabaseBuilder(builder) }
        )
    }

    /**
     * Adds callbacks or other builder options. The test-controlled execution is applied afterwards,
     * so a database this base builds always runs its queries on the test scheduler.
     */
    protected open fun configureDatabaseBuilder(builder: RoomDatabase.Builder<AppDatabase>): RoomDatabase.Builder<AppDatabase> = builder

    /** Lets all pending work finish through the shared test scope helper. */
    protected fun TestScope.finishPendingWork() {
        finishAllPendingWork()
    }

    /** A real [IIconImageStore] over the test app's private files directory. */
    fun createIconImageStore(): IIconImageStore = IIconImageStoreImpl(context = RuntimeEnvironment.getApplication())

    /** A real [IIconImageStore] holding an image for each of [fileNames]. */
    fun createImageStoreWithFiles(vararg fileNames: String): IIconImageStore = createIconImageStore().apply {
        fileNames.forEach { fileName ->
            assertTrue(write(fileName = fileName, bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)))
        }
    }

    /** A real [IPreferencesRepository] over the test database, writing on this test scope. */
    fun TestScope.createPreferencesRepository(
        launchableCustomizationDao: LaunchableCustomizationDao = database.getLaunchableCustomizationDao(),
        launchablePackCustomIconDao: LaunchablePackCustomIconDao = database.getLaunchablePackCustomIconDao(),
        settingsDao: SettingsDao = database.getSettingsDao(),
        iconImageStore: IIconImageStore = createIconImageStore(),
        dispatcher: CoroutineDispatcher = databaseDispatcher,
        launchableStateProvider: () -> StateFlow<LaunchableState> = {
            MutableStateFlow(
                LaunchableState(
                    groups = emptyList(),
                    launchables = emptyList(),
                    readiness = LaunchableReadiness.AppListReady
                )
            )
        }
    ): IPreferencesRepository = IPreferencesRepositoryImpl(
        launchableCustomizationDao = launchableCustomizationDao,
        launchablePackCustomIconDao = launchablePackCustomIconDao,
        settingsDao = settingsDao,
        imageStore = iconImageStore,
        scope = this,
        accentColorArgb = createDatabaseAppearanceSettingsRepository().accentColorArgb,
        dispatcher = dispatcher,
        launchableStateProvider = launchableStateProvider
    )

    /** Stores a pack Custom icon for [key] chosen under [iconPack], as the preferences repository would. */
    suspend fun seedPackCustomIcon(key: String, iconPack: String, icon: CustomIcon) {
        database.getLaunchablePackCustomIconDao().set(key = key, iconPack = iconPack, icon = icon)
    }

    /** Stores the Icon shape [shape] in this test database's settings row. */
    suspend fun setIconShape(shape: IconShape) {
        database.getSettingsDao().update { settings -> settings.copy(iconShape = shape) }
    }

    /** Stores Reshape old icons [enabled] in this test database's settings row. */
    suspend fun setReshapeOldIcons(enabled: Boolean) {
        database.getSettingsDao().update { settings -> settings.copy(reshapeOldIcons = enabled) }
    }

    /** Stores the Icon style [style] in this test database's settings row. */
    suspend fun setIconStyle(style: IconStyle) {
        database.getSettingsDao().update { settings -> settings.copy(iconStyle = style) }
    }

    /** Stores the Dot colour [dotColor] in this test database's settings row. */
    suspend fun setDotColor(dotColor: DotColor) {
        database.getSettingsDao().update { settings -> settings.copy(dotColor = dotColor) }
    }

    /** Stores the Accent colour [accentColor] in this test database's Appearance settings row. */
    suspend fun setAccentColor(accentColor: AccentColor) {
        database.getAppearanceSettingsDao().update { settings -> settings.withAccentColor(accentColor) }
    }

    /** The one real [IAppearanceSettingsRepositoryImpl] over the test database, on this test scope. */
    fun TestScope.createDatabaseAppearanceSettingsRepository(): IAppearanceSettingsRepositoryImpl {
        val memoizedRepository: IAppearanceSettingsRepositoryImpl? = databaseAppearanceSettingsRepository
        if (memoizedRepository != null) {
            return memoizedRepository
        }
        val repository: IAppearanceSettingsRepositoryImpl = IAppearanceSettingsRepositoryImpl(
            context = RuntimeEnvironment.getApplication(),
            appearanceSettingsDao = database.getAppearanceSettingsDao(),
            scope = backgroundScope
        )
        databaseAppearanceSettingsRepository = repository
        return repository
    }

    /** A real [IIconRepositoryImpl] over the test database, reading packs through [iconPackSource]. */
    fun TestScope.createIconRepository(
        iconPackSource: IIconPackSource,
        profileSource: IProfileSource = createProfileSourceMock(),
        packIconDao: PackIconDao = database.getPackIconDao(),
        scope: CoroutineScope = backgroundScope,
        dispatcher: CoroutineDispatcher = databaseDispatcher
    ): IIconRepositoryImpl = IIconRepositoryImpl(
        context = RuntimeEnvironment.getApplication(),
        iconPackDao = database.getCachedIconPackDao(),
        iconDao = packIconDao,
        iconPackSource = iconPackSource,
        imageStore = createIconImageStore(),
        profileSource = profileSource,
        preferencesRepository = createPreferencesRepository(),
        scope = scope,
        dispatcher = dispatcher
    )

    @After
    fun closeDatabase() {
        database.close()
    }

    fun widgetAreaDao(): WidgetAreaDao = database.getWidgetAreaDao()

    /** A reconciler over [dao] and [host] that reserves its rebind ids in the test database. */
    fun createWidgetLifecycleReconciler(
        host: IAppWidgetHostSource,
        dao: WidgetAreaDao = database.getWidgetAreaDao(),
        profileSource: IProfileSource = createProfileSourceMock(),
        pendingIdStore: IPendingAppWidgetIds = IPendingAppWidgetIdsImpl(database.getPendingAppWidgetDao())
    ): IWidgetLifecycleReconcilerImpl = IWidgetLifecycleReconcilerImpl(
        dao = dao,
        host = host,
        profileSource = profileSource,
        pendingIdStore = pendingIdStore
    )

    /** Seeds the Widget Area rows a production write would store. */
    suspend fun seedWidgetArea(places: List<WidgetPlaceRecord> = emptyList(), widgets: List<WidgetRecord> = emptyList()) {
        places.forEach { place -> widgetAreaDao().insertPlace(place) }
        widgets.forEach { widget -> widgetAreaDao().insertWidget(widget) }
    }

    /** Stores a Favorite for [key] at [position], as the Favorites repository would leave it. */
    suspend fun seedFavorite(key: String, position: Int) {
        database.getFavoriteDao().add(key)
        database.getFavoriteDao().update(listOf(FavoriteRecord(key = key, position = position)))
    }

    suspend fun favoriteRecords(): List<FavoriteRecord> = database.getFavoriteDao().observeAll().first()

    /** The stored Launchable name customizations, optionally waiting for [predicate]. */
    suspend fun customizations(predicate: (List<LaunchableCustomization>) -> Boolean = { true }): List<LaunchableCustomization> =
        database.getLaunchableCustomizationDao().observeAllWithPackCustomIcons().map { customizations: LaunchableCustomizations ->
            customizations.customizations
        }.first(predicate)
}
