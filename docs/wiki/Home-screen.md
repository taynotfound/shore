# Home screen

![Shelf layout with app banners](https://raw.githubusercontent.com/taynotfound/shore/main/docs/images/tcl/shelf.jpg)

## Layouts

Five layouts: **Dock**, **List**, **Shelf**, **Console** and **Stage** (see below). *Dock* and *List* draw every app logo the same way: Shore's own logos in colour or in one colour, or the icons from an installed icon pack (for example one made for Projectivy Launcher). *Shelf* shows each app's own banner, with a [Top Shelf](Top-Shelf) above it.

![The Layout page in Settings](https://raw.githubusercontent.com/taynotfound/shore/main/docs/images/tcl/layout.jpg)

## Themes, Console and Stage

*Settings › Themes* sets the layout, background, text and controls in one press: **Shore**, **Console**, **Console light**, **Stage**, **Cinema**, **Paper** and **Midnight**. You can change any single setting afterwards; the page then shows *Your own*.

- **Console**: big square tiles in each app's colour, the focused name above, round buttons underneath, your profile at the top left and the TV's name at the bottom.
- **Stage**: a row of small tiles along the top. The focused one grows, and the app's picks (or, without picks, its name and a large faint logo) fill the screen, with an *Open* button below.
- *Profile* (on the Themes page): pick one of the TV's Google accounts in Android's own account picker. Shore keeps only the part before @, on the TV.

### Day and night themes

*Themes › By time of day*: pick a theme for the day and one for the night, and Shore switches between them at the Night hours (*Settings › Night*). A change you make by hand stays until the next switch.

### Glow and click sounds

*Settings › Style* has *App colour glow* (a soft light in the focused app's colour behind Dock and Console) and *Click sounds* (quiet clicks from the TV's own sounds as you move). Both are off at first.

### Community themes

Under the built-in themes, *Community* lists themes other people made, from [`themes/index.json`](https://github.com/taynotfound/shore/blob/main/themes/index.json) in the Shore repository. Shore reads that file from GitHub only while the Themes page is open, at most every six hours, and keeps a copy for offline use. A community theme can set only Look settings (layout, background, colours, text, clock, icons and a built-in wallpaper); Shore ignores anything else in it.

*Share this look* shows a code: scan it with your phone to open a GitHub issue with this TV's look filled in, name it and send it. Only the look is shared, nothing about you or your apps. How to add one by pull request: [`themes/README.md`](https://github.com/taynotfound/shore/blob/main/themes/README.md).

Console and Stage were inspired by the Switch-style theme of [axon-launcher](https://github.com/axon05/axon-launcher); they share no code or artwork with it.

## Your apps

- Shore finds your installed apps. Pick up to nine for Home and put them in order, under *Settings › Apps on Home* or in the [phone companion](Phone-companion).
- *Recently used*: in Dock, up to three apps you opened lately but haven't put on Home follow Home's apps, after a thin line. Turn it off in *Settings › Home screen*.
- Your own icon for each app: hold OK on an app and choose *Icon*, or go to *Settings › Home screen › App icons › Per app*. Pick one of Shore's icons, the app's own icon or a one-colour version.
- An app you uninstall leaves Home and *Recently used* the next time Home opens.
- Hold OK on *Settings* on Home to open the TV's own settings (behind the parental lock's PIN when it has one).
- Hold OK on an app on Home for *Open*, *Move*, *Remove*, *Icon* or *App info*. A normal press still opens the app; Move and Remove go through *Apps on Home*, so they can be undone.

## Folders

Hold OK on an app on Home and choose *Folder* to put it in a folder: an existing one, or a new one named *Games*, *Kids*, *Music*, *Films and TV*, *Sports*, *News*, *Streaming*, *Favourites* or *Tools*. A folder takes one of Home's nine places and holds up to twelve apps; its tile shows four of them.

- OK on a folder opens it. Hold OK on an app inside for *Take out of folder*; it goes back on Home after the folder when there is room.
- Hold OK on a folder for *Open*, *Rename*, *Move* or *Ungroup*. Ungroup puts its apps back on Home in its place, as many as fit.
- Removing a folder in *Apps on Home* keeps its apps installed; they stay in *All apps*.
- In Kids mode, folders open up: the kids' apps from every folder show on Home.

## Continue watching

In Dock, a row under the apps with what you were watching in apps that share it with Android (Twitch, Apple TV and others). In Shelf, each app's own items come first in its Top Shelf row. Allow it when Android asks.

## Music button

While something plays, a ♪ *Music* button joins the top-right row and opens the [music view](Music-view). After a pause it stays for 10 minutes so you can resume. It needs Notification access, like Now playing.

## Quiet by default

- *Hide controls when idle* (Night page): after 1 or 5 minutes only the picture and clock stay.
- Animations pause outside Home, so menus stay snappy.

![The clock with weather and a headline](https://raw.githubusercontent.com/taynotfound/shore/main/docs/images/tcl/clock.jpg)

See also: [HDMI inputs](HDMI-inputs) · [Search and settings](Search-and-settings) · [Wallpapers](Wallpapers) · [Under the clock](Under-the-clock)

## Jump back in

Press Home twice in a row, from anywhere, to see the apps you used last, big, and open one with OK. Back closes it.
