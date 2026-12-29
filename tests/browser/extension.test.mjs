// The extension in a real Chrome, on a pretend YouTube.
import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { CHANNEL, KEY, LIVE, makeWorld, VIDEO } from "./world.mjs";

let world, chrome, page, tube;
before(async () => {
  world = await makeWorld();
  chrome = await world.browser({ extension: true });
  page = await chrome.page("index.html");
});
after(async () => { await chrome?.close(); await world?.close(); });
const press = (name, where = page) => where.getByRole("button", { name, exact: true }).click();

// The window on YouTube is in a closed shadow root, so not even a test can look inside. It is pressed at its place, and read from its picture of the accessibility tree.
async function seen() {
  const session = await chrome.context.newCDPSession(tube), { nodes } = await session.send("Accessibility.getFullAXTree");
  await session.detach();
  return nodes.filter(n => !n.ignored && n.name?.value);
}
async function waitFor(text) {
  for (let i = 0; i < 80; i++) {
    if ((await seen()).some(n => n.name.value.includes(text))) return;
    await tube.waitForTimeout(250);
  }
  assert.fail(`"${text}" did not appear. There is: ${(await seen()).map(n => n.name.value).join(" | ")}`);
}
async function pressOnTube(name) {
  await waitFor(name);
  const node = (await seen()).find(n => n.role.value === "button" && n.name.value === name), session = await chrome.context.newCDPSession(tube);
  await session.send("DOM.scrollIntoViewIfNeeded", { backendNodeId: node.backendDOMNodeId });
  const { model: { content: c } } = await session.send("DOM.getBoxModel", { backendNodeId: node.backendDOMNodeId });
  await tube.mouse.click((c[0] + c[4]) / 2, (c[1] + c[5]) / 2);
  await session.detach();
}
const lane = name => tube.locator(`.glosscue-${name} > span`).textContent();

test("the key and a word are saved on the page of the extension", async () => {
  await press("Add your key");
  await page.getByLabel("Key").fill(KEY);
  await page.getByLabel("I am 18 or older").check();
  await press("Save");
  await page.getByText("No subs yet").waitFor();
  await page.goto(page.url().replace(/#.*|$/, "#context"));
  await press("Add a word");
  await page.getByLabel("As it is said or written").fill("준호");
  await page.getByLabel("In English, as you want it").fill("Junho");
  await press("Save");
});

test("the button on YouTube makes subs, and they appear on the video", async () => {
  tube = await chrome.page(`https://www.youtube.com/watch?v=${VIDEO}`);
  await pressOnTube("Glosscue subs");
  await waitFor("Make English subs?");
  await waitFor("Gemini needs about 1 request.");
  await pressOnTube("Make subs");
  await waitFor("This video has your subs");
  await tube.evaluate(() => { document.querySelector("video").currentTime = 9; });
  await tube.waitForFunction(() => document.querySelector(".glosscue-bottom > span")?.textContent === "Junho burned it again.");
  assert.equal(await lane("top"), "A moment later");
  const { body } = world.asked.find(a => a.path.includes("3.8-flash:stream"));
  assert.match(body.contents[0].parts[1].text, /\["준호","Junho"\]/);
});

test("the subs are on YouTube, but nothing of the player is hidden", async () => {
  const boxes = await tube.evaluate(() => ({ video: getComputedStyle(document.querySelector("video")).visibility, children: document.querySelector("#movie_player").firstElementChild.tagName }));
  assert.deepEqual(boxes, { video: "visible", children: "VIDEO" });
});

test("a click that a script makes does nothing", async () => {
  await tube.mouse.click(300, 300); // closes the window
  await tube.evaluate(() => document.querySelector(".glosscue")?.click());
  await tube.waitForTimeout(500);
  assert.ok(!(await seen()).some(n => n.name.value === "Hide subs"));
});

test("live subs: a sentence that comes in two halves becomes one line", async () => {
  tube = await chrome.page(`https://www.youtube.com/watch?v=${LIVE}`);
  await tube.evaluate(() => document.querySelector("video").play());
  await pressOnTube("Glosscue subs");
  await waitFor("Translate live");
  await pressOnTube("Start");
  await waitFor("Live subs are on");
  await tube.waitForFunction(() => [...document.querySelectorAll(".glosscue-live span")].some(s => s.textContent === "EN(저는 항상 마지막에 간을 봐요.)"), null, { timeout: 30_000 });
  const live = world.asked.find(a => a.path === "live");
  assert.deepEqual(live.setup.inputAudioTranscription.languageCodes, ["ko-KR"]);
  assert.deepEqual(live.setup.inputAudioTranscription.customVocabulary, ["준호"]);
  assert.ok(live.sounds > 5);
  await pressOnTube("Stop");
  await waitFor("Translate live");
});

test("a channel is followed without a second key, also when YouTube's feed is away for a while", async () => {
  tube = await chrome.page(`https://www.youtube.com/watch?v=${VIDEO}`);
  await pressOnTube("Glosscue subs");
  await pressOnTube("Follow this channel");
  await waitFor("Stop following");
  await page.goto(page.url().replace(/#.*|$/, "#videos"));
  await page.reload();
  await press("Refresh");
  await page.getByText("YouTube's list of new videos does not answer right now").waitFor();
  world.google.feed = 200;
  await press("Refresh");
  await page.getByText("새로운 요리").waitFor();
  assert.equal(await page.getByText("New on your channels").count(), 1);
  await page.goto(page.url().replace(/#.*|$/, "#settings"));
  await page.getByText("Kitchen <b>bold</b>").waitFor(); // a name with code in it stays text
  assert.ok(CHANNEL);
});

test("the size and the style of the small window reach the video", async () => {
  const small = await chrome.page("popup.html");
  const before = await tube.evaluate(() => parseFloat(document.querySelector(".glosscue-bottom").style.fontSize));
  await small.locator("#size").selectOption({ label: "Huge" });
  await tube.waitForFunction(old => parseFloat(document.querySelector(".glosscue-bottom").style.fontSize) > old, before);
  await small.locator("#show").uncheck();
  await tube.evaluate(() => { document.querySelector("video").currentTime = 9; });
  await tube.waitForFunction(() => document.querySelector(".glosscue-bottom > span").textContent === "");
  assert.deepEqual(small.problems, []);
});

test("YouTube's page never sees the key, and nothing went to an unknown place", async () => {
  for (const one of chrome.context.pages().filter(p => p.url().startsWith("https://www.youtube.com"))) {
    const heard = await one.evaluate(() => JSON.stringify(window.heard) + document.documentElement.outerHTML + JSON.stringify({ ...localStorage }));
    assert.ok(!heard.includes(KEY));
  }
  const unknown = world.asked.map(a => a.path).filter(path => path.startsWith("UNKNOWN") && !/ (accounts|update|clients\d?|safebrowsing\w*|optimizationguide-pa)\.google(apis)?\.com/.test(path)); // Chrome itself asks those
  assert.deepEqual(unknown, []);
  assert.deepEqual(page.problems.filter(p => !p.includes("503")), []); // the feed was away on purpose
});
