/** The language of the Link window. */

/**
 * Reads the saved choice. A locale with a region, such as ru-RU or uk_UA, is accepted too;
 * a missing or unknown language keeps the English fallback.
 */
export function chooseLanguage(saved, supported) {
  const code = String(saved ?? "").trim().toLowerCase().split(/[-_]/, 1)[0];
  return supported.includes(code) ? code : "en";
}
