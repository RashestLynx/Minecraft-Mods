package dev.livingseasons.test.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.WorldLoader;
import net.minecraft.world.level.dimension.LevelStem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The test server leaves out worlds that a mod adds. A real server does not. */
@Mixin(GameTestServer.class)
public class TestWorldsMixin {
	@ModifyArg(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/WorldDimensions;bake(Lnet/minecraft/core/Registry;)Lnet/minecraft/world/level/levelgen/WorldDimensions$Complete;"))
	private static Registry<LevelStem> livingSeasons$worlds(Registry<LevelStem> none, @Local(argsOnly = true) WorldLoader.DataLoadContext c) {
		return c.datapackDimensions().lookupOrThrow(Registries.LEVEL_STEM);
	}
}
