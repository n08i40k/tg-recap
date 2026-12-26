package ru.n08i40k.recap.core.channel

import ru.n08i40k.recap.core.message.MessageKind

data class PostReaction(
    val key: String,
    val count: Int,
)

data class ChannelPost(
    val id: Int,
    val date: Int,
    val kind: MessageKind,
    val albumId: Long = 0L,
    val isRepost: Boolean = false,
    val views: Int = 0,
    val forwards: Int = 0,
    val comments: Int = 0,
    val reactions: List<PostReaction> = emptyList(),
) {
    val reactionCount: Int
        get() = reactions.sumOf { it.count }
}

// у каждой картинки альбома свой счётчик просмотров, но пост один
internal fun mergeAlbums(posts: List<ChannelPost>): List<ChannelPost> {
    val (single, parts) = posts.partition { it.albumId == 0L }

    val albums = parts.groupBy { it.albumId }.values.map { album ->
        val first = album.minBy { it.id }

        first.copy(
            views = album.maxOf { it.views },
            forwards = album.maxOf { it.forwards },
            comments = album.maxOf { it.comments },
            reactions = album
                .flatMap { it.reactions }
                .groupBy { it.key }
                .map { (key, reactions) -> PostReaction(key, reactions.sumOf { it.count }) }
        )
    }

    return (single + albums).sortedBy { it.date }
}
