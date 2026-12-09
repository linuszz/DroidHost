# Touch after a background resume: what is known, what is not, and how to tell them apart

Written 2026-12-09 while chasing "after coming back from the background the front end sometimes
does not react to touch at all". It records the evidence, the two wrong conclusions that were
drawn along the way, the one system mechanism that matches the symptom, and the diagnostic build
that settles the rest on the device where the problem shows.

## The report

The front end comes back from the background and then does not react to touch. Not "the first tap
is lost" - no touch at all, while the screen still shows the launcher.

## What was measured, and what it rules out

### The app side does not lose the touch events

On a Mi12 the whole round was run on the device, one adb call, with a probe in
`dispatchTouchEvent` and in the rail callbacks:

```
=== cycle 1  want=system at 872,2316 ===
dispatch action=0 x=872.0 y=2316.0 downTime=1432549031 ... focus=true shown=true attached=true
dispatch action=1 x=872.0 y=2316.0 downTime=1432549031 ...
onRailSelect key=system uptime=1432549050
showRailPage key=system pageKey=null uptime=1432549050
```

Eight of eight rounds delivered `ACTION_DOWN`, `ACTION_UP`, the rail callback and the page change.
On that path the front end does not drop anything.

### The process stays alive, so it is a resume and not a cold start

```
pid after launch: 31799      pid 2s after HOME: 31799
pid after 11s: 31799         pid 8s after HOME: 31799
pid 1s after resume: 31799   pid 6s after resume: 31799
```

`dumpsys activity exit-info` shows only `reason=10 (USER REQUESTED) subreason=21 (FORCE STOP)`
entries, which are the ones the test script made itself. No LMK, no ANR, no crash.

### Ruled out

| hypothesis | how it was ruled out |
|---|---|
| another window took the focus while the app held it | `mCurrentFocus` was the front end, `mObscuringWindow=null`, activity `RESUMED mVisible=true reportedDrawn=true`, `DispatchEnabled: true`, `FocusRequests result='OK'` |
| the process was killed and restarted | the pid never changed, exit-info has no LMK/ANR |
| a floating window from another app covered the screen | `dumpsys window windows` has exactly one window for `com.droidhost.launcher` |
| the system touch exploration ate the gestures | `touch_exploration_enabled=0`, `enabled_accessibility_services=null` |
| the first frame was not ready | the process was alive, this was a resume and not a start |

## The two measurements that were wrong

**"The first tap after the resume is swallowed" was a broken probe.** `adb shell input tap` failed
with `protocol fault (couldn't read status length): connection reset` in 2 of 30 attempts, and
those taps never reached the device. The rounds that looked like "the first tap did nothing"
were the rounds where the tap never arrived. `adb logcat -c` fails the same way, so a cleared
buffer that was not cleared makes the counters count old lines too.

**"The UI takes seconds to react" was a broken probe as well.** `uiautomator dump` needs 1.5-3s and
leaves the previous file behind when it fails, so it cannot measure a reaction time and it turns a
failed dump into "the app did not respond".

Both conclusions were withdrawn. A touch is only counted when the app itself says it received it.

## The one mechanism that matches the symptom

The notification shade is a full screen touchable window:

```
Window #10 Window{a51b217 u0 NotificationShade}:
  mAttrs={... ty=NOTIFICATION_SHADE fmt=TRANSLUCENT ...}
  fl=TOUCHABLE_WHEN_WAKING SECURE ALT_FOCUSABLE_IM WATCH_OUTSIDE_TOUCH
      SHOW_WALLPAPER SPLIT_TOUCH HARDWARE_ACCELERATED ...
  surface=[0,0][1080,2400]
  isOnScreen=true isVisible=true isVisibleRequestedOrAdding=true
```

While it holds the input focus, every touch on the screen is consumed by systemui and none of them
reach the front end. The screen still shows the launcher, and the launcher answers nothing. That is
"no touch response at all", not "the first tap is lost".

`uiautomator dump` at that moment showed systemui on top (`legacy_window_root` ->
`scrim_behind`, `scrim_notifications`), and `cmd statusbar collapse`, `KEYCODE_BACK` and a swipe up
all failed to dismiss it.

