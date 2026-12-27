# When the phone rings

| Gap | What used to happen | Recovery |
| --- | --- | --- |
| Android kills the process | Both the list of finishes and the record of posted alerts disappeared | Load each computer’s encrypted journal before the first connection. Check Android’s active tags before retrying a post. |
| Android stops or refuses the service | A non-sticky service watched only while work was known | Restart the watch and use a persisted periodic job independently. |
| Battery saver or doze | Timers and sockets could sleep with the phone | Offer unrestricted battery use, check again on wake and reconcile the next snapshot. |
| The network changes | The phone could give up on the old connection | Reconnect on the new network and compare sessions again. |
| The computer sleeps or goes away | A turn that both started and ended between checks was invisible | Compare run and request identities and server times, including sessions first seen after the gap. |
| The phone restarts or blud updates | Only a previously scheduled job might run | Restore the watch on boot and package replacement. |
| A second computer starts work | An idle connection could be closed until the next check | Watch all paired computers. Keep each journal and each notification tag scoped to its computer. |
| Another session is on screen | The whole computer counted as read | Suppress only the session on screen. |

The journal records the latest turn and request of each main session, with pending alerts in the same write. An alert stays pending until Android shows it or the session is read. An answered question is withdrawn. Helpers never ring. A parent waits for its helpers to finish. Turning notifications off ends that watch.

There is no push server. A force stop, a sleeping computer or Android delaying all background work can postpone delivery until blud runs and reconnects. A snapshot can recover only what the computer still reports. Suggestions live only in the server’s memory.

## What to try on a phone

1. Pair two computers. In settings, turn on “tell me” and allow notifications. Tap “fix” for any warning. The battery prompt explains the cost once. Later taps open Android’s battery settings.
2. Tap “send me a test” and lock the phone. Expect an alert in about ten seconds. Repeat with “hide words when locked”. Check that the alert and the quiet line hide the words, then unlock and check the title. Unlocking should be quiet.
3. Pick different sounds for “needs you”, “finished” and “failed or hit a limit”. Open a session’s menu, choose “notification sound”, and pick another sound. Try mute, then default. Silence a channel in Android and check that changing sounds in blud respects it.
4. Keep a session open on the first computer. Finish another on each computer. Expect its title, time and last sentence. Read a session as it finishes and check that it stays quiet. Let a turn end while helpers still run. Only the main session should ring, once, after the last helper stops. Try a failed turn and a usage limit.
5. Ask a short approval, a question with three choices, a longer list, a form and a secret. Expand each alert. Tap a choice, type a reply, or open the session. Secrets need the session. For a finished turn, try reply and any suggested next prompt.
6. Turn off the network before answering. Check the waiting message. Restart blud, restore the network and check for one answer and “sent”. Resolve a different request elsewhere before reconnecting and check the reason if the answer is refused. The existing outbox asks before retrying approvals and answers over fifteen minutes old.
7. Switch between wi-fi and mobile data. Leave the phone locked for twenty minutes. Finish a turn while offline. Restore the network and check for one alert with the original time. Repeat while the computer sleeps, after a reboot and after installing an update over the same app. Unlock once after reboot so Android can open the encrypted files.
8. Stop background listening with Android’s running apps control, leaving notifications enabled. Check again after Android lets the periodic job run. “Force stop” in app info can suppress all automatic recovery until the next launch.
