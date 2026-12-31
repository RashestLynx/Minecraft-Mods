package dev.livingseasons.arms;

import dev.livingseasons.beast.Mammoth;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.gun.Guns;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** What the turret knows: its rounds, whose it is, and where it looks. */
public class TurretEntity extends BlockEntity {
	/** How high the barrel is above the ground it stands on. */
	public static final double HIGH = 0.76;
	private int rounds, wait;
	private UUID owner;
	private LivingEntity target;
	/** Where it looks, a tick ago, and where it wants to look. */
	public float yaw, yawO, pitch, pitchO;
	private float goalYaw, goalPitch, toldYaw, toldPitch;

	public TurretEntity(BlockPos pos, BlockState s) {
		super(Arms.TURRET, pos, s);
	}

	private Turret.Kind kind() {
		return ((Turret) getBlockState().getBlock()).kind;
	}

	/** The part that turns, as a thing that can be drawn. */
	public ItemStack head() {
		ItemStack s = new ItemStack(Items.STICK);
		s.set(DataComponents.ITEM_MODEL, LivingSeasons.id(getBlockState().is(Arms.SNIPER_TURRET) ? "sniper_turret_head" : "machine_gun_turret_head"));
		return s;
	}

	public int rounds() {
		return rounds;
	}

	void add(int n) {
		rounds += n;
		setChanged();
	}

	void placed(LivingEntity who) {
		owner = who.getUUID();
		yaw = yawO = goalYaw = who.getYRot();
		tell();
	}

	/** All its rounds, in stacks. */
	List<ItemStack> empty() {
		List<ItemStack> out = new ArrayList<>();
		for (; rounds > 0; rounds -= 64) out.add(new ItemStack(Guns.ITEMS.get(kind().ammo()), Math.min(64, rounds)));
		rounds = 0;
		setChanged();
		return out;
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState s) {
		super.preRemoveSideEffects(pos, s);
		if (level != null) for (ItemStack out : empty()) Block.popResource(level, pos, out);
	}

	private Vec3 eye() {
		return Vec3.atBottomCenterOf(worldPosition).add(0, HIGH, 0);
	}

	private static Vec3 middle(LivingEntity e) {
		return e.position().add(0, e.getBbHeight() * 0.6, 0);
	}

	/** Monsters, and those that are peaceful only while they are angry. Never players, animals, villagers or what somebody has tamed. */
	static boolean hunts(LivingEntity e) {
		if (e instanceof OwnableEntity o && o.getOwnerReference() != null) return false;
		if (e instanceof Mammoth m && !(m.getTarget() instanceof Player)) return false;
		return e instanceof Enemy && e.isAlive() && !e.isInvulnerable() && !(e instanceof NeutralMob n && !n.isAngry() && !(e instanceof Mob m && m.getTarget() instanceof Player));
	}

	private boolean sees(ServerLevel level, LivingEntity e) {
		Vec3 to = middle(e), from = eye();
		if (to.distanceToSqr(from) > kind().range() * kind().range()) return false;
		// Its own legs are not in the way.
		from = from.add(to.subtract(from).normalize().scale(0.8));
		return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS;
	}

	public static void tick(Level world, BlockPos pos, BlockState s, TurretEntity t) {
		t.yawO = t.yaw;
		t.pitchO = t.pitch;
		Turret.Kind k = t.kind();
		t.yaw += Mth.clamp(Mth.wrapDegrees(t.goalYaw - t.yaw), -k.turns(), k.turns());
		t.pitch += Mth.clamp(t.goalPitch - t.pitch, -k.turns(), k.turns());
		if (!(world instanceof ServerLevel level)) return;
		if (t.wait > 0) t.wait--;
		if (t.target != null && (!hunts(t.target) || t.target.level() != level || !t.sees(level, t.target))) t.target = null;
		if (t.target == null) {
			if (t.rounds == 0 || (level.getGameTime() + pos.asLong()) % 8 != 0) return;
			t.target = level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(k.range()), TurretEntity::hunts).stream().sorted(Comparator.comparingDouble(e -> e.distanceToSqr(t.eye()))).filter(e -> t.sees(level, e)).findFirst().orElse(null);
			if (t.target == null) return;
		}
		Vec3 v = middle(t.target).subtract(t.eye());
		t.goalYaw = (float) (Mth.atan2(v.z, v.x) * Mth.RAD_TO_DEG) - 90;
		t.goalPitch = (float) (-Mth.atan2(v.y, v.horizontalDistance()) * Mth.RAD_TO_DEG);
		if (Math.abs(Mth.wrapDegrees(t.goalYaw - t.toldYaw)) > 2 || Math.abs(t.goalPitch - t.toldPitch) > 2) t.tell();
		if (t.wait == 0 && t.rounds > 0 && Math.abs(Mth.wrapDegrees(t.goalYaw - t.yaw)) < 6 && Math.abs(t.goalPitch - t.pitch) < 6) t.shoot(level, v.normalize());
	}

	private void shoot(ServerLevel level, Vec3 way) {
		Turret.Kind k = kind();
		wait = k.every();
		rounds--;
		setChanged();
		Vec3 end = eye().add(way.scale(1.3));
		level.playSound(null, end.x, end.y, end.z, Guns.SOUNDS.get(k.sound()), SoundSource.BLOCKS, 2, k.pitch() * (0.97F + level.random.nextFloat() * 0.06F));
		level.sendParticles(ParticleTypes.FLAME, end.x, end.y, end.z, 3, 0.03, 0.03, 0.03, 0.01);
		level.sendParticles(ParticleTypes.SMOKE, end.x, end.y, end.z, 2, 0.04, 0.04, 0.04, 0.01);
		if (level.random.nextFloat() >= k.hits()) return;
		target.invulnerableTime = 0;
		// So that it leaves behind what it would for a player.
		if (owner != null) target.setLastHurtByPlayer(owner, 100);
		target.hurtServer(level, new DamageSource(level.registryAccess().getOrThrow(Guns.BULLET)), Gear.bullet(target, k.damage()));
	}

	private void tell() {
		toldYaw = goalYaw;
		toldPitch = goalPitch;
		setChanged();
		if (level instanceof ServerLevel l) l.getChunkSource().blockChanged(worldPosition);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider r) {
		return saveCustomOnly(r);
	}

	@Override
	protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		out.putInt("rounds", rounds);
		out.putFloat("yaw", goalYaw);
		out.putFloat("pitch", goalPitch);
		out.storeNullable("owner", UUIDUtil.CODEC, owner);
	}

	@Override
	protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		rounds = Math.clamp(in.getIntOr("rounds", 0), 0, Turret.HOLDS);
		goalYaw = in.getFloatOr("yaw", 0);
		goalPitch = in.getFloatOr("pitch", 0);
		owner = in.read("owner", UUIDUtil.CODEC).orElse(null);
	}
}
