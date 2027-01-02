<p align="center"><img src="docs/logo.svg" width="120" alt="iKeyboard logo"></p>
<h1 align="center">iKeyboard</h1>
<p align="center">iOS keyboard for Android</p>
<p align="center"><a href="https://github.com/voai-llc/iKeyboard/releases/latest"><b>Download the app</b></a> · <a href="https://ikeyboard.voai.im"><b>Try it in your browser</b></a></p>

It looks and behaves like the iPhone's keyboard in iOS 27. Android 11 or newer.
What you type stays on your phone. The app goes online only to download the words of a language that you add, from this GitHub page.

To install it, download the APK on your phone and open it. Android asks you to allow installs from your browser the first time.
Then open iKeyboard and follow the two steps.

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

![The number row with comma and period keys, and the keyboard while its edges are dragged](docs/number-row-resize.png)

<img src="docs/app.png" width="600" alt="The home page and the languages page">

![The same keyboard in the styles of an iPhone, Gboard, Samsung and SwiftKey](docs/styles.png)

## Languages

There are 106 keyboards to choose from, with search. Your phone's own language is on from the start.

In the app, with word suggestions: English, Arabic, Indonesian, Malay, Filipino, Spanish, Portuguese (Brazil), French, German, Italian, Dutch, Polish, Turkish, Russian, Thai, Thai (24 Keys), Korean, Japanese (Kana), Japanese (Romaji), Chinese (Simplified), Chinese (Traditional), Chinese (Zhuyin).

With word suggestions to download (7 to 500 KB each, once, then they work offline): Afrikaans, Albanian, Armenian, Basque, Bengali, Bosnian, Breton, Bulgarian, Catalan, Croatian, Czech, Danish, Esperanto, Estonian, Finnish, Galician, Greek, Hebrew, Hindi, Hungarian, Icelandic, Kazakh, Latvian, Lithuanian, Macedonian, Malayalam, Norwegian, Persian, Portuguese (Portugal), Romanian, Serbian, Sinhala, Slovak, Slovenian, Swedish, Tamil, Telugu, Ukrainian, Urdu, Vietnamese.

Without word suggestions so far. The keyboard learns the words you type: Assamese, Azerbaijani, Belarusian, Cebuano, Faroese, Frisian, Georgian, Gujarati, Haitian Creole, Hausa, Hawaiian, Igbo, Irish, Javanese, Kannada, Khmer, Kurdish (Kurmanji), Kurdish (Sorani), Kyrgyz, Lao, Latin, Luxembourgish, Malagasy, Maltese, Māori, Marathi, Mongolian, Nepali, Odia, Pashto, Punjabi, Samoan, Scottish Gaelic, Somali, Sundanese, Swahili, Tajik, Tatar, Turkmen, Uzbek, Welsh, Xhosa, Yoruba, Zulu.

Most of the new layouts were not checked by people who type in these languages every day. If something is in the wrong place, please open an issue.

![The Indonesian, Spanish, French, German, Turkish and Russian keyboards](docs/languages.png)

