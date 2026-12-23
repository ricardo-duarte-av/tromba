package pt.aguiarvieira.tromba.backend.mastodon

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.accept
import io.ktor.client.request.request
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.serialization.ContentConvertException
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import pt.aguiarvieira.tromba.backend.api.BackendException

internal val mastodonJson = Json {
    ignoreUnknownKeys = true
    // Turns an explicit null into the default where the type does not allow null.
    coerceInputValues = true
    explicitNulls = false
}

/** Shares the engine and connection pool of [base]. */
internal fun mastodonClient(base: HttpClient): HttpClient = base.config {
    expectSuccess = false
    install(ContentNegotiation) { json(mastodonJson) }
    install(HttpTimeout) {
        connectTimeoutMillis = 15_000
        requestTimeoutMillis = 30_000
    }
}

/** Sends a request and maps every failure to a [BackendException]. */
internal suspend inline fun <reified T> HttpClient.fetch(block: HttpRequestBuilder.() -> Unit): Pair<T, HttpResponse> =
    translatingErrors {
        val response = request {
            accept(ContentType.Application.Json)
            block()
        }
        if (!response.status.isSuccess()) throw response.toException()
        response.body<T>() to response
    }

internal inline fun <T> translatingErrors(block: () -> T): T = try {
    block()
} catch (e: IOException) {
    throw BackendException.Offline(e)
} catch (e: ContentConvertException) {
    throw BackendException.Unexpected("Unreadable answer from the server", e)
} catch (e: SerializationException) {
    throw BackendException.Unexpected("Unreadable answer from the server", e)
} catch (e: io.ktor.client.call.NoTransformationFoundException) {
    throw BackendException.Unexpected("The server did not answer with JSON", e)
}

internal fun HttpResponse.toException(): BackendException = when (status) {
    HttpStatusCode.Unauthorized -> BackendException.SignedOut()
    HttpStatusCode.NotFound, HttpStatusCode.Gone -> BackendException.NotFound()
    HttpStatusCode.Forbidden, HttpStatusCode.UnprocessableEntity -> BackendException.Rejected()
    HttpStatusCode.TooManyRequests -> BackendException.RateLimited()
    else -> BackendException.Unexpected("The server answered with status ${status.value}")
}
