# Community themes

Shore lists these themes under **Settings → Look → Themes → Community**. The TV reads `index.json` from the `main` branch on GitHub when the Themes page is open, at most every six hours, and keeps a copy for when it's offline.

## Add a theme

1. On your TV, set the look you like, then open **Themes → Share this look**. Scan the code with your phone: it opens an issue form with your look filled in. Give it a name and send it.
2. Or open a pull request that adds an entry to `index.json` yourself.

An entry:

```json
{
  "id": "my-theme",
  "name": "My theme",
  "author": "your name",
  "description": "One line about it",
  "look": { "bg": "photo", "layout": "dock", "tint": "cool" },
  "wallpaper": "alpine"
}
```

- `id`: lower-case letters, digits and `-`, up to 40 characters, unique.
- `name` and `author`: up to 40 characters. `description`: up to 120.
- `look`: only the Look settings below, with the values Shore offers. Shore drops anything else, so a theme can't change performance, ad blocking, Home Assistant or other settings.
- `wallpaper` (optional): the id of a built-in wallpaper (`app/assets/wallpapers/SOURCES.json`). Leave it out to keep the viewer's own.

Look settings: `bg`, `layout`, `lstyle`, `focus`, `material`, `tint`, `dglass`, `font`, `tweight`, `tsize`, `apps`, `controls`, `istyle`, `isize`, `cpos`, `csize`, `cweight`, `cformat`, `cdate`, `cweather`, `csec`, `cwave`, `motion`. Their values are in `Axes.VALUES` in `android/app/src/main/java/app/cleanframe/tv/ShoreState.kt`; on/off settings take `"on"` or `"off"`.

`npm run check` validates the file. Keep names friendly and your own: no other products' names or logos.
