package dev.livingseasons.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Written by tools/gen_parachute.py. Change the shapes there, not here. */
final class ParachuteShapes {
	private ParachuteShapes() {
	}

	static LayerDefinition canopy() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition canopy = root.addOrReplaceChild("canopy", CubeListBuilder.create().texOffs(0, 56).addBox(-9.0F, -54.0F, -17.0F, 18.0F, 2.0F, 34.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		canopy.addOrReplaceChild("side_l", CubeListBuilder.create().texOffs(0, 92).addBox(0.0F, 0.0F, -17.0F, 16.0F, 2.0F, 34.0F), PartPose.offsetAndRotation(9.0F, -54.0F, 0.0F, 0.0F, 0.0F, 0.384F));
		canopy.addOrReplaceChild("side_r", CubeListBuilder.create().texOffs(0, 92).addBox(-16.0F, 0.0F, -17.0F, 16.0F, 2.0F, 34.0F), PartPose.offsetAndRotation(-9.0F, -54.0F, 0.0F, 0.0F, 0.0F, -0.384F));
		canopy.addOrReplaceChild("edge_l", CubeListBuilder.create().texOffs(12, 0).addBox(0.0F, 0.0F, -17.0F, 14.0F, 2.0F, 34.0F), PartPose.offsetAndRotation(23.835F, -48.006F, 0.0F, 0.0F, 0.0F, 0.7854F));
		canopy.addOrReplaceChild("edge_r", CubeListBuilder.create().texOffs(12, 0).addBox(-14.0F, 0.0F, -17.0F, 14.0F, 2.0F, 34.0F), PartPose.offsetAndRotation(-23.835F, -48.006F, 0.0F, 0.0F, 0.0F, -0.7854F));
		canopy.addOrReplaceChild("line_0lb", CubeListBuilder.create().texOffs(0, 0).addBox(-0.25F, -54.52F, -0.25F, 0.5F, 54.52F, 0.5F), PartPose.offsetAndRotation(5.0F, 0.0F, 0.0F, -0.2979F, 0.0F, 0.0672F));
		canopy.addOrReplaceChild("line_0lf", CubeListBuilder.create().texOffs(0, 0).addBox(-0.25F, -54.52F, -0.25F, 0.5F, 54.52F, 0.5F), PartPose.offsetAndRotation(5.0F, 0.0F, 0.0F, 0.2979F, 0.0F, 0.0672F));
		canopy.addOrReplaceChild("line_0rb", CubeListBuilder.create().texOffs(0, 0).addBox(-0.25F, -54.52F, -0.25F, 0.5F, 54.52F, 0.5F), PartPose.offsetAndRotation(-5.0F, 0.0F, 0.0F, -0.2979F, 0.0F, -0.0672F));
		canopy.addOrReplaceChild("line_0rf", CubeListBuilder.create().texOffs(0, 0).addBox(-0.25F, -54.52F, -0.25F, 0.5F, 54.52F, 0.5F), PartPose.offsetAndRotation(-5.0F, 0.0F, 0.0F, 0.2979F, 0.0F, -0.0672F));
		canopy.addOrReplaceChild("line_1lb", CubeListBuilder.create().texOffs(4, 0).addBox(-0.25F, -52.05F, -0.25F, 0.5F, 52.05F, 0.5F), PartPose.offsetAndRotation(5.0F, 0.0F, 0.0F, -0.3125F, 0.0F, 0.3792F));
		canopy.addOrReplaceChild("line_1lf", CubeListBuilder.create().texOffs(4, 0).addBox(-0.25F, -52.05F, -0.25F, 0.5F, 52.05F, 0.5F), PartPose.offsetAndRotation(5.0F, 0.0F, 0.0F, 0.3125F, 0.0F, 0.3792F));
		canopy.addOrReplaceChild("line_1rb", CubeListBuilder.create().texOffs(4, 0).addBox(-0.25F, -52.05F, -0.25F, 0.5F, 52.05F, 0.5F), PartPose.offsetAndRotation(-5.0F, 0.0F, 0.0F, -0.3125F, 0.0F, -0.3792F));
		canopy.addOrReplaceChild("line_1rf", CubeListBuilder.create().texOffs(4, 0).addBox(-0.25F, -52.05F, -0.25F, 0.5F, 52.05F, 0.5F), PartPose.offsetAndRotation(-5.0F, 0.0F, 0.0F, 0.3125F, 0.0F, -0.3792F));
		canopy.addOrReplaceChild("line_2lb", CubeListBuilder.create().texOffs(8, 0).addBox(-0.25F, -48.55F, -0.25F, 0.5F, 48.55F, 0.5F), PartPose.offsetAndRotation(5.0F, 0.0F, 0.0F, -0.3359F, 0.0F, 0.6636F));
		canopy.addOrReplaceChild("line_2lf", CubeListBuilder.create().texOffs(8, 0).addBox(-0.25F, -48.55F, -0.25F, 0.5F, 48.55F, 0.5F), PartPose.offsetAndRotation(5.0F, 0.0F, 0.0F, 0.3359F, 0.0F, 0.6636F));
		canopy.addOrReplaceChild("line_2rb", CubeListBuilder.create().texOffs(8, 0).addBox(-0.25F, -48.55F, -0.25F, 0.5F, 48.55F, 0.5F), PartPose.offsetAndRotation(-5.0F, 0.0F, 0.0F, -0.3359F, 0.0F, -0.6636F));
		canopy.addOrReplaceChild("line_2rf", CubeListBuilder.create().texOffs(8, 0).addBox(-0.25F, -48.55F, -0.25F, 0.5F, 48.55F, 0.5F), PartPose.offsetAndRotation(-5.0F, 0.0F, 0.0F, 0.3359F, 0.0F, -0.6636F));
		return LayerDefinition.create(mesh, 128, 256);
	}
}
