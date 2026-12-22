package com.example.restapi

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

data class GalleryItem(
    val id: String? = null,
    val sender: String,
    val imageUrl: String,
    val date: String
)

object GalleryClient {
    private const val BASE_URL = "https://6b2966d29778255df633dc75.mockapi.io/api/v1/"

    val service: GalleryApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GalleryApiService::class.java)
    }
}

interface GalleryApiService {
    @GET("gallery")
    suspend fun getGallery(): List<GalleryItem>

    @POST("gallery")
    suspend fun postGallery(@Body item: GalleryItem): GalleryItem
}
