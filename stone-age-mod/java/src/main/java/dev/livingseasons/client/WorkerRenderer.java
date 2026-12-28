package dev.livingseasons.client;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.worker.Job;
import dev.livingseasons.worker.Worker;
import dev.livingseasons.worker.Workers;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer;
import net.minecraft.client.renderer.entity.state.HoldingEntityRenderState;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;

/** The shape of a villager in the clothes of its job, with its tool in its hands. */
public class WorkerRenderer extends MobRenderer<Worker, WorkerRenderer.State, VillagerModel> {
	public static class State extends VillagerRenderState {
		Job job = Job.FARMER;
	}

	static void register() {
		EntityRendererRegistry.register(Workers.WORKER, WorkerRenderer::new);
	}

	private WorkerRenderer(EntityRendererProvider.Context context) {
		super(context, new VillagerModel(context.bakeLayer(ModelLayers.VILLAGER)), 0.5F);
		addLayer((net.minecraft.client.renderer.entity.layers.RenderLayer) new CrossedArmsItemLayer(this));
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Worker w, State s, float partial) {
		super.extractRenderState(w, s, partial);
		HoldingEntityRenderState.extractHoldingEntityRenderState(w, s, itemModelResolver);
		s.job = w.job();
	}

	@Override
	public Identifier getTextureLocation(State s) {
		return LivingSeasons.id("textures/entity/worker/" + s.job.name + ".png");
	}
}
