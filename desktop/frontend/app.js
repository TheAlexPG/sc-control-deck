import { texts } from "./texts.js";

const { invoke } = window.__TAURI__.core;
const { listen } = window.__TAURI__.event;

const $ = (id) => document.getElementById(id);
let language = localStorage.getItem("language") === "uk" ? "uk" : "en";
let status = null;
let about = { version: "", deck: "", canInstall: false, autostart: false };
/** The job in progress, or null. */
let busy = null;
/** Keep message keys so a language change also translates progress and errors. */
let note = null;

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
  $("passphrase").placeholder = t("passHint");
  document.querySelectorAll("[data-language]").forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.language === language)));
  $("autostart").checked = about.autostart;
  $("version").textContent = about.version;
  if (!status) return;

  const list = steps(status, about);
  const current = list.findIndex((x) => x.state === "now");
  const all = current === -1;
  const progress = all ? "" : t("current", { n: current + 1 });
  document.body.dataset.state = all ? "ready" : "waiting";
  $("progress").textContent = progress;
  $("summary").textContent = t(all ? "ready" : "waiting");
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
  $("download").hidden = status.adb;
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
about = await invoke("about");
status = await invoke("status");
render();
