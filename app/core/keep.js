// What this browser keeps: subs, words, style and your key. Nothing here is ever sent to Glosscue.
let opened;

function store(mode, work) {
  opened ??= new Promise((done, failed) => {
    const ask = indexedDB.open("glosscue", 1);
    ask.onupgradeneeded = () => ask.result.createObjectStore("kept");
    ask.onsuccess = () => done(ask.result);
    ask.onerror = () => failed(ask.error);
  });
  return opened.then(base => new Promise((done, failed) => {
    const change = base.transaction("kept", mode);
    const ask = work(change.objectStore("kept"));
    change.oncomplete = () => done(ask.result);
    change.onerror = change.onabort = () => failed(change.error);
  }));
}

export const kept = {
  get: (name, otherwise) => store("readonly", box => box.get(name)).then(found => found ?? otherwise),
  set: (name, value) => store("readwrite", box => box.put(value, name)),
  delete: name => store("readwrite", box => box.delete(name)),
  /** All names that begin like this. */
  names: start => store("readonly", box => box.getAllKeys(IDBKeyRange.bound(start, start + "\uffff"))),
  clear: () => store("readwrite", box => box.clear()),
};

/** Changes a kept value and gives the new one. The lock makes sure that only one tab changes it at a time. */
export const change = (name, otherwise, how) => navigator.locks.request(`glosscue ${name}`, async () => {
  const value = how(await kept.get(name, otherwise));
  await kept.set(name, value);
  return value;
});

/** Something to tell the person. The words are ready to show, and never hold a key. */
export class Problem extends Error {}

/** Is this page a part of the Chrome extension, or the website? */
export const inExtension = !!globalThis.chrome?.runtime?.id;
