/** The game does not tell a script whom an animal is after, so this works it out the way the animal does: who is near, in sight and not kept safe by fire or light. */
const far = (a, b) => Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z);
const alive = (e) => (e.getComponent("minecraft:health")?.currentValue ?? 0) > 0;

export function inSight(e, who) {
  const a = e.getHeadLocation(), b = who.getHeadLocation(), d = far(a, b);
  if (d < 1.5) return true;
  try {
    return !e.dimension.getBlockFromRay(a, { x: (b.x - a.x) / d, y: (b.y - a.y) / d, z: (b.z - a.z) / d }, { maxDistance: d, includePassableBlocks: false, includeLiquidBlocks: false });
  } catch (err) {
    return false;
  }
}

/** sees: from how far; safe: the tag of those it keeps away from; deer: it hunts those too. */
export function preyOf(e, sees, { safe, deer } = {}) {
  const at = e.location, fair = (p) => /^(Survival|Adventure)$/i.test(p.getGameMode()) && alive(p) && inSight(e, p);
  const who = e.dimension.getPlayers({ location: at, maxDistance: sees, closest: 4, ...(safe ? { excludeTags: [safe] } : {}) }).find(fair);
  if (who || !deer) return who;
  return e.dimension.getEntities({ families: ["deer"], location: at, maxDistance: Math.min(16, sees), closest: 2 }).find((d) => alive(d) && inSight(e, d));
}
