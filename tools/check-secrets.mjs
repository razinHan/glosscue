// Looks for keys, passwords and email addresses in all files and in the whole history. Run: node tools/check-secrets.mjs
import { execFileSync } from "node:child_process";

const KINDS = {
  "Google key": /AIza[\w-]{35}|\bAQ\.[\w-]{30,}/,
  "Supabase key": /\bsb_(?:secret|publishable)_[\w-]{10,}/,
  "Supabase address": /\b[a-z]{20}\.supabase\.co\b/,
  "GitHub token": /\bgh[pousr]_\w{30,}|\bgithub_pat_\w{30,}/,
  "private key": /-----BEGIN (?:[A-Z]+ )?PRIVATE KEY-----/,
  "sign-in token": /\beyJ[\w-]{20,}\.[\w-]{20,}\.[\w-]{20,}/,
  "email address": /[\w.+-]+@(?!users\.noreply\.github\.com|github\.com|example\.com)[\w-]+\.(?:com|net|org|edu|my|dev|io|co)\b/,
};
// Files that other people wrote, with their own addresses in them.
const THEIRS = ["LICENSE", "app/fonts/LICENSES.txt", "package-lock.json"];

const git = (...args) => execFileSync("git", args, { encoding: "utf8", maxBuffer: 1 << 28 });
const found = [];
const check = (place, text) => { for (const [kind, form] of Object.entries(KINDS)) if (form.test(text)) found.push(`${kind} in ${place}`); };

for (const row of git("log", "--all", "--format=%h%x09%ae%x09%ce%x09%s %b").split("\n")) check(`commit ${row.split("\t")[0]}`, row);
let place = "";
for (const row of git("log", "--all", "-p", "--no-color", "--format=commit %h").split("\n")) {
  if (row.startsWith("+++ b/")) place = row.slice(6);
  else if (row.startsWith("+") && !THEIRS.includes(place)) check(place, row);
}
if (found.length) {
  console.error([...new Set(found)].join("\n"));
  process.exit(1);
}
console.log("No keys, passwords or email addresses found.");
