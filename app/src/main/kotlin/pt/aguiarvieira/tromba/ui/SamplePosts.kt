package pt.aguiarvieira.tromba.ui

import pt.aguiarvieira.tromba.core.model.PostId

/** Stand-in content for the M0 shell. Replaced by the real timeline in M1. */
internal data class SamplePost(val id: PostId, val author: String, val text: String)

internal val samplePosts =
    List(40) { index ->
        SamplePost(
            id = PostId("sample-$index"),
            author = "Sample author ${index + 1}",
            text = "Placeholder post ${index + 1}. Real timelines arrive with the next milestone."
        )
    }
