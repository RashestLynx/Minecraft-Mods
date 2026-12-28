import { system } from "@minecraft/server";

/** Runs something in a few ticks, without letting one failure stop anything else. */
export function later(ticks, run) {
  system.runTimeout(() => {
    try {
      run();
    } catch (e) {
      console.warn(`Stone Age Mod: ${e} ${e.stack}`);
    }
  }, ticks);
}
