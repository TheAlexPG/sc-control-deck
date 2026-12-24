import { texts } from "./texts.js";
import { chooseLanguage } from "./language.js";

const { invoke } = window.__TAURI__.core;
const { listen } = window.__TAURI__.event;

const $ = (id) => document.getElementById(id);
  // First run: follow the Windows/WebView UI language when it has a deck translation.
  // A saved explicit choice (EN/УКР/РУС) always wins; unsupported system languages fall back to English.
  let language = chooseLanguage(localStorage.getItem("language") || navigator.language, Object.keys(texts));
/** Which of the two ways to connect is open: usb or lan. */
let way = localStorage.getItem("way") === "lan" ? "lan" : "usb";
let status = null;
let sharing = null;
let about = { version: "", deck: "", canInstall: false, web: false, autostart: false };
/** The job in progress, or null. */
let busy = null;
/** Keep message keys so a language change also translates progress and errors. */
let note = null;
/** What the strip under the title bar says about a newer version, or null. Holds a message key. */
let news = null;
/** The version that can be installed, or null. */
let newer = null;
/** The address was just copied. */
let copied = false;

const t = (key, values = {}) => fill(texts[language][key], values);
const fill = (text, values) => text.replace(/\{(\w+)\}/g, (_, name) => values[name] ?? "");
const explain = (code) => {
  const errors = texts[language].errors;
  return Object.hasOwn(errors, code) ? errors[code] : fill(errors.unknown, { e: code });
};

/** What each step shows. state is done, now (the player must act), or later (waits for an earlier step). */
export function steps(s, a) {
  const waiting = s.devices.some((d) => !d.allowed);
  const several = !s.tablet && s.devices.filter((d) => d.allowed).length > 1;
  const tablet = s.devices.find((d) => d.serial === s.tablet);
  const outdated = Boolean(s.installed && a.canInstall && a.deck && s.installed !== a.deck);
  const list = [
    { id: "adb", done: s.adb, text: s.adb ? t("adbOk") : t("adbMissing") },
    {
      id: "tablet",
      done: Boolean(s.tablet && s.linked),
      text: tablet ? (s.linked ? tablet.model : t("tabletLinking", { model: tablet.model }))
        : several ? t("tabletChoose") : waiting ? t("tabletWaiting") : t("tabletNone"),
    },
    {
      id: "app",
      done: Boolean(s.installed) && !outdated,
      text: !s.installed ? t(a.canInstall ? "appMissing" : "appManual")
        : outdated ? t("appUpdate", { v: s.installed, n: a.deck }) : t("appVersion", { v: s.installed }),
    },
    { id: "game", done: s.game, text: s.game ? t("gameOk") : t("gameOff") },
  ];
  if (!s.checked) return list.map((x) => ({ ...x, done: false, text: "", state: "later" }));
  const current = list.findIndex((x) => !x.done);
  return list.map((x, i) => ({ ...x, state: x.done ? "done" : i === current ? "now" : "later" }));
}

function renderDevices() {
  const devices = $("devices");
  const allowed = status.devices.filter((d) => d.allowed);
  devices.replaceChildren();
  if (allowed.length < 2) return;

  function label(d) {
    return allowed.some((other) => other !== d && other.model === d.model)
      ? `${d.model} · ${d.serial}` : d.model;
  }
  const choose = (d) => job("choose", "tablet", () => invoke("choose_tablet", { serial: d.serial }), "working");
  // Two direct choices for first setup. After selection the switcher fits on the status line.
  if (!status.tablet && allowed.length === 2) {
    for (const d of allowed) {
      const button = document.createElement("button");
      button.textContent = button.title = label(d);
      button.disabled = Boolean(busy);
      button.onclick = () => choose(d);
      devices.append(button);
    }
  } else {
    const select = document.createElement("select");
    select.setAttribute("aria-label", t("selectDevice"));
    if (!status.tablet) select.add(new Option(t("selectDevice"), ""));
    for (const d of allowed) select.add(new Option(label(d), d.serial));
    select.value = status.tablet ?? "";
    select.title = select.selectedOptions[0]?.text ?? "";
    select.disabled = Boolean(busy);
    select.onchange = () => {
      const device = allowed.find((d) => d.serial === select.value);
      if (device) choose(device);
    };
    devices.append(select);
  }
}

