package ru.n08i40k.recap.ui.share

import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.MediaController
import org.telegram.messenger.SendMessagesHelper
import org.telegram.messenger.UserConfig
import org.telegram.ui.LaunchActivity
import org.telegram.ui.Stories.recorder.StoryEntry
import org.telegram.ui.Stories.recorder.StoryRecorder
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.util.BulletinHelper
import ru.n08i40k.recap.util.createDialogPicker
import java.io.File

internal enum class ShareTarget(val needsActiveAccount: Boolean) {
    CHAT(true) {
        override fun send(accountId: Int, files: List<File>) {
            LaunchActivity.getSafeLastFragment()
                ?.presentFragment(createDialogPicker { sendToChat(accountId, it, files) })
        }
    },

    STORY(true) {
        override fun send(accountId: Int, files: List<File>) {
            val activity = LaunchActivity.getSafeLastFragment()?.parentActivity
                ?: return

            // редактор удаляет переданный файл
            val copy = files.first().copyTo(StoryEntry.makeCacheFile(accountId, "png"), overwrite = true)

            StoryRecorder.getInstance(activity, accountId)
                .openBotEntry(0L, "", StoryEntry.fromPhotoShoot(copy, 0), null)
        }
    },

    GALLERY(false) {
        override fun send(accountId: Int, files: List<File>) {
            for (file in files) {
                MediaController.saveFile(
                    file.path,
                    ApplicationLoader.applicationContext,
                    SAVE_AS_IMAGE,
                    null,
                    null
                )
            }

            BulletinHelper.success(Strings.share_saved())
        }
    },

    OTHER_APP(false) {
        override fun send(accountId: Int, files: List<File>) {
            val activity = LaunchActivity.getSafeLastFragment()?.parentActivity
                ?: return

            val intent = Intent(Intent.ACTION_SEND_MULTIPLE)
                .setType("image/png")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(files.map(::uriOf)))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

            activity.startActivity(Intent.createChooser(intent, null))
        }
    };

    abstract fun send(accountId: Int, files: List<File>)

    fun isAvailable(accountId: Int): Boolean =
        !needsActiveAccount || UserConfig.selectedAccount == accountId

    companion object {
        private const val SAVE_AS_IMAGE = 0
        private const val FILE_PREFIX = "recap-"

        fun createFile(index: Int): File =
            File(AndroidUtilities.getSharingDirectory().apply { mkdirs() }, "$FILE_PREFIX$index.png")

        fun deleteFiles() {
            AndroidUtilities.getSharingDirectory()
                .listFiles { file -> file.name.startsWith(FILE_PREFIX) }
                ?.forEach { it.delete() }
        }

        private fun uriOf(file: File): Uri =
            FileProvider.getUriForFile(
                ApplicationLoader.applicationContext,
                ApplicationLoader.getApplicationId() + ".provider",
                file
            )

        private fun sendToChat(accountId: Int, dialogId: Long, files: List<File>) {
            val media = files.map { file ->
                SendMessagesHelper.SendingMediaInfo().apply { path = file.path }
            }

            SendMessagesHelper.prepareSendingMedia(
                AccountInstance.getInstance(accountId),
                ArrayList(media),
                dialogId,
                null,
                null,
                null,
                null,
                false,
                media.size > 1,
                null,
                true,
                0,
                0,
                0,
                false,
                null,
                null,
                0L,
                false,
                0L,
                0L,
                null
            )
        }
    }
}
