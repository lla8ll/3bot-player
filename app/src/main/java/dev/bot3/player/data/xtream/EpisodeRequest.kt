package dev.bot3.player.data.xtream

import okhttp3.Interceptor
import okhttp3.Response

/** Apply negotiation only to the selected episode, never to HLS segments or other media. */
class EpisodeRequest(private val episodeUrl: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.method != "GET" || request.url.toString() != episodeUrl) return chain.proceed(request)

        val first = request.newBuilder().header("Accept", "*/*")
            .header("Accept-Encoding", "identity").build()
        val response = chain.proceed(first)
        if (response.code != 406 || chain.call().isCanceled()) return response

        // Keep the provider URL and any existing seek range. Some panels expect
        // an explicit initial byte range and video media types on file requests.
        response.close()
        val retry = first.newBuilder()
            .header("Accept", "video/*, application/octet-stream, application/vnd.apple.mpegurl, */*;q=0.8")
        if (first.header("Range") == null) retry.header("Range", "bytes=0-")
        return chain.proceed(retry.build())
    }
}