function render() {
  document.documentElement.lang = language;
  document.querySelector(".languages").setAttribute("aria-label", t("language"));
  document.querySelectorAll("[data-text]").forEach((e) => (e.textContent = t(e.dataset.text)));
  document.querySelectorAll("[data-label]").forEach((e) => {
    e.title = t(e.dataset.label);
    e.setAttribute("aria-label", e.title);
  });
  document.querySelector(".ways").setAttribute("aria-label", t("way"));
  $("passphrase").placeholder = t("passHint");
  document.querySelectorAll("[data-language]").forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.language === language)));
  document.querySelectorAll("[data-way]").forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.way === way)));
  $("usb").hidden = way !== "usb";
  $("lan").hidden = way !== "lan";
  $("autostart").checked = about.autostart;
  $("version").textContent = about.version;
  $("updates").checked = updatesOn();
  const shown = news ?? (newer ? { key: "updateOut" } : null);
  $("update").hidden = !shown;
  if (shown) {
    $("update").dataset.bad = String(Boolean(shown.code));
    $("update").querySelector("p").textContent = shown.code ? explain(shown.code) : t(shown.key, { v: newer ?? about.version });
  }
  for (const id of ["news", "update-now"]) $(id).hidden = !newer || shown?.key === "updating";
  $("update-now").disabled = Boolean(busy);
  if (!status || !sharing) return;
  renderSharing();

  const list = steps(status, about);
  const current = list.findIndex((x) => x.state === "now");
  const all = status.checked && current === -1;
  const progress = all || !status.checked ? "" : t("current", { n: current + 1 });
  document.body.dataset.state = all ? "ready" : "waiting";
  document.body.classList.toggle("live", Boolean(all || sharing?.running));
  $("progress").textContent = progress;
  $("summary").textContent = t(!status.checked ? "checking" : all ? "ready" : "waiting");
  for (const [i, step] of list.entries()) {
    const box = $(`step-${step.id}`);
    const station = $(`station-${step.id}`);
    station.dataset.state = step.state;
    if (i) station.dataset.powered = String(list[i - 1].done && step.done);
    box.dataset.state = step.state;
    const heading = box.querySelector("h2");
    const state = step.done ? t("complete") : i === current ? progress : t("later");
    heading.setAttribute("aria-label", `${heading.textContent}, ${state}`);
    const detail = box.querySelector(".text");
    detail.textContent = detail.title = step.text;
  }

  const linked = list[1].done;
  $("pair").hidden = !linked || !list[2].done;
  $("download").hidden = status.adb || !status.checked;
  $("install").hidden = !linked || !about.canInstall || list[2].done;
  $("install").textContent = t(status.installed ? "update" : "install");
  $("open").hidden = !linked || !status.installed;
  $("send").disabled = $("pair").hidden || Boolean(busy);
  $("passphrase").readOnly = busy === "send";
  for (const id of ["download", "install", "open"]) $(id).disabled = Boolean(busy);
  renderDevices();

  // A cable can come out while a command is running, hiding its original controls.
  const displaced = (note?.step === "pass" && $("pair").hidden) || (note?.step === "app" && !linked);
  const noteStep = displaced ? list[current]?.id : note?.step;
  document.querySelectorAll(".note").forEach((e) => {
    const mine = noteStep === e.dataset.step ? note : null;
    e.textContent = e.title = !mine ? "" : mine.bad ? explain(mine.code) : t(mine.key);
    e.dataset.bad = String(Boolean(mine?.bad));
    e.dataset.busy = String(Boolean(mine && busy));
  });
}

