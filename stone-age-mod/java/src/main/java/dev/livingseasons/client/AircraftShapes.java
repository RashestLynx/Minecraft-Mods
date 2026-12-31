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
		root.addOrReplaceChild("hull", CubeListBuilder.create().texOffs(0, 0).addBox(-6.0F, 2.0F, -22.0F, 12.0F, 12.0F, 36.0F).texOffs(164, 0).addBox(-4.0F, 3.0F, 14.0F, 8.0F, 8.0F, 18.0F).texOffs(144, 48).addBox(-5.0F, 3.0F, -28.0F, 10.0F, 10.0F, 6.0F).texOffs(206, 84).addBox(-5.0F, -4.0F, -17.0F, 10.0F, 6.0F, 1.0F).texOffs(208, 93).addBox(-4.0F, -1.0F, 13.0F, 8.0F, 3.0F, 1.0F).texOffs(126, 48).addBox(-1.0F, -9.0F, 25.0F, 2.0F, 12.0F, 7.0F).texOffs(122, 84).addBox(-14.0F, 4.0F, 26.0F, 28.0F, 1.0F, 7.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("right_wing", CubeListBuilder.create().texOffs(0, 69).addBox(-30.0F, 0.0F, -6.0F, 30.0F, 2.0F, 13.0F).texOffs(170, 69).addBox(-34.0F, 0.5F, -5.0F, 4.0F, 1.0F, 11.0F), PartPose.offsetAndRotation(-6.0F, 11.0F, -8.0F, 0.0F, 0.0F, 0.06F));
		root.addOrReplaceChild("left_wing", CubeListBuilder.create().texOffs(0, 69).addBox(0.0F, 0.0F, -6.0F, 30.0F, 2.0F, 13.0F).texOffs(170, 69).addBox(30.0F, 0.5F, -5.0F, 4.0F, 1.0F, 11.0F), PartPose.offsetAndRotation(6.0F, 11.0F, -8.0F, 0.0F, 0.0F, -0.06F));
		root.addOrReplaceChild("propeller", CubeListBuilder.create().texOffs(240, 84).addBox(-1.5F, -1.5F, -2.0F, 3.0F, 3.0F, 3.0F).texOffs(150, 93).addBox(-14.0F, -1.5F, -1.0F, 28.0F, 3.0F, 1.0F).texOffs(96, 0).addBox(-1.5F, -14.0F, -1.0F, 3.0F, 28.0F, 1.0F), PartPose.offset(0.0F, 8.0F, -28.5F));
		root.addOrReplaceChild("gear", CubeListBuilder.create().texOffs(200, 69).addBox(-8.0F, 13.0F, -13.0F, 1.0F, 9.0F, 2.0F).texOffs(200, 69).addBox(7.0F, 13.0F, -13.0F, 1.0F, 9.0F, 2.0F).texOffs(164, 69).addBox(-0.5F, 11.0F, 28.0F, 1.0F, 10.0F, 2.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("right_wheel", CubeListBuilder.create().texOffs(228, 69).addBox(-1.0F, -2.5F, -2.5F, 2.0F, 5.0F, 5.0F), PartPose.offset(-9.0F, 21.5F, -12.0F));
		root.addOrReplaceChild("left_wheel", CubeListBuilder.create().texOffs(228, 69).addBox(-1.0F, -2.5F, -2.5F, 2.0F, 5.0F, 5.0F), PartPose.offset(9.0F, 21.5F, -12.0F));
		root.addOrReplaceChild("tail_wheel", CubeListBuilder.create().texOffs(0, 93).addBox(-1.0F, -1.5F, -1.5F, 2.0F, 3.0F, 3.0F), PartPose.offset(0.0F, 22.5F, 29.0F));
		root.addOrReplaceChild("bomb", CubeListBuilder.create().texOffs(0, 48).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(74, 84).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(0, 84).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(10, 93).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(86, 69).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
		root.addOrReplaceChild("hbomb", CubeListBuilder.create().texOffs(42, 48).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(90, 84).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(38, 84).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(70, 93).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(106, 69).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
		root.addOrReplaceChild("mini", CubeListBuilder.create().texOffs(116, 69).addBox(-3.0F, 0.0F, -8.0F, 6.0F, 6.0F, 8.0F).texOffs(228, 84).addBox(-2.0F, 1.0F, -10.0F, 4.0F, 4.0F, 2.0F).texOffs(192, 84).addBox(-1.5F, 1.5F, 0.0F, 3.0F, 3.0F, 4.0F).texOffs(98, 93).addBox(-4.0F, 2.5F, 1.0F, 8.0F, 1.0F, 4.0F).texOffs(154, 69).addBox(-0.5F, -1.0F, 1.0F, 1.0F, 8.0F, 4.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
		root.addOrReplaceChild("neutron", CubeListBuilder.create().texOffs(84, 48).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(106, 84).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(56, 84).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(122, 93).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(144, 69).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
		root.addOrReplaceChild("giant", CubeListBuilder.create().texOffs(104, 0).addBox(-5.0F, 0.0F, -8.0F, 10.0F, 9.0F, 20.0F).texOffs(18, 84).addBox(-4.0F, 1.0F, -10.0F, 8.0F, 7.0F, 2.0F).texOffs(206, 69).addBox(-3.5F, 1.5F, 12.0F, 7.0F, 6.0F, 4.0F).texOffs(38, 93).addBox(-6.0F, 4.0F, 13.0F, 12.0F, 1.0F, 4.0F).texOffs(96, 69).addBox(-0.5F, 0.0F, 13.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
		return LayerDefinition.create(mesh, 256, 256);
	}

	static LayerDefinition helicopter() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("cabin", CubeListBuilder.create().texOffs(150, 0).addBox(-9.0F, -12.0F, -16.0F, 18.0F, 26.0F, 24.0F).texOffs(84, 109).addBox(-5.0F, -17.0F, -8.0F, 10.0F, 5.0F, 16.0F).texOffs(64, 130).addBox(-8.0F, 5.0F, -15.0F, 16.0F, 8.0F, 3.0F).texOffs(152, 109).addBox(-8.0F, -3.0F, 5.0F, 16.0F, 16.0F, 2.0F).texOffs(72, 144).addBox(-1.0F, -21.0F, -1.0F, 2.0F, 4.0F, 2.0F).texOffs(0, 73).addBox(-3.0F, -9.0F, 8.0F, 6.0F, 6.0F, 30.0F).texOffs(136, 109).addBox(-1.0F, -17.0F, 33.0F, 2.0F, 14.0F, 6.0F).texOffs(14, 144).addBox(-8.0F, -7.0F, 30.0F, 16.0F, 1.0F, 5.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("rotor", CubeListBuilder.create().texOffs(56, 144).addBox(-2.0F, -1.5F, -2.0F, 4.0F, 2.0F, 4.0F).texOffs(0, 151).addBox(-36.0F, -1.0F, -1.5F, 72.0F, 1.0F, 3.0F).texOffs(0, 0).addBox(-1.5F, -1.0F, -36.0F, 3.0F, 1.0F, 72.0F), PartPose.offset(0.0F, -21.0F, 0.0F));
		root.addOrReplaceChild("tail_rotor", CubeListBuilder.create().texOffs(188, 109).addBox(-1.0F, -8.0F, -1.0F, 1.0F, 16.0F, 2.0F).texOffs(194, 109).addBox(-1.0F, -1.0F, -8.0F, 1.0F, 2.0F, 16.0F), PartPose.offset(2.0F, -12.0F, 36.0F));
		root.addOrReplaceChild("skids", CubeListBuilder.create().texOffs(72, 73).addBox(-11.0F, 22.5F, -17.0F, 2.0F, 1.5F, 30.0F).texOffs(72, 73).addBox(9.0F, 22.5F, -17.0F, 2.0F, 1.5F, 30.0F).texOffs(58, 130).addBox(-9.5F, 13.0F, -11.0F, 1.0F, 10.0F, 2.0F).texOffs(58, 130).addBox(-9.5F, 13.0F, 3.0F, 1.0F, 10.0F, 2.0F).texOffs(58, 130).addBox(8.5F, 13.0F, -11.0F, 1.0F, 10.0F, 2.0F).texOffs(58, 130).addBox(8.5F, 13.0F, 3.0F, 1.0F, 10.0F, 2.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("bomb", CubeListBuilder.create().texOffs(196, 73).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(198, 130).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(124, 130).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(92, 144).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(228, 109).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
		root.addOrReplaceChild("hbomb", CubeListBuilder.create().texOffs(0, 109).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(214, 130).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(162, 130).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(152, 144).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(0, 130).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
		root.addOrReplaceChild("mini", CubeListBuilder.create().texOffs(10, 130).addBox(-3.0F, 0.0F, -8.0F, 6.0F, 6.0F, 8.0F).texOffs(80, 144).addBox(-2.0F, 1.0F, -10.0F, 4.0F, 4.0F, 2.0F).texOffs(0, 144).addBox(-1.5F, 1.5F, 0.0F, 3.0F, 3.0F, 4.0F).texOffs(180, 144).addBox(-4.0F, 2.5F, 1.0F, 8.0F, 1.0F, 4.0F).texOffs(48, 130).addBox(-0.5F, -1.0F, 1.0F, 1.0F, 8.0F, 4.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
		root.addOrReplaceChild("neutron", CubeListBuilder.create().texOffs(42, 109).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(230, 130).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(180, 130).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(204, 144).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(38, 130).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
		root.addOrReplaceChild("giant", CubeListBuilder.create().texOffs(136, 73).addBox(-5.0F, 0.0F, -8.0F, 10.0F, 9.0F, 20.0F).texOffs(142, 130).addBox(-4.0F, 1.0F, -10.0F, 8.0F, 7.0F, 2.0F).texOffs(102, 130).addBox(-3.5F, 1.5F, 12.0F, 7.0F, 6.0F, 4.0F).texOffs(120, 144).addBox(-6.0F, 4.0F, 13.0F, 12.0F, 1.0F, 4.0F).texOffs(238, 109).addBox(-0.5F, 0.0F, 13.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 14.0F, 0.0F));
		return LayerDefinition.create(mesh, 256, 256);
	}

	static LayerDefinition fallingBomb() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("bomb", CubeListBuilder.create().texOffs(60, 0).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(18, 64).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(70, 50).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(92, 64).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(84, 29).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 8.0F, 0.0F));
		root.addOrReplaceChild("hbomb", CubeListBuilder.create().texOffs(0, 29).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(34, 64).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(108, 50).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(32, 73).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(104, 29).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 8.0F, 0.0F));
		root.addOrReplaceChild("mini", CubeListBuilder.create().texOffs(0, 50).addBox(-3.0F, 0.0F, -8.0F, 6.0F, 6.0F, 8.0F).texOffs(80, 64).addBox(-2.0F, 1.0F, -10.0F, 4.0F, 4.0F, 2.0F).texOffs(66, 64).addBox(-1.5F, 1.5F, 0.0F, 3.0F, 3.0F, 4.0F).texOffs(60, 73).addBox(-4.0F, 2.5F, 1.0F, 8.0F, 1.0F, 4.0F).texOffs(38, 50).addBox(-0.5F, -1.0F, 1.0F, 1.0F, 8.0F, 4.0F), PartPose.offset(0.0F, 8.0F, 0.0F));
		root.addOrReplaceChild("neutron", CubeListBuilder.create().texOffs(42, 29).addBox(-4.0F, 0.0F, -8.0F, 8.0F, 8.0F, 13.0F).texOffs(50, 64).addBox(-3.0F, 1.0F, -10.0F, 6.0F, 6.0F, 2.0F).texOffs(0, 64).addBox(-2.5F, 1.5F, 5.0F, 5.0F, 5.0F, 4.0F).texOffs(84, 73).addBox(-5.0F, 3.5F, 6.0F, 10.0F, 1.0F, 4.0F).texOffs(28, 50).addBox(-0.5F, -1.0F, 6.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 8.0F, 0.0F));
		root.addOrReplaceChild("giant", CubeListBuilder.create().texOffs(0, 0).addBox(-5.0F, 0.0F, -8.0F, 10.0F, 9.0F, 20.0F).texOffs(88, 50).addBox(-4.0F, 1.0F, -10.0F, 8.0F, 7.0F, 2.0F).texOffs(48, 50).addBox(-3.5F, 1.5F, 12.0F, 7.0F, 6.0F, 4.0F).texOffs(0, 73).addBox(-6.0F, 4.0F, 13.0F, 12.0F, 1.0F, 4.0F).texOffs(94, 29).addBox(-0.5F, 0.0F, 13.0F, 1.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 8.0F, 0.0F));
		return LayerDefinition.create(mesh, 128, 128);
	}
}
