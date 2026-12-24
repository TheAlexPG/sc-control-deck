// node --test desktop/tests
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { chooseLanguage } from "../frontend/language.js";
import { texts } from "../frontend/texts.js";

const flat = (o, at = "") => Object.entries(o).flatMap(([k, v]) => (typeof v === "string" ? [[at + k, v]] : flat(v, `${at}${k}.`)));
const languages = Object.keys(texts);
const textsBy = Object.fromEntries(languages.map((language) => [language, new Map(flat(texts[language]))]));
const en = textsBy.en;
const cyrillic = /\p{Script=Cyrillic}/u;
const same = new Set(["title", "gameTitle"]);
const blanks = (s) => (s.match(/\{\w+\}/g) ?? []).sort();
const html = readFileSync(new URL("../frontend/index.html", import.meta.url), "utf8");
const js = readFileSync(new URL("../frontend/app.js", import.meta.url), "utf8");

test("English, Ukrainian and Russian are present", () => assert.deepEqual(languages, ["en", "uk", "ru"]));

test("English has no blank or Cyrillic text", () => {
  for (const [key, text] of en) {
    assert.ok(text.trim().length > 0, `en.${key} is empty`);
    assert.ok(!cyrillic.test(text), `${key} is not English`);
  }
});

for (const language of languages.filter((code) => code !== "en")) {
  test(`${language} holds every English key and no others`, () => assert.deepEqual([...textsBy[language].keys()], [...en.keys()]));

  test(`${language} is complete, translated and keeps its placeholders`, () => {
    for (const [key, text] of en) {
      const translated = textsBy[language].get(key);
      assert.ok(typeof translated === "string" && translated.trim().length > 0, `${language}.${key} is empty`);
      assert.ok(same.has(key) || cyrillic.test(translated), `${language}.${key} is not translated: ${translated}`);
      assert.ok(same.has(key) || translated !== text, `${language}.${key} repeats English: ${translated}`);
      assert.deepEqual(blanks(translated), blanks(text), `${language}.${key} lost a placeholder`);
    }
  });
}

test("every text the page asks for exists in every language", () => {
  const asked = [...html.matchAll(/data-(?:text|label)="(\w+)"/g), ...js.matchAll(/\bt\("(\w+)"/g), ...js.matchAll(/\? "(\w+)" : "(\w+)"\)/g)].flatMap((m) => m.slice(1));
  assert.ok(asked.length > 20);
  for (const key of asked) {
    for (const language of languages) assert.ok(textsBy[language].has(key), `missing ${language}.${key}`);
  }
});

test("every state of the game and every error from the program has a text in every language", () => {
  const rust = (name) => readFileSync(new URL(`../src/${name}.rs`, import.meta.url), "utf8");
  const states = [...rust("lan").matchAll(/tell\("([\w-]+)"\)/g)].map((m) => m[1]);
  assert.equal(new Set(states).size, 5);
  for (const state of states) {
    for (const language of languages) assert.ok(textsBy[language].has(`gameStates.${state}`), `missing ${language} state ${state}`);
  }
  const errors = [...(rust("main") + rust("sharing")).matchAll(/Err\("([\w-]+)"\.into\(\)\)|map_err\(\|_\| "(\w+)"\)/g)].map((m) => m[1] ?? m[2]);
  errors.push(...[...rust("update").matchAll(/"(update-\w+)"/g)].map((m) => m[1]));
  assert.deepEqual([...new Set(errors)].sort(), ["no-passphrase", "passphrase", "port", "update-broken", "update-folder", "update-offline"]);
  for (const error of errors) {
    for (const language of languages) assert.ok(textsBy[language].has(`errors.${error}`), `missing ${language} error ${error}`);
  }
});

test("the visible switch offers every language", () => {
  const buttons = [...html.matchAll(/<button\b([^>]*\bdata-language="([^"]+)"[^>]*)>/g)].map((m) => ({ attributes: m[1], code: m[2] }));
  assert.deepEqual(buttons.map((b) => b.code).sort(), ["en", "ru", "uk"]);
  for (const { attributes, code } of buttons) {
    assert.ok(attributes.includes(`lang="${code}"`), `button ${code} has no lang attribute`);
    assert.match(attributes, /(?:^|\s)title="[^"]+"/, `button ${code} has no title`);
    assert.match(attributes, /(?:^|\s)aria-label="[^"]+"/, `button ${code} has no aria-label`);
  }
  const russian = buttons.find((b) => b.code === "ru");
  assert.ok(russian.attributes.includes('title="Русский"') && russian.attributes.includes('aria-label="Русский"'), "the Russian switch button is not labelled in Russian");
});

test("the choice is saved and restored, with English as the fallback", () => {
  assert.match(js, /chooseLanguage\(localStorage\.getItem\("language"\) \|\| navigator\.language, Object\.keys\(texts\)\)/);
  assert.match(js, /localStorage\.setItem\("language", language\)/);
  const supported = languages;
  assert.equal(chooseLanguage("ru", supported), "ru");
  assert.equal(chooseLanguage("uk", supported), "uk");
  assert.equal(chooseLanguage("en", supported), "en");
  for (const tag of ["ru-RU", " RU_ru ", "ru"]) assert.equal(chooseLanguage(tag, supported), "ru");
  for (const tag of ["uk-UA", "UK_ua"]) assert.equal(chooseLanguage(tag, supported), "uk");
  for (const tag of [null, undefined, "", "de", "rus", "xx-YY", 42]) assert.equal(chooseLanguage(tag, supported), "en");
});
