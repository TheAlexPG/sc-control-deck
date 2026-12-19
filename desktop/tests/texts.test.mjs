// node --test desktop/tests
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { texts } from "../frontend/texts.js";

const flat = (o, at = "") => Object.entries(o).flatMap(([k, v]) => (typeof v === "string" ? [[at + k, v]] : flat(v, `${at}${k}.`)));
const en = new Map(flat(texts.en));
const uk = new Map(flat(texts.uk));
const same = new Set(["title", "gameTitle"]);

test("both languages hold the same texts", () => assert.deepEqual([...en.keys()], [...uk.keys()]));

test("each text is in its own language and keeps its blanks", () => {
  for (const [key, text] of en) {
    assert.ok(!/\p{Script=Cyrillic}/u.test(text), `${key} is not English`);
    assert.ok(same.has(key) || /\p{Script=Cyrillic}/u.test(uk.get(key)), `${key} is not Ukrainian`);
    const blanks = (s) => (s.match(/\{\w+\}/g) ?? []).sort();
    assert.deepEqual(blanks(uk.get(key)), blanks(text), `${key} lost a blank`);
  }
});

test("every text the page asks for exists", () => {
  const html = readFileSync(new URL("../frontend/index.html", import.meta.url), "utf8");
  const js = readFileSync(new URL("../frontend/app.js", import.meta.url), "utf8");
  const asked = [...html.matchAll(/data-text="(\w+)"/g), ...js.matchAll(/\bt\("(\w+)"/g)].map((m) => m[1]);
  assert.ok(asked.length > 20);
  for (const key of asked) assert.ok(en.has(key), `missing text ${key}`);
});
