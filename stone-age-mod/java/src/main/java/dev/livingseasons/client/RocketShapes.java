package dev.livingseasons.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Written by tools/gen_rocket.py. Change the shapes there, not here. */
final class RocketShapes {
	private RocketShapes() {
	}

	static LayerDefinition rocket() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("hull", CubeListBuilder.create().texOffs(0, 0).addBox(-14.0F, -88.0F, -14.0F, 28.0F, 92.0F, 28.0F).texOffs(140, 0).addBox(-11.0F, -102.0F, -11.0F, 22.0F, 14.0F, 22.0F).texOffs(144, 120).addBox(-7.0F, -114.0F, -7.0F, 14.0F, 12.0F, 14.0F).texOffs(72, 156).addBox(-2.0F, -124.0F, -2.0F, 4.0F, 10.0F, 4.0F).texOffs(0, 156).addBox(-9.0F, 4.0F, -9.0F, 18.0F, 5.0F, 18.0F).texOffs(56, 120).addBox(-11.0F, 9.0F, -11.0F, 22.0F, 7.0F, 22.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("fins", CubeListBuilder.create().texOffs(228, 0).addBox(-26.0F, -14.0F, -1.0F, 12.0F, 34.0F, 2.0F).texOffs(88, 156).addBox(-26.0F, 20.0F, -2.0F, 4.0F, 4.0F, 4.0F).texOffs(112, 0).addBox(-1.0F, -14.0F, -26.0F, 2.0F, 34.0F, 12.0F).texOffs(88, 156).addBox(-2.0F, 20.0F, -26.0F, 4.0F, 4.0F, 4.0F).texOffs(228, 0).addBox(14.0F, -14.0F, -1.0F, 12.0F, 34.0F, 2.0F).texOffs(88, 156).addBox(22.0F, 20.0F, -2.0F, 4.0F, 4.0F, 4.0F).texOffs(112, 0).addBox(-1.0F, -14.0F, 14.0F, 2.0F, 34.0F, 12.0F).texOffs(88, 156).addBox(-2.0F, 20.0F, 22.0F, 4.0F, 4.0F, 4.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("flame", CubeListBuilder.create().texOffs(0, 120).addBox(-7.0F, 0.0F, -7.0F, 14.0F, 22.0F, 14.0F).texOffs(200, 120).addBox(-4.0F, 22.0F, -4.0F, 8.0F, 18.0F, 8.0F), PartPose.offset(0.0F, 15.0F, 0.0F));
		return LayerDefinition.create(mesh, 256, 256);
	}
}
