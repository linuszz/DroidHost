# Settings UI: the tab switch cost and the warm-up window

Written 2026-12-08 while looking at the settings page on a Mi12 (60Hz, 16.67ms budget). It
records how the tab switch is measured, the two measurements that were wrong before, the cause of
the cost, the fix, and what is left of the frame afterwards.

## The two measurements that were wrong

**Tab switch frames were read from the wrong frame.** `dumpsys gfxinfo reset` does not clear the
framestats buffer on this ROM, and a script that took the first frame in the buffer read frames
from up to fifteen seconds earlier. The numbers reported before (11-13ms for a warm tab, 29-39ms
for a switch) were that artefact. The recipe now marks the frame that was current before the tap
and takes the first frame whose `IntendedVsync` is newer than the mark:

```
adb shell dumpsys gfxinfo com.droidhost.launcher framestats   # before the tap: keep the last IntendedVsync
adb shell input tap <chip x> 240
adb shell dumpsys gfxinfo com.droidhost.launcher framestats   # after: first frame with IntendedVsync > mark
```

**The long frames in the scroll window were the warm-up.** The scroll script sent one swipe per
adb call, with about five seconds between them. The idle gate then fired the warm-up inside what
the script called the scroll window, and the warm-up's long frames were counted as scroll frames.
One adb call with the swipes chained measures scrolling and nothing else:

```
adb shell "input swipe 540 1900 540 500 320; sleep 0.15; input swipe 540 1900 540 500 320; ..."
```

With that, 120 frames of continuous scrolling: p50 14.7-15.1ms, max 17.8-20.9ms, **no frame
over 30ms**, before and after the change alike.

## What the columns mean

`dumpsys gfxinfo framestats` prints a PROFILEDATA table. The columns used here are

| name | columns | meaning |
|---|---|---|
| `total` | 16 - 2 | frame duration, from the intended vsync to the completed frame |
| `inputLat` | 5 - 3 | from the vsync to the start of input handling |
| `trav` | 7 - 6 | the UI thread work between the animation phase and the traversal: recomposition and measure |
| `draw` | 8 - 7 | measure and layout |
| `cmd` | 14 - 13 | recording the draw commands |
| `swap` | 15 - 14 | waiting for the buffer |
| `gpu` | 19 - 14 | the GPU work of the frame |
| `aft` | 16 - 15 | from the swap to the completed frame: waiting for the buffer to come back |

`trav` is the part that belongs to the app. The rest is the device.

## The cause

Every settings tab stays in the composition, so a switch only changes which one is visible. The
hidden one was marked with `Modifier.clearAndSetSemantics {}`, which means the modifier chain grew
and shrank with the selection. Compose measures a node again when its modifier chain changes, and
the page had already been measured: the chain change threw that away and the whole page was laid
out again on every switch.

## The fix

One semantics node now stays on every tab and only flips whether it clears its descendants, which
is what `clearAndSetSemantics` did to the hidden tab
(`app/src/main/java/com/droidhost/launcher/ui/FrontEndSemantics.kt`). The chain length never
changes, so no page is measured again, and the semantics tree is the one from before the change:
one node per row, the hidden tab's rows cleared.

The first attempt at this (commit 89174c014) merged the whole page into a single semantics node
(`semantics(mergeDescendants = true)` plus `invisibleToUser()`). That keeps the chain stable as
well, but it merges the rows of the visible page into one node in the Compose semantics tree.
`SettingsReorderRowsTest` then found two "Restart session" nodes, one of them on the hidden tab,
and failed; and a test that clicks a row would click the centre of the page instead.

## The numbers

Mi12 (280142ff), 60Hz. Before: 088cae123, built locally from the same tree. After: 7360819e4, the
CI artifact on the device. The first switch after the app opens is left out, it carries the start
up.

| | before | after |
|---|---|---|
| response frame of a tab switch | 48.19 / 35.98 / 39.47 / 31.04 ms | 35.53 / 34.45 / 25.01 ms |
| `trav` of that frame | 17.41 / 12.04 / 9.43 / 7.43 ms | 6.68 / 5.89 / 4.51 ms |
| scrolling | p50 14.73ms, max 18.06ms, 0 frames over 30ms | p50 14.9ms, max 20.9ms, 0 frames over 30ms |
| idle | 12-15ms | 12-15ms |

The app's own part of the frame, `trav`, went from 11.6ms to about 5.3ms.

What is left is not the app's: `swap` 5.4-6.0ms, `gpu` 14.1-14.6ms and `aft` 8.4-8.7ms, about
29ms of the response frame, is the GPU and the display pipeline of this device. Compose cannot
remove it.

## The warm-up window

The pre-warm waits for 1200ms without input before it touches a tab. From the logcat
(`SetupWarmup`):

```
09:20:24.448 effect tab=display pending=7
09:20:24.726 warm input idle=1243ms
09:20:25.478 warm advanced idle=1996ms
...
09:20:28.186 warm glasses idle=4704ms
```

and a run where the page is scrolled right after it opens:

```
08:52:01.528 wait input idle=67ms
08:52:03.365 wait input idle=69ms
08:52:05.201 wait input idle=1009ms
08:52:05.442 warm input idle=1250ms
```

During the scroll the gate refuses, three times in a row, and the warm-up starts only once the
screen has been quiet for 1.2s. The warm-up itself composes seven pages for the first time, which
costs six or seven long frames (180-780ms) in that idle window. It happens while nobody is
touching the screen and the visible page does not change.

## Accessibility

The tree is the one from before the change: the same 27 rows in the same order, with the hidden
tab's rows cleared in the Compose semantics tree. Note a pre-existing leak that this change does
not touch and does not make worse: the hidden tab's rows are still in the Android accessibility
tree, because `clearAndSetSemantics` never removed them either.
