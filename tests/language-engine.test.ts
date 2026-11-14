import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { translate, type Key } from "../lib/i18n";
import { isLocale, locales, preferredLocale } from "../lib/locales";

const root = "android-native/app/src/main/res";
const resources = (folder: string) => {
  const xml = readFileSync(`${root}/${folder}/strings.xml`, "utf8");
  const entries = [...xml.matchAll(/<string name="([^"]+)">([\s\S]*?)<\/string>/g)];
  const map = new Map(entries.map((entry) => [entry[1], entry[2]]));
  assert.equal(map.size, entries.length, `Duplicate strings in ${folder}`);
  return map;
};
test("core Android resources cover every key in English, Amharic and Afaan Oromoo", () => {
  const english = resources("values");
  for (const folder of ["values-am", "values-om"]) {
    const localized = resources(folder);
    assert.deepEqual([...localized.keys()].sort(), [...english.keys()].sort());
    for (const [key, value] of localized) assert.ok(value.trim(), `${folder}: ${key}`);
    assert.equal(localized.get("app_name"), "Sera");
  }
  assert.equal(resources("values-am").get("refresh_feed"), "ልጥፎችን አድስ");
});
test("web interface dictionary has explicit Afaan Oromoo translations for every key", () => {
  const source = readFileSync("lib/i18n.ts", "utf8");
  const [english, oromo] = source.split("const oromo:");
  const keys = [...english.matchAll(/^  (\w+): \[/gm)].map(m => m[1] as Key);
  const translated = [...oromo.matchAll(/^  "(\w+)":/gm)].map(m => m[1]);
  assert.ok(keys.length > 0);
  assert.deepEqual([...keys].sort(), translated.sort());
  for (const key of keys) for (const locale of ["en", "am", "om"] as const) {
    assert.ok(translate(locale, key).trim(), `${locale}: ${key}`);
  }
});
test("only the three supported UI locales are accepted", () => {
  assert.deepEqual(locales.map(l => l.code), ["en", "am", "om"]);
  for (const value of ["ar", "ti", "so", "aa", "fr", null]) assert.equal(isLocale(value), false);
});

test("explicit locale wins over browser preference and unsupported locales fall back safely", () => {
  assert.equal(preferredLocale("am", ["om-ET", "en-US"]), "am");
  assert.equal(preferredLocale(null, ["om-ET", "en-US"]), "om");
  assert.equal(preferredLocale(null, ["fr-FR", "am-ET"]), "am");
  assert.equal(preferredLocale("ar", ["fr-FR"]), "en");
  assert.equal(preferredLocale(null, []), "en");
});

// The selector updates client state instead of navigating or re-fetching the route.
test("language switching does not refresh or navigate the current web page", () => {
  const selector = readFileSync("components/language-selector.tsx", "utf8");
  assert.match(selector, /setLang\(next\)/);
  assert.doesNotMatch(selector, /router\.(?:refresh|push|replace)\(|location\.(?:reload|assign|replace)\(/);
  const store = readFileSync("components/store.tsx", "utf8");
  assert.match(store, /const interfaceLocale = value\.locale;/);
});

test("premium inputs preserve shared styling and explicit text-only scope", () => {
  const css = readFileSync("app/sera-premium-inputs.css", "utf8");
  assert.match(css, /\.sera-premium-composer \.sera-premium-editor textarea/);
  assert.match(css, /\.sera-chat-page \.sera-chat-compose-row textarea/);
  assert.match(css, /data-sera-theme=dark/);
  assert.match(css, /input:is\(\[type=text\]/);
  assert.match(readFileSync("app/layout.tsx", "utf8"), /sera-premium-inputs\.css/);
  const native = readFileSync("android-native/app/src/main/java/et/sera/nativeapp/SeraInputDesign.kt", "utf8");
  assert.match(native, /MaterialTheme\.typography\.bodyLarge/);
  assert.match(native, /fillMaxWidth\(\)/);
});
