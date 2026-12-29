package dev.livingseasons.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Written by tools/gen_beasts.py. Change the shapes there, not here. */
final class BeastShapes {
	private BeastShapes() {
	}

	static LayerDefinition direWolf() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, 0.0F, -4.0F, 8.0F, 8.0F, 13.0F), PartPose.offset(0.0F, 6.0F, 0.0F));
		body.addOrReplaceChild("mane", CubeListBuilder.create().texOffs(42, 0).addBox(-5.0F, -5.0F, -4.0F, 10.0F, 10.0F, 8.0F), PartPose.offset(0.0F, 3.5F, -5.0F));
		body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(116, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F), PartPose.offsetAndRotation(0.0F, 1.0F, 9.0F, 0.75F, 0.0F, 0.0F));
		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(78, 0).addBox(-3.5F, -4.0F, -5.0F, 7.0F, 7.0F, 6.0F).texOffs(38, 21).addBox(-1.5F, 0.0F, -10.0F, 3.0F, 3.0F, 5.0F), PartPose.offset(0.0F, 7.0F, -9.0F));
		head.addOrReplaceChild("collar", CubeListBuilder.create().texOffs(18, 21).addBox(-4.0F, -4.5F, -2.0F, 8.0F, 8.0F, 2.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(54, 21).addBox(-1.0F, -3.0F, -0.5F, 2.0F, 3.0F, 1.0F), PartPose.offsetAndRotation(-2.2F, -3.5F, -1.0F, 0.0F, 0.0F, -0.15F));
		head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(54, 21).addBox(-1.0F, -3.0F, -0.5F, 2.0F, 3.0F, 1.0F), PartPose.offsetAndRotation(2.2F, -3.5F, -1.0F, 0.0F, 0.0F, 0.15F));
		root.addOrReplaceChild("right_front_leg", CubeListBuilder.create().texOffs(104, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F), PartPose.offset(-2.4F, 14.0F, -5.0F));
		root.addOrReplaceChild("right_hind_leg", CubeListBuilder.create().texOffs(104, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F).texOffs(0, 21).addBox(-2.0F, -4.0F, -2.5F, 4.0F, 6.0F, 5.0F), PartPose.offset(-2.4F, 14.0F, 7.0F));
		root.addOrReplaceChild("left_front_leg", CubeListBuilder.create().texOffs(104, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F), PartPose.offset(2.4F, 14.0F, -5.0F));
		root.addOrReplaceChild("left_hind_leg", CubeListBuilder.create().texOffs(104, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F).texOffs(0, 21).addBox(-2.0F, -4.0F, -2.5F, 4.0F, 6.0F, 5.0F), PartPose.offset(2.4F, 14.0F, 7.0F));
		return LayerDefinition.create(mesh, 128, 64);
	}

	static LayerDefinition sabertooth() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-4.5F, 0.0F, -2.0F, 9.0F, 9.0F, 12.0F), PartPose.offset(0.0F, 5.5F, 0.0F));
		body.addOrReplaceChild("shoulders", CubeListBuilder.create().texOffs(42, 0).addBox(-5.5F, -5.5F, -4.0F, 11.0F, 11.0F, 8.0F), PartPose.offset(0.0F, 4.5F, -5.0F));
		body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(68, 21).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 2.0F, 10.0F, 0.6F, 0.0F, 0.0F));
		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 21).addBox(-4.0F, -4.0F, -6.0F, 8.0F, 7.0F, 7.0F).texOffs(80, 21).addBox(-2.5F, -1.0F, -9.0F, 5.0F, 3.0F, 3.0F), PartPose.offset(0.0F, 6.5F, -8.5F));
		head.addOrReplaceChild("fangs", CubeListBuilder.create().texOffs(76, 21).addBox(-2.3F, 0.0F, -0.5F, 1.0F, 5.0F, 1.0F).texOffs(76, 21).addBox(1.3F, 0.0F, -0.5F, 1.0F, 5.0F, 1.0F), PartPose.offset(0.0F, 2.0F, -8.0F));
		body.addOrReplaceChild("saddle", CubeListBuilder.create().texOffs(80, 0).addBox(-5.0F, -1.0F, 0.0F, 10.0F, 7.0F, 9.0F).texOffs(96, 21).addBox(-4.0F, -2.5F, 7.0F, 8.0F, 2.0F, 2.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(116, 21).addBox(-1.0F, -2.0F, -0.5F, 2.0F, 2.0F, 1.0F), PartPose.offsetAndRotation(-3.0F, -3.5F, -2.0F, 0.0F, 0.0F, -0.15F));
		head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(116, 21).addBox(-1.0F, -2.0F, -0.5F, 2.0F, 2.0F, 1.0F), PartPose.offsetAndRotation(3.0F, -3.5F, -2.0F, 0.0F, 0.0F, 0.15F));
		root.addOrReplaceChild("right_front_leg", CubeListBuilder.create().texOffs(30, 21).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 9.5F, 4.0F), PartPose.offset(-3.0F, 14.5F, -5.0F));
		root.addOrReplaceChild("right_hind_leg", CubeListBuilder.create().texOffs(30, 21).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 9.5F, 4.0F).texOffs(46, 21).addBox(-2.5F, -4.0F, -3.0F, 5.0F, 6.0F, 6.0F), PartPose.offset(-3.0F, 14.5F, 7.5F));
		root.addOrReplaceChild("left_front_leg", CubeListBuilder.create().texOffs(30, 21).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 9.5F, 4.0F), PartPose.offset(3.0F, 14.5F, -5.0F));
		root.addOrReplaceChild("left_hind_leg", CubeListBuilder.create().texOffs(30, 21).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 9.5F, 4.0F).texOffs(46, 21).addBox(-2.5F, -4.0F, -3.0F, 5.0F, 6.0F, 6.0F), PartPose.offset(3.0F, 14.5F, 7.5F));
		return LayerDefinition.create(mesh, 128, 64);
	}

	static LayerDefinition caveBear() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-7.0F, 0.0F, -8.0F, 14.0F, 13.0F, 20.0F), PartPose.offset(0.0F, 1.0F, 0.0F));
		body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(44, 33).addBox(-1.5F, 0.0F, 0.0F, 3.0F, 3.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 4.0F, 12.0F, 0.3F, 0.0F, 0.0F));
		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(68, 0).addBox(-4.5F, -4.0F, -7.0F, 9.0F, 9.0F, 8.0F).texOffs(26, 33).addBox(-2.5F, 0.0F, -11.0F, 5.0F, 4.0F, 4.0F), PartPose.offset(0.0F, 6.0F, -9.0F));
		head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(54, 33).addBox(-1.5F, -3.0F, -0.5F, 3.0F, 3.0F, 1.0F), PartPose.offsetAndRotation(-3.4F, -3.5F, -3.0F, 0.0F, 0.0F, -0.1F));
		head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(54, 33).addBox(-1.5F, -3.0F, -0.5F, 3.0F, 3.0F, 1.0F), PartPose.offsetAndRotation(3.4F, -3.5F, -3.0F, 0.0F, 0.0F, 0.1F));
		root.addOrReplaceChild("right_front_leg", CubeListBuilder.create().texOffs(102, 0).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 11.0F, 5.0F), PartPose.offset(-4.2F, 13.0F, -5.5F));
		root.addOrReplaceChild("right_hind_leg", CubeListBuilder.create().texOffs(102, 0).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 11.0F, 5.0F).texOffs(0, 33).addBox(-3.0F, -5.0F, -3.5F, 6.0F, 8.0F, 7.0F), PartPose.offset(-4.2F, 13.0F, 8.5F));
		root.addOrReplaceChild("left_front_leg", CubeListBuilder.create().texOffs(102, 0).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 11.0F, 5.0F), PartPose.offset(4.2F, 13.0F, -5.5F));
		root.addOrReplaceChild("left_hind_leg", CubeListBuilder.create().texOffs(102, 0).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 11.0F, 5.0F).texOffs(0, 33).addBox(-3.0F, -5.0F, -3.5F, 6.0F, 8.0F, 7.0F), PartPose.offset(4.2F, 13.0F, 8.5F));
		return LayerDefinition.create(mesh, 128, 128);
	}

	static LayerDefinition nightStalker() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-3.0F, 0.0F, -7.0F, 6.0F, 6.0F, 16.0F), PartPose.offset(0.0F, 5.0F, 0.0F));
		body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(52, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 13.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 1.0F, 9.0F, 1.15F, 0.0F, 0.0F));
		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(60, 0).addBox(-3.0F, -3.0F, -7.0F, 6.0F, 5.0F, 7.0F).texOffs(104, 0).addBox(-2.0F, -1.0F, -10.0F, 4.0F, 3.0F, 3.0F), PartPose.offset(0.0F, 5.0F, -7.0F));
		head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(100, 0).addBox(-0.5F, -5.0F, -0.5F, 1.0F, 5.0F, 1.0F), PartPose.offsetAndRotation(-2.0F, -2.5F, -1.0F, 0.0F, 0.0F, -0.35F));
		head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(100, 0).addBox(-0.5F, -5.0F, -0.5F, 1.0F, 5.0F, 1.0F), PartPose.offsetAndRotation(2.0F, -2.5F, -1.0F, 0.0F, 0.0F, 0.35F));
		root.addOrReplaceChild("right_front_leg", CubeListBuilder.create().texOffs(44, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 14.0F, 2.0F), PartPose.offset(-2.2F, 10.0F, -5.5F));
		root.addOrReplaceChild("right_hind_leg", CubeListBuilder.create().texOffs(44, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 14.0F, 2.0F).texOffs(86, 0).addBox(-1.5F, -4.5F, -2.0F, 3.0F, 7.0F, 4.0F), PartPose.offset(-2.2F, 10.0F, 7.0F));
		root.addOrReplaceChild("left_front_leg", CubeListBuilder.create().texOffs(44, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 14.0F, 2.0F), PartPose.offset(2.2F, 10.0F, -5.5F));
		root.addOrReplaceChild("left_hind_leg", CubeListBuilder.create().texOffs(44, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 14.0F, 2.0F).texOffs(86, 0).addBox(-1.5F, -4.5F, -2.0F, 3.0F, 7.0F, 4.0F), PartPose.offset(2.2F, 10.0F, 7.0F));
		return LayerDefinition.create(mesh, 128, 64);
	}

	static LayerDefinition hyena() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-3.5F, 0.0F, -7.0F, 7.0F, 8.0F, 14.0F), PartPose.offsetAndRotation(0.0F, 6.5F, 0.0F, -0.16F, 0.0F, 0.0F));
		body.addOrReplaceChild("mane", CubeListBuilder.create().texOffs(80, 0).addBox(-1.0F, -2.0F, -5.0F, 2.0F, 3.0F, 10.0F), PartPose.offset(0.0F, 0.0F, -3.0F));
		body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(0, 22).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 7.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 1.0F, 7.0F, 0.6F, 0.0F, 0.0F));
		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(42, 0).addBox(-3.5F, -4.0F, -5.0F, 7.0F, 7.0F, 6.0F).texOffs(8, 22).addBox(-2.0F, -1.0F, -9.0F, 4.0F, 4.0F, 4.0F), PartPose.offset(0.0F, 5.5F, -8.0F));
		head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(24, 22).addBox(-1.5F, -3.0F, -0.5F, 3.0F, 3.0F, 1.0F), PartPose.offsetAndRotation(-2.6F, -3.5F, -1.0F, 0.0F, 0.0F, -0.15F));
		head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(24, 22).addBox(-1.5F, -3.0F, -0.5F, 3.0F, 3.0F, 1.0F), PartPose.offsetAndRotation(2.6F, -3.5F, -1.0F, 0.0F, 0.0F, 0.15F));
		root.addOrReplaceChild("right_front_leg", CubeListBuilder.create().texOffs(68, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F), PartPose.offset(-2.2F, 14.0F, -4.5F));
		root.addOrReplaceChild("right_hind_leg", CubeListBuilder.create().texOffs(68, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F).texOffs(104, 0).addBox(-2.0F, -4.0F, -2.5F, 4.0F, 6.0F, 5.0F), PartPose.offset(-2.2F, 14.0F, 5.5F));
		root.addOrReplaceChild("left_front_leg", CubeListBuilder.create().texOffs(68, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F), PartPose.offset(2.2F, 14.0F, -4.5F));
		root.addOrReplaceChild("left_hind_leg", CubeListBuilder.create().texOffs(68, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F).texOffs(104, 0).addBox(-2.0F, -4.0F, -2.5F, 4.0F, 6.0F, 5.0F), PartPose.offset(2.2F, 14.0F, 5.5F));
		return LayerDefinition.create(mesh, 128, 64);
	}

	static LayerDefinition mammoth() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-9.0F, 0.0F, -11.0F, 18.0F, 17.0F, 24.0F), PartPose.offset(0.0F, -9.0F, 0.0F));
		body.addOrReplaceChild("shoulders", CubeListBuilder.create().texOffs(0, 117).addBox(-6.0F, -4.0F, -6.0F, 12.0F, 5.0F, 11.0F), PartPose.offset(0.0F, 0.0F, -5.0F));
		body.addOrReplaceChild("skirt", CubeListBuilder.create().texOffs(0, 41).addBox(-9.5F, 0.0F, -11.5F, 19.0F, 4.0F, 25.0F), PartPose.offset(0.0F, 17.0F, 0.0F));
		body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(62, 117).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 10.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 3.0F, 13.0F, 0.25F, 0.0F, 0.0F));
		body.addOrReplaceChild("saddle", CubeListBuilder.create().texOffs(0, 94).addBox(-10.0F, -1.0F, 1.0F, 20.0F, 12.0F, 11.0F).texOffs(22, 133).addBox(-7.0F, -3.0F, 9.0F, 14.0F, 3.0F, 3.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		body.addOrReplaceChild("chests", CubeListBuilder.create().texOffs(62, 94).addBox(-14.0F, 6.0F, 2.0F, 4.0F, 8.0F, 9.0F).texOffs(62, 94).addBox(10.0F, 6.0F, 2.0F, 4.0F, 8.0F, 9.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 70).addBox(-6.0F, -8.0F, -9.0F, 12.0F, 14.0F, 10.0F).texOffs(82, 117).addBox(-4.0F, -11.0F, -7.0F, 8.0F, 4.0F, 7.0F), PartPose.offset(0.0F, -6.0F, -11.0F));
		PartDefinition trunk = head.addOrReplaceChild("trunk", CubeListBuilder.create().texOffs(46, 117).addBox(-2.0F, 0.0F, -3.0F, 4.0F, 10.0F, 4.0F), PartPose.offsetAndRotation(0.0F, 3.0F, -8.0F, -0.12F, 0.0F, 0.0F));
		trunk.addOrReplaceChild("trunk_tip", CubeListBuilder.create().texOffs(70, 117).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 9.0F, 3.0F), PartPose.offsetAndRotation(0.0F, 9.5F, -1.0F, 0.3F, 0.0F, 0.0F));
		PartDefinition right_tusk = head.addOrReplaceChild("right_tusk", CubeListBuilder.create().texOffs(112, 117).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 8.0F, 2.0F), PartPose.offsetAndRotation(-4.0F, 4.0F, -8.0F, -0.55F, 0.0F, 0.25F));
		PartDefinition right_tusk_bend = right_tusk.addOrReplaceChild("right_tusk_bend", CubeListBuilder.create().texOffs(10, 133).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 7.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 7.5F, 0.0F, -0.75F, 0.0F, -0.2F));
		right_tusk_bend.addOrReplaceChild("right_tusk_tip", CubeListBuilder.create().texOffs(18, 133).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 5.0F, 1.0F), PartPose.offsetAndRotation(0.0F, 6.5F, 0.0F, -0.65F, 0.0F, -0.3F));
		PartDefinition left_tusk = head.addOrReplaceChild("left_tusk", CubeListBuilder.create().texOffs(112, 117).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 8.0F, 2.0F), PartPose.offsetAndRotation(4.0F, 4.0F, -8.0F, -0.55F, 0.0F, -0.25F));
		PartDefinition left_tusk_bend = left_tusk.addOrReplaceChild("left_tusk_bend", CubeListBuilder.create().texOffs(10, 133).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 7.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 7.5F, 0.0F, -0.75F, 0.0F, 0.2F));
		left_tusk_bend.addOrReplaceChild("left_tusk_tip", CubeListBuilder.create().texOffs(18, 133).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 5.0F, 1.0F), PartPose.offsetAndRotation(0.0F, 6.5F, 0.0F, -0.65F, 0.0F, 0.3F));
		head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(0, 133).addBox(-0.5F, -5.0F, -2.0F, 1.0F, 5.0F, 4.0F), PartPose.offsetAndRotation(-6.6F, -1.0F, -2.0F, 0.0F, 0.0F, 0.2F));
		head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(0, 133).addBox(-0.5F, -5.0F, -2.0F, 1.0F, 5.0F, 4.0F), PartPose.offsetAndRotation(6.6F, -1.0F, -2.0F, 0.0F, 0.0F, -0.2F));
		root.addOrReplaceChild("right_front_leg", CubeListBuilder.create().texOffs(44, 70).addBox(-3.5F, 0.0F, -3.5F, 7.0F, 16.0F, 7.0F), PartPose.offset(-5.0F, 8.0F, -6.5F));
		root.addOrReplaceChild("right_hind_leg", CubeListBuilder.create().texOffs(44, 70).addBox(-3.5F, 0.0F, -3.5F, 7.0F, 16.0F, 7.0F).texOffs(88, 94).addBox(-4.0F, -5.0F, -4.5F, 8.0F, 8.0F, 9.0F), PartPose.offset(-5.0F, 8.0F, 8.5F));
		root.addOrReplaceChild("left_front_leg", CubeListBuilder.create().texOffs(44, 70).addBox(-3.5F, 0.0F, -3.5F, 7.0F, 16.0F, 7.0F), PartPose.offset(5.0F, 8.0F, -6.5F));
		root.addOrReplaceChild("left_hind_leg", CubeListBuilder.create().texOffs(44, 70).addBox(-3.5F, 0.0F, -3.5F, 7.0F, 16.0F, 7.0F).texOffs(88, 94).addBox(-4.0F, -5.0F, -4.5F, 8.0F, 8.0F, 9.0F), PartPose.offset(5.0F, 8.0F, 8.5F));
		return LayerDefinition.create(mesh, 128, 256);
	}

	static LayerDefinition stormWolf() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, 0.0F, -4.0F, 8.0F, 8.0F, 13.0F), PartPose.offset(0.0F, 6.0F, 0.0F));
		PartDefinition mane = body.addOrReplaceChild("mane", CubeListBuilder.create().texOffs(42, 0).addBox(-5.0F, -5.0F, -4.0F, 10.0F, 10.0F, 8.0F), PartPose.offset(0.0F, 3.5F, -5.0F));
		body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(116, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F), PartPose.offsetAndRotation(0.0F, 1.0F, 9.0F, 0.75F, 0.0F, 0.0F));
		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(78, 0).addBox(-3.5F, -4.0F, -5.0F, 7.0F, 7.0F, 6.0F).texOffs(18, 21).addBox(-1.5F, 0.0F, -10.0F, 3.0F, 3.0F, 5.0F), PartPose.offset(0.0F, 7.0F, -9.0F));
		head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(62, 21).addBox(-1.0F, -3.0F, -0.5F, 2.0F, 3.0F, 1.0F), PartPose.offsetAndRotation(-2.2F, -3.5F, -1.0F, 0.0F, 0.0F, -0.15F));
		head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(62, 21).addBox(-1.0F, -3.0F, -0.5F, 2.0F, 3.0F, 1.0F), PartPose.offsetAndRotation(2.2F, -3.5F, -1.0F, 0.0F, 0.0F, 0.15F));
		root.addOrReplaceChild("right_front_leg", CubeListBuilder.create().texOffs(104, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F), PartPose.offset(-2.4F, 14.0F, -5.0F));
		root.addOrReplaceChild("right_hind_leg", CubeListBuilder.create().texOffs(104, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F).texOffs(0, 21).addBox(-2.0F, -4.0F, -2.5F, 4.0F, 6.0F, 5.0F), PartPose.offset(-2.4F, 14.0F, 7.0F));
		root.addOrReplaceChild("left_front_leg", CubeListBuilder.create().texOffs(104, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F), PartPose.offset(2.4F, 14.0F, -5.0F));
		root.addOrReplaceChild("left_hind_leg", CubeListBuilder.create().texOffs(104, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F).texOffs(0, 21).addBox(-2.0F, -4.0F, -2.5F, 4.0F, 6.0F, 5.0F), PartPose.offset(2.4F, 14.0F, 7.0F));
		mane.addOrReplaceChild("spark0", CubeListBuilder.create().texOffs(34, 21).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 2.0F), PartPose.offsetAndRotation(0.0F, -4.5F, -2.0F, -0.5F, 0.0F, 0.0F));
		mane.addOrReplaceChild("spark1", CubeListBuilder.create().texOffs(42, 21).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F), PartPose.offsetAndRotation(0.0F, -4.5F, 2.0F, -0.7F, 0.0F, 0.0F));
		mane.addOrReplaceChild("spark2", CubeListBuilder.create().texOffs(50, 21).addBox(-0.5F, -5.0F, -0.5F, 1.0F, 5.0F, 1.0F), PartPose.offsetAndRotation(-3.5F, -4.0F, 0.0F, -0.5F, 0.0F, -0.5F));
		mane.addOrReplaceChild("spark3", CubeListBuilder.create().texOffs(50, 21).addBox(-0.5F, -5.0F, -0.5F, 1.0F, 5.0F, 1.0F), PartPose.offsetAndRotation(3.5F, -4.0F, 0.0F, -0.5F, 0.0F, 0.5F));
		body.addOrReplaceChild("spark4", CubeListBuilder.create().texOffs(54, 21).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 0.5F, 4.0F, -0.8F, 0.0F, 0.0F));
		body.addOrReplaceChild("spark5", CubeListBuilder.create().texOffs(68, 21).addBox(-0.5F, -3.0F, -0.5F, 1.0F, 3.0F, 1.0F), PartPose.offsetAndRotation(0.0F, 0.5F, 7.0F, -0.9F, 0.0F, 0.0F));
		head.addOrReplaceChild("spark6", CubeListBuilder.create().texOffs(68, 21).addBox(-0.5F, -3.0F, -0.5F, 1.0F, 3.0F, 1.0F), PartPose.offsetAndRotation(0.0F, -3.5F, -1.0F, -0.6F, 0.0F, 0.0F));
		return LayerDefinition.create(mesh, 128, 128);
	}

	static LayerDefinition emberSabertooth() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-4.5F, 0.0F, -2.0F, 9.0F, 9.0F, 12.0F), PartPose.offset(0.0F, 5.5F, 0.0F));
		PartDefinition shoulders = body.addOrReplaceChild("shoulders", CubeListBuilder.create().texOffs(42, 0).addBox(-5.5F, -5.5F, -4.0F, 11.0F, 11.0F, 8.0F), PartPose.offset(0.0F, 4.5F, -5.0F));
		body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(30, 21).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 2.0F, 10.0F, 0.6F, 0.0F, 0.0F));
		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(80, 0).addBox(-4.0F, -4.0F, -6.0F, 8.0F, 7.0F, 7.0F).texOffs(50, 21).addBox(-2.5F, -1.0F, -9.0F, 5.0F, 3.0F, 3.0F), PartPose.offset(0.0F, 6.5F, -8.5F));
		head.addOrReplaceChild("fangs", CubeListBuilder.create().texOffs(38, 21).addBox(-2.3F, 0.0F, -0.5F, 1.0F, 5.0F, 1.0F).texOffs(38, 21).addBox(1.3F, 0.0F, -0.5F, 1.0F, 5.0F, 1.0F), PartPose.offset(0.0F, 2.0F, -8.0F));
		head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(74, 21).addBox(-1.0F, -2.0F, -0.5F, 2.0F, 2.0F, 1.0F), PartPose.offsetAndRotation(-3.0F, -3.5F, -2.0F, 0.0F, 0.0F, -0.15F));
		head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(74, 21).addBox(-1.0F, -2.0F, -0.5F, 2.0F, 2.0F, 1.0F), PartPose.offsetAndRotation(3.0F, -3.5F, -2.0F, 0.0F, 0.0F, 0.15F));
		root.addOrReplaceChild("right_front_leg", CubeListBuilder.create().texOffs(110, 0).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 9.5F, 4.0F), PartPose.offset(-3.0F, 14.5F, -5.0F));
		root.addOrReplaceChild("right_hind_leg", CubeListBuilder.create().texOffs(110, 0).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 9.5F, 4.0F).texOffs(0, 21).addBox(-2.5F, -4.0F, -3.0F, 5.0F, 6.0F, 6.0F), PartPose.offset(-3.0F, 14.5F, 7.5F));
		root.addOrReplaceChild("left_front_leg", CubeListBuilder.create().texOffs(110, 0).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 9.5F, 4.0F), PartPose.offset(3.0F, 14.5F, -5.0F));
		root.addOrReplaceChild("left_hind_leg", CubeListBuilder.create().texOffs(110, 0).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 9.5F, 4.0F).texOffs(0, 21).addBox(-2.5F, -4.0F, -3.0F, 5.0F, 6.0F, 6.0F), PartPose.offset(3.0F, 14.5F, 7.5F));
		shoulders.addOrReplaceChild("flame0", CubeListBuilder.create().texOffs(22, 21).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F), PartPose.offsetAndRotation(0.0F, -5.0F, -2.0F, -0.3F, 0.0F, 0.0F));
		shoulders.addOrReplaceChild("flame1", CubeListBuilder.create().texOffs(42, 21).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F), PartPose.offsetAndRotation(-3.0F, -5.0F, 1.0F, -0.5F, 0.0F, -0.35F));
		shoulders.addOrReplaceChild("flame2", CubeListBuilder.create().texOffs(42, 21).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F), PartPose.offsetAndRotation(3.0F, -5.0F, 1.0F, -0.5F, 0.0F, 0.35F));
		shoulders.addOrReplaceChild("flame3", CubeListBuilder.create().texOffs(42, 21).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F), PartPose.offsetAndRotation(0.0F, -5.0F, 3.0F, -0.7F, 0.0F, 0.0F));
		body.addOrReplaceChild("flame4", CubeListBuilder.create().texOffs(66, 21).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 0.5F, 5.0F, -0.7F, 0.0F, 0.0F));
		head.addOrReplaceChild("flame5", CubeListBuilder.create().texOffs(66, 21).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 2.0F), PartPose.offsetAndRotation(0.0F, -3.5F, -2.0F, -0.4F, 0.0F, 0.0F));
		return LayerDefinition.create(mesh, 128, 128);
	}

	static LayerDefinition elderBear() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-7.0F, 0.0F, -8.0F, 14.0F, 13.0F, 20.0F), PartPose.offset(0.0F, 1.0F, 0.0F));
		body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(90, 53).addBox(-1.5F, 0.0F, 0.0F, 3.0F, 3.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 4.0F, 12.0F, 0.3F, 0.0F, 0.0F));
		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(62, 33).addBox(-4.5F, -4.0F, -7.0F, 9.0F, 9.0F, 8.0F).texOffs(34, 53).addBox(-2.5F, 0.0F, -11.0F, 5.0F, 4.0F, 4.0F), PartPose.offset(0.0F, 6.0F, -9.0F));
		head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(100, 53).addBox(-1.5F, -3.0F, -0.5F, 3.0F, 3.0F, 1.0F), PartPose.offsetAndRotation(-3.4F, -3.5F, -3.0F, 0.0F, 0.0F, -0.1F));
		head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(100, 53).addBox(-1.5F, -3.0F, -0.5F, 3.0F, 3.0F, 1.0F), PartPose.offsetAndRotation(3.4F, -3.5F, -3.0F, 0.0F, 0.0F, 0.1F));
		root.addOrReplaceChild("right_front_leg", CubeListBuilder.create().texOffs(96, 33).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 11.0F, 5.0F), PartPose.offset(-4.2F, 13.0F, -5.5F));
		root.addOrReplaceChild("right_hind_leg", CubeListBuilder.create().texOffs(96, 33).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 11.0F, 5.0F).texOffs(0, 53).addBox(-3.0F, -5.0F, -3.5F, 6.0F, 8.0F, 7.0F), PartPose.offset(-4.2F, 13.0F, 8.5F));
		root.addOrReplaceChild("left_front_leg", CubeListBuilder.create().texOffs(96, 33).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 11.0F, 5.0F), PartPose.offset(4.2F, 13.0F, -5.5F));
		root.addOrReplaceChild("left_hind_leg", CubeListBuilder.create().texOffs(96, 33).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 11.0F, 5.0F).texOffs(0, 53).addBox(-3.0F, -5.0F, -3.5F, 6.0F, 8.0F, 7.0F), PartPose.offset(4.2F, 13.0F, 8.5F));
		body.addOrReplaceChild("moss_back", CubeListBuilder.create().texOffs(0, 33).addBox(-7.5F, -1.0F, -6.0F, 15.0F, 4.0F, 16.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		head.addOrReplaceChild("moss_head", CubeListBuilder.create().texOffs(60, 53).addBox(-3.0F, -5.0F, -5.0F, 6.0F, 2.0F, 5.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		body.addOrReplaceChild("horn0", CubeListBuilder.create().texOffs(26, 53).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 0.0F, -5.0F, -0.4F, 0.0F, 0.0F));
		body.addOrReplaceChild("horn1", CubeListBuilder.create().texOffs(52, 53).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.6F, 0.0F, 0.0F));
		body.addOrReplaceChild("horn2", CubeListBuilder.create().texOffs(82, 53).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 0.0F, 5.0F, -0.8F, 0.0F, 0.0F));
		return LayerDefinition.create(mesh, 128, 128);
	}

	static LayerDefinition frostMammoth() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-9.0F, 0.0F, -11.0F, 18.0F, 17.0F, 24.0F), PartPose.offset(0.0F, -9.0F, 0.0F));
		PartDefinition shoulders = body.addOrReplaceChild("shoulders", CubeListBuilder.create().texOffs(0, 94).addBox(-6.0F, -4.0F, -6.0F, 12.0F, 5.0F, 11.0F), PartPose.offset(0.0F, 0.0F, -5.0F));
		body.addOrReplaceChild("skirt", CubeListBuilder.create().texOffs(0, 41).addBox(-9.5F, 0.0F, -11.5F, 19.0F, 4.0F, 25.0F), PartPose.offset(0.0F, 17.0F, 0.0F));
		body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(74, 94).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 10.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 3.0F, 13.0F, 0.25F, 0.0F, 0.0F));
		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 70).addBox(-6.0F, -8.0F, -9.0F, 12.0F, 14.0F, 10.0F).texOffs(94, 94).addBox(-4.0F, -11.0F, -7.0F, 8.0F, 4.0F, 7.0F), PartPose.offset(0.0F, -6.0F, -11.0F));
		PartDefinition trunk = head.addOrReplaceChild("trunk", CubeListBuilder.create().texOffs(46, 94).addBox(-2.0F, 0.0F, -3.0F, 4.0F, 10.0F, 4.0F), PartPose.offsetAndRotation(0.0F, 3.0F, -8.0F, -0.12F, 0.0F, 0.0F));
		trunk.addOrReplaceChild("trunk_tip", CubeListBuilder.create().texOffs(82, 94).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 9.0F, 3.0F), PartPose.offsetAndRotation(0.0F, 9.5F, -1.0F, 0.3F, 0.0F, 0.0F));
		PartDefinition right_tusk = head.addOrReplaceChild("right_tusk", CubeListBuilder.create().texOffs(0, 110).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 8.0F, 2.0F), PartPose.offsetAndRotation(-4.0F, 4.0F, -8.0F, -0.55F, 0.0F, 0.25F));
		PartDefinition right_tusk_bend = right_tusk.addOrReplaceChild("right_tusk_bend", CubeListBuilder.create().texOffs(18, 110).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 7.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 7.5F, 0.0F, -0.75F, 0.0F, -0.2F));
		right_tusk_bend.addOrReplaceChild("right_tusk_tip", CubeListBuilder.create().texOffs(54, 110).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 5.0F, 1.0F), PartPose.offsetAndRotation(0.0F, 6.5F, 0.0F, -0.65F, 0.0F, -0.3F));
		PartDefinition left_tusk = head.addOrReplaceChild("left_tusk", CubeListBuilder.create().texOffs(0, 110).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 8.0F, 2.0F), PartPose.offsetAndRotation(4.0F, 4.0F, -8.0F, -0.55F, 0.0F, -0.25F));
		PartDefinition left_tusk_bend = left_tusk.addOrReplaceChild("left_tusk_bend", CubeListBuilder.create().texOffs(18, 110).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 7.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 7.5F, 0.0F, -0.75F, 0.0F, 0.2F));
		left_tusk_bend.addOrReplaceChild("left_tusk_tip", CubeListBuilder.create().texOffs(54, 110).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 5.0F, 1.0F), PartPose.offsetAndRotation(0.0F, 6.5F, 0.0F, -0.65F, 0.0F, 0.3F));
		head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(8, 110).addBox(-0.5F, -5.0F, -2.0F, 1.0F, 5.0F, 4.0F), PartPose.offsetAndRotation(-6.6F, -1.0F, -2.0F, 0.0F, 0.0F, 0.2F));
		head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(8, 110).addBox(-0.5F, -5.0F, -2.0F, 1.0F, 5.0F, 4.0F), PartPose.offsetAndRotation(6.6F, -1.0F, -2.0F, 0.0F, 0.0F, -0.2F));
		root.addOrReplaceChild("right_front_leg", CubeListBuilder.create().texOffs(44, 70).addBox(-3.5F, 0.0F, -3.5F, 7.0F, 16.0F, 7.0F), PartPose.offset(-5.0F, 8.0F, -6.5F));
		root.addOrReplaceChild("right_hind_leg", CubeListBuilder.create().texOffs(44, 70).addBox(-3.5F, 0.0F, -3.5F, 7.0F, 16.0F, 7.0F).texOffs(72, 70).addBox(-4.0F, -5.0F, -4.5F, 8.0F, 8.0F, 9.0F), PartPose.offset(-5.0F, 8.0F, 8.5F));
		root.addOrReplaceChild("left_front_leg", CubeListBuilder.create().texOffs(44, 70).addBox(-3.5F, 0.0F, -3.5F, 7.0F, 16.0F, 7.0F), PartPose.offset(5.0F, 8.0F, -6.5F));
		root.addOrReplaceChild("left_hind_leg", CubeListBuilder.create().texOffs(44, 70).addBox(-3.5F, 0.0F, -3.5F, 7.0F, 16.0F, 7.0F).texOffs(72, 70).addBox(-4.0F, -5.0F, -4.5F, 8.0F, 8.0F, 9.0F), PartPose.offset(5.0F, 8.0F, 8.5F));
		shoulders.addOrReplaceChild("ice0", CubeListBuilder.create().texOffs(62, 94).addBox(-1.5F, -9.0F, -1.5F, 3.0F, 9.0F, 3.0F), PartPose.offsetAndRotation(0.0F, -3.5F, -2.0F, -0.3F, 0.0F, 0.0F));
		shoulders.addOrReplaceChild("ice1", CubeListBuilder.create().texOffs(26, 110).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F), PartPose.offsetAndRotation(-4.0F, -3.5F, 1.0F, -0.4F, 0.0F, -0.45F));
		shoulders.addOrReplaceChild("ice2", CubeListBuilder.create().texOffs(26, 110).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F), PartPose.offsetAndRotation(4.0F, -3.5F, 1.0F, -0.4F, 0.0F, 0.45F));
		body.addOrReplaceChild("ice3", CubeListBuilder.create().texOffs(34, 110).addBox(-1.5F, -6.0F, -1.5F, 3.0F, 6.0F, 3.0F), PartPose.offsetAndRotation(0.0F, 0.5F, 4.0F, -0.6F, 0.0F, 0.0F));
		body.addOrReplaceChild("ice4", CubeListBuilder.create().texOffs(46, 110).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F), PartPose.offsetAndRotation(-5.0F, 0.5F, 7.0F, -0.7F, 0.0F, -0.4F));
		body.addOrReplaceChild("ice5", CubeListBuilder.create().texOffs(46, 110).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F), PartPose.offsetAndRotation(5.0F, 0.5F, 7.0F, -0.7F, 0.0F, 0.4F));
		head.addOrReplaceChild("ice6", CubeListBuilder.create().texOffs(46, 110).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F), PartPose.offsetAndRotation(0.0F, -10.5F, -4.0F, -0.25F, 0.0F, 0.0F));
		return LayerDefinition.create(mesh, 128, 256);
	}

	static LayerDefinition backpack() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("pack", CubeListBuilder.create().texOffs(12, 0).addBox(-4.0F, 1.0F, 2.1F, 8.0F, 10.0F, 4.0F).texOffs(0, 15).addBox(-3.0F, 6.0F, 6.1F, 6.0F, 4.0F, 1.0F).texOffs(36, 0).addBox(-5.0F, -1.5F, 2.6F, 10.0F, 3.0F, 3.0F).texOffs(0, 0).addBox(-3.5F, -0.1F, -2.6F, 1.0F, 10.0F, 5.0F).texOffs(0, 0).addBox(2.5F, -0.1F, -2.6F, 1.0F, 10.0F, 5.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
		return LayerDefinition.create(mesh, 64, 32);
	}
}
