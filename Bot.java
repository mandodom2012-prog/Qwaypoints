package pl.basefinder;

import net.minecraft.block.BlockState;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.function.Predicate;

/** Glowna maszyna stanow: spawn -> portal -> nether -> RTP -> portal -> overworld -> kopanie -> /spawn -> od nowa. */
public final class Bot {
    public enum State {
        IDLE, SPAWN_PORTAL, NETHER_BUTTON, NETHER_RTP_WAIT, NETHER_PORTAL, OW_ARRIVE, DIG, SPAWN_CMD, FOUND
    }

    public static State state = State.IDLE;
    public static boolean running = false;
    public static String status = "";
    public static String foundText = "";
    public static String lastEvent = "";

    private static RegistryKey<World> lastDim;
    private static int timer, ticks, scanTick, soundTicks, attempts, wanderTicks;
    private static BlockPos spawnPos;       // gdzie jestesmy po /spawn (strefa ignorowana przez skaner)
    private static BlockPos buttonPos, portalPos;
    private static Vec3d rtpFrom;
    private static float wanderYaw;
    private static boolean searchEnabled;   // szukanie baz wlaczone dopiero po przejsciu portalu z nethera

    private Bot() {}

    public static void toggle() { if (running) stop("Zatrzymano recznie"); else start(); }

    public static void start() {
        ClientPlayerEntity p = Util.mc.player;
        if (p == null) return;
        running = true;
        foundText = "";
        searchEnabled = false;
        spawnPos = p.getBlockPos();
        lastDim = p.getWorld().getRegistryKey();
        Digger.reset();
        if (lastDim == World.NETHER) enter(State.NETHER_BUTTON, 60);
        else enter(State.SPAWN_PORTAL, 20);
        lastEvent = "Start";
    }

    public static void stop(String why) {
        running = false;
        state = State.IDLE;
        Nav.clear();
        Util.releaseAll();
        Look.active = false;
        lastEvent = why;
    }

    private static void enter(State s, int wait) {
        state = s; timer = wait; ticks = 0; attempts = 0; wanderTicks = 0;
        buttonPos = null; portalPos = null;
        Nav.clear();
    }

    // ================= tick =================
    public static void tick() {
        ClientPlayerEntity p = Util.mc.player;
        ClientWorld w = Util.mc.world;
        if (p == null || w == null) { if (running) stop("Rozlaczono"); return; }

        if (state == State.FOUND) { foundAlert(p); return; }
        if (!running) { return; }

        if (p.isDead()) { p.requestRespawn(); stop("Gracz zginal - bot zatrzymany"); return; }
        if (Config.logoutOnPlayer && playerNearby(p, w)) return;

        RegistryKey<World> dim = w.getRegistryKey();
        if (dim != lastDim) { onDimension(dim); lastDim = dim; }

        status = state.name();
        ticks++;

        // skaner skrzynek (tylko overworld)
        if (++scanTick >= 10) {
            scanTick = 0;
            Scan.run();
            if (searchEnabled && dim == World.OVERWORLD && (state == State.OW_ARRIVE || state == State.DIG)) {
                Scan.Cluster base = Scan.findBase(spawnPos);
                if (base != null) { found(base); return; }
            }
        }

        switch (state) {
            case SPAWN_PORTAL -> goToPortal(true);
            case NETHER_BUTTON -> netherButton(p, w);
            case NETHER_RTP_WAIT -> netherRtpWait(p);
            case NETHER_PORTAL -> goToPortal(false);
            case OW_ARRIVE -> { Util.releaseAll(); if (--timer <= 0) { Digger.reset(); enter(State.DIG, 0); } }
            case DIG -> {
                if (p.getBlockY() <= Config.minY) { spawnCommand(p); return; }
                Digger.tick();
            }
            case SPAWN_CMD -> spawnWait(p);
            default -> {}
        }
        Look.tick();
    }

    private static void onDimension(RegistryKey<World> dim) {
        if (dim == World.NETHER && state == State.SPAWN_PORTAL) enter(State.NETHER_BUTTON, 60);
        else if (dim == World.OVERWORLD && (state == State.NETHER_PORTAL || state == State.NETHER_BUTTON || state == State.NETHER_RTP_WAIT)) {
            spawnPos = Util.mc.player.getBlockPos();
            searchEnabled = true;            // dopiero teraz (po portalu z nethera) szukamy baz
            enter(State.OW_ARRIVE, 40);
        }
    }

    // ================= /spawn: stoimy 6 s bez ruchu =================
    private static void spawnCommand(ClientPlayerEntity p) {
        Util.releaseAll();
        Nav.clear();
        searchEnabled = false;         // na spawnie nie szukamy skrzynek
        Look.active = false;           // zadnego ruchu, nawet kamera
        p.networkHandler.sendChatCommand("spawn");
        enter(State.SPAWN_CMD, Config.spawnStandTicks + (Config.humanize ? Util.rng.nextInt(25) : 0));
        lastEvent = "Nic nie znaleziono - /spawn";
    }

    private static void spawnWait(ClientPlayerEntity p) {
        Util.releaseAll();             // zero ruchu przez caly czas odliczania
        Look.active = false;
        if (--timer <= 0) {
            spawnPos = p.getBlockPos();
            Scan.storages.clear();
            enter(State.SPAWN_PORTAL, 30);
        }
    }

