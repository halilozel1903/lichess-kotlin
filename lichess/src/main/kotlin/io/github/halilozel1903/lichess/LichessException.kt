package io.github.halilozel1903.lichess

/** Every failure of [LichessClient]. */
public sealed class LichessException(
    /** The requested address. */
    public val url: String,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    /** There is no such user, game or puzzle. */
    public class NotFound(url: String) : LichessException(url, "Nothing found at $url")

    /** Too many requests. Lichess asks to wait a full minute before the next one. */
    public class RateLimited(url: String) : LichessException(url, "Lichess asks to wait a minute before the next request ($url)")

    /** Any other answer that is not a success. */
    public class Http(url: String, public val status: Int, public val body: String) : LichessException(url, "HTTP $status for $url")

    /** No answer: offline, a timeout or a lost connection. */
    public class Network(url: String, cause: Throwable) :
        LichessException(url, "Request failed for $url: ${cause.message ?: cause::class.simpleName}", cause)

    /** An answer that this library can't read. */
    public class Decoding(url: String, cause: Throwable) : LichessException(url, "Could not read the answer of $url: ${cause.message}", cause)
}
