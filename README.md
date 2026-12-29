<img src="brand/logo.svg" width="72" alt="">

# Hintmark

**Good English subs for YouTube videos and lives that have none. You tell it the names, nicknames and inside jokes, and it uses them.**

[![Watch the 75-second video](docs/video.jpg)](https://youtu.be/kRscYusGSEI)

**[Watch the video (75 seconds)](https://youtu.be/kRscYusGSEI)** · **[Open the website](https://hintmark.nhanrazin.workers.dev)** · **[Guide with pictures](docs/guide.md)**

Many subtitle tools translate word by word and get every name wrong. Hintmark does four things differently:

1. **Context.** You keep a small list of names, nicknames and jokes. Every video and live uses it, and you can share it as a file.
2. **It reads the picture too.** Speech goes at the bottom. Text that is printed on the video goes at the top.
3. **Whole sentences in live subs.** It waits until a sentence is finished, so you don't read broken pieces.
4. **Your own AI key.** It uses your free Gemini key. There is no Hintmark server, no account and nothing to pay.

It has a Chrome extension, which shows the subs on YouTube itself, and a [website](https://hintmark.nhanrazin.workers.dev), which shows a video with its subs underneath. The [Android app](docs/guide.md#on-an-android-phone) floats them over the YouTube app.

![The extension at work: a word in the context, making subs, and subs on a video](docs/showcase.gif)

*The real extension on a cartoon that was made for this page. Every line is Gemini's real answer, saved and played back. [Watch the cartoon on YouTube](https://youtu.be/EABcRUUjZ-Y).*

## Does the context help? A first look

One 85-second cartoon in Spanish, Korean and Japanese, once without a context and once with five nicknames in it:

| Said in the video | Wanted | Without context | With context |
|---|---|---|---|
| ¿Tú has cocinado alguna vez, **Chef Quemado**? | Chef Burnt | burnt chef | **Chef Burnt** |
| ¡Oye, **Quemado**, el humo! | Burnt | "Hey, what did I burn? The smoke." (wrong) | "Hey, what's all that smoke?" (name missing) |
| La **Tía Cucharón** se va a enfadar | Auntie Ladle | Aunt Ladle | **Auntie Ladle** |
| **허당 대장**님, 설명서 거꾸로 들고 있는데요? | Captain Clumsy | Clumsy Captain | **Captain Clumsy** |
| また**長靴さん**だね | Mr. Boot | **Mr. Boot** | **Mr. Boot** |

The wanted name came out **1 time in 5 without the context and 4 times in 5 with it**. Other things that this clip showed:

- Without the context, some lines of two people were put into one long line. With it, they were not. One try can't prove that the context is the reason.
- Both times, two small comic captions (당황 and 털썩) were missed, and spoken lines began about 0.8 seconds early.

This is one clip and one run each, so it shows what can happen and not how often. A larger test is next on the list. The clip was drawn and voiced with AI. The answers and the nicknames are in [`docs/demo`](docs/demo).

## Try it in 3 minutes

**[Step by step, with pictures](docs/guide.md)** for Chrome, Android and the website. The short version for Chrome, if you are 18 or older:

1. **Get a free key** from [Google AI Studio](https://aistudio.google.com/apikey): press **Create API key** and copy it.
2. **Get Hintmark.** Download `hintmark-extension-….zip` from [Releases](https://github.com/razinHan/hintmark/releases/latest) and unpack it.
3. **Add it to Chrome.** Open `chrome://extensions`, turn on **Developer mode** (1), press **Load unpacked** (2) and choose the unpacked folder.

   ![Developer mode and Load unpacked in Chrome](docs/guide/1-chrome.jpg)
4. **Add your key.** Click the Hintmark icon next to the address bar, then **Add your Gemini key**.
5. **Make subs.** On a YouTube video, press the round button in the corner (1), then **Make subs** (2).

   ![The button on the video, and Make subs](docs/guide/3-make.jpg)

The subs come in parts of 6 minutes, and you can start watching when the first part is ready. For a live, press **Start** under **Translate live**.

**Not yet for the EU, the UK and Switzerland.** Google only allows paid keys for apps that are offered there.

## What works, and what does not yet

| | |
|---|---|
| Videos, any spoken language to English | works |
| Live subs, Korean | works |
| Live subs, Japanese, Malay, Spanish and others | beta, see below |
| Context, packs as files, fixing lines, styles, following channels, saving subs as .srt | works |
| Android app: the same, on top of the YouTube app, and live subs over other apps | test version. It passed its tests on an emulator, but few real phones have tried it |
| Sharing between devices, AI on your own computer | planned |

**Beta** is only about lives, and only about where a sentence is cut. A language loses the word when 10 minutes of real live speech were checked and at least 9 of 10 lines are whole sentences.

Speech that is already in English gets a line too, so nothing is missing when people mix languages.

A free Gemini key allows about 20 requests a day for the best model, as developers report it. One request makes 6 minutes of subs. When it is used up, lighter models go on, and the video says so.

## How it works

```mermaid
flowchart LR
  subgraph browser [Your browser]
    button[Button on YouTube] --> maker[maker.js<br>cuts the video into parts]
    pack[(Your context)] --> maker
    pack --> live
    sound[Sound of the live] --> live[live.js<br>puts sentences together]
    maker --> subs[(Subs)] --> overlay[Lines on the video]
    live --> overlay
  end
  maker <-->|YouTube link, instructions| gemini[Gemini]
  live <-->|sound, then sentences| gemini
```

- **Videos.** Gemini opens the public YouTube link itself, so nothing is downloaded. It gets the instructions, your context and one part of the video, and returns lines with times. `core/making.js` repairs wrong times, joins the parts, and shows words that are both spoken and printed only once.
- **Lives.** The extension listens to the player and sends the sound to Gemini's live speech recognition. `core/phrases.js` decides when a sentence is finished, with rules for each language. Then a small, fast model translates it with your context.
- **One page, two homes.** The website and the extension use the same files in `app/`. There is no framework and no build step, so the code you read is the code that runs.
- **The Android app** in `android/` is written in Kotlin, with its own code for the same work. `tools/make-shared-cases.mjs` writes down what the browser code answers for hundreds of invented examples, and the Android tests must give exactly the same answers. The app follows the video's position through Android's media controls. Android calls that notification access, but the app switches off every kind of notification for itself, so it never receives one.

### Adding a language

A language is one small file in [`app/languages`](app/languages) and one line in `index.js`. It says how the language is called, its code for speech recognition, and how its sentences end. [`korean.js`](app/languages/korean.js) shows why that matters: Korean puts the verb last, so the last word tells whether more is coming.

## For developers

You need Node 22 or newer.

```sh
npm ci
npm test                          # the logic, in a second
npx playwright install chromium
npm run test:browser              # website and extension in a real Chrome, with a stand-in for YouTube and Google
npm run website                   # the website, in dist/website
npm run android-files             # after a change in app/core: the styles and the shared test cases of the Android app
```

GitHub builds the Android app and tests it on an emulator. To do it yourself, you need JDK 17 and Gradle 8.11: `cd android && gradle testReleaseUnitTest assembleRelease`.

The browser tests need no key and no internet. They also attack the app: a context pack that gives the AI orders, code inside names, a website that shows Hintmark inside itself, and a YouTube page that tries to see your key.

## Privacy and safety

- Your key, subs and words stay in your browser, or on your phone. The key is only sent to Google.
- With a free key, Google may use what you send to improve its products, and people may read it. For lives, that includes the sound of the video. See [Google's terms](https://ai.google.dev/gemini-api/terms).
- How Hintmark is protected, and how to report a problem: [SECURITY.md](SECURITY.md).

## Who made this

I am Nurhan Razin, a student of Intelligent Systems Engineering in Malaysia. I designed Hintmark, decided how it works and tested it. The code was written with help from AI (Claude).

Hintmark is free software under the [AGPL-3.0](LICENSE). You may use, study, change and share it. If you change it and offer it to others, also as an online service, you have to share your changes under the same licence. The fonts have their own free licences, in [`app/fonts/LICENSES.txt`](app/fonts/LICENSES.txt).

Hintmark is not connected to YouTube or Google.
