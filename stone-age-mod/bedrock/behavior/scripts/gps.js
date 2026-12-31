import { world, system } from "@minecraft/server";
import { ActionFormData, ModalFormData } from "@minecraft/server-ui";
import { WORDS } from "./gpswords.js";
import * as Aircraft from "./aircraft.js";
import { line } from "./phone.js";
import { satellites } from "./moon.js";

/** Keeps places, and shows the way to one of them: in the hand, in a car, and to the autopilot of an aircraft. */
export const GPS = "ls:gps";
const KEY = "ls:gps", MOST = 50, LONG = 24, NEAR = 8, ARROWS = ["↑", "↑→", "→", "↓→", "↓", "←↓", "←", "←↑"], FAR = 29999000;
export const text = (key, ...with_) => {
  let i = 0;
  return WORDS[key].replace(/%s/g, () => with_[i++]);
};

const known = new Map();
/** {all: [{n, w, x, z}], to}. */
export function pins(p) {
  let s = known.get(p.id);
  if (!s) known.set(p.id, (s = JSON.parse(p.getDynamicProperty(KEY) ?? '{"all":[],"to":-1}')));
  return s;
}
const save = (p) => p.setDynamicProperty(KEY, JSON.stringify(pins(p)));
export const left = (id) => (known.delete(id), quiet.delete(id));
export const target = (p) => pins(p).all[pins(p).to];

/** Until when somebody is to read something else than the way. */
const quiet = new Map();
export function say(p, key, ...with_) {
  p.onScreenDisplay.setActionBar(text(key, ...with_));
  quiet.set(p.id, system.currentTick + 50);
}
export const hushed = (p) => (quiet.get(p.id) ?? 0) > system.currentTick;

const clean = (name, i) => String(name ?? "").replace(/§.?|[\n\r%]/g, "").trim().slice(0, LONG).trim() || text("default", i);
const spot = (v) => (/^-?\d+$/.test(String(v).trim()) ? Math.max(-FAR, Math.min(FAR, parseInt(v))) : undefined);

/** What somebody chose. */
export function told(p, what, which, name, x, z) {
  if (!satellites() && (what === "pin" || what === "go" || what === "fly")) return say(p, "no_signal");
  const s = pins(p), n = s.all[which], c = Aircraft.flownBy(p);
  if (what === "pin" || what === "add") {
    if (s.all.length >= MOST) return say(p, "full");
    const at = what === "pin" ? { x: Math.floor(p.location.x), z: Math.floor(p.location.z) } : { x: spot(x), z: spot(z) };
    if (at.x === undefined || at.z === undefined) return say(p, "number");
    s.all.push({ n: clean(name, s.all.length + 1), w: p.dimension.id, ...at });
    say(p, "pinned", s.all[s.all.length - 1].n);
  } else if (what === "stop") {
    s.to = -1;
    if (c) c.auto = undefined;
    say(p, "stopped");
  } else if (!n) return;
  else if (what === "rename") n.n = clean(name, which + 1);
  else if (what === "delete") {
    s.all.splice(which, 1);
    if (s.to === which) {
      s.to = -1;
      if (c) c.auto = undefined;
    } else if (s.to > which) s.to--;
  } else if (n.w !== p.dimension.id) return say(p, "elsewhere", n.n);
  else {
    if (what === "fly" && !c) return say(p, "seat");
    s.to = which;
    if (what === "fly") Aircraft.autopilot(c, p, n);
    else {
      if (c) c.auto = undefined;
      say(p, "guides", n.n);
    }
  }
  save(p);
}

/** Nobody needs to be guided any more. */
export function arrived(p) {
  pins(p).to = -1;
  save(p);
  p.dimension.playSound("note.bell", p.location, { volume: 0.7, pitch: 1.4 });
}

// ---------------------------------------------------------------- the way

