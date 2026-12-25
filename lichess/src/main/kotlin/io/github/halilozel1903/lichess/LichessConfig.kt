package io.github.halilozel1903.lichess

import io.ktor.client.engine.HttpClientEngine

/** Settings for [LichessClient], set in its builder block. */
public class LichessConfig internal constructor() {
    /**
     * Who is asking. Lichess wants every app to send its name with a website or a contact address, and may refuse or
     * slow down requests without one, so set your own.
     */
    public var userAgent: String = "lichess-kotlin/1.0.0"

    /**
     * A [personal access token](https://lichess.org/account/oauth/token), or null. Nothing here needs one. With a token
     * that has the `puzzle:read` scope, [LichessClient.nextPuzzle] skips the puzzles you have seen.
     */
    public var token: String? = null

    /** The root of the site. Change it for a Lichess of your own. */
    public var baseUrl: String = "https://lichess.org"

    /** The Ktor engine. Null uses CIO. The client does not close an engine that you pass. */
    public var engine: HttpClientEngine? = null

    /** The longest time a request may take, in milliseconds. Streams run for as long as they are collected. */
    public var requestTimeoutMillis: Long = 20_000

    /** How often a request is tried again after a server error or a lost connection, waiting longer each time. */
    public var retries: Int = 2
}
