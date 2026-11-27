package heading.ai.ztra.automation.command

import android.util.Log
import heading.ai.ztra.automation.phone.PhoneControlManager
import heading.ai.ztra.automation.whatsapp.WhatsAppAssistant
import heading.ai.ztra.automation.youtube.YouTubeAutomationManager
import heading.ai.ztra.data.memory.MemoryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CommandExecutor(
    private val phoneManager: PhoneControlManager,
    private val youtubeManager: YouTubeAutomationManager,
    private val whatsappAssistant: WhatsAppAssistant,
    private val memoryManager: MemoryManager
) {
    companion object {
        private const val TAG = "CommandExecutor"
    }

    suspend fun execute(command: HeadingCommand): String = withContext(Dispatchers.Main) {
        Log.i(TAG, "Executing command: $command")
        when (command) {
            // YouTube
            is HeadingCommand.PlayYouTube -> {
                val resolvedSong = memoryManager.resolveSongQuery(command.query)
                memoryManager.trackSongPlay(resolvedSong)
                youtubeManager.playVideo(resolvedSong)
            }
            is HeadingCommand.SearchYouTube -> youtubeManager.searchYouTube(command.query)
            is HeadingCommand.PauseMedia -> youtubeManager.pausePlayback()
            is HeadingCommand.ResumeMedia -> youtubeManager.resumePlayback()
            is HeadingCommand.NextMedia -> youtubeManager.nextMedia()
            is HeadingCommand.PreviousMedia -> youtubeManager.previousMedia()
            is HeadingCommand.SubscribeChannel -> youtubeManager.subscribeToChannel()
            is HeadingCommand.ToggleFullscreen -> youtubeManager.toggleFullscreen()

            // Phone Controls
            is HeadingCommand.Flash -> phoneManager.setFlashlight(command.enabled)
            is HeadingCommand.Brightness -> {
                if (command.isRelative) {
                    phoneManager.adjustBrightness(command.delta > 0)
                } else {
                    phoneManager.setBrightnessPercent(command.level)
                }
            }
            is HeadingCommand.Volume -> {
                if (command.isRelative) {
                    phoneManager.adjustVolume(command.delta > 0)
                } else {
                    phoneManager.setVolumePercent(command.level)
                }
            }
            is HeadingCommand.OpenApp -> phoneManager.openApp(command.packageName)
            is HeadingCommand.OpenWebUrls -> phoneManager.openMultipleUrls(command.urls)
            is HeadingCommand.PhoneCall -> phoneManager.makePhoneCall(command.contactOrNumber)
            is HeadingCommand.SearchWeb -> phoneManager.searchWeb(command.query)

            // WhatsApp
            is HeadingCommand.WhatsAppMessage -> whatsappAssistant.sendMessageDirectly(command.contact, command.message)
            is HeadingCommand.WhatsAppCall -> whatsappAssistant.makeCall(command.contact, command.video)
            is HeadingCommand.WhatsAppDeleteMessage -> whatsappAssistant.deleteLastMessage(command.contact, command.forEveryone)
            is HeadingCommand.ConfirmAction -> {
                if (command.confirmed) {
                    whatsappAssistant.confirmAndSend()
                } else {
                    whatsappAssistant.cancelDraft()
                }
            }
            is HeadingCommand.DisambiguationChoice -> whatsappAssistant.handleDisambiguationChoice(command.choice)

            // Memory
            is HeadingCommand.Remember -> memoryManager.rememberFact(command.text)
            is HeadingCommand.Forget -> memoryManager.forgetFact(command.query)
            is HeadingCommand.WhatDoYouRemember -> memoryManager.getWhatDoYouRemember()
            is HeadingCommand.RecallBirthday -> memoryManager.getBirthdayResponse()
            is HeadingCommand.RecallFavoriteSong -> memoryManager.getFavoriteSongResponse()
            is HeadingCommand.RecallRoutine -> memoryManager.getRoutineResponse()
            is HeadingCommand.GoToBackground -> "Going to background."
        }
    }
}
