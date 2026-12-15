package dev.sprintbridge.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.world.World;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import org.lwjgl.input.Mouse;

/**
 * Legit telly from BSLegitTelly (NeverBeBanned): sneak at an edge, hold RMB
 * for the green prompt, release sneak to start. Setup backs and jumps, then a
 * 21-phase rotation/input curve carries the bridge while blocks are placed
 * under the player with real (quantized) camera aim and plain Use input.
 */
public final class BsTelly {
    private static final float[] YAW = {
            91.68f, 98.88f, 78.94f, 37.45f, 1.61f, -21.69f, -33.98f,
            -35.80f, -34.64f, -33.85f, -33.06f, -31.55f, -29.26f, -26.65f,
            -24.19f, -21.07f, -18.84f, -17.06f, -8.87f, 2.61f, 41.94f
    };
    private static final float[] PITCH = {
            64.31f, 59.95f, 60.57f, 61.46f, 60.64f, 58.89f, 56.91f,
            56.63f, 58.65f, 61.63f, 64.20f, 66.74f, 68.69f, 70.64f,
            73.01f, 75.37f, 77.46f, 78.56f, 78.90f, 77.22f, 72.25f
    };
    private static final float[] FORWARD = {
            1.0f, 1.0f, 0.0f, 0.0f, -1.0f, -1.0f, -1.0f,
            -1.0f, -1.0f, -1.0f, -1.0f, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
    };
    private static final float[] STRAFE = {
            -1.0f, -1.0f, -1.0f, -1.0f, 0.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f, 0.0f, 0.0f, -1.0f, -1.0f, -1.0f, -1.0f,
            0, 0, 0, 0, 0
    };

    private static final double SENSITIVITY_QUANTUM = 0.03404715;
    private static final int[] YAW_NUDGE_PATTERN = {0, 1, -1, 2, -2};
    private static final float ACTIVATION_PITCH = 75.0f;
    private static final int[] ALLOWED_PLACE_FACES = {2, 3, 4, 5, 1};
    private static final double[] FACE_HIT_OFFSETS = {0.5, 0.25, 0.75, 0.15, 0.85};
    private static final String[] UNPLACEABLE_EXACT = {
            "snow_layer", "web", "sapling", "daylight_detector", "beacon", "banner",
            "end_portal_frame", "end_portal", "lever", "stone_button", "wooden_button",
            "skull", "cactus", "double_plant", "waterlily", "carpet", "tripwire_hook",
            "tallgrass", "yellow_flower", "red_flower", "flower_pot", "sign", "ladder",
            "torch", "redstone_torch", "unlit_redstone_torch", "gravel", "clay", "sand",
            "soul_sand", "chest", "trapped_chest", "ender_chest", "furnace", "lit_furnace",
            "jukebox", "enchanting_table", "dropper", "dispenser", "hopper", "anvil",
            "noteblock", "crafting_table", "mob_spawner", "brewing_stand", "bed"
    };
    private static final String[] UNPLACEABLE_CONTAINS = {
            "stairs", "slab", "fence", "pane", "rail", "door",
            "torch", "pumpkin", "flower", "sapling", "banner", "button",
            "skull", "web", "carpet", "cactus", "sign", "mushroom"
    };

    private static boolean running;
    private static Object playerRef, worldRef;
    private static long lastTickAt;

    private static long activatePromptAt, promptBrokeAt;
    private static boolean activationMovementHeld;
    private static boolean holdWasDown, holdRun;
    private static long lastKeyHintAt;
    private static String lastPrompt = "";

    private static int setupTick;
    private static int setupJumpTick = 2;
    private static int cyclePhase = 19;
    private static float baseYaw;
    private static int travelX, travelZ;
    private static double antiSwayLane;
    private static float antiSwayYawOffset;
    private static boolean antiSwayTapUsed;
    private static int bridgeLaneBlock, bridgeStartProgress;
    private static int[] latestStraightPlacedPos;
    private static boolean firstTellyPlacementPending;
    private static boolean adaptiveAimValid;
    private static float adaptiveAimYaw, adaptiveAimPitch;
    private static long adaptiveAimUpdatedAt;

    private static boolean rotationActive;
    private static long rotationStartedAt;
    private static long rotationDuration = 50L;
    private static float rotationStartYaw, rotationStartPitch, rotationTargetYaw, rotationTargetPitch;
    private static float scriptedRotationYaw, scriptedRotationPitch;
    private static int rotationStepCounter;

    private static float lastForward, lastStrafe;
    private static boolean keyForward, keyBack, keyLeft, keyRight, keyJump, keySprint;
    private static boolean useWindow;
    private static boolean[] initialHold = new boolean[7];

    private static int currentClientTick;
    private static boolean placedThisTick;
    private static int lastSuccessfulPlaceTick = Integer.MIN_VALUE;
    private static int placedCount;
    private static long lastFailLogAt;
    private static String lastFailReason = "";
    private static int[] lastPlacedPos, lastSupportPos;
    private static int lastSupportFace = -1;
    private static Map<String, Integer> rejectedTargets = new HashMap<>();
    private static Candidate cachedCandidate;
    private static int cachedCandidateTick = Integer.MIN_VALUE;
    private static float cachedCandidateYaw = Float.NaN, cachedCandidatePitch = Float.NaN;

    private static final class Candidate {
        float pitch;
        int[] support;
        int face;
        Vec3 hitVec;
        int[] target;
    }

    private BsTelly() {}

    public static boolean running() { return running; }

    static boolean controllingLook() { return running; }

    static boolean controlsMovement() { return running || activationMovementHeld; }

    /** Movement bindings while this controller owns them; null lets normal routing decide. */
    static Boolean desiredKey(Minecraft mc, KeyBinding key, boolean physical) {
        if (mc == null || mc.gameSettings == null) return null;
        net.minecraft.client.settings.GameSettings g = mc.gameSettings;
        if (key == g.keyBindUseItem || key == g.keyBindAttack) return null;
        if (running) {
            if (key == g.keyBindForward) return keyForward;
            if (key == g.keyBindBack) return keyBack;
            if (key == g.keyBindLeft) return keyLeft;
            if (key == g.keyBindRight) return keyRight;
            if (key == g.keyBindJump) return keyJump;
            if (key == g.keyBindSprint) return keySprint;
            if (key == g.keyBindSneak) return false;
            return null;
        }
        if (activationMovementHeld) {
            if (key == g.keyBindBack || key == g.keyBindRight) return true;
            if (key == g.keyBindSneak) return false;
        }
        return null;
    }

