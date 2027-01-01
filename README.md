<p align="center"><img src="docs/logo.svg" width="120" alt="iKeyboard logo"></p>
<h1 align="center">iKeyboard</h1>
<p align="center">iOS keyboard for Android</p>
<p align="center"><a href="https://github.com/voai-llc/iKeyboard/releases/latest"><b>Download the app</b></a></p>

It looks and behaves like the iPhone's keyboard in iOS 27. Android 11 or newer.
The app has no internet permission, so it can't send your typing anywhere.

To install it, download the APK on your phone and open it. Android asks you to allow installs from your browser the first time.
Then open iKeyboard and follow the three steps.

| Light | Dark |
|---|---|
| ![Light glass over a colourful app](docs/light-glass.png) | ![Dark glass over a colourful app](docs/dark-glass.png) |

| Letter preview | Slide to type | Paste |
|---|---|---|
| ![The pressed letter floats over its key](docs/key-preview.png) | ![A word drawn over the letters](docs/slide.png) | ![Copied text offered above the keys](docs/paste.png) |

| Emoji | Clipboard | Arabic |
|---|---|---|
| ![Emoji page](docs/emoji.png) | ![Clipboard history](docs/clipboard.png) | ![Arabic letters](docs/arabic.png) |

![The keyboard in purple, green, pink and black](docs/colors.png)

## Languages

English, Arabic, Indonesian, Malay, Filipino, Spanish, Portuguese, French, German, Italian, Dutch, Polish, Turkish, Russian, Thai, Korean, Japanese and Chinese.

![The Indonesian, Spanish, French, German, Turkish and Russian keyboards](docs/languages.png)

- Korean: the letters join into blocks as you type
- Japanese: the iPhone's kana keyboard (slide from あ for い, う, え and お) or Romaji, with kanji
- Chinese: Pinyin, Simplified or Traditional. First letters are enough for common words: `nh` for 你好

![The Korean, Japanese and Chinese keyboards](docs/korean-japanese-chinese.png)

Turn them on in the app under Languages. Your phone's own language is on from the start. Tap the globe for the next one, or hold it to choose.
Each has its own word list for suggestions and slide to type. Whole words are corrected in English only; the others get missing accents.
Sliding to type does not work in Korean, Japanese or Chinese.

Thai has two keyboards. Enable either or both under Languages.

- **Thai** uses Kedmanee. Tap Shift for the other letters, Thai digits and ฿.
- **Thai, 24 Keys** groups letters on larger keys. Tap once per letter and watch the suggestions, or hold a key and slide to choose an exact character. Tap the arrow to see more choices. Both keys marked **รับคำเสนอ** keep the current suggestion. Tap **วรรค** to add a space.
  With Slide to Type and Predictive Text enabled, slide across the groups for a whole word. Tap another suggestion to replace it or press delete to undo the swipe. Slide the next word to continue without a space.

To add a language, add a line to `Lang` in `Layouts.kt`, its first words in `Words.kt`, and its word list with `tools/make_data.py`.

The pictures are drawn by the app's tests, not photographed on a phone.

## What it does

- Liquid glass panel on Android 13 and newer, with live blur of the app behind it on phones that allow window blur
- Suggestions, corrections and grey word endings that the space bar accepts
- Slide to type, a trackpad on the space bar, one-handed mode, dictation
- Copied text is offered above the keys, with a clipboard history that stays on the phone
- Your own look: colors, or the one of your wallpaper, height, key corners, letter size, bold
- Without predictions: no bar at all, or one with tools
- Symbols in the iPhone's places or in Gboard's
- A button that puts the keyboard away
- Key sounds, and your own sound file for each kind of key

<img src="docs/sounds.png" width="300" alt="Sound settings with a row for each kind of key">

## Build

You need JDK 17 or newer and the Android SDK (platform 37).

    ./gradlew :app:assembleDebug         # app/build/outputs/apk/debug/
    ./gradlew :app:testDebugUnitTest     # also draws pictures into previews/

Install the APK, open iKeyboard and follow the three steps.

To sign release builds, put `twinkeys.jks` (key alias `twinkeys`) and `twinkeys.properties` (`password=...`) in `signing/`.
That folder is not in git. Keep a copy of yours: updates only install over an app signed with the same key.

## Code

Everything is in `app/src/main/java/im/voai/twinkeys/` (Twinkeys was the first name).

- `BoardView.kt`: drawing and touch. `Layouts.kt`: keys and sizes. `Look.kt`: colours and icons. `PickActivity.kt`: the cards to choose a look from. `EmojiPane.kt`: emoji page
- `Convert.kt`: Korean blocks, kana, and the conversion to kanji and Chinese characters. `Picks.kt`: the row and page to choose them from
- `Glass.kt`: the glass, and the blur of the app behind
- `Words.kt`: suggestions and corrections. `Swipe.kt`: slide to type. `Typist.kt`: changes to the text
- `TwinService.kt`: the Android keyboard service. `Sounds.kt`: key sounds. `Clips.kt`: clipboard
- `tools/make_data.py` makes the word and emoji lists, `tools/make_cjk.py` the Korean, Japanese and Chinese data, `tools/make_sounds.py` the key sounds

## License

The code is under the [MIT License](LICENSE). Other people's work in this repo keeps its own license: see [NOTICE.md](NOTICE.md).

iKeyboard is not made by, connected with or approved by Apple. iPhone and iOS are trademarks of their owners. No Apple files are
included: the font is Inter Tight, the icons are drawn in code and the sounds are generated. Sizes and light colours were measured from public pictures.