    // ================= portal =================
    private static void goToPortal(boolean fromSpawn) {
        ClientPlayerEntity p = Util.mc.player;
        if (timer > 0) { timer--; Util.releaseAll(); return; }

        if (portalPos == null || ticks % 40 == 0) {
            BlockPos f = findNearest(s -> s.isOf(net.minecraft.block.Blocks.NETHER_PORTAL), 64, 24);
            if (f != null) { portalPos = f; wanderTicks = 0; }
        }
        if (portalPos != null) {
            Nav.setGoal(portalPos, 0);
            Nav.R r = Nav.tick();
            if (r == Nav.R.ARRIVED) { Util.releaseAll(); Look.active = false; } // stoimy w portalu az nas przeniesie
            else if (r == Nav.R.FAILED) { portalPos = null; }
        } else {
            exploreOrGiveUp(p);
        }
        if (ticks > 2400) spawnCommand(p);
    }

    private static void exploreOrGiveUp(ClientPlayerEntity p) {
        if (wanderTicks-- <= 0) { wanderYaw = Util.rng.nextFloat() * 360f - 180f; wanderTicks = 80 + Util.rng.nextInt(80); }
        Nav.wander(wanderYaw);
    }

    // ================= nether: przycisk RTP =================
    private static void netherButton(ClientPlayerEntity p, ClientWorld w) {
        if (timer > 0) { timer--; Util.releaseAll(); return; }
        if (buttonPos == null || ticks % 60 == 0) {
            BlockPos b = findNearest(s -> s.isIn(BlockTags.BUTTONS), 40, 12);
            if (b != null) buttonPos = b;
        }
        if (buttonPos == null) {
            if (ticks > 600) { spawnCommand(p); return; }
            exploreOrGiveUp(p);
            return;
        }
        Nav.setGoal(buttonPos, 2.6);
        Nav.R r = Nav.tick();
        if (r == Nav.R.FAILED) { buttonPos = null; return; }
        if (r != Nav.R.ARRIVED) return;

        Look.aim(Vec3d.ofCenter(buttonPos));
        HitResult hr = Util.mc.crosshairTarget;
        if (hr instanceof BlockHitResult b && b.getBlockPos().equals(buttonPos) && Look.aligned(Config.humanize ? 5f : 90f)) {
            if (Config.humanize && Util.rng.nextInt(6) == 0) return; // chwila "namyslu"
            Util.mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, b);
            p.swingHand(Hand.MAIN_HAND);
            rtpFrom = p.getPos();
            enter(State.NETHER_RTP_WAIT, 0);
        }
    }

    private static void netherRtpWait(ClientPlayerEntity p) {
        Util.releaseAll();
        Look.active = false;
        if (rtpFrom != null && Math.hypot(p.getX() - rtpFrom.x, p.getZ() - rtpFrom.z) > 100) {
            enter(State.NETHER_PORTAL, 60);   // dajemy chunkom sie zaladowac
        } else if (ticks > 240) {
            enter(State.NETHER_BUTTON, 10);   // nie zadzialalo - klikamy jeszcze raz
        }
    }

    // ================= alerty =================
    private static void found(Scan.Cluster c) {
        Util.releaseAll(); Nav.clear(); Look.active = false;
        running = false;
        state = State.FOUND;
        soundTicks = 0;
        foundText = "ZNALEZIONO BAZE! " + c.blocks.size() + " kontenerow  X:" + c.center.getX() + " Y:" + c.center.getY() + " Z:" + c.center.getZ();
        lastEvent = foundText;
        Util.mc.player.sendMessage(Text.literal("§c[BaseFinder] §f" + foundText), false);
    }

    private static void foundAlert(ClientPlayerEntity p) {
        Util.releaseAll();
        Look.active = false;
        if (Config.sound && soundTicks < 200) {
            if (soundTicks % 10 == 0)
                p.playSound(soundTicks % 20 == 0 ? SoundEvents.ENTITY_PLAYER_LEVELUP : SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
            soundTicks++;
            return;
        }
        // dzwiek odegrany -> bot jest wylaczony i stoi w miejscu, dopoki go znowu nie wlaczysz
        state = State.IDLE;
        running = false;
    }

    public static void dismissFound() { if (state == State.FOUND) { state = State.IDLE; foundText = ""; } }

    // ================= gracz w poblizu -> logout =================
    private static boolean playerNearby(ClientPlayerEntity me, ClientWorld w) {
        for (PlayerEntity o : w.getPlayers()) {
            if (o == me || o.isSpectator()) continue;
            if (me.distanceTo(o) <= Config.playerRadius) {
                String msg = "Gracz " + o.getName().getString() + " w promieniu " + Config.playerRadius + " - logout";
                lastEvent = msg;
                stop(msg);
                Util.mc.getNetworkHandler().getConnection().disconnect(Text.literal("[BaseFinder] " + msg));
                return true;
            }
        }
        return false;
    }

    // ================= szukanie bloku =================
    private static BlockPos findNearest(Predicate<BlockState> test, int rh, int rv) {
        ClientWorld w = Util.mc.world;
        BlockPos c = Util.mc.player.getBlockPos();
        BlockPos best = null; double bd = Double.MAX_VALUE;
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int x = -rh; x <= rh; x++) for (int z = -rh; z <= rh; z++) {
            if (!Util.loaded(w, m.set(c.getX() + x, c.getY(), c.getZ() + z))) { z += 15; continue; }
            for (int y = -rv; y <= rv; y++) {
                m.set(c.getX() + x, c.getY() + y, c.getZ() + z);
                if (!test.test(w.getBlockState(m))) continue;
                double d = m.getSquaredDistance(c);
                if (d < bd) { bd = d; best = m.toImmutable(); }
            }
        }
        // portal: bierzemy dolny blok kolumny
        if (best != null) {
            while (w.getBlockState(best.down()).isOf(net.minecraft.block.Blocks.NETHER_PORTAL)) best = best.down();
        }
        return best;
    }
}