- Korean: the letters join into blocks as you type
- Japanese: the iPhone's kana keyboard (slide from あ for い, う, え and お) or Romaji, with kanji
- Vietnamese: Telex (`tieengs` for tiếng)
- Thai: Kedmanee, or **24 Keys** with bigger keys: tap once per letter and watch the suggestions, or hold a key for an exact letter. **รับคำเสนอ** keeps the word, **วรรค** adds a space. By [tinywifi](https://github.com/tinywifi)
- Chinese: Pinyin, Simplified or Traditional. First letters are enough for common words: `nh` for 你好
- Chinese, Zhuyin (注音, Bopomofo): Traditional Chinese on the Dachen layout. Tones can be left out, and `ㄋㄏ` is enough for 你好

![The Korean, Japanese and Chinese keyboards](docs/korean-japanese-chinese.png)

![The Thai, Thai 24 Keys and Zhuyin keyboards](docs/thai-zhuyin.png)

Add them in the app under Languages. Tap the globe for the next one, or hold it to choose.
Whole words are corrected in English only; the others get missing accents.
Sliding to type does not work in Korean, Japanese, Chinese, Vietnamese, Lao, Khmer and the languages of India.

To add a language, add a line to `Lang` in `Languages.kt`. `tools/make_packs.py` makes the word lists to download, which are in the branch `languages`.

The pictures are drawn by the app's tests, not photographed on a phone.

## What it does

- Liquid glass panel on Android 13 and newer, with live blur of the app behind it on phones that allow window blur
- Suggestions, corrections and grey word endings that the space bar accepts
- Slide to type, a trackpad on the space bar, one-handed mode, dictation
- Copied text is offered above the keys, with a clipboard history that stays on the phone and keeps what you pin on top
- Your own look: colors, or the one of your wallpaper, height, key corners, letter size, bold
- Any size: hold the globe and choose Resize Keyboard, then drag the top or the sides. The space below the keys has its own setting
- A number row, and comma and period keys beside the space bar, if you want them
- Key popups like iOS 27, the older bubble, or none
- Without predictions: no bar at all, or one with tools
- English letters as QWERTY, AZERTY, QWERTZ, Dvorak or Colemak. Auto-correction and swipe typing follow the layout
- Keyboard styles: one tap arranges the keys like on an iPhone, Gboard, Samsung or SwiftKey. Size, colors and languages stay, and everything can still be changed
- Search for any setting, and switch it right in the results
- A three-dot button on the keyboard with resize, one-handed, number row, symbols, predictions, sound, vibration and more
- Advanced settings: hold time, delete and cursor speed, how long copied text is kept, and a switch to hide the language button
- Icons in the empty space under the space bar, if you want them: copy, paste, cut, undo, redo, cursor arrows, clipboard and more, up to five
- Symbols on the letters: hold one to type its symbol
- A comma in place of the emoji key, and a button to other keyboards, if you want them
- The symbols can also be arranged like on Gboard, Samsung or SwiftKey
- A button that puts the keyboard away
- Key sounds, and your own sound file for each kind of key

<img src="docs/sounds.png" width="300" alt="Sound settings with a row for each kind of key">

## Build

You need JDK 17 or newer and the Android SDK (platform 37).

    ./gradlew :app:assembleDebug         # app/build/outputs/apk/debug/
    ./gradlew :app:testDebugUnitTest     # also draws pictures into previews/

Install the APK, open iKeyboard and follow the two steps.

To sign release builds, put `twinkeys.jks` (key alias `twinkeys`) and `twinkeys.properties` (`password=...`) in `signing/`.
That folder is not in git. Keep a copy of yours: updates only install over an app signed with the same key.

## Code

Everything is in `app/src/main/java/im/voai/twinkeys/` (Twinkeys was the first name).

- `BoardView.kt`: drawing and touch. `Layouts.kt`: keys and sizes. `Look.kt`: colours and icons. `PickActivity.kt`: the cards to choose a look from. `EmojiPane.kt`: emoji page
- `Convert.kt`: Korean blocks, kana, and the conversion to kanji and Chinese characters. `Picks.kt`: the row and page to choose them from
- `Languages.kt`: the languages and their letters. `Packs.kt`: the downloads, the only file that goes online
- `SetupActivity.kt`, `LanguagesActivity.kt`, `Page.kt`: the app's own screens
- `Glass.kt`: the glass, and the blur of the app behind
- `Words.kt`: suggestions and corrections. `Swipe.kt`: slide to type. `Typist.kt`: changes to the text
- `TwinService.kt`: the Android keyboard service. `Sounds.kt`: key sounds. `Clips.kt`: clipboard
- `tools/make_data.py` makes the word and emoji lists, `tools/make_cjk.py` the Korean, Japanese and Chinese data, `tools/make_sounds.py` the key sounds

The landing page is in `site/` (React and Vite): `npm install`, then `npm run dev`.

## License

The code is under the [MIT License](LICENSE). Other people's work in this repo keeps its own license: see [NOTICE.md](NOTICE.md).

iKeyboard is not made by, connected with or approved by Apple. It is also not connected with Google, Samsung or Microsoft. iPhone, iOS, Gboard, Samsung and SwiftKey are trademarks of their owners; the styles copy only where keys are, no files or pictures. No Apple files are
included: the font is Inter Tight, the icons are drawn in code and the sounds are generated. Sizes and light colours were measured from public pictures.
