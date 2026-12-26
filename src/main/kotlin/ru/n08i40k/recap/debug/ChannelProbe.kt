package ru.n08i40k.recap.debug

import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLRPC
import ru.n08i40k.recap.Plugin
import ru.n08i40k.recap.core.channel.ChannelReport
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.download.TelegramRequester
import ru.n08i40k.recap.recap.ChannelAccess
import ru.n08i40k.recap.recap.ChannelPosts
import ru.n08i40k.recap.util.Logger
import java.time.LocalDate

internal object ChannelProbe {
    suspend fun findDialogId(accountId: Int, username: String): Long {
        val requester = TelegramRequester(accountId, responseCache = null, awaitAllowed = {}, onWait = {})

        val resolved = requester.request(
            TLRPC.TL_contacts_resolveUsername().apply { this.username = username }
        ) as TLRPC.TL_contacts_resolvedPeer

        MessagesController.getInstance(accountId).putChats(resolved.chats, false)

        return -resolved.chats.first().id
    }

    suspend fun logReport(accountId: Int, dialogId: Long) {
        val report = Plugin.getInstance().recapRepository.loadChannel(
            UserConfig.getInstance(accountId).clientUserId,
            dialogId,
            RecapPeriod.default(LocalDate.now())
        )

        if (report == null) {
            Logger.info("[Channel] no snapshot")
            return
        }

        log(report)

        val posts = ChannelPosts(accountId, ChannelAccess.find(accountId, dialogId) ?: return)
        val previews = posts.loadPreviews(report).values

        Logger.info(
            "[Channel] previews ${previews.size}, pictures ${previews.count { it.picture != null }}, " +
                    "videos ${previews.count { it.videoSeconds != null }}, polls ${previews.count { it.poll != null }}"
        )
        Logger.info("[Channel] subscribers with photos ${posts.loadSubscribers().size}")
    }

    private fun log(report: ChannelReport) = with(report) {
        Logger.info("[Channel] posts $posts by month ${postsByMonth.values}, pause ${pause?.days}")
        Logger.info("[Channel] views $views, typical $typicalViews, reach $reach, comments $comments")
        Logger.info("[Channel] reactions $reactionCount of ${reactions.size} kinds, record ${mostReacted?.reactionCount}")
        Logger.info("[Channel] top ${topPosts.take(3).map { it.views }}, forwards ${mostForwarded?.forwards}")
        Logger.info("[Channel] hours usual ${hours?.usualHour}, best ${hours?.bestHour}, gain ${hours?.gain}")
        Logger.info("[Channel] words ${content.text.favoriteWords.size}, emojis ${content.expression.emojis.size}")

        audience?.let { audience ->
            Logger.info("[Channel] stats ${audience.firstDay}..${audience.lastDay}, joined ${audience.joined.sumOf { it.count }}, left ${audience.left.sumOf { it.count }}")
            Logger.info("[Channel] sources ${audience.followerSources.map { it.count }}, languages ${audience.languages.size}, notifications ${audience.notificationsShare}")
        }
    }
}