function renderSharing() {
  const { running, url, qr, addresses, address, game, saved } = sharing;
  $("lan").dataset.on = String(running);
  $("lan-off").hidden = $("lan-off-text").hidden = running;
  $("lan-on").hidden = $("place").hidden = !running;

  // An SVG has no hidden property, only the attribute.
  $("qr").toggleAttribute("hidden", !qr);
  $("scan").hidden = !qr;
  if (qr) {
    // Four empty modules around the code help cameras to find it.
    $("qr").setAttribute("viewBox", `-4 -4 ${qr.size + 8} ${qr.size + 8}`);
    $("qr").setAttribute("aria-label", t("scan"));
    $("qr").firstElementChild.setAttribute("d", qr.path);
  }
  $("url").textContent = url ?? t("noAddress");
  // Break the line in front of the key.
  if (url) $("url").replaceChildren(url.split("#")[0], document.createElement("wbr"), `#${url.split("#")[1]}`);
  $("copy").hidden = !url;
  $("copy").querySelector("span").textContent = t(copied ? "copied" : "copy");
  $("browsers").querySelector("span").textContent = t("connected", { n: sharing.browsers });
  // Without a browser nobody has tried the passphrase yet, only whether the game is there.
  $("lan-game").querySelector("span").textContent = game ? texts[language].gameStates[game] : t(status.game ? "gameOk" : "telemetryOff");
  $("lan-game").dataset.good = String(game ? game === "live" : status.game);

  $("address-row").hidden = addresses.length < 2;
  $("address").replaceChildren(...addresses.map((a) => new Option(`${a.ip} · ${a.name}`, a.ip)));
  $("address").value = address ?? "";

  // While sharing, the passphrase matters again only when the game refuses it.
  const refused = game === "wrong-passphrase" || game === "no-passphrase";
  $("share").hidden = running && !refused;
  document.querySelector(".hints").hidden = running && refused;
  // A connected device has proved that the network and the firewall are fine.
  document.querySelectorAll(".hints .first").forEach((e) => (e.hidden = sharing.browsers > 0));
  $("lan-pass-help").hidden = saved;
  $("lan-passphrase").placeholder = t(saved ? "passSaved" : "passHint");
  $("lan-passphrase").readOnly = busy === "share";
  $("start").textContent = t(running ? "save" : "start");
  $("new-key").title = t("newKeyHelp");
  for (const id of ["start", "stop", "new-key", "address"]) $(id).disabled = Boolean(busy);
  $("no-deck").hidden = about.web;
  $("at-start").checked = sharing.atStart;
}

async function job(name, step, run, during, after) {
  if (busy) return;
  busy = name;
  note = { step, key: during };
  render();
  try {
    await run();
    note = after ? { step, key: after } : null;
    return true;
  } catch (code) {
    note = { step, code: String(code), bad: true };
    return false;
  } finally {
    busy = null;
    render();
  }
}

