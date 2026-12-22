# Play Console answers (Policy > App content)

| Form | Answer |
|---|---|
| Privacy policy | https://zekicandemiralay.github.io/Namazim/privacy.html |
| Ads | No ads |
| App access | All functionality available without restrictions |
| Content rating | Category "All other app types". Answer No to violence, sexuality, language, drugs, gambling, user interaction, location sharing with other users, purchases |
| Target audience | 13-15, 16-17, 18 and over. Do not tick under 13 |
| News app | No |
| Government app | No |
| Financial features | None |
| Health features | None |
| Advertising ID | No (not used) |

## Data safety
- Collects or shares user data: **Yes**. Encrypted in transit: **Yes**.
- Account creation: **None**. Data deletion request: the developer holds no user data.

| Data type | Collected | Shared | Ephemeral | Required? | Purpose |
|---|---|---|---|---|---|
| Location > Approximate location | Yes | Yes | No | Optional | App functionality |
| Location > Precise location | Yes | Yes | No | Optional | App functionality |
| App activity > In-app search history (city search) | Yes | Yes | No | Optional | App functionality |

Declare nothing else: prayer records, settings and counts never leave the phone to the developer.

## Exact alarm permission (USE_EXACT_ALARM)
Core function: alarm. Text to paste:

> Namazım is a prayer-time app. Its core function is to alarm the user, with a notification or the call to
> prayer (ezan), at the exact minute each of the daily prayer times begins, and to remind them before the time
> ends. A prayer may only be performed within its time, so an alarm delayed by battery optimisation makes the
> app fail at its main purpose. The user chooses for each prayer time whether it rings, is silent or is off.

## Foreground service: media playback
Upload `background-playback.mp4` to YouTube as **Unlisted** and paste the link. Task: audio playback. Text:

> The user starts listening to a Qur'an recitation. Playback must continue when they leave the app or turn off
> the screen, with play, pause and skip controls in the media notification. The service stops when playback ends
> or the user stops it. If it were interrupted, the recitation would break off in the middle of a verse.
