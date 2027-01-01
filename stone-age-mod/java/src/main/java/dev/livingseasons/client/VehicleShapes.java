package dev.livingseasons.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Written by tools/gen_vehicles.py. Change the shapes there, not here. */
final class VehicleShapes {
	private VehicleShapes() {
	}

	static LayerDefinition car() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("hull", CubeListBuilder.create().texOffs(0, 0).addBox(-13.0F, 14.0F, -28.0F, 26.0F, 4.0F, 56.0F).texOffs(0, 60).addBox(-11.0F, 7.0F, -28.0F, 22.0F, 7.0F, 16.0F).texOffs(72, 95).addBox(-9.0F, 8.0F, -29.0F, 18.0F, 5.0F, 1.0F).texOffs(110, 60).addBox(-11.0F, 7.0F, 18.0F, 22.0F, 7.0F, 10.0F).texOffs(164, 0).addBox(-13.0F, 7.0F, -12.0F, 2.0F, 7.0F, 30.0F).texOffs(164, 0).addBox(11.0F, 7.0F, -12.0F, 2.0F, 7.0F, 30.0F).texOffs(88, 83).addBox(-11.0F, -4.0F, -12.0F, 22.0F, 11.0F, 1.0F).texOffs(198, 83).addBox(-10.0F, 6.0F, -11.0F, 20.0F, 4.0F, 3.0F).texOffs(56, 83).addBox(-9.0F, 10.0F, -4.0F, 8.0F, 4.0F, 8.0F).texOffs(56, 83).addBox(1.0F, 10.0F, -4.0F, 8.0F, 4.0F, 8.0F).texOffs(134, 83).addBox(-9.0F, 1.0F, 3.0F, 8.0F, 9.0F, 2.0F).texOffs(134, 83).addBox(1.0F, 1.0F, 3.0F, 8.0F, 9.0F, 2.0F).texOffs(0, 83).addBox(-10.0F, 10.0F, 8.0F, 20.0F, 4.0F, 8.0F).texOffs(154, 83).addBox(-10.0F, 1.0F, 15.0F, 20.0F, 9.0F, 2.0F).texOffs(14, 95).addBox(-13.0F, 15.0F, -31.0F, 26.0F, 3.0F, 3.0F).texOffs(14, 95).addBox(-13.0F, 15.0F, 28.0F, 26.0F, 3.0F, 3.0F).texOffs(174, 60).addBox(-16.0F, 13.0F, -25.0F, 5.0F, 2.0F, 14.0F).texOffs(174, 60).addBox(11.0F, 13.0F, -25.0F, 5.0F, 2.0F, 14.0F).texOffs(174, 60).addBox(-16.0F, 13.0F, 12.0F, 5.0F, 2.0F, 14.0F).texOffs(174, 60).addBox(11.0F, 13.0F, 12.0F, 5.0F, 2.0F, 14.0F).texOffs(102, 60).addBox(-12.0F, -8.0F, 17.0F, 2.0F, 15.0F, 2.0F).texOffs(102, 60).addBox(10.0F, -8.0F, 17.0F, 2.0F, 15.0F, 2.0F).texOffs(110, 95).addBox(-10.0F, -8.0F, 17.0F, 20.0F, 2.0F, 2.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("handle", CubeListBuilder.create().texOffs(0, 95).addBox(-3.0F, -3.0F, 0.0F, 6.0F, 6.0F, 1.0F), PartPose.offsetAndRotation(5.0F, 5.0F, -8.0F, -0.5F, 0.0F, 0.0F));
		root.addOrReplaceChild("front_right_wheel", CubeListBuilder.create().texOffs(76, 60).addBox(-2.0F, -4.5F, -4.5F, 4.0F, 9.0F, 9.0F), PartPose.offset(-14.0F, 19.5F, -18.0F));
		root.addOrReplaceChild("front_left_wheel", CubeListBuilder.create().texOffs(76, 60).addBox(-2.0F, -4.5F, -4.5F, 4.0F, 9.0F, 9.0F), PartPose.offset(14.0F, 19.5F, -18.0F));
		root.addOrReplaceChild("back_right_wheel", CubeListBuilder.create().texOffs(76, 60).addBox(-2.0F, -4.5F, -4.5F, 4.0F, 9.0F, 9.0F), PartPose.offset(-14.0F, 19.5F, 19.0F));
		root.addOrReplaceChild("back_left_wheel", CubeListBuilder.create().texOffs(76, 60).addBox(-2.0F, -4.5F, -4.5F, 4.0F, 9.0F, 9.0F), PartPose.offset(14.0F, 19.5F, 19.0F));
		return LayerDefinition.create(mesh, 256, 256);
	}

	static LayerDefinition moonRover() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("frame", CubeListBuilder.create().texOffs(0, 0).addBox(-10.0F, 14.0F, -20.0F, 20.0F, 2.0F, 40.0F).texOffs(44, 58).addBox(-12.0F, 17.0F, -16.0F, 24.0F, 2.0F, 2.0F).texOffs(44, 58).addBox(-12.0F, 17.0F, 14.0F, 24.0F, 2.0F, 2.0F).texOffs(116, 42).addBox(-8.0F, 10.0F, -21.0F, 16.0F, 4.0F, 7.0F).texOffs(28, 58).addBox(-7.0F, 11.0F, -22.0F, 3.0F, 3.0F, 1.0F).texOffs(28, 58).addBox(4.0F, 11.0F, -22.0F, 3.0F, 3.0F, 1.0F).texOffs(232, 42).addBox(1.0F, 9.0F, -11.0F, 2.0F, 5.0F, 2.0F).texOffs(0, 58).addBox(-3.0F, 6.0F, -12.0F, 11.0F, 3.0F, 3.0F).texOffs(170, 42).addBox(-9.0F, 11.0F, -5.0F, 7.0F, 2.0F, 8.0F).texOffs(170, 42).addBox(2.0F, 11.0F, -5.0F, 7.0F, 2.0F, 8.0F).texOffs(200, 42).addBox(-9.0F, 2.0F, 3.0F, 7.0F, 9.0F, 1.0F).texOffs(200, 42).addBox(2.0F, 2.0F, 3.0F, 7.0F, 9.0F, 1.0F).texOffs(156, 0).addBox(-9.0F, 8.0F, 7.0F, 18.0F, 6.0F, 12.0F).texOffs(162, 42).addBox(-1.0F, 0.0F, 14.0F, 2.0F, 8.0F, 2.0F).texOffs(0, 42).addBox(-12.0F, -1.0F, 7.0F, 24.0F, 1.0F, 15.0F).texOffs(152, 0).addBox(-9.0F, -4.0F, -20.0F, 1.0F, 18.0F, 1.0F).texOffs(216, 42).addBox(-12.0F, -9.0F, -20.0F, 7.0F, 7.0F, 1.0F).texOffs(36, 58).addBox(-9.0F, -6.0F, -23.0F, 1.0F, 1.0F, 3.0F).texOffs(78, 42).addBox(-17.0F, 10.0F, -22.0F, 6.0F, 1.0F, 13.0F).texOffs(78, 42).addBox(11.0F, 10.0F, -22.0F, 6.0F, 1.0F, 13.0F).texOffs(78, 42).addBox(-17.0F, 10.0F, 9.0F, 6.0F, 1.0F, 13.0F).texOffs(78, 42).addBox(11.0F, 10.0F, 9.0F, 6.0F, 1.0F, 13.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("handle", CubeListBuilder.create().texOffs(96, 58).addBox(-2.0F, -1.0F, 0.0F, 4.0F, 2.0F, 1.0F), PartPose.offsetAndRotation(5.0F, 7.0F, -8.0F, -0.5F, 0.0F, 0.0F));
		root.addOrReplaceChild("front_right_wheel", CubeListBuilder.create().texOffs(120, 0).addBox(-2.0F, -6.0F, -6.0F, 4.0F, 12.0F, 12.0F), PartPose.offset(-14.0F, 18.0F, -15.0F));
		root.addOrReplaceChild("front_left_wheel", CubeListBuilder.create().texOffs(120, 0).addBox(-2.0F, -6.0F, -6.0F, 4.0F, 12.0F, 12.0F), PartPose.offset(14.0F, 18.0F, -15.0F));
		root.addOrReplaceChild("back_right_wheel", CubeListBuilder.create().texOffs(120, 0).addBox(-2.0F, -6.0F, -6.0F, 4.0F, 12.0F, 12.0F), PartPose.offset(-14.0F, 18.0F, 15.0F));
		root.addOrReplaceChild("back_left_wheel", CubeListBuilder.create().texOffs(120, 0).addBox(-2.0F, -6.0F, -6.0F, 4.0F, 12.0F, 12.0F), PartPose.offset(14.0F, 18.0F, 15.0F));
		return LayerDefinition.create(mesh, 256, 256);
	}

	static LayerDefinition wagon() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("bed", CubeListBuilder.create().texOffs(0, 50).addBox(-13.0F, 8.0F, -20.0F, 26.0F, 3.0F, 40.0F).texOffs(100, 0).addBox(-14.0F, 1.0F, -20.0F, 2.0F, 8.0F, 40.0F).texOffs(100, 0).addBox(12.0F, 1.0F, -20.0F, 2.0F, 8.0F, 40.0F).texOffs(62, 124).addBox(-12.0F, 2.0F, 18.0F, 24.0F, 6.0F, 2.0F).texOffs(114, 124).addBox(-12.0F, 4.0F, -20.0F, 24.0F, 4.0F, 2.0F).texOffs(0, 124).addBox(-12.0F, 3.0F, -14.0F, 24.0F, 3.0F, 7.0F).texOffs(166, 124).addBox(-14.0F, 14.0F, -13.0F, 28.0F, 2.0F, 2.0F).texOffs(166, 124).addBox(-14.0F, 14.0F, 11.0F, 28.0F, 2.0F, 2.0F).texOffs(0, 93).addBox(-3.0F, 11.0F, -14.0F, 6.0F, 3.0F, 28.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("cover", CubeListBuilder.create().texOffs(132, 50).addBox(-14.0F, -16.0F, -5.0F, 2.0F, 17.0F, 24.0F).texOffs(132, 50).addBox(12.0F, -16.0F, -5.0F, 2.0F, 17.0F, 24.0F).texOffs(156, 93).addBox(-10.0F, -21.0F, -5.0F, 20.0F, 2.0F, 24.0F).texOffs(68, 93).addBox(-13.0F, -19.0F, -5.0F, 4.0F, 4.0F, 24.0F).texOffs(68, 93).addBox(9.0F, -19.0F, -5.0F, 4.0F, 4.0F, 24.0F).texOffs(144, 134).addBox(-13.0F, -20.0F, -6.0F, 26.0F, 1.0F, 1.0F).texOffs(144, 134).addBox(-13.0F, -20.0F, 19.0F, 26.0F, 1.0F, 1.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("shafts", CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, -1.0F, -48.0F, 2.0F, 2.0F, 48.0F).texOffs(60, 134).addBox(-20.0F, -1.0F, -4.0F, 40.0F, 2.0F, 2.0F).texOffs(0, 134).addBox(-14.0F, -2.0F, -46.0F, 28.0F, 2.0F, 2.0F), PartPose.offset(0.0F, 12.0F, -20.0F));
		root.addOrReplaceChild("front_right_wheel", CubeListBuilder.create().texOffs(124, 93).addBox(-1.0F, -7.0F, -7.0F, 2.0F, 14.0F, 14.0F), PartPose.offset(-16.0F, 17.0F, -12.0F));
		root.addOrReplaceChild("front_left_wheel", CubeListBuilder.create().texOffs(124, 93).addBox(-1.0F, -7.0F, -7.0F, 2.0F, 14.0F, 14.0F), PartPose.offset(16.0F, 17.0F, -12.0F));
		root.addOrReplaceChild("back_right_wheel", CubeListBuilder.create().texOffs(184, 50).addBox(-1.0F, -8.0F, -8.0F, 2.0F, 16.0F, 16.0F), PartPose.offset(-16.0F, 16.0F, 12.0F));
		root.addOrReplaceChild("back_left_wheel", CubeListBuilder.create().texOffs(184, 50).addBox(-1.0F, -8.0F, -8.0F, 2.0F, 16.0F, 16.0F), PartPose.offset(16.0F, 16.0F, 12.0F));
		return LayerDefinition.create(mesh, 256, 256);
	}

	static LayerDefinition storageTrailer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("bed", CubeListBuilder.create().texOffs(128, 42).addBox(-11.0F, 12.0F, -12.0F, 22.0F, 2.0F, 24.0F).texOffs(140, 0).addBox(-10.0F, 1.0F, -11.0F, 20.0F, 11.0F, 22.0F).texOffs(36, 42).addBox(-11.0F, -1.0F, -12.0F, 22.0F, 2.0F, 24.0F).texOffs(84, 0).addBox(-7.0F, -2.0F, -13.0F, 2.0F, 14.0F, 26.0F).texOffs(84, 0).addBox(5.0F, -2.0F, -13.0F, 2.0F, 14.0F, 26.0F).texOffs(52, 74).addBox(-11.0F, 15.0F, 0.0F, 22.0F, 2.0F, 2.0F).texOffs(0, 74).addBox(-3.0F, 14.0F, -10.0F, 6.0F, 2.0F, 20.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("shafts", CubeListBuilder.create().texOffs(0, 0).addBox(-11.0F, -1.0F, -40.0F, 2.0F, 2.0F, 40.0F).texOffs(0, 0).addBox(9.0F, -1.0F, -40.0F, 2.0F, 2.0F, 40.0F).texOffs(100, 74).addBox(-9.0F, -1.0F, -2.0F, 18.0F, 2.0F, 2.0F), PartPose.offset(0.0F, 12.0F, -11.0F));
		root.addOrReplaceChild("back_right_wheel", CubeListBuilder.create().texOffs(0, 42).addBox(-1.0F, -8.0F, -8.0F, 2.0F, 16.0F, 16.0F), PartPose.offset(-13.0F, 16.0F, 1.0F));
		root.addOrReplaceChild("back_left_wheel", CubeListBuilder.create().texOffs(0, 42).addBox(-1.0F, -8.0F, -8.0F, 2.0F, 16.0F, 16.0F), PartPose.offset(13.0F, 16.0F, 1.0F));
		return LayerDefinition.create(mesh, 256, 256);
	}

	static LayerDefinition chariot() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("bed", CubeListBuilder.create().texOffs(174, 0).addBox(-10.0F, 12.0F, -6.0F, 20.0F, 2.0F, 17.0F).texOffs(30, 52).addBox(-10.0F, 1.0F, -8.0F, 20.0F, 12.0F, 2.0F).texOffs(144, 0).addBox(-12.0F, 4.0F, -7.0F, 2.0F, 9.0F, 13.0F).texOffs(144, 0).addBox(10.0F, 4.0F, -7.0F, 2.0F, 9.0F, 13.0F).texOffs(74, 52).addBox(-11.0F, -1.0F, -9.0F, 22.0F, 2.0F, 3.0F).texOffs(0, 52).addBox(-12.0F, 2.0F, -7.0F, 2.0F, 2.0F, 13.0F).texOffs(0, 52).addBox(10.0F, 2.0F, -7.0F, 2.0F, 2.0F, 13.0F).texOffs(124, 52).addBox(-12.0F, 14.0F, 2.0F, 24.0F, 2.0F, 2.0F).texOffs(84, 67).addBox(-23.0F, 14.0F, 2.0F, 6.0F, 1.0F, 2.0F).texOffs(84, 67).addBox(17.0F, 14.0F, 2.0F, 6.0F, 1.0F, 2.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("shafts", CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, -1.0F, -50.0F, 2.0F, 2.0F, 50.0F).texOffs(0, 67).addBox(-20.0F, -1.0F, -4.0F, 40.0F, 2.0F, 2.0F).texOffs(176, 52).addBox(-14.0F, -2.0F, -48.0F, 28.0F, 2.0F, 2.0F), PartPose.offset(0.0F, 12.0F, -7.0F));
		root.addOrReplaceChild("back_right_wheel", CubeListBuilder.create().texOffs(104, 0).addBox(-1.0F, -9.0F, -9.0F, 2.0F, 18.0F, 18.0F), PartPose.offset(-14.0F, 15.0F, 3.0F));
		root.addOrReplaceChild("back_left_wheel", CubeListBuilder.create().texOffs(104, 0).addBox(-1.0F, -9.0F, -9.0F, 2.0F, 18.0F, 18.0F), PartPose.offset(14.0F, 15.0F, 3.0F));
		return LayerDefinition.create(mesh, 256, 256);
	}

	static LayerDefinition locomotive() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("hull", CubeListBuilder.create().texOffs(0, 0).addBox(-5.0F, 15.0F, -25.0F, 10.0F, 4.0F, 48.0F).texOffs(116, 0).addBox(-9.0F, 13.0F, -25.0F, 18.0F, 2.0F, 48.0F).texOffs(70, 52).addBox(-6.0F, 1.0F, -22.0F, 12.0F, 12.0F, 25.0F).texOffs(0, 52).addBox(-5.0F, 0.0F, -22.0F, 10.0F, 14.0F, 25.0F).texOffs(164, 91).addBox(-5.0F, 2.0F, -24.0F, 10.0F, 10.0F, 2.0F).texOffs(88, 109).addBox(-2.0F, -4.0F, -23.0F, 4.0F, 4.0F, 3.0F).texOffs(130, 91).addBox(-2.0F, -10.0F, -19.0F, 4.0F, 11.0F, 4.0F).texOffs(218, 91).addBox(-3.0F, -13.0F, -20.0F, 6.0F, 3.0F, 6.0F).texOffs(0, 109).addBox(-2.0F, -3.0F, -9.0F, 4.0F, 4.0F, 4.0F).texOffs(102, 109).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F).texOffs(144, 52).addBox(-9.0F, 3.0F, 3.0F, 2.0F, 10.0F, 13.0F).texOffs(144, 52).addBox(7.0F, 3.0F, 3.0F, 2.0F, 10.0F, 13.0F).texOffs(188, 91).addBox(-7.0F, 3.0F, 3.0F, 14.0F, 10.0F, 1.0F).texOffs(72, 91).addBox(-9.0F, -13.0F, 3.0F, 2.0F, 16.0F, 2.0F).texOffs(72, 91).addBox(7.0F, -13.0F, 3.0F, 2.0F, 16.0F, 2.0F).texOffs(72, 91).addBox(-9.0F, -13.0F, 14.0F, 2.0F, 16.0F, 2.0F).texOffs(72, 91).addBox(7.0F, -13.0F, 14.0F, 2.0F, 16.0F, 2.0F).texOffs(0, 91).addBox(-10.0F, -15.0F, 2.0F, 20.0F, 2.0F, 16.0F).texOffs(80, 91).addBox(-9.0F, 5.0F, 16.0F, 18.0F, 8.0F, 7.0F).texOffs(50, 109).addBox(-7.0F, 3.0F, 17.0F, 14.0F, 2.0F, 5.0F).texOffs(16, 109).addBox(-7.0F, 16.0F, -28.0F, 14.0F, 5.0F, 3.0F).texOffs(122, 109).addBox(-5.0F, 18.0F, -30.0F, 10.0F, 3.0F, 2.0F).texOffs(110, 109).addBox(-1.0F, 15.0F, 23.0F, 2.0F, 2.0F, 4.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("front_right_wheel", CubeListBuilder.create().texOffs(146, 91).addBox(-1.0F, -3.5F, -3.5F, 2.0F, 7.0F, 7.0F), PartPose.offset(-6.0F, 20.5F, -17.0F));
		root.addOrReplaceChild("front_left_wheel", CubeListBuilder.create().texOffs(146, 91).addBox(-1.0F, -3.5F, -3.5F, 2.0F, 7.0F, 7.0F), PartPose.offset(6.0F, 20.5F, -17.0F));
		root.addOrReplaceChild("middle_right_wheel", CubeListBuilder.create().texOffs(174, 52).addBox(-1.0F, -5.0F, -5.0F, 2.0F, 10.0F, 10.0F), PartPose.offset(-6.0F, 19.0F, -5.0F));
		root.addOrReplaceChild("middle_left_wheel", CubeListBuilder.create().texOffs(174, 52).addBox(-1.0F, -5.0F, -5.0F, 2.0F, 10.0F, 10.0F), PartPose.offset(6.0F, 19.0F, -5.0F));
		root.addOrReplaceChild("back_right_wheel", CubeListBuilder.create().texOffs(174, 52).addBox(-1.0F, -5.0F, -5.0F, 2.0F, 10.0F, 10.0F), PartPose.offset(-6.0F, 19.0F, 8.0F));
		root.addOrReplaceChild("back_left_wheel", CubeListBuilder.create().texOffs(174, 52).addBox(-1.0F, -5.0F, -5.0F, 2.0F, 10.0F, 10.0F), PartPose.offset(6.0F, 19.0F, 8.0F));
		return LayerDefinition.create(mesh, 256, 256);
	}

	static LayerDefinition passengerCar() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("hull", CubeListBuilder.create().texOffs(124, 51).addBox(-5.0F, 15.0F, -20.0F, 10.0F, 3.0F, 40.0F).texOffs(0, 51).addBox(-10.0F, 13.0F, -21.0F, 20.0F, 2.0F, 42.0F).texOffs(0, 0).addBox(-10.0F, 4.0F, -21.0F, 2.0F, 9.0F, 42.0F).texOffs(0, 0).addBox(8.0F, 4.0F, -21.0F, 2.0F, 9.0F, 42.0F).texOffs(168, 95).addBox(-8.0F, 4.0F, -21.0F, 16.0F, 9.0F, 2.0F).texOffs(168, 95).addBox(-8.0F, 4.0F, 19.0F, 16.0F, 9.0F, 2.0F).texOffs(108, 95).addBox(-10.0F, -11.0F, -21.0F, 2.0F, 15.0F, 2.0F).texOffs(108, 95).addBox(-10.0F, -11.0F, -8.0F, 2.0F, 15.0F, 2.0F).texOffs(108, 95).addBox(-10.0F, -11.0F, 6.0F, 2.0F, 15.0F, 2.0F).texOffs(108, 95).addBox(-10.0F, -11.0F, 19.0F, 2.0F, 15.0F, 2.0F).texOffs(108, 95).addBox(8.0F, -11.0F, -21.0F, 2.0F, 15.0F, 2.0F).texOffs(108, 95).addBox(8.0F, -11.0F, -8.0F, 2.0F, 15.0F, 2.0F).texOffs(108, 95).addBox(8.0F, -11.0F, 6.0F, 2.0F, 15.0F, 2.0F).texOffs(108, 95).addBox(8.0F, -11.0F, 19.0F, 2.0F, 15.0F, 2.0F).texOffs(88, 0).addBox(-11.0F, -13.0F, -22.0F, 22.0F, 2.0F, 44.0F).texOffs(0, 95).addBox(-7.0F, -15.0F, -20.0F, 14.0F, 2.0F, 40.0F).texOffs(204, 95).addBox(-8.0F, 9.0F, -16.0F, 16.0F, 4.0F, 6.0F).texOffs(204, 95).addBox(-8.0F, 9.0F, -3.0F, 16.0F, 4.0F, 6.0F).texOffs(204, 95).addBox(-8.0F, 9.0F, 10.0F, 16.0F, 4.0F, 6.0F).texOffs(134, 95).addBox(-8.0F, 2.0F, -10.0F, 16.0F, 11.0F, 1.0F).texOffs(134, 95).addBox(-8.0F, 2.0F, 3.0F, 16.0F, 11.0F, 1.0F).texOffs(134, 95).addBox(-8.0F, 2.0F, 16.0F, 16.0F, 11.0F, 1.0F).texOffs(0, 137).addBox(-1.0F, 15.0F, -24.0F, 2.0F, 2.0F, 4.0F).texOffs(0, 137).addBox(-1.0F, 15.0F, 20.0F, 2.0F, 2.0F, 4.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("front_right_wheel", CubeListBuilder.create().texOffs(116, 95).addBox(-1.0F, -3.5F, -3.5F, 2.0F, 7.0F, 7.0F), PartPose.offset(-6.0F, 20.5F, -13.0F));
		root.addOrReplaceChild("front_left_wheel", CubeListBuilder.create().texOffs(116, 95).addBox(-1.0F, -3.5F, -3.5F, 2.0F, 7.0F, 7.0F), PartPose.offset(6.0F, 20.5F, -13.0F));
		root.addOrReplaceChild("back_right_wheel", CubeListBuilder.create().texOffs(116, 95).addBox(-1.0F, -3.5F, -3.5F, 2.0F, 7.0F, 7.0F), PartPose.offset(-6.0F, 20.5F, 13.0F));
		root.addOrReplaceChild("back_left_wheel", CubeListBuilder.create().texOffs(116, 95).addBox(-1.0F, -3.5F, -3.5F, 2.0F, 7.0F, 7.0F), PartPose.offset(6.0F, 20.5F, 13.0F));
		return LayerDefinition.create(mesh, 256, 256);
	}

	static LayerDefinition freightCar() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("hull", CubeListBuilder.create().texOffs(124, 57).addBox(-5.0F, 15.0F, -20.0F, 10.0F, 3.0F, 40.0F).texOffs(116, 0).addBox(-10.0F, 13.0F, -21.0F, 20.0F, 2.0F, 42.0F).texOffs(0, 0).addBox(-9.0F, -4.0F, -20.0F, 18.0F, 17.0F, 40.0F).texOffs(0, 57).addBox(-10.0F, -6.0F, -21.0F, 20.0F, 2.0F, 42.0F).texOffs(224, 57).addBox(-10.0F, -2.0F, -6.0F, 1.0F, 14.0F, 12.0F).texOffs(224, 57).addBox(9.0F, -2.0F, -6.0F, 1.0F, 14.0F, 12.0F).texOffs(18, 101).addBox(-1.0F, 15.0F, -24.0F, 2.0F, 2.0F, 4.0F).texOffs(18, 101).addBox(-1.0F, 15.0F, 20.0F, 2.0F, 2.0F, 4.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		root.addOrReplaceChild("front_right_wheel", CubeListBuilder.create().texOffs(0, 101).addBox(-1.0F, -3.5F, -3.5F, 2.0F, 7.0F, 7.0F), PartPose.offset(-6.0F, 20.5F, -13.0F));
		root.addOrReplaceChild("front_left_wheel", CubeListBuilder.create().texOffs(0, 101).addBox(-1.0F, -3.5F, -3.5F, 2.0F, 7.0F, 7.0F), PartPose.offset(6.0F, 20.5F, -13.0F));
		root.addOrReplaceChild("back_right_wheel", CubeListBuilder.create().texOffs(0, 101).addBox(-1.0F, -3.5F, -3.5F, 2.0F, 7.0F, 7.0F), PartPose.offset(-6.0F, 20.5F, 13.0F));
		root.addOrReplaceChild("back_left_wheel", CubeListBuilder.create().texOffs(0, 101).addBox(-1.0F, -3.5F, -3.5F, 2.0F, 7.0F, 7.0F), PartPose.offset(6.0F, 20.5F, 13.0F));
		return LayerDefinition.create(mesh, 256, 256);
	}

	static LayerDefinition harness() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("gear", CubeListBuilder.create().texOffs(28, 23).addBox(-7.0F, 1.0F, -14.0F, 2.0F, 10.0F, 3.0F).texOffs(28, 23).addBox(5.0F, 1.0F, -14.0F, 2.0F, 10.0F, 3.0F).texOffs(38, 37).addBox(-5.0F, 7.0F, -14.0F, 10.0F, 3.0F, 2.0F).texOffs(0, 23).addBox(-6.0F, 2.0F, -9.0F, 12.0F, 12.0F, 2.0F).texOffs(0, 37).addBox(-6.0F, 4.0F, 7.0F, 12.0F, 5.0F, 4.0F).texOffs(0, 0).addBox(-1.0F, 2.0F, -12.0F, 2.0F, 1.0F, 22.0F).texOffs(32, 37).addBox(-8.0F, 6.0F, -13.0F, 1.0F, 3.0F, 2.0F).texOffs(32, 37).addBox(7.0F, 6.0F, -13.0F, 1.0F, 3.0F, 2.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		return LayerDefinition.create(mesh, 64, 64);
	}
}
