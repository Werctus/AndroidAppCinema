package com.example.cinemaclient.di

import android.util.Log
import com.example.cinemaclient.BuildConfig
import com.example.cinemaclient.data.api.CinemaApi
import com.example.cinemaclient.util.Constants
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import retrofit2.Invocation
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authInterceptor: AuthInterceptor,
        tokenAuthenticator: TokenAuthenticator
    ): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .authenticator(tokenAuthenticator)
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor { chain ->
                        val request = chain.request()
                        val operation = request.tag(Invocation::class.java)?.method()?.name ?: "request"
                        val started = System.nanoTime()
                        try {
                            chain.proceed(request).also { response ->
                                val duration = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
                                Log.d("CinemaApi", "$operation status=${response.code} duration=${duration}ms")
                            }
                        } catch (error: IOException) {
                            Log.w("CinemaApi", "$operation network error (${error.javaClass.simpleName})")
                            throw error
                        }
                    }
                }
            }
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(Constants.BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

    @Provides
    @Singleton
    fun provideCinemaApi(retrofit: Retrofit): CinemaApi =
        retrofit.create(CinemaApi::class.java)
}
