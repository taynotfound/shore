# Performance

![Performance: Auto, High end, Balanced and Potato](https://raw.githubusercontent.com/taynotfound/shore/main/site/shots/performance.jpg)

*Settings › Performance.* None of the four choices changes the look, your apps or any setting; they change what moves.

| Choice | What it does |
| --- | --- |
| **High end** | Keeps every animation and effect that is switched on. |
| **Balanced** | Keeps the focus slides, but stops everything that animates while Home just sits there: drift, weather effects, GIF wallpapers (MP4 clips keep playing), the screensaver's slow pan and zoom, the beat pulse. |
| **Potato** | Also removes every transition: focus moves at once, and the fades at the ends of the app list and Dock go. |
| **Auto** (default) | Starts from what the TV reports (a gigabyte of memory or less: Potato at most; two gigabytes or two cores or fewer: Balanced at most), then measures how long this TV takes to show key presses and settles on the tier it can draw smoothly. It steps up only with a clear margin and remembers the result. |

The page says what Auto chose and why ("Auto chose Balanced: this TV shows a key press in 45 ms.").

## Close background apps

*Settings › Performance › Close background apps* ends the cached processes of apps you left, and says how much memory came back. Android never lets it touch the app on screen or music that is playing, and some apps start their services again soon after.

## What things cost

What each feature and add-on costs, and how to measure it, is in [docs/performance.md](https://github.com/taynotfound/shore/blob/main/docs/performance.md). Those numbers come from a throttled desktop browser: they compare features with each other and are not a measurement of your TV, so judge by how the remote feels.

[Add-ons](Add-ons) are not loaded at all while they are off, and each says what it costs a slow TV.