**What this does not say:** the observation was made on a locked screen, where the shade takes the
focus on its own. It proves the mechanism exists and that it produces exactly this symptom. It does
not prove that the shade is what takes the focus when the front end comes back on the device where
the problem is reported. That is the open question, and it is what the diagnostic build is for.

## The diagnostic build

Two switches in `Settings.Global`, both off by default. Nothing is logged and nothing changes
unless they are asked for, so the same build serves as the fix candidate.

```
adb shell settings put global droidhost_touch_diag 1       # log the events
adb shell settings put global droidhost_resume_input_fix 1 # try to take the focus back
```

The switches are read on every resume, so no rebuild is needed to change them. Everything is
written under the `TouchDiag` tag:

```
adb logcat -d -v time -s TouchDiag
```

| mark | where | what it tells |
|---|---|---|
| `onResume`, `onPause`, `onStop` | `FrontEndActivity` | the lifecycle timeline, stamped with the uptime clock |
| `windowFocus hasFocus=…` | `FrontEndActivity` | when the window gained or lost the input focus |
| `focusProbe[resume] after=300\|900\|2000ms hasFocus=… shown=… attached=… resumed=…` | `FrontEndActivity` | the focus state after the resume settled |
| `focusLostAfterResume` | `FrontEndActivity` | resumed and visible, but without the input focus |
| `touch action=0\|1 x=… y=… focus=… shown=… attached=…` | `FrontEndActivity.dispatchTouchEvent` | the touch reached the window |
| `railSelect key=…`, `showRailPage key=…` | `FrontEndScreen` | the compose layer acted on it |
| `petAttach`, `petLayer shown=…` | `AgentPet` | the full screen pet overlay is attached and visible |
| `voteSurfaceCreated\|Changed\|Destroyed`, `voteSurfaceTouch` | `PeakSurfaceVote` | the refresh rate vote surface was rebuilt |

The refresh rate vote surface is logged because that path only runs on nubia, which is where the
problem is reported, and because it is a `SurfaceView` with `setZOrderOnTop(true)`.

### How to read it

| observation | conclusion |
|---|---|
| no `touch action=0`, `mCurrentFocus` is `NotificationShade` | the shade holds the input focus and eats every touch. This is the symptom |
| `touch action=0` but no `railSelect` | the touch reached the window and the compose layer ignored it. Look at `focusProbe`, `petLayer` and the vote surface marks |
| `touch action=0` and `railSelect` | the front end works, the loss is elsewhere (a different window, a different app) |
| `focusLostAfterResume` without any `touch` | the front end came back without the input focus |

### The candidate fix

With `droidhost_resume_input_fix` on, a front end that finds itself resumed and visible but
without the input focus hides the system bars again and asks for the focus back, 700ms after the
resume. The log then shows `focusLostAfterResume`, `reclaimRequested focus=…` and a
`focusProbe[reclaim]` series, which says whether the focus came back.

This is a candidate, not a fix. It is off by default, it is in the diagnostic build so that one
build can be A/B tested on the device where the problem shows, and the actual fix belongs to the
main development once the mechanism is confirmed.

## Notes for the next round of taking evidence

- `adb shell input tap` loses the tap in about 6.7% of the attempts. A tap counts only when the app
  logs it.
- `adb logcat -c` fails the same way, and a buffer that was not cleared makes the counters wrong.
- `uiautomator dump` takes 1.5-3s and leaves the old file behind when it fails. Remove the file
  first and check that the answer contains `dumped to`.
- `KEYCODE_SLEEP` locks the screen on MIUI and on nubia. After that every tap lands on the keyguard
  and `mCurrentFocus` stays `NotificationShade`, which looks exactly like the bug. Do not turn the
  screen off while taking evidence.
- `KEYCODE_POWER` toggles the screen, it does not wake it. Use `KEYCODE_WAKEUP` (224).
- The refresh rate vote log only appears while the overlay is voting, so it is not a proxy for
  "the app received the touch".
