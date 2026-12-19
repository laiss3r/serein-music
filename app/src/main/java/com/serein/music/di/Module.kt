package com.serein.music.di
import android.content.Context
import com.serein.music.data.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Singleton

@Module @InstallIn(SingletonComponent::class) object AppModule {
    @Provides @Singleton fun dao(@ApplicationContext context: Context): MusicDao = MusicDatabase.get(context).dao()
    @Provides @Singleton fun settings(@ApplicationContext context: Context) = Settings(context)
    @Provides @Singleton fun api(): CommonsApi {
        val client = OkHttpClient.Builder().addInterceptor { c -> c.proceed(c.request().newBuilder().header("User-Agent", "SereinMusic/0.1 (Android; https://commons.wikimedia.org/wiki/Commons:Contact_us)").build()) }.build()
        return Retrofit.Builder().baseUrl("https://commons.wikimedia.org/").client(client).addConverterFactory(GsonConverterFactory.create()).build().create(CommonsApi::class.java)
    }
}