    private static long now() { return System.currentTimeMillis(); }

    private static int floor(double v) { int i = (int) v; return v < i ? i - 1 : i; }

    private static float wrap(float a) {
        a = a % 360f;
        if (a >= 180f) a -= 360f;
        if (a < -180f) a += 360f;
        return a;
    }

    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : v > hi ? hi : v; }

    private static double clamp(double v, double lo, double hi) { return v < lo ? lo : v > hi ? hi : v; }

    // ---------- tick entry points ----------

    public static void tick(Minecraft mc) {
        if (!SprintBridge.normalTelly()) {
            if (running) stop();
            clearPrompt();
            return;
        }
        if (mc.thePlayer == null || mc.theWorld == null) {
            if (running) stop();
            clearPrompt();
            return;
        }
        if (running && (playerRef != mc.thePlayer || worldRef != mc.theWorld)) stop("world/player changed");
        if (!mc.thePlayer.isEntityAlive()) {
            if (running) stop();
            clearPrompt();
            return;
        }
        long t = now();
        if (!running) {
            tickActivation(mc);
            return;
        }
        // Freeze guard: the game stopped ticking us for more than 300 ms.
        if (mc.currentScreen != null) { stop("screen opened"); return; }
        if (holdRun && !SprintBridge.holdKeyDown()) { stop("hold released"); return; }
        if (lastTickAt != 0L && t - lastTickAt > 300L) { stop("tick freeze"); return; }
        lastTickAt = t;
        EntityPlayerSP p = mc.thePlayer;

        if (p.fallDistance > 7.0f) { stop("fallDistance"); return; }
        handleAutoSwap(mc, p);
        if (!isUsableBlockStack(p.getHeldItem()) || p.isUsingItem()) { stop("no usable block"); return; }
        if (manualMovementHeld(mc)) { stop("manual movement"); return; }

        syncPlacementTick(p);
        suppressSneak(mc);
        if (firstTellyPlacementPending) updateAdaptivePlacementAim(p);
        applySmoothedRotation(t, p);

        if (setupTick >= 0) {
            if (setupTick < 12) {
                boolean setupJump = setupTick >= setupJumpTick;
                applyMovement(p, -1.0f, -1.0f, setupJump, false);
                useWindow = true;
                if (setupTick == 11) setRotationTarget(p, baseYaw + YAW[19], PITCH[19], 50L, t);
                else setRotationTarget(p, baseYaw, 74.52f, 50L, t);
                attemptPlacement(mc, p);
                setupTick++;
                return;
            }
            setupTick = -1;
            captureInitialHolds(mc);
            cyclePhase = 19;
            firstTellyPlacementPending = true;
            adaptiveAimValid = false;
            clearCachedCandidate();
            updateAdaptivePlacementAim(p);
        }

        int phase = cyclePhase;
        float strafe = STRAFE[phase];
        boolean sprinting = phase == 0 || phase == 1;
        boolean jumping = phase >= 1 && phase <= 19;
        applyMovement(p, FORWARD[phase], strafe, jumping, sprinting);
        useWindow = true;
        int nextPhase = (phase + 1) % YAW.length;
        setRotationTarget(p, baseYaw + YAW[nextPhase], PITCH[nextPhase], 50L, now());
        // Placement runs after the next target is captured so the aim override
        // is not overwritten before this tick's Use input is processed.
        attemptPlacement(mc, p);
        cyclePhase = nextPhase;
    }

    /** Per-frame camera/placement interpolation, same place bridge look is applied. */
    public static void frame(Minecraft mc, float partialTicks) {
        if (!running || mc.thePlayer == null) return;
        applySmoothedRotation(now(), mc.thePlayer);
    }

    // ---------- activation ----------

    private static void tickActivation(Minecraft mc) {
        if (mc.currentScreen != null) { clearPrompt(); return; }
        EntityPlayerSP p = mc.thePlayer;
        long t = now();
        if (p == null) { clearPrompt(); return; }
        if (SprintBridge.held()) { clearPrompt(); return; }
        boolean holdDown = SprintBridge.holdKeyDown();
        boolean holdPressed = holdDown && !holdWasDown;
        holdWasDown = holdDown;
        if (holdPressed) {
            if (isAtBridgeStart(mc, p)) {
                clearPrompt();
                beginAutomation(mc, p);
                holdRun = true;
                return;
            }
            if (t - lastKeyHintAt >= 1200L) {
                lastKeyHintAt = t;
                updatePromptText("Stand at the edge facing the gap");
                if (mc.ingameGUI != null) mc.ingameGUI.setRecordPlayingMessage("Stand at the edge facing the gap");
            }
        }
        boolean mouseDown = Mouse.isCreated() && Mouse.isButtonDown(1);
        boolean ready = activatePromptAt != 0L && t - activatePromptAt >= 1000L;
        boolean suppress = activatePromptAt != 0L && t - activatePromptAt >= 850L;
        setActivationHold(ready && mouseDown);

        boolean edge = isAtBridgeEdge(mc, p);
        if (edge && !p.isSneaking() && activatePromptAt == 0L) edgeHint();
        else if (!edge && activatePromptAt == 0L) lastHintAt = 0L;
        if (p.isSneaking() && edge) {
            if (activatePromptAt == 0L) { activatePromptAt = t; log("armed at edge"); }
            promptBrokeAt = 0L;
            if (suppress) suppressPhysicalUse(mc);
            showPrompt("Activate?", t);
            return;
        }
        if (activatePromptAt == 0L) return;
        if (!ready) { clearPrompt(); return; }
        if (promptBrokeAt == 0L) promptBrokeAt = t;
        suppressPhysicalUse(mc);
        showPrompt("Activate?", t);
        if (!p.isSneaking() && mouseDown && isUsableBlockStack(p.getHeldItem())) {
            holdRun = false;
            activatePromptAt = 0L;
            promptBrokeAt = 0L;
            setActivationHold(false);
            clearPromptText();
            beginAutomation(mc, p);
            return;
        }
        if (t - promptBrokeAt > 300L) clearPrompt();
    }

    private static long lastHintAt;
    private static long lastPromptRefreshAt;

    private static void edgeHint() {
        long t = now();
        if (t - lastHintAt < 1500L) return;
        lastHintAt = t;
        updatePromptText("Sneak to arm");
        if (Minecraft.getMinecraft().ingameGUI != null)
            Minecraft.getMinecraft().ingameGUI.setRecordPlayingMessage("Sneak to arm");
    }

    /** The action-bar line fades on its own, so re-send it while it should stay up. */
    private static void showPrompt(String text, long t) {
        if (!text.equals(lastPrompt)) updatePromptText(text);
        if (t - lastPromptRefreshAt >= 400L) {
            lastPromptRefreshAt = t;
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.ingameGUI != null) mc.ingameGUI.setRecordPlayingMessage(text);
        }
    }

    private static final org.apache.logging.log4j.Logger LOG =
            org.apache.logging.log4j.LogManager.getLogger("SpeedTelly");

    private static void log(String message) {
        LOG.info("BS telly: {}", message);
    }

    /**
     * Arm point: holding a block, standing on solid ground at the lip of a
     * drop in the direction you face, looking steeply down. The script's old
     * side-face raycast and exact diagonal yaw were stance-specific; the
     * travel axis is taken from the facing and the yaw is snapped to the
     * matching curve diagonal at start.
     */
    private static boolean isAtBridgeEdge(Minecraft mc, EntityPlayerSP p) {
        return p.rotationPitch >= ACTIVATION_PITCH && isAtBridgeStart(mc, p);
    }

    private static boolean isAtBridgeStart(Minecraft mc, EntityPlayerSP p) {
        if (!isUsableBlockStack(p.getHeldItem())) return false;
        if (!p.onGround) return false;
        int standX = floor(p.posX), standZ = floor(p.posZ);
        int floorY = floor(p.posY) - 1;
        if (isReplaceable(mc.theWorld, standX, floorY, standZ)) return false;
        int[] travel = travelFromFacing(p.rotationYaw);
        int aheadX = standX + travel[0], aheadZ = standZ + travel[1];
        if (!isReplaceable(mc.theWorld, aheadX, floorY, aheadZ)) return false;
        if (!isReplaceable(mc.theWorld, aheadX, floorY + 1, aheadZ)) return false;
        double lip;
        if (travel[0] > 0) lip = (standX + 1) - p.posX;
        else if (travel[0] < 0) lip = p.posX - standX;
        else if (travel[1] > 0) lip = (standZ + 1) - p.posZ;
        else lip = p.posZ - standZ;
        return lip <= 1.0;
    }

    private static int[] travelFromFacing(float yaw) {
        double r = Math.toRadians(yaw);
        double fx = -Math.sin(r), fz = Math.cos(r);
        if (Math.abs(fx) >= Math.abs(fz)) return new int[]{fx >= 0.0 ? 1 : -1, 0};
        return new int[]{0, fz >= 0.0 ? 1 : -1};
    }

    private static float diagonalForTravel(int tx, int tz) {
        if (tx > 0) return 135f;
        if (tx < 0) return 315f;
        if (tz > 0) return 225f;
        return 45f;
    }

    private static void setActivationHold(boolean hold) {
        // Staying sneaked at the lip already pins the player; the script's
        // back+right hold would walk away from the edge at this yaw.
        activationMovementHeld = false;
    }

    private static void suppressPhysicalUse(Minecraft mc) {
        // Vanilla has already queued the press by the time we run; clearing the
        // held state stops a held button from continuing to place.
        int code = mc.gameSettings.keyBindUseItem.getKeyCode();
        if (code >= 0) KeyBinding.setKeyBindState(code, false);
    }

    private static void updatePromptText(String text) {
        if (text.equals(lastPrompt)) return;
        lastPrompt = text;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.ingameGUI != null) mc.ingameGUI.setRecordPlayingMessage(text);
    }

    private static void clearPromptText() { updatePromptText(""); }

    private static void clearPrompt() {
        if (activatePromptAt == 0L && !activationMovementHeld) { clearPromptText(); return; }
        activatePromptAt = 0L;
        promptBrokeAt = 0L;
        setActivationHold(false);
        clearPromptText();
    }

    private static void beginAutomation(Minecraft mc, EntityPlayerSP p) {
        if (!isUsableBlockStack(p.getHeldItem())) return;
        int[] travel = travelFromFacing(p.rotationYaw);
        travelX = travel[0];
        travelZ = travel[1];
        baseYaw = diagonalForTravel(travelX, travelZ);
        setupJumpTick = 2;
        log("start yaw=" + p.rotationYaw + " travel=(" + travelX + "," + travelZ + ") baseYaw=" + baseYaw
                + " jumpTick=" + setupJumpTick
                + " pos=" + String.format("%.2f,%.2f,%.2f", p.posX, p.posY, p.posZ));
        antiSwayLane = travelX != 0 ? p.posZ : p.posX;
        antiSwayYawOffset = 0f;
        antiSwayTapUsed = false;
        initializeStraightBridgeLane(mc, p);
        firstTellyPlacementPending = false;
        adaptiveAimValid = false;
        adaptiveAimUpdatedAt = 0L;
        setupTick = 0;
        cyclePhase = 19;
        running = true;
        playerRef = p;
        worldRef = mc.theWorld;
        lastTickAt = now();
        useWindow = true;
        scriptedRotationYaw = p.rotationYaw;
        scriptedRotationPitch = p.rotationPitch;
        for (int i = 0; i < initialHold.length; i++) initialHold[i] = false;
        resetControllerState();
        suppressSneak(mc);
        placedCount = 0;
        // Turn to baseYaw first; setup movement begins next tick, otherwise the
        // first S+D step would use the player's old facing and step off-lane.
        keyForward = keyBack = keyJump = keySprint = false;
        keyLeft = keyRight = false;
        setRotationTarget(p, baseYaw, 74.52f, 50L, now());
    }



    private static void stop() {
        stop(null);
    }

    private static void stop(String reason) {
        if (running && reason != null) log("stop: " + reason);
        running = false;
        holdRun = false;
        setupTick = 0;
        cyclePhase = 19;
        rotationActive = false;
        activationMovementHeld = false;
        useWindow = false;
        antiSwayYawOffset = 0f;
        antiSwayTapUsed = false;
        firstTellyPlacementPending = false;
        latestStraightPlacedPos = null;
        adaptiveAimValid = false;
        adaptiveAimUpdatedAt = 0L;
        scriptedRotationYaw = 0f;
        scriptedRotationPitch = 0f;
        lastTickAt = 0L;
        keyForward = keyBack = keyLeft = keyRight = keyJump = keySprint = false;
        resetControllerState();
        Minecraft stopClient = Minecraft.getMinecraft();
        if (stopClient != null && stopClient.thePlayer != null) UseClick.release(stopClient);
        playerRef = null;
        worldRef = null;
    }

    private static void resetControllerState() {
        currentClientTick = Integer.MIN_VALUE;
        placedThisTick = false;
        lastSuccessfulPlaceTick = Integer.MIN_VALUE;
        clearCachedCandidate();
        lastPlacedPos = null;
        lastSupportPos = null;
        lastSupportFace = -1;
        rejectedTargets.clear();
    }

    private static void syncPlacementTick(EntityPlayerSP p) {
        int tick = p.ticksExisted;
        if (tick == currentClientTick) return;
        currentClientTick = tick;
        placedThisTick = false;
    }

    private static void suppressSneak(Minecraft mc) {
        int code = mc.gameSettings.keyBindSneak.getKeyCode();
        if (code >= 0 && mc.gameSettings.keyBindSneak.isKeyDown()) KeyBinding.setKeyBindState(code, false);
    }

    private static void handleAutoSwap(Minecraft mc, EntityPlayerSP p) {
        ItemStack held = p.getHeldItem();
        int heldCount = isUsableBlockStack(held) ? held.stackSize : 0;
        if (heldCount > 5) return;
        int bestSlot = -1, bestSize = heldCount;
        for (int slot = 0; slot <= 8; slot++) {
            if (slot == p.inventory.currentItem) continue;
            ItemStack stack = p.inventory.mainInventory[slot];
            if (!isUsableBlockStack(stack)) continue;
            if (stack.stackSize > bestSize) { bestSize = stack.stackSize; bestSlot = slot; }
        }
        if (bestSlot != -1) {
            p.inventory.currentItem = bestSlot;
        }
    }

    private static void captureInitialHolds(Minecraft mc) {
        initialHold[0] = MovementKeys.hardwareDown(mc.gameSettings.keyBindForward.getKeyCode());
        initialHold[1] = MovementKeys.hardwareDown(mc.gameSettings.keyBindBack.getKeyCode());
        initialHold[2] = MovementKeys.hardwareDown(mc.gameSettings.keyBindLeft.getKeyCode());
        initialHold[3] = MovementKeys.hardwareDown(mc.gameSettings.keyBindRight.getKeyCode());
        initialHold[4] = MovementKeys.hardwareDown(mc.gameSettings.keyBindJump.getKeyCode());
        initialHold[5] = MovementKeys.hardwareDown(mc.gameSettings.keyBindSneak.getKeyCode());
        initialHold[6] = MovementKeys.hardwareDown(mc.gameSettings.keyBindSprint.getKeyCode());
    }

    private static boolean manualMovementHeld(Minecraft mc) {
        if (setupTick >= 0) return false;
        KeyBinding[] keys = {mc.gameSettings.keyBindForward, mc.gameSettings.keyBindBack, mc.gameSettings.keyBindLeft,
                mc.gameSettings.keyBindRight, mc.gameSettings.keyBindJump, mc.gameSettings.keyBindSneak, mc.gameSettings.keyBindSprint};
        boolean[] heldNow = new boolean[keys.length];
        for (int i = 0; i < keys.length; i++) {
            int code = keys[i].getKeyCode();
            boolean hw = MovementKeys.hardwareDown(code);
            heldNow[i] = hw;
            if (!hw) initialHold[i] = false;
            if (hw && !initialHold[i] && !scriptKeyHeld(keys[i], mc)) return true;
        }
        return false;
    }

    private static boolean scriptKeyHeld(KeyBinding key, Minecraft mc) {
        if (key == mc.gameSettings.keyBindForward) return keyForward;
        if (key == mc.gameSettings.keyBindBack) return keyBack;
        if (key == mc.gameSettings.keyBindLeft) return keyLeft;
        if (key == mc.gameSettings.keyBindRight) return keyRight;
        if (key == mc.gameSettings.keyBindJump) return keyJump;
        if (key == mc.gameSettings.keyBindSprint) return keySprint;
        return key == mc.gameSettings.keyBindSneak && false;
    }

    // ---------- movement / rotation ----------

    private static void applyMovement(EntityPlayerSP p, float forward, float strafe, boolean jumping, boolean sprinting) {
        float corrected = strafe;
        if (running) corrected = applyAntiSwayCorrection(p, forward, strafe);
        else antiSwayYawOffset = 0f;
        lastForward = forward;
        lastStrafe = corrected;
        keyForward = forward > 0.03f;
        keyBack = forward < -0.03f;
        keyLeft = corrected > 0.5f;
        keyRight = corrected < -0.5f;
        keyJump = jumping;
        keySprint = sprinting;
    }

    private static float applyAntiSwayCorrection(EntityPlayerSP p, float forward, float recordedStrafe) {
        double lanePosition = travelX != 0 ? p.posZ : p.posX;
        double laneVelocity = travelX != 0 ? p.motionZ : p.motionX;
        double error = antiSwayLane - lanePosition;
        if (Math.abs(error) < 0.015 && Math.abs(laneVelocity) < 0.008) {
            antiSwayTapUsed = false;
            antiSwayYawOffset *= 0.65f;
            if (Math.abs(antiSwayYawOffset) < 0.03f) antiSwayYawOffset = 0f;
            return recordedStrafe;
        }
        double desired = clamp(error * 0.42 - laneVelocity * 0.78, -0.16, 0.16);
        double velocityCorrection = desired - laneVelocity;
        double rad = Math.toRadians(p.rotationYaw);
        double sin = Math.sin(rad), cos = Math.cos(rad);
        double derivative = travelX != 0 ? -forward * sin + recordedStrafe * cos : -forward * cos - recordedStrafe * sin;
        double desiredOffset = 0.0;
        if (Math.abs(derivative) >= 0.12) desiredOffset = Math.toDegrees(velocityCorrection * 0.55 / derivative);
        desiredOffset = clamp(desiredOffset, -2.25, 2.25);
        antiSwayYawOffset = antiSwayYawOffset * 0.60f + (float) desiredOffset * 0.40f;
        double strafeLaneAxis = travelX != 0 ? sin : cos;
        boolean tapHelps = Math.abs(strafeLaneAxis) >= 0.20 && velocityCorrection * strafeLaneAxis > 0.0;
        if (tapHelps && !antiSwayTapUsed && Math.abs(velocityCorrection) >= 0.03 && recordedStrafe < 0.5f) {
            antiSwayTapUsed = true;
            return recordedStrafe + 1.0f;
        }
        return recordedStrafe;
    }

    private static void setRotationTarget(EntityPlayerSP p, float targetYaw, float targetPitch, long duration, long t) {
        applySmoothedRotation(t, p);
        rotationStartYaw = p.rotationYaw;
        rotationStartPitch = p.rotationPitch;
        float correctedTargetYaw = targetYaw;
        boolean adaptive = running && useWindow && firstTellyPlacementPending && adaptiveAimValid
                && t - adaptiveAimUpdatedAt <= 125L;
        if (adaptive) {
            correctedTargetYaw = adaptiveAimYaw;
            targetPitch = adaptiveAimPitch;
        } else if (running) {
            correctedTargetYaw += antiSwayYawOffset;
        }
        rotationStepCounter++;
        correctedTargetYaw += (float) (SENSITIVITY_QUANTUM * YAW_NUDGE_PATTERN[rotationStepCounter % 5]);
        rotationTargetYaw = rotationStartYaw + wrap(correctedTargetYaw - rotationStartYaw);
        rotationTargetPitch = clamp(targetPitch, -90f, 90f);
        rotationStartedAt = t;
        rotationDuration = Math.max(1L, duration);
        rotationActive = true;
    }

    private static void applySmoothedRotation(long t, EntityPlayerSP p) {
        if (!rotationActive) return;
        double progress = (double) (t - rotationStartedAt) / (double) rotationDuration;
        progress = clamp(progress, 0.0, 1.0);
        float desiredYaw = rotationStartYaw + (rotationTargetYaw - rotationStartYaw) * (float) progress;
        float desiredPitch = clamp(rotationStartPitch + (rotationTargetPitch - rotationStartPitch) * (float) progress, -90f, 90f);
        // Legit.applyLook clamps one call to 90 yaw / 45 pitch; repeat for the
        // same sample so a long setup snap (up to 180) still lands this call.
        for (int i = 0; i < 4; i++) {
            if (Math.abs(wrap(desiredYaw - p.rotationYaw)) < 0.02f
                    && Math.abs(desiredPitch - p.rotationPitch) < 0.02f) break;
            Legit.applyLook(p, desiredYaw, desiredPitch);
        }
        p.prevRotationYawHead += p.rotationYaw - p.rotationYawHead;
        p.rotationYawHead = p.rotationYaw;
        scriptedRotationYaw = p.rotationYaw;
        scriptedRotationPitch = p.rotationPitch;
        if (progress >= 1.0) rotationActive = false;
    }

    // ---------- straight lane ----------

    private static void initializeStraightBridgeLane(Minecraft mc, EntityPlayerSP p) {
        int startX = floor(p.posX);
        int startY = floor(p.posY) - 1;
        int startZ = floor(p.posZ);
        bridgeLaneBlock = travelX != 0 ? startZ : startX;
        bridgeStartProgress = startX * travelX + startZ * travelZ;
        Object[] hit = rayCast(mc, p, p.rotationYaw, p.rotationPitch);
        if (hit != null) {
            int[] hp = (int[]) hit[0];
            int hitLane = travelX != 0 ? hp[2] : hp[0];
            int hitProgress = hp[0] * travelX + hp[2] * travelZ;
            if (hitLane == bridgeLaneBlock && Math.abs(hp[0] - startX) <= 2 && Math.abs(hp[2] - startZ) <= 2
                    && hitProgress < bridgeStartProgress) bridgeStartProgress = hitProgress;
        }
        latestStraightPlacedPos = new int[]{startX, startY, startZ};
    }

    private static boolean isStraightTellyTarget(int[] pos) {
        if (!running || pos == null) return true;
        int lane = travelX != 0 ? pos[2] : pos[0];
        if (lane != bridgeLaneBlock) return false;
        return pos[0] * travelX + pos[2] * travelZ >= bridgeStartProgress;
    }

    private static void updateAdaptivePlacementAim(EntityPlayerSP p) {
        if (!firstTellyPlacementPending) return;
        if (cachedCandidate != null) {
            Candidate c = cachedCandidate;
            if (isStraightTellyTarget(c.target) && c.hitVec != null) {
                setAdaptiveAimToPoint(p, c.hitVec);
                return;
            }
        }
        int[] support = latestStraightPlacedPos != null ? latestStraightPlacedPos : lastPlacedPos;
        if (support == null || !isStraightTellyTarget(support)) return;
        int face = travelX > 0 ? 5 : travelX < 0 ? 4 : travelZ > 0 ? 3 : 2;
        int[] next = offsetPos(support, face);
        if (!isStraightTellyTarget(next)) return;
        if (!isReplaceable(p.worldObj, next[0], next[1], next[2])) return;
        setAdaptiveAimToPoint(p, supportFaceHitVec(support, face, 0.5, 0.5));
    }

    private static void setAdaptiveAimToPoint(EntityPlayerSP p, Vec3 point) {
        if (point == null) return;
        double eyeX = p.posX, eyeY = p.posY + p.getEyeHeight(), eyeZ = p.posZ;
        double dx = point.xCoord - eyeX, dy = point.yCoord - eyeY, dz = point.zCoord - eyeZ;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 1.0E-5 && Math.abs(dy) < 1.0E-5) return;
        adaptiveAimYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        adaptiveAimPitch = clamp((float) (-Math.toDegrees(Math.atan2(dy, horizontal))), -89f, 89f);
        adaptiveAimUpdatedAt = now();
        adaptiveAimValid = true;
    }

    // ---------- placement ----------

    private static boolean attemptPlacement(Minecraft mc, EntityPlayerSP p) {
        if (!useWindow || placedThisTick) return false;
        if (p.isUsingItem() || !isUsableBlockStack(p.getHeldItem())) return false;
        if (!isBlockBelowPlayerReplaceable(p)) return false;
        float yaw = p.rotationYaw;
        float pitch = p.rotationPitch;
        Candidate c = resolveCandidate(mc, p, yaw, pitch);
        if (c == null) { logFail("no placement candidate yaw=" + String.format("%.1f", yaw) + " pitch=" + String.format("%.1f", pitch)); clearCachedCandidate(); return false; }
        if (Math.abs(c.pitch - p.rotationPitch) > 0.05f) {
            for (int i = 0; i < 3 && Math.abs(c.pitch - p.rotationPitch) > 0.05f; i++)
                Legit.applyLook(p, p.rotationYaw, c.pitch);
            p.prevRotationYawHead += p.rotationYaw - p.rotationYawHead;
            p.rotationYawHead = p.rotationYaw;
        }
        mc.entityRenderer.getMouseOver(1f);
        MovingObjectPosition hit = mc.objectMouseOver;
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) { logFail("mouse-over miss"); return false; }
        if (!samePos(hit.getBlockPos().getX(), hit.getBlockPos().getY(), hit.getBlockPos().getZ(), c.support)) { logFail("mouse-over support mismatch"); return false; }
        if (faceOf(hit.sideHit) != c.face) { logFail("mouse-over face mismatch"); return false; }
        if (!isReplaceable(mc.theWorld, c.target[0], c.target[1], c.target[2])) { logFail("target no longer air"); return false; }
        if (!isSupportAvailable(mc.theWorld, c.support[0], c.support[1], c.support[2])) { logFail("support gone"); return false; }
        if (intersectsPlayer(p, c.target)) { logFail("target intersects player"); return false; }
        if (!UseClick.press(mc)) { logFail("UseClick: " + UseClick.lastBlocker()); return false; }
        lastPlacedPos = new int[]{c.target[0], c.target[1], c.target[2]};
        lastSupportPos = new int[]{c.support[0], c.support[1], c.support[2]};
        lastSupportFace = c.face;
        lastSuccessfulPlaceTick = currentClientTick;
        if (placedCount < 12) log("placed " + c.target[0] + "," + c.target[1] + "," + c.target[2] + " support=" + c.support[0] + "," + c.support[1] + "," + c.support[2] + " face=" + c.face + " pitch=" + String.format("%.1f", c.pitch));
        placedCount++;
        placedThisTick = true;
        latestStraightPlacedPos = new int[]{c.target[0], c.target[1], c.target[2]};
        if (firstTellyPlacementPending && setupTick < 0) {
            firstTellyPlacementPending = false;
            adaptiveAimValid = false;
            adaptiveAimUpdatedAt = 0L;
        }
        clearCachedCandidate();
        return true;
    }

    private static Candidate resolveCandidate(Minecraft mc, EntityPlayerSP p, float yaw, float pitch) {
        if (cachedCandidateTick == currentClientTick && cachedCandidate != null
                && !Float.isNaN(cachedCandidateYaw) && Math.abs(wrap(yaw - cachedCandidateYaw)) <= 0.75f
                && Math.abs(pitch - cachedCandidatePitch) <= 0.75f) return cachedCandidate;
        Candidate c = findPlacement(mc, p, yaw, pitch);
        cachedCandidate = c;
        cachedCandidateTick = currentClientTick;
        cachedCandidateYaw = yaw;
        cachedCandidatePitch = pitch;
        return c;
    }

    private static void logFail(String reason) {
        long t = now();
        if (reason.equals(lastFailReason) && t - lastFailLogAt < 1000L) return;
        lastFailLogAt = t;
        lastFailReason = reason;
        log("placement: " + reason);
    }

    private static void clearCachedCandidate() {
        cachedCandidate = null;
        cachedCandidateTick = Integer.MIN_VALUE;
        cachedCandidateYaw = Float.NaN;
        cachedCandidatePitch = Float.NaN;
    }

    private static Candidate findPlacement(Minecraft mc, EntityPlayerSP p, float yaw, float pitch) {
        Object[] direct = rayCast(mc, p, yaw, pitch);
        if (direct != null) {
            int[] support = (int[]) direct[0];
            int face = (Integer) direct[1];
            Vec3 hv = (Vec3) direct[2];
            int[] target = offsetPos(support, face);
            Candidate c = new Candidate();
            c.pitch = clamp(pitch, -89f, 89f);
            c.support = support;
            c.face = face;
            c.hitVec = hv;
            c.target = target;
            if (isStrictOneBelow(p, target[1]) && isTargetAvailable(mc, p, target)
                    && isSupportAvailable(mc.theWorld, support[0], support[1], support[2])
                    && isWithinReach(p, support)) return c;
        }
        List<int[]> targets = buildTargets(p, yaw);
        Candidate best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (int[] target : targets) {
            if (!isTargetAvailable(mc, p, target)) continue;
            for (int face : ALLOWED_PLACE_FACES) {
                int[] support = offsetPos(target, opposite(face));
                if (!isSupportAvailable(mc.theWorld, support[0], support[1], support[2])) continue;
                if (!isWithinReach(p, support)) continue;
                for (double po : FACE_HIT_OFFSETS) {
                    for (double so : FACE_HIT_OFFSETS) {
                        Vec3 hv = supportFaceHitVec(support, face, po, so);
                        Float cp = computePitch(p, hv);
                        if (cp == null) continue;
                        Object[] traced = rayCast(mc, p, yaw, cp);
                        if (traced == null) continue;
                        int[] ts = (int[]) traced[0];
                        int tf = (Integer) traced[1];
                        if (!samePos(ts[0], ts[1], ts[2], support) || tf != face) continue;
                        double score = Math.abs(wrap(cp - pitch)) + 2.0 * (Math.abs(po - 0.5) + Math.abs(so - 0.5))
                                + (face == 1 ? 0.0 : 0.35);
                        if (score < bestScore) {
                            bestScore = score;
                            Candidate c = new Candidate();
                            c.pitch = cp;
                            c.support = support;
                            c.face = face;
                            c.hitVec = hv;
                            c.target = target;
                            best = c;
                        }
                    }
                }
            }
        }
        return best;
    }

    private static List<int[]> buildTargets(EntityPlayerSP p, float yaw) {
        List<int[]> targets = new ArrayList<>();
        int currentY = currentBelowTargetY(p);
        int strictY = strictBelowTargetY(p);
        int previousY = floor(p.prevPosY) - 1;
        int[] feet = {floor(p.posX), currentY, floor(p.posZ)};
        addTarget(p, targets, feet);
        addTarget(p, targets, offsetPos(feet, facingFromYaw(yaw)));
        addTarget(p, targets, new int[]{feet[0], strictY, feet[2]});
        addTarget(p, targets, new int[]{feet[0], previousY, feet[2]});
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                addTarget(p, targets, new int[]{feet[0] + dx, currentY, feet[2] + dz});
                addTarget(p, targets, new int[]{feet[0] + dx, strictY, feet[2] + dz});
                addTarget(p, targets, new int[]{feet[0] + dx, previousY, feet[2] + dz});
            }
        }
        if (!p.onGround) {
            int[] motion1 = {floor(p.posX + p.motionX), currentY, floor(p.posZ + p.motionZ)};
            int[] motion2 = {floor(p.posX + p.motionX * 1.7), currentY, floor(p.posZ + p.motionZ * 1.7)};
            addTarget(p, targets, motion1);
            addTarget(p, targets, motion2);
            addTarget(p, targets, new int[]{floor(p.posX + p.motionX), previousY, floor(p.posZ + p.motionZ)});
        }
        return targets;
    }

    private static void addTarget(EntityPlayerSP p, List<int[]> targets, int[] c) {
        if (c == null || !isStrictOneBelow(p, c[1])) return;
        for (int[] e : targets) if (samePos(e[0], e[1], e[2], c)) return;
        targets.add(c);
    }

    private static boolean isStrictOneBelow(EntityPlayerSP p, int y) {
        if (y == currentBelowTargetY(p) || y == strictBelowTargetY(p)) return true;
        if (y == floor(p.prevPosY) - 1) return true;
        return !isDiagonalMovementContext()
                && (p.motionY > 0.0 || p.posY > p.prevPosY + 1.0E-4)
                && y == currentBelowTargetY(p) + 1;
    }

    private static double stableBelowReferenceY(EntityPlayerSP p) {
        double referenceY = p.posY;
        if (!p.onGround && p.motionY > -0.12 && p.motionY <= 0.0) {
            referenceY = Math.max(referenceY, p.prevPosY);
        }
        return referenceY;
    }

    private static int currentBelowTargetY(EntityPlayerSP p) {
        return floor(stableBelowReferenceY(p)) - 1;
    }

    private static int strictBelowTargetY(EntityPlayerSP p) {
        if (isDiagonalMovementContext()) return currentBelowTargetY(p);
        double projectedY = stableBelowReferenceY(p);
        if (!p.onGround && p.motionY < -0.12) projectedY = p.posY + p.motionY * 0.75;
        return floor(projectedY) - 1;
    }

    private static boolean isDiagonalMovementContext() {
        float f = Math.abs(lastForward), s = Math.abs(lastStrafe);
        if (f >= 0.08f || s >= 0.08f) return !(f >= 0.08f && s >= 0.08f);
        return false;
    }

    private static boolean isTargetAvailable(Minecraft mc, EntityPlayerSP p, int[] target) {
        if (target == null) return false;
        if (!isStraightTellyTarget(target)) return false;
        Integer rejected = rejectedTargets.get(target[0] + "," + target[1] + "," + target[2]);
        if (rejected != null && currentClientTick - rejected <= 4) return false;
        if (intersectsPlayer(p, target)) return false;
        return isReplaceable(mc.theWorld, target[0], target[1], target[2]);
    }

    private static boolean isSupportAvailable(World w, int x, int y, int z) {
        return !isReplaceable(w, x, y, z);
    }

    private static boolean isWithinReach(EntityPlayerSP p, int[] pos) {
        if (pos == null) return false;
        double ex = p.posX, ey = p.posY + p.getEyeHeight(), ez = p.posZ;
        double cx = clamp(ex, pos[0], pos[0] + 1.0);
        double cy = clamp(ey, pos[1], pos[1] + 1.0);
        double cz = clamp(ez, pos[2], pos[2] + 1.0);
        double dx = ex - cx, dy = ey - cy, dz = ez - cz;
        double reach = reach(p);
        return dx * dx + dy * dy + dz * dz <= reach * reach;
    }

    private static double reach(EntityPlayerSP p) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.playerController != null) {
            double r = mc.playerController.getBlockReachDistance();
            if (r > 0) return r;
        }
        return p.capabilities.isCreativeMode ? 5.0 : 4.5;
    }

    private static boolean isBlockBelowPlayerReplaceable(EntityPlayerSP p) {
        return isReplaceable(p.worldObj, floor(p.posX), floor(p.posY) - 1, floor(p.posZ));
    }

    private static boolean intersectsPlayer(EntityPlayerSP p, int[] pos) {
        double half = p.width / 2.0, height = p.height;
        if (boxIntersects(p.posX - half, p.posY, p.posZ - half, p.posX + half, p.posY + height, p.posZ + half, pos)) return true;
        int px = floor(p.posX), py = floor(p.posY), pz = floor(p.posZ);
        return pos[0] == px && pos[2] == pz && (pos[1] == py || pos[1] == py + 1);
    }

    private static boolean boxIntersects(double minX, double minY, double minZ, double maxX, double maxY, double maxZ, int[] pos) {
        return maxX > pos[0] && minX < pos[0] + 1.0 && maxY > pos[1] && minY < pos[1] + 1.0 && maxZ > pos[2] && minZ < pos[2] + 1.0;
    }

    // ---------- ray casting / blocks ----------

    private static Object[] rayCast(Minecraft mc, EntityPlayerSP p, float yaw, float pitch) {
        WorldClient w = mc.theWorld;
        if (w == null) return null;
        double eyeX = p.posX, eyeY = p.posY + p.getEyeHeight(), eyeZ = p.posZ;
        double r = reach(p);
        double rad = Math.toRadians(yaw), prad = Math.toRadians(pitch);
        double cosPitch = Math.cos(prad);
        double lx = -Math.sin(rad) * cosPitch;
        double ly = -Math.sin(prad);
        double lz = Math.cos(rad) * cosPitch;
        Vec3 start = new Vec3(eyeX, eyeY, eyeZ);
        Vec3 end = new Vec3(eyeX + lx * r, eyeY + ly * r, eyeZ + lz * r);
        MovingObjectPosition hit = w.rayTraceBlocks(start, end, false, false, false);
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) return null;
        int face = faceOf(hit.sideHit);
        if (face <= 0) return null;
        BlockPos bp = hit.getBlockPos();
        return new Object[]{new int[]{bp.getX(), bp.getY(), bp.getZ()}, face, hit.hitVec};
    }

    private static int faceOf(EnumFacing f) {
        if (f == null) return -1;
        switch (f) {
            case DOWN: return 0;
            case UP: return 1;
            case NORTH: return 2;
            case SOUTH: return 3;
            case WEST: return 4;
            case EAST: return 5;
            default: return -1;
        }
    }

    private static Float computePitch(EntityPlayerSP p, Vec3 hv) {
        if (hv == null) return null;
        double dx = hv.xCoord - p.posX;
        double dy = hv.yCoord - (p.posY + p.getEyeHeight());
        double dz = hv.zCoord - p.posZ;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, horizontal)));
        if (Float.isNaN(pitch) || Float.isInfinite(pitch)) return null;
        return clamp(pitch, -89f, 89f);
    }

    private static Vec3 supportFaceHitVec(int[] s, int face, double primary, double secondary) {
        double p = clamp(primary, 0.001, 0.999), q = clamp(secondary, 0.001, 0.999);
        if (face == 2) return new Vec3(s[0] + p, s[1] + q, s[2] + 0.001);
        if (face == 3) return new Vec3(s[0] + p, s[1] + q, s[2] + 0.999);
        if (face == 5) return new Vec3(s[0] + 0.999, s[1] + p, s[2] + q);
        if (face == 4) return new Vec3(s[0] + 0.001, s[1] + p, s[2] + q);
        if (face == 0) return new Vec3(s[0] + p, s[1] + 0.001, s[2] + q);
        return new Vec3(s[0] + p, s[1] + 0.999, s[2] + q);
    }

    private static final String[] REPLACEABLE_NAMES = {
            "air", "water", "flowing_water", "lava", "flowing_lava", "fire", "tallgrass",
            "deadbush", "snow_layer", "double_plant", "vine", "sapling", "yellow_flower",
            "red_flower", "brown_mushroom", "red_mushroom", "wheat", "carrots", "potatoes",
            "nether_wart", "reeds"
    };

    private static boolean isReplaceable(World w, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        IBlockState state = w.getBlockState(pos);
        Block b = state.getBlock();
        if (b.isReplaceable(w, pos)) return true;
        String name = b.getUnlocalizedName();
        if (name != null) {
            name = name.toLowerCase();
            if (name.startsWith("tile.")) name = name.substring(5);
            name = name.replace("_", "");
            for (String r : REPLACEABLE_NAMES) if (name.equals(r.replace("_", ""))) return true;
        }
        Material m = b.getMaterial();
        return m == Material.air || m == Material.water || m == Material.lava || m == Material.vine || m == Material.fire;
    }

    private static boolean isUsableBlockStack(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || !(stack.getItem() instanceof ItemBlock)) return false;
        String name = stack.getItem().getUnlocalizedName(stack);
        if (name == null) return true;
        name = name.toLowerCase();
        if (name.startsWith("tile.")) name = name.substring(5);
        for (String bad : UNPLACEABLE_EXACT) if (name.equals(bad)) return false;
        for (String bad : UNPLACEABLE_CONTAINS) if (name.contains(bad)) return false;
        return true;
    }

    private static int[] offsetPos(int[] pos, int face) {
        if (face == 0) return new int[]{pos[0], pos[1] - 1, pos[2]};
        if (face == 1) return new int[]{pos[0], pos[1] + 1, pos[2]};
        if (face == 2) return new int[]{pos[0], pos[1], pos[2] - 1};
        if (face == 3) return new int[]{pos[0], pos[1], pos[2] + 1};
        if (face == 4) return new int[]{pos[0] - 1, pos[1], pos[2]};
        return new int[]{pos[0] + 1, pos[1], pos[2]};
    }

    private static int opposite(int face) {
        if (face == 0) return 1;
        if (face == 1) return 0;
        if (face == 2) return 3;
        if (face == 3) return 2;
        if (face == 4) return 5;
        return 4;
    }

    private static int facingFromYaw(float yaw) {
        int index = floor(yaw / 90.0 + 0.5) & 3;
        if (index == 0) return 3;
        if (index == 1) return 4;
        if (index == 2) return 2;
        return 5;
    }

    private static boolean samePos(int x, int y, int z, int[] p) {
        return p != null && p[0] == x && p[1] == y && p[2] == z;
    }
}
