// Subs as an .srt file, which other players and editors understand.

const time = seconds => {
  const all = Math.round(seconds * 1000), two = n => String(Math.floor(n)).padStart(2, "0");
  return `${two(all / 3_600_000)}:${two(all / 60_000 % 60)}:${two(all / 1000 % 60)},${String(all % 1000).padStart(3, "0")}`;
};

/** Printed text goes to the top. {\an8} is the sign for that, and most players know it. */
export const toSrt = lines => lines.map((line, i) =>
  `${i + 1}\n${time(line.start)} --> ${time(line.end)}\n${line.lane === "top" ? "{\\an8}" : ""}${line.text.replace(/\n{2,}/g, "\n").trim()}\n`).join("\n");
