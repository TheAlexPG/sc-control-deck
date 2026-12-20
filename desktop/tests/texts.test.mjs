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
  const asked = [...html.matchAll(/data-(?:text|label)="(\w+)"/g), ...js.matchAll(/\bt\("(\w+)"/g), ...js.matchAll(/\? "(\w+)" : "(\w+)"\)/g)].flatMap((m) => m.slice(1));
  assert.ok(asked.length > 20);
  for (const key of asked) assert.ok(en.has(key), `missing text ${key}`);
});

test("every state of the game and every error from the program has a text", () => {
  const rust = (name) => readFileSync(new URL(`../src/${name}.rs`, import.meta.url), "utf8");
  const states = [...rust("lan").matchAll(/tell\("([\w-]+)"\)/g)].map((m) => m[1]);
  assert.equal(new Set(states).size, 5);
  for (const state of states) assert.ok(en.has(`gameStates.${state}`), `missing state ${state}`);
  const errors = [...(rust("main") + rust("sharing")).matchAll(/Err\("([\w-]+)"\.into\(\)\)|map_err\(\|_\| "(\w+)"\)/g)].map((m) => m[1] ?? m[2]);
  errors.push(...[...rust("update").matchAll(/"(update-\w+)"/g)].map((m) => m[1]));
  assert.deepEqual([...new Set(errors)].sort(), ["no-passphrase", "passphrase", "port", "update-broken", "update-folder", "update-offline"]);
  for (const error of errors) assert.ok(en.has(`errors.${error}`), `missing error ${error}`);
});
