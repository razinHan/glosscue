// The hidden page of the extension that makes subs. It goes on when you close YouTube, until Chrome is closed.
import { videos, work } from "./core/maker.js";

let quiet = 0;
async function round() {
  await work().catch(console.error);
  quiet = (await videos()).some(v => ["waiting", "working"].includes(v.status)) ? 0 : quiet + 1;
  if (quiet > 12) window.close(); // a minute without work
  else setTimeout(round, 5000);
}
round();
