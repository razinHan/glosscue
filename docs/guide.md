# Hintmark step by step

**On a computer:** [1 Get a key](#1-get-a-free-key-from-google) · [2 Add it to Chrome](#2-add-hintmark-to-chrome) · [3 Add your key](#3-add-your-key) · [4 Make subs](#4-make-subs) · [5 Teach it your words](#5-teach-it-your-words) · [6 Lives](#6-lives)<br>
**On an Android phone:** [Install](#install) · [Set it up](#set-it-up) · [Make subs](#make-subs-on-the-phone) · [Words and lives](#words-and-lives-on-the-phone)<br>
**Without installing anything:** [The website](#the-website)

The red numbers in the pictures are the numbers in the text. The cartoon in them was made for this project.

## On a computer

You need Chrome and a Google account. You have to be 18 or older. Google does not allow free keys for apps that are offered in the EU, the UK and Switzerland, so please don't use it there yet.

### 1. Get a free key from Google

1. Open [Google AI Studio](https://aistudio.google.com/apikey) and sign in with your Google account.
2. Press **Create API key**.
3. Copy the long key. Never show it to anybody. It works like a password.

### 2. Add Hintmark to Chrome

Download `hintmark-extension-….zip` from [Releases](https://github.com/razinHan/hintmark/releases/latest) and unpack it into a folder that you will not delete. Then write `chrome://extensions` into the address bar and press Enter.

![The top of Chrome's page for extensions, with Developer mode and Load unpacked marked](guide/1-chrome.jpg)

1. Turn on **Developer mode** at the top right.
2. Press **Load unpacked** at the top left and choose the folder that you unpacked.

To see Hintmark all the time, press the puzzle piece next to the address bar, then the pin next to Hintmark.

**Getting a newer version.** Chrome does not update an extension that you added by hand. Download the new `.zip`, unpack it into the same folder and let it replace the old files. Then press the round arrow on Hintmark's card in `chrome://extensions`, and reload YouTube. Your key, videos and words stay. The card shows the version.

**Do you still have Glosscue 0.1.0, the first name of this app?** Chrome sees Hintmark as a new app. On Glosscue's **Context** page, press **Save as a file**. Remove Glosscue, add Hintmark as above, and press **Open a pack** on its **Context** page. Add your key again. Subs that you made have to be made again, or saved as `.srt` files first.

### 3. Add your key

![The small Hintmark window, and the window for the key](guide/2-key.jpg)

1. Click the Hintmark icon next to the address bar, then **Add your Gemini key**.
2. Paste the key.
3. Tick the box if you are 18 or older.
4. Press **Save**.

### 4. Make subs

Open a YouTube video that has no English subs.

![A video with the Hintmark button in its corner and the window that it opens](guide/3-make.jpg)

1. Press the round button in the top right corner of the video.
2. Press **Make subs**. You see first how many of your free requests it needs.

The subs come in parts of 6 minutes. You can start watching when the first part is ready.

![Two moments of the cartoon: a printed text with its sub at the top, and a spoken line with its sub at the bottom](guide/4-subs.jpg)

Printed text gets its line at the top. What people say is at the bottom. Drag a line up or down if it is in the way.

### 5. Teach it your words

Do this before you make subs, because only new subs use your words. Click the Hintmark icon, then **Open**, then **Context**.

![The Context page and the window for a new word](guide/5-words.jpg)

1. Press **Add a word**.
2. Write the name, nickname or joke as people say it.
3. Write how you want to read it.
4. Press **Save**.

A friend can send you a whole list as a file. Press **Open a pack** to add it.

### 6. Lives

Open a live on YouTube.

![A live with the window for live subs](guide/6-live.jpg)

1. Press the round button.
2. Choose the language that people speak.
3. Press **Start**. The lines appear a few seconds after somebody speaks.

This also works for normal videos, if you don't want to wait for full subs.

## On an Android phone

You need Android 10 or newer and the YouTube app.

### Install

1. On the phone, open [Releases](https://github.com/razinHan/hintmark/releases/latest) and tap the file that ends in `.apk`.
2. Open the file. Android asks if your browser may install apps. Allow it and go back.
3. Tap **Install**. The app is not in the Play Store, so Play Protect can ask if you are sure.

### Set it up

![Four pictures of the phone: the three steps, the key, notification access, and display over other apps](guide/phone-1-setup.jpg)

1. **Add the key.** Paste your key (a), tick the box (b) and tap **Save** (c). To get a key, see [step 1 above](#1-get-a-free-key-from-google).
2. **Follow the video's position.** Tap **Allow**, then turn on the switch. Android calls this notification access, but Hintmark switches off every kind of notification for itself.
3. **Show subs over YouTube.** Tap **Allow**, then tap **Hintmark** in the list and turn it on.

> **Is the switch in step 2 grey, or does Android say "Restricted setting"?** That happens with apps from outside the Play Store. Tap **App info** under step 2, then the three dots at the top right, then **Allow restricted settings**. After that, tap **Allow** again.

### Make subs on the phone

![Three pictures of the phone: Share, Make subs, and the finished subs on the video](guide/phone-2-subs.jpg)

1. Play the video in the YouTube app for a moment. Then tap **Share** and choose **Hintmark**. You may have to scroll or tap **More** to find it.
2. Tap **Make subs**. You can use other apps while it works.

Play the video again and the subs float on top of it. Tap a line to move its time, fix a word or hide the subs. Drag it to move it.

### Words and lives on the phone

![Two pictures of the phone: the Context page and the Live page](guide/phone-3-more.jpg)

**Your words** are under **Context**: tap **Add a word** (1).

**Lives** are under **Live**:

1. Choose the language that people speak.
2. Tap **Open YouTube** for a live on YouTube.
3. Or tap **Choose an app** for a live in another app. Some apps don't share their sound, and then there are no subs.

Android asks every time if Hintmark may record. Choose the whole screen. When the live starts, tap the floating Hintmark logo.

## The website

[hintmark.nhanrazin.workers.dev](https://hintmark.nhanrazin.workers.dev) works in every browser, without installing anything. It shows the video with its subs underneath. It can't do lives.

![The website with the window for a YouTube link](guide/7-website.jpg)

1. Press **Add a link** (add your key first, like in [step 3](#3-add-your-key)).
2. Paste the link of a YouTube video.
3. Press **Check**, then **Make subs**. Keep the page open until they are ready.

## When something does not work

| You see | What to do |
|---|---|
| Google did not accept that key | Copy the key again, without spaces |
| You used all free requests of today | Wait for the time that it says. Finished parts are saved |
| Google is too busy right now | Nothing. It tries again by itself, or press **Try now** later |
| No round button on YouTube | Load the YouTube page again |
| On the phone, no subs on the video | Look if both switches from the setup are still on |
| A name is wrong | Add it under **Context**, remove the video from the list, and make its subs again |

Something else? [Tell me on GitHub](https://github.com/razinHan/hintmark/issues), and please never put your key in there.
