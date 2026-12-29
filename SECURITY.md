# Security

## Reporting a problem

Please don't open a public issue for a security problem. On the page of this repository, open **Security**, then **Report a vulnerability**. Only the maintainer can read it. You get an answer within a week.

Only the newest version is supported.

## What could go wrong, and what stops it

| Way in | What stops it | Test |
|---|---|---|
| Somebody wants your Gemini key | It is kept only in the storage of the extension or the website, sent only to Google, and never put into the page, a message or an error | `tests/browser` |
| YouTube's page looks for the key | The key is typed in the extension's own page. The window on YouTube is in a closed shadow root | `extension.test.mjs` |
| A script on YouTube presses our buttons | Only real clicks count | `extension.test.mjs` |
| Foreign code in Glosscue sends data away | Strict content policy: only own code, and only Google can be reached. No inline scripts or styles | `website.test.mjs` |
| Another website shows Glosscue inside itself to steal a click | `frame-ancestors 'none'` from the host, and the page removes itself | `website.test.mjs` |
| A context pack from a stranger holds code | Text is only ever shown as text. Size, form, length and hidden signs are checked | `pack.test.mjs`, `website.test.mjs` |
| A pack or a video tells the AI to do something else | The words are sent as marked data. The answer must have the form of subtitle lines, and is only shown as text. **What is left:** a bad pack can still make subs wrong, so you see all its words before you add it | `pack.test.mjs` |
| An odd video or channel id reaches another address | Every id is checked before it is used | `making.test.mjs`, `channels.test.mjs` |
| Another Android app wants your key | It is locked with a secret that Android itself keeps, and backups are off | `PhoneTest.kt` |
| Somebody offers a false Android app | Real ones are signed with the maintainer's own key. The build tools never see it, because the signature is put on afterwards | `tools/sign-android.sh` |
| A build tool is swapped | Fixed versions for packages, fixed commits for GitHub actions | `.github/workflows` |
| A key is committed by mistake | `tools/check-secrets.mjs` looks through all files and the whole history on every push | `check.yml` |

## Things you should know

- Google's live service only accepts a key inside the address of the connection when a browser asks. The connection is encrypted, and the address is not shown or saved by Glosscue.
- Everybody who can use your browser profile can use your key. You can delete it under **Settings**, and in [Google AI Studio](https://aistudio.google.com/apikey).
- Nothing in this repository is secret. There is no Glosscue server.
