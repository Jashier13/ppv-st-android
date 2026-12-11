package st.ppvs.android.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.edsuns.adfilter.AdFilter
import st.ppvs.android.adblock.AdFilterEngine
import st.ppvs.android.adblock.EdsunsAdFilterEngine
import javax.inject.Singleton

/**
 * Ad-blocking DI (Phase 4). The Edsuns engine is a singleton wrapping the
 * library's `AdFilter` singleton (created here; also created defensively in
 * `PpvsApplication.onCreate` so the library is initialised even before the
 * first injection). Swapping to adblock-rust means replacing this module's
 * implementation — nothing else references Edsuns types outside `adblock/`.
 */
@Module
@InstallIn(SingletonComponent::class)
object AdBlockModule {

    @Provides
    @Singleton
    fun provideEdsunsAdFilterEngine(@ApplicationContext context: Context): EdsunsAdFilterEngine =
        EdsunsAdFilterEngine(AdFilter.create(context))

    @Provides
    @Singleton
    fun provideAdFilterEngine(engine: EdsunsAdFilterEngine): AdFilterEngine = engine
}