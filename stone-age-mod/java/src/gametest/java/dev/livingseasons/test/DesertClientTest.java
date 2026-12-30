package dev.livingseasons.test;

import dev.livingseasons.client.Ambience;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.world.SeasonEngine;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;

/** The clothes against sand and sun, and a sandstorm with and without goggles. */
public class DesertClientTest implements FabricClientGameTest {
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private static void dress(LivingEntity e, String... ids) {
		for (int i = 0; i < 4; i++) e.setItemSlot(ARMOR[i], i < ids.length ? new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(ids[i]))) : ItemStack.EMPTY);
	}

	private static final String D = "living_seasons:desert_", L = "flintfall:linen_";

	@Override
	public void runTest(ClientGameTestContext context) {
		try (var game = context.worldBuilder().create()) {
			var server = game.getServer();
			game.getClientWorld().waitForChunksRender();
			server.runOnServer(s -> {
				var l = s.overworld();
				var p = l.players().getFirst();
				l.setDayTime(5000);
				SeasonEngine.setYear(SeasonClock.stageStart(3, 0.4));
				SeasonEngine.setStorm(l, false, false);
				int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
				for (int x = -64; x < 64; x += 16) for (int z = -64; z < 64; z += 16) {
					s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "fillbiome %d %d %d %d %d %d desert".formatted(x, Math.max(l.getMinY(), y - 8), z, x + 15, y + 40, z + 15));
					s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "fill %d %d %d %d %d %d sand".formatted(x, y - 1, z, x + 15, y - 1, z + 15));
				}
				for (int[] c : new int[][]{{3, 12}, {-4, 24}, {5, 36}, {-3, 48}}) s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "fill %d %d %d %d %d %d red_sandstone".formatted(c[0], y, c[1], c[0] + 1, y + 5, c[1] + 1));
				String[][] sets = {{D + "helmet", D + "chestplate", D + "leggings", D + "boots"}, {"living_seasons:straw_hat", L + "chestplate", L + "leggings", L + "boots"}, {L + "helmet", L + "chestplate", L + "leggings", L + "boots"}};
				for (int i = 0; i < 3; i++) {
					ArmorStand a = new ArmorStand(EntityType.ARMOR_STAND, l);
					a.setPos(1.6 - i * 1.2, y, 3.2);
					a.setYRot(150 + i * 30);
					a.setShowArms(true);
					dress(a, sets[i]);
					l.addFreshEntity(a);
				}
				p.setGameMode(GameType.CREATIVE);
				p.teleportTo(l, 0.5, y, 0.5, java.util.Set.of(), 0, 12, true);
			});
			context.runOnClient(mc -> mc.options.hideGui = true);
			context.waitTicks(60);
			context.takeScreenshot("desert_clothes");
			server.runOnServer(s -> {
				var p = s.overworld().players().getFirst();
				s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "kill @e[type=armor_stand]");
				p.setGameMode(GameType.SURVIVAL);
				p.teleportTo(s.overworld(), 0.5, p.getY(), 0.5, java.util.Set.of(), 0, 2, true);
				SeasonEngine.setSandstorm();
			});
			context.runOnClient(mc -> mc.options.hideGui = false);
			context.waitTicks(330);
			context.takeScreenshot("desert_rises");
			// Until the thick of a gust.
			for (int i = 0; i < 120 && context.computeOnClient(mc -> Ambience.sand) < 0.8F; i++) context.waitTicks(10);
			context.takeScreenshot("desert_bare_eyes");
			server.runOnServer(s -> dress(s.overworld().players().getFirst(), D + "helmet", D + "chestplate", D + "leggings", D + "boots"));
			context.waitTicks(25);
			context.takeScreenshot("desert_goggles");
			float sand = context.computeOnClient(mc -> Ambience.sand);
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(5);
			context.takeScreenshot("desert_goggles_front");
			server.runOnServer(s -> dress(s.overworld().players().getFirst(), "living_seasons:straw_hat", L + "chestplate", L + "leggings", L + "boots"));
			context.waitTicks(10);
			context.takeScreenshot("desert_hat_front");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			if (sand < 0.6F) throw new AssertionError("the sandstorm never got going: " + sand);
		}
	}
}
