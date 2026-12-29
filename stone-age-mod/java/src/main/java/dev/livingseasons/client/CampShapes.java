package dev.livingseasons.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Written by tools/gen_camp.py. Change the shapes there, not here. */
final class CampShapes {
	private CampShapes() {
	}

	static LayerDefinition scoutOwl() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-3.0F, 0.0F, -2.5F, 6.0F, 8.0F, 5.0F), PartPose.offset(0.0F, 13.0F, 0.0F));
		body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(0, 13).addBox(-2.0F, 0.0F, 0.0F, 4.0F, 4.0F, 1.0F), PartPose.offsetAndRotation(0.0F, 7.0F, 2.0F, 0.45F, 0.0F, 0.0F));
		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(34, 0).addBox(-3.5F, -6.0F, -3.0F, 7.0F, 6.0F, 6.0F).texOffs(10, 13).addBox(-0.5F, -3.0F, -4.0F, 1.0F, 2.0F, 1.0F), PartPose.offset(0.0F, 13.5F, 0.0F));
		head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(14, 13).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 2.0F, 1.0F), PartPose.offsetAndRotation(-2.6F, -5.8F, -1.5F, -0.2F, 0.0F, -0.35F));
		head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(14, 13).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 2.0F, 1.0F), PartPose.offsetAndRotation(2.6F, -5.8F, -1.5F, -0.2F, 0.0F, 0.35F));
		root.addOrReplaceChild("right_wing", CubeListBuilder.create().texOffs(22, 0).addBox(-1.0F, 0.0F, -2.5F, 1.0F, 8.0F, 5.0F), PartPose.offset(-3.0F, 13.5F, 0.0F));
		root.addOrReplaceChild("left_wing", CubeListBuilder.create().texOffs(22, 0).addBox(0.0F, 0.0F, -2.5F, 1.0F, 8.0F, 5.0F), PartPose.offset(3.0F, 13.5F, 0.0F));
		root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(26, 13).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 2.0F, 1.0F).texOffs(18, 13).addBox(-1.0F, 2.0F, -2.0F, 2.0F, 1.0F, 2.0F), PartPose.offset(-1.5F, 21.0F, 0.0F));
		root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(26, 13).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 2.0F, 1.0F).texOffs(18, 13).addBox(-1.0F, 2.0F, -2.0F, 2.0F, 1.0F, 2.0F), PartPose.offset(1.5F, 21.0F, 0.0F));
		return LayerDefinition.create(mesh, 64, 32);
	}

	static LayerDefinition dugoutCanoe() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("hull", CubeListBuilder.create().texOffs(0, 20).addBox(-20.0F, 1.0F, -6.0F, 40.0F, 2.0F, 12.0F).texOffs(20, 34).addBox(-20.0F, -4.0F, -8.0F, 40.0F, 6.0F, 2.0F).texOffs(20, 34).addBox(-20.0F, -4.0F, 6.0F, 40.0F, 6.0F, 2.0F).texOffs(40, 0).addBox(20.0F, -5.0F, -6.0F, 3.0F, 7.0F, 12.0F).texOffs(0, 34).addBox(23.0F, -6.0F, -3.0F, 4.0F, 7.0F, 6.0F).texOffs(40, 0).addBox(-23.0F, -5.0F, -6.0F, 3.0F, 7.0F, 12.0F).texOffs(0, 34).addBox(-27.0F, -6.0F, -3.0F, 4.0F, 7.0F, 6.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("left_paddle", CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, 0.0F, -5.0F, 2.0F, 2.0F, 18.0F).texOffs(104, 20).addBox(-1.001F, -3.0F, 8.0F, 1.0F, 6.0F, 7.0F), PartPose.offsetAndRotation(3.0F, -5.0F, 9.0F, 0.0F, 0.0F, 0.19634955F));
		root.addOrReplaceChild("right_paddle", CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, 0.0F, -5.0F, 2.0F, 2.0F, 18.0F).texOffs(104, 20).addBox(-1.001F, -3.0F, 8.0F, 1.0F, 6.0F, 7.0F), PartPose.offsetAndRotation(3.0F, -5.0F, -9.0F, 0.0F, 3.141592653589793F, 0.19634955F));
		return LayerDefinition.create(mesh, 128, 128);
	}
}
