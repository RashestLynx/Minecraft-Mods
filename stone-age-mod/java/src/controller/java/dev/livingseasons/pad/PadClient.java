package dev.livingseasons.pad;

import net.fabricmc.api.ClientModInitializer;

/** The controller, an add-on with its own file. */
public final class PadClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		Pad.register();
	}
}
