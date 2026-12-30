package pt.aguiarvieira.tromba.backend.mastodon

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import pt.aguiarvieira.tromba.backend.api.Credentials
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.Page

/** Authorised requests to one account's server. */
internal class MastodonApi(val client: HttpClient, val credentials: Credentials) {
    suspend inline fun <reified T> call(
        method: HttpMethod,
        path: String,
        crossinline block: HttpRequestBuilder.() -> Unit = {}
    ): Pair<T, HttpResponse> = client.fetch {
        this.method = method
        serverUrl(credentials.host, path)
        bearerAuth(credentials.accessToken)
        block()
    }

    suspend inline fun <reified T> get(path: String, crossinline block: HttpRequestBuilder.() -> Unit = {}): T =
        call<T>(HttpMethod.Get, path, block).first

    /** Ignores the answer. */
    suspend inline fun send(method: HttpMethod, path: String, crossinline block: HttpRequestBuilder.() -> Unit = {}) {
        call<String>(method, path, block)
    }

    /** @param map turns each item into a domain type, or drops it with null. */
    suspend inline fun <reified T, R : Any> page(
        path: String,
        cursor: Cursor?,
        crossinline block: HttpRequestBuilder.() -> Unit = {},
        map: (T) -> R?
    ): Page<R> {
        val (items, response) = call<List<T>>(HttpMethod.Get, path) {
            url.parameters["limit"] = LIST_PAGE_SIZE
            block()
            startAt(cursor)
        }
        return Page(items.mapNotNull(map), response.nextCursor())
    }
}

internal const val LIST_PAGE_SIZE = "40"

internal inline fun <reified T> HttpRequestBuilder.jsonBody(body: T) {
    contentType(ContentType.Application.Json)
    setBody(body)
}
