<img src="brand/logo.svg" width="72" alt="">

# Glosscue

**Good English subs for YouTube videos and lives that have none. You tell it the names, nicknames and inside jokes, and it uses them.**

![The extension at work: a word in the context, making subs, and subs on a video](docs/showcase.gif)

*The real extension on a cartoon that was drawn for this page. The example subs were written by hand, so this shows how the app works and not how good the AI is. Measured results are next on the list.*

Many subtitle tools translate word by word and get every name wrong. Glosscue does four things differently:

1. **Context.** You keep a small list of names, nicknames and jokes. Every video and live uses it, and you can share it as a file.
2. **It reads the picture too.** Speech goes at the bottom. Text that is printed on the video goes at the top.
3. **Whole sentences in live subs.** It waits until a sentence is finished, so you don't read broken pieces.
4. **Your own AI key.** It uses your free Gemini key. There is no Glosscue server, no account and nothing to pay.

It has a Chrome extension, which shows the subs on YouTube itself, and a website, which shows a video with its subs underneath.

## Try it in 3 minutes

You need Chrome on a computer and a Google account. You have to be 18 or older, because Google asks for that.

1. **Get a free key.** Open [Google AI Studio](https://aistudio.google.com/apikey), press **Create API key** and copy it.
2. **Get Glosscue.** On this page, press the green **Code** button, then **Download ZIP**. Unpack the file.
3. **Add it to Chrome.** Open `chrome://extensions`, turn on **Developer mode** at the top right, press **Load unpacked**, and choose the folder `app` inside the folder that you unpacked.
4. **Add your key.** Click the Glosscue icon at the top right of Chrome (it can be behind the puzzle piece), then **Add your Gemini key**.
5. **Make subs.** Open a YouTube video without English subs and press the round button in its top right corner, then **Make subs**.

The subs come in parts of 6 minutes, and you can start watching when the first part is ready. For a live, press **Start** under **Translate live**.

**Not yet for the EU, the UK and Switzerland.** Google only allows paid keys for apps that are offered there.

## What works, and what does not yet

| | |
|---|---|
| Videos, any spoken language to English | works |
| Live subs, Korean | works |
| Live subs, Japanese, Malay, Spanish and others | beta, see below |
| Context, packs as files, fixing lines, styles, following channels, saving subs as .srt | works |
| Android app, sharing between devices, AI on your own computer | planned |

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
node tools/make-showcase.mjs      # the moving picture above, after npm run website (needs ffmpeg)
```

The browser tests need no key and no internet. They also attack the app: a context pack that gives the AI orders, code inside names, a website that shows Glosscue inside itself, and a YouTube page that tries to see your key.

## Privacy and safety

- Your key, subs and words stay in your browser. The key is only sent to Google.
- With a free key, Google may use what you send to improve its products, and people may read it. For lives, that includes the sound of the video. See [Google's terms](https://ai.google.dev/gemini-api/terms).
- How Glosscue is protected, and how to report a problem: [SECURITY.md](SECURITY.md).

## Who made this

I am Nurhan Razin, a student of Intelligent Systems Engineering in Malaysia. I designed Glosscue, decided how it works and tested it. The code was written with help from AI (Claude).

Glosscue is free software under the [AGPL-3.0](LICENSE). You may use, study, change and share it. If you change it and offer it to others, also as an online service, you have to share your changes under the same licence. The fonts have their own free licences, in [`app/fonts/LICENSES.txt`](app/fonts/LICENSES.txt).

Glosscue is not connected to YouTube or Google.