$("download").onclick = () => job("download", "adb", () => invoke("download_adb", {}), "working");
$("install").onclick = () => job("install", "app", () => invoke("install_deck", {}), "confirm");
$("open").onclick = () => job("open", "app", () => invoke("open_deck", {}), "working");
$("pair").onsubmit = async (event) => {
  event.preventDefault();
  if ($("send").disabled) return;
  const sent = await job("send", "pass", () => invoke("send_passphrase", { passphrase: $("passphrase").value }), "working", "passSent");
  if (sent) $("passphrase").value = "";
};
$("share").onsubmit = async (event) => {
  event.preventDefault();
  const passphrase = $("lan-passphrase").value;
  const done = await job("share", "lan", () => (sharing.running
    ? invoke("save_passphrase", { passphrase }) : invoke("start_sharing", { passphrase })), "working", passphrase ? "passStored" : "");
  if (done) $("lan-passphrase").value = "";
  else $("lan-passphrase").focus();
};
$("stop").onclick = () => job("stop", "lan", () => invoke("stop_sharing"), "working");
$("new-key").onclick = () => job("new-key", "lan", () => invoke("new_key"), "working", "newKeyDone");
$("address").onchange = (event) => {
  // Read now: starting the job draws the list again.
  const ip = event.target.value;
  job("address", "lan", () => invoke("choose_address", { ip }), "working");
};
$("copy").onclick = async () => {
  await navigator.clipboard.writeText(sharing.url);
  copied = true;
  render();
  setTimeout(() => {
    copied = false;
    render();
  }, 2000);
};
$("at-start").onchange = (event) => invoke("share_at_start", { on: event.target.checked }).catch(render);
$("autostart").onchange = async (event) => {
  const on = event.target.checked;
  try {
    await invoke("set_autostart", { on });
    about.autostart = on;
  } catch {
    render();
  }
};
document.querySelectorAll("[data-language]").forEach((button) => {
  button.onclick = () => {
    language = button.dataset.language;
    localStorage.setItem("language", language);
    render();
  };
});

document.querySelectorAll("[data-way]").forEach((button) => {
  button.onclick = () => {
    way = button.dataset.way;
    localStorage.setItem("way", way);
    render();
  };
});

const updatesOn = () => localStorage.getItem("updates") !== "false";
/** Asks GitHub for a newer version. Only the player who asked is told when there is none or no answer. */
async function lookForUpdate(asked) {
  if (busy === "update") return;
  if (asked) say({ key: "updateLooking" });
  try {
    newer = await invoke("check_update");
    if (asked) say(newer ? null : { key: "updateNone" }, 4000);
    else render();
  } catch (code) {
    if (asked) say({ code: String(code) }, 8000);
  }
}
/** Shows a message in the strip, for a while if it is only news. */
function say(message, forHowLong) {
  news = message;
  render();
  if (message && forHowLong) setTimeout(() => news === message && say(null), forHowLong);
}
$("version").onclick = () => lookForUpdate(true);
$("news").onclick = () => invoke("open_news").catch(() => {});
$("update-now").onclick = async () => {
  if (busy) return;
  busy = "update";
  say({ key: "updating" });
  try {
    await invoke("install_update");
  } catch (code) {
    busy = null;
    say({ code: String(code) }, 12000);
  }
};
$("updates").onchange = (event) => {
  localStorage.setItem("updates", event.target.checked);
  if (event.target.checked) lookForUpdate(true);
};

// The bar replaces the Windows title bar. Closing only hides the window, the link stays in the tray.
const frame = window.__TAURI__.window.getCurrentWindow();
$("minimize").addEventListener("click", () => frame.minimize());
$("close").addEventListener("click", () => frame.close());
addEventListener("focus", () => document.body.classList.remove("behind"));
addEventListener("blur", () => document.body.classList.add("behind"));

// The page is laid out for 460 pixels. With enlarged Windows text it gets fewer, so ask for a larger window.
if (innerWidth < 455) await invoke("fit_window", { scale: 460 / innerWidth }).catch(() => {});

await listen("status", (event) => {
  if (status?.tablet !== event.payload.tablet) {
    $("passphrase").value = "";
    if (!busy) note = null;
  }
  status = event.payload;
  render();
});
await listen("sharing", (event) => {
  sharing = event.payload;
  // It was saved, but that is no news any more when the game refuses it.
  if (!busy && note?.key === "passStored" && sharing.game === "wrong-passphrase") note = null;
  render();
});
about = await invoke("about");
status = await invoke("status");
sharing = await invoke("sharing");
render();
if (about.updated) say({ key: "updated" }, 8000);
if (updatesOn()) lookForUpdate(false);
setInterval(() => updatesOn() && lookForUpdate(false), 24 * 3600 * 1000);
