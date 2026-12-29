package dev.livingseasons.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Written by tools/gen_aircraft.py. Change the shapes there, not here. */
final class AircraftShapes {
	private AircraftShapes() {
	}

	static LayerDefinition propellerPlane() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("hull", CubeListBuilder.create().texOffs(0, 0).addBox(-6.0F, 2.0F, -22.0F, 12.0F, 12.0F, 36.0F).texOffs(104, 0).addBox(-4.0F, 3.0F, 14.0F, 8.0F, 8.0F, 18.0F).texOffs(18, 48).addBox(-5.0F, 3.0F, -28.0F, 10.0F, 10.0F, 6.0F).texOffs(102, 67).addBox(-5.0F, -4.0F, -17.0F, 10.0F, 6.0F, 1.0F).texOffs(58, 75).addBox(-4.0F, -1.0F, 13.0F, 8.0F, 3.0F, 1.0F).texOffs(0, 48).addBox(-1.0F, -9.0F, 25.0F, 2.0F, 12.0F, 7.0F).texOffs(32, 67).addBox(-14.0F, 4.0F, 26.0F, 28.0F, 1.0F, 7.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("right_wing", CubeListBuilder.create().texOffs(50, 48).addBox(-30.0F, 0.0F, -6.0F, 30.0F, 2.0F, 13.0F).texOffs(162, 48).addBox(-34.0F, 0.5F, -5.0F, 4.0F, 1.0F, 11.0F), PartPose.offsetAndRotation(-6.0F, 11.0F, -8.0F, 0.0F, 0.0F, 0.06F));
		root.addOrReplaceChild("left_wing", CubeListBuilder.create().texOffs(50, 48).addBox(0.0F, 0.0F, -6.0F, 30.0F, 2.0F, 13.0F).texOffs(162, 48).addBox(30.0F, 0.5F, -5.0F, 4.0F, 1.0F, 11.0F), PartPose.offsetAndRotation(6.0F, 11.0F, -8.0F, 0.0F, 0.0F, -0.06F));
		root.addOrReplaceChild("propeller", CubeListBuilder.create().texOffs(124, 67).addBox(-1.5F, -1.5F, -2.0F, 3.0F, 3.0F, 3.0F).texOffs(0, 75).addBox(-14.0F, -1.5F, -1.0F, 28.0F, 3.0F, 1.0F).texOffs(96, 0).addBox(-1.5F, -14.0F, -1.0F, 3.0F, 28.0F, 1.0F), PartPose.offset(0.0F, 8.0F, -28.5F));
		root.addOrReplaceChild("gear", CubeListBuilder.create().texOffs(192, 48).addBox(-8.0F, 13.0F, -13.0F, 1.0F, 9.0F, 2.0F).texOffs(192, 48).addBox(7.0F, 13.0F, -13.0F, 1.0F, 9.0F, 2.0F).texOffs(156, 48).addBox(-0.5F, 11.0F, 28.0F, 1.0F, 10.0F, 2.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("right_wheel", CubeListBuilder.create().texOffs(198, 48).addBox(-1.0F, -2.5F, -2.5F, 2.0F, 5.0F, 5.0F), PartPose.offset(-9.0F, 21.5F, -12.0F));
		root.addOrReplaceChild("left_wheel", CubeListBuilder.create().texOffs(198, 48).addBox(-1.0F, -2.5F, -2.5F, 2.0F, 5.0F, 5.0F), PartPose.offset(9.0F, 21.5F, -12.0F));
		root.addOrReplaceChild("tail_wheel", CubeListBuilder.create().texOffs(136, 67).addBox(-1.0F, -1.5F, -1.5F, 2.0F, 3.0F, 3.0F), PartPose.offset(0.0F, 22.5F, 29.0F));
		root.addOrReplaceChild("bomb", CubeListBuilder.create().texOffs(156, 0).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(0, 67).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(212, 48).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(146, 67).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(136, 48).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
		root.addOrReplaceChild("hbomb", CubeListBuilder.create().texOffs(198, 0).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(16, 67).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(230, 48).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(174, 67).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(146, 48).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
		return LayerDefinition.create(mesh, 256, 256);
	}

	static LayerDefinition helicopter() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("cabin", CubeListBuilder.create().texOffs(150, 0).addBox(-9.0F, -12.0F, -16.0F, 18.0F, 26.0F, 24.0F).texOffs(0, 109).addBox(-5.0F, -17.0F, -8.0F, 10.0F, 5.0F, 16.0F).texOffs(170, 109).addBox(-8.0F, 5.0F, -15.0F, 16.0F, 8.0F, 3.0F).texOffs(68, 109).addBox(-8.0F, -3.0F, 5.0F, 16.0F, 16.0F, 2.0F).texOffs(90, 130).addBox(-1.0F, -21.0F, -1.0F, 2.0F, 4.0F, 2.0F).texOffs(0, 73).addBox(-3.0F, -9.0F, 8.0F, 6.0F, 6.0F, 30.0F).texOffs(52, 109).addBox(-1.0F, -17.0F, 33.0F, 2.0F, 14.0F, 6.0F).texOffs(32, 130).addBox(-8.0F, -7.0F, 30.0F, 16.0F, 1.0F, 5.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("rotor", CubeListBuilder.create().texOffs(74, 130).addBox(-2.0F, -1.5F, -2.0F, 4.0F, 2.0F, 4.0F).texOffs(0, 138).addBox(-36.0F, -1.0F, -1.5F, 72.0F, 1.0F, 3.0F).texOffs(0, 0).addBox(-1.5F, -1.0F, -36.0F, 3.0F, 1.0F, 72.0F), PartPose.offset(0.0F, -21.0F, 0.0F));
		root.addOrReplaceChild("tail_rotor", CubeListBuilder.create().texOffs(104, 109).addBox(-1.0F, -8.0F, -1.0F, 1.0F, 16.0F, 2.0F).texOffs(110, 109).addBox(-1.0F, -1.0F, -8.0F, 1.0F, 2.0F, 16.0F), PartPose.offset(2.0F, -12.0F, 36.0F));
		root.addOrReplaceChild("skids", CubeListBuilder.create().texOffs(72, 73).addBox(-11.0F, 22.5F, -17.0F, 2.0F, 1.5F, 30.0F).texOffs(72, 73).addBox(9.0F, 22.5F, -17.0F, 2.0F, 1.5F, 30.0F).texOffs(164, 109).addBox(-9.5F, 13.0F, -11.0F, 1.0F, 10.0F, 2.0F).texOffs(164, 109).addBox(-9.5F, 13.0F, 3.0F, 1.0F, 10.0F, 2.0F).texOffs(164, 109).addBox(8.5F, 13.0F, -11.0F, 1.0F, 10.0F, 2.0F).texOffs(164, 109).addBox(8.5F, 13.0F, 3.0F, 1.0F, 10.0F, 2.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("bomb", CubeListBuilder.create().texOffs(136, 73).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(0, 130).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(208, 109).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(98, 130).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(144, 109).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
		root.addOrReplaceChild("hbomb", CubeListBuilder.create().texOffs(178, 73).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(16, 130).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(226, 109).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(126, 130).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(154, 109).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
		return LayerDefinition.create(mesh, 256, 256);
	}

	static LayerDefinition fallingBomb() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("bomb", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(36, 42).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(0, 42).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(16, 51).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(42, 21).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 8.0F, 0.0F));
		root.addOrReplaceChild("hbomb", CubeListBuilder.create().texOffs(0, 21).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(0, 51).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(18, 42).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(0, 59).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(52, 21).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 8.0F, 0.0F));
		return LayerDefinition.create(mesh, 64, 64);
	}
}
