package io.xiuusi.heimanmanga.data.remote

import io.xiuusi.heimanmanga.BuildConfig
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import io.xiuusi.heimanmanga.data.repository.RemoteMangaRepository
import io.xiuusi.heimanmanga.data.repository.RemoteTagRepository
import io.xiuusi.heimanmanga.data.repository.TagRepository
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object NetworkModule {
    val userAgent: String = listOf(
        "heiman",
        BuildConfig.VERSION_NAME,
        BuildConfig.VERSION_CODE.toString(),
    ).joinToString("-") { value ->
        value.map { if (it.code in 0x20..0x7e) it else '_' }.joinToString("")
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("Accept", "application/json")
                    .header("User-Agent", userAgent)
                    .build(),
            )
        }
        .build()

    private val api: HeimanApi = Retrofit.Builder()
        .baseUrl(ApiUrls.BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(HeimanApi::class.java)

    val repository: MangaRepository = RemoteMangaRepository(api)
    val tagRepository: TagRepository = RemoteTagRepository(api)
}