export const way = (dx, dz) => (Math.atan2(-dx, dz) * 180) / Math.PI;
export const arrow = (to, look) => ARROWS[((Math.round(Aircraft.wrap(to - look) / 45) % 8) + 8) % 8];
const gone = (p, n) => ({ dx: n.x + 0.5 - p.location.x, dz: n.z + 0.5 - p.location.z });
const far = (p, n) => Math.hypot(gone(p, n).dx, gone(p, n).dz);
const comma = (v) => String(Math.round(v)).replace(/\B(?=(\d{3})+$)/g, ",");
const points = (p, n) => `${arrow(way(gone(p, n).dx, gone(p, n).dz), p.getRotation().y)}`;

/** An arrow, the name and how far it is. Empty if nobody is guided. */
export function guide(p) {
  const n = target(p);
  if (!n) return "";
  if (!satellites()) return `§7${text("no_signal")}§r`;
  return n.w === p.dimension.id ? `§a${points(p, n)} ${n.n} ${comma(far(p, n))}§r` : `§7${text("elsewhere", n.n)}§r`;
}
/** The same for the dials of a vehicle. */
export const dial = (p) => (target(p) ? "   " + guide(p) : "");

const holds = (p) => {
  const worn = p.getComponent("minecraft:equippable");
  return worn?.getEquipment("Mainhand")?.typeId === GPS || worn?.getEquipment("Offhand")?.typeId === GPS;
};

/** On foot it shows the way while it is in a hand. Whoever gets there is told. */
export function tick() {
  if (system.currentTick % 5) return;
  for (const p of world.getAllPlayers()) {
    if (!p.isValid) continue;
    const n = target(p), on = n && p.getComponent("minecraft:riding")?.entityRidingOn;
    if (!n || Aircraft.isCraft(on)) continue;
    if (satellites() && n.w === p.dimension.id && far(p, n) < NEAR) {
      say(p, "here", n.n);
      arrived(p);
    } else if (on?.typeId !== "ls:car" && on?.typeId !== "ls:moon_rover" && !hushed(p) && holds(p)) line(p, guide(p));
  }
}

// ---------------------------------------------------------------- its screen

export function used(p, item) {
  if (item?.typeId === GPS) system.run(() => open(p).catch(() => {}));
}

async function open(p) {
  const s = pins(p), f = new ActionFormData().title(text("title")), does = [];
  const button = (t, run) => (f.button(t), does.push(run));
  if (!s.all.length) f.body(text("none"));
  button(text("pin"), async () => {
    const { canceled, formValues } = await new ModalFormData().title(text("pin")).textField(text("name"), text("default", s.all.length + 1)).submitButton(text("pin")).show(p);
    if (!canceled) told(p, "pin", 0, formValues[0]);
  });
  button(text("add"), async () => {
    const { canceled, formValues } = await new ModalFormData().title(text("add")).textField(text("name"), text("default", s.all.length + 1)).textField("X", "0").textField("Z", "0").submitButton(text("add")).show(p);
    if (!canceled) told(p, "add", 0, ...formValues);
  });
  if (target(p)) button(text("stop"), () => told(p, "stop"));
  s.all.forEach((n, i) => button(`${i === s.to ? "§2" : ""}${n.n}§r\n${n.w === p.dimension.id ? points(p, n) + " " + comma(far(p, n)) : n.w.replace(/.*:/, "")}`, () => place(p, n)));
  const { canceled, selection } = await f.show(p);
  if (!canceled && p.isValid) await does[selection]();
}

async function place(p, n) {
  const pilot = Aircraft.flownBy(p), { canceled, selection } = await new ActionFormData().title(n.n).body(`X ${n.x}   Z ${n.z}`).button(text(pilot ? "fly" : "go")).button(text("rename")).button(text("delete")).show(p);
  // It may have moved in the list meanwhile.
  const i = pins(p).all.indexOf(n);
  if (canceled || i < 0) return;
  if (selection === 0) return told(p, pilot ? "fly" : "go", i);
  if (selection === 2) return told(p, "delete", i);
  const { canceled: no, formValues } = await new ModalFormData().title(text("rename")).textField(text("name"), n.n, { defaultValue: n.n }).submitButton(text("rename")).show(p);
  if (!no) told(p, "rename", pins(p).all.indexOf(n), formValues[0]);
}
