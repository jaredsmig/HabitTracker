package com.breakingbadhabits.app.di

import android.content.Context
import androidx.room.Room
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.data.db.BbhDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    /**
     * The real app keeps a database on disk. BBH Lab's lives in memory only — that is the whole
     * of "nothing here is saved": kill the app and it's gone, and the real app's file is never
     * opened by Lab at all (it's a different app, so it couldn't be anyway).
     */
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): BbhDatabase =
        if (AppChannel.isLab) {
            Room.inMemoryDatabaseBuilder(context, BbhDatabase::class.java).build()
        } else {
            Room.databaseBuilder(context, BbhDatabase::class.java, "bbh.db")
                .addMigrations(
                    BbhDatabase.MIGRATION_1_2, BbhDatabase.MIGRATION_2_3, BbhDatabase.MIGRATION_3_4,
                    BbhDatabase.MIGRATION_4_5,
                    BbhDatabase.MIGRATION_5_6,
                    BbhDatabase.MIGRATION_6_7,
                    BbhDatabase.MIGRATION_7_8,
                    BbhDatabase.MIGRATION_8_9,
                    BbhDatabase.MIGRATION_9_10,
                    BbhDatabase.MIGRATION_10_11,
                    BbhDatabase.MIGRATION_11_12,
                    BbhDatabase.MIGRATION_12_13,
                    BbhDatabase.MIGRATION_13_14,
                    BbhDatabase.MIGRATION_14_15,
                    BbhDatabase.MIGRATION_15_16,
                )
                .build()
        }

    @Provides
    @Singleton
    fun json(): Json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    @Provides
    @Singleton
    fun okHttp(): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", "BreakingBadHabits/1.0 (Android)").build())
        }
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
}
