package myau.module.modules;

import myau.Myau;
import myau.enums.ChatColors;
import myau.event.EventTarget;
import myau.event.types.EventType;
import myau.event.types.Priority;
import myau.events.HitBlockEvent;
import myau.events.LeftClickMouseEvent;
import myau.events.LoadWorldEvent;
import myau.events.MoveInputEvent;
import myau.events.Render2DEvent;
import myau.events.Render3DEvent;
import myau.events.RightClickMouseEvent;
import myau.events.UpdateEvent;
import myau.mixin.IAccessorKeyBinding;
import myau.mixin.IAccessorMinecraft;
import myau.module.Module;
import myau.property.Property;
import myau.property.properties.BooleanProperty;
import myau.property.properties.IntProperty;
import myau.property.properties.ModeProperty;
import myau.util.BlockUtil;
import myau.util.ChatUtil;
import myau.util.RotationUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovingObjectPosition;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

/**
 * Normalbridge - 移植自 RavenB4 脚本 Normalbridge (Made By Monster_Sang, 已解密)。
 * Normal-click bridging: 三种模式 GreatWall / Sy / Clutch。
 */
public class Normalbridge extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final String scriptName = "Normalbridge";

    public final ModeProperty modeProperty = new ModeProperty("Mode", 0, new String[]{"GreatWall", "Sy", "Clutch"});
    public final BooleanProperty extraClicksProperty = new BooleanProperty("Extra Clicks", false);
    public final BooleanProperty autoSwitchProperty = new BooleanProperty("Auto Switch", true);
    public final BooleanProperty showCountProperty = new BooleanProperty("Show Count", true);
    public final BooleanProperty hideOnLookProperty = new BooleanProperty("Hide On Look", true);
    public final BooleanProperty debugProperty = new BooleanProperty("Debug", false);

    private final ClientApi client = new ClientApi();
    private final ModulesApi modules = new ModulesApi();
    private final KeybindsApi keybinds = new KeybindsApi();
    private final InventoryApi inventory = new InventoryApi();
    private final WorldApi world = new WorldApi();
    private final RenderApi render = new RenderApi();
    private final GlApi gl = new GlApi();
    private final UtilApi util = new UtilApi();

    public Normalbridge() {
        super("Normalbridge", false);
    }

    // ------------------------------------------------------------------
    // Myau event hooks
    // ------------------------------------------------------------------
    @EventTarget(Priority.HIGHEST)
    public void handleUpdate(UpdateEvent event) {
        if (!this.isEnabled()) return;
        if (event.getType() == EventType.PRE) {
            onPreUpdate();
            if (bridging) {
                PlayerState state = new PlayerState(event);
                onPreMotion(state);
                event.setRotation(state.yaw, state.pitch, 5);
                event.setPervRotation(state.yaw, 5);
            }
        }
    }

    @EventTarget(Priority.HIGHEST)
    public void handleMoveInput(MoveInputEvent event) {
        if (this.isEnabled()) onPostPlayerInput();
    }

    @EventTarget(Priority.HIGHEST)
    public void handleRender2D(Render2DEvent event) {
        if (this.isEnabled()) onRenderTick(event.getPartialTicks());
    }

    @EventTarget(Priority.HIGHEST)
    public void handleRender3D(Render3DEvent event) {
        if (this.isEnabled()) onRenderWorld(event.getPartialTicks());
    }

    @EventTarget(Priority.HIGHEST)
    public void handleLeftClick(LeftClickMouseEvent event) {
        if (this.isEnabled() && !onMouse(0, true, 0, 0)) event.setCancelled(true);
    }

    @EventTarget(Priority.HIGHEST)
    public void handleRightClick(RightClickMouseEvent event) {
        if (this.isEnabled() && !onMouse(1, true, 0, 0)) event.setCancelled(true);
    }

    @EventTarget(Priority.HIGHEST)
    public void handleHitBlock(HitBlockEvent event) {
        if (this.isEnabled() && !onMouse(0, true, 0, 0)) event.setCancelled(true);
    }

    @EventTarget(Priority.HIGHEST)
    public void handleWorldLoad(LoadWorldEvent event) {
        if (this.isEnabled()) onDisable();
    }

    @Override
    public void onEnabled() {
        onEnable();
    }

    @Override
    public void onDisabled() {
        onDisable();
    }

    // ------------------------------------------------------------------
    // === decrypted RavenB4 script body (ported) ===
    // ------------------------------------------------------------------
    boolean bridging = false;

    boolean rotationActive = false;
    long rotationStartedAt = 0;
    long rotationDuration = 300;
    float rotationStartYaw = 0, rotationStartPitch = 0;
    float rotationTargetYaw = 0, rotationTargetPitch = 0;
    double SENSITIVITY_QUANTUM = 0.03404715;

    int PHASE_IDLE = 0;
    int PHASE_WALK = 1;
    int PHASE_BRIDGE = 2;
    int phase = PHASE_IDLE;
    long phaseStart = 0;

    boolean wasOnGround = false;
    int placeTick = 0;
    int placeCount = 0;
    final long RELEASE_S_MS = 70;
    long releaseSUntil = 0;
    long useStartAt = 0;
    boolean placing = false;
    long noPromptUntil = 0;
    boolean rightClickStopArmed = false;

    int bridgeBlockStartTotal = 0;
    int bridgePlacedMax = 0;
    int bridgeCount = 0;
    String countLabel = null;
    int countLabelValue = -1;
    int countLabelMode = -1;
    float countLabelWidth = 0;
    double lastGroundY = 0;

    long activateAt = 0;
    float promptAlpha = 0;
    long promptFadeLastAt = 0;
    int promptRgb = 0xFF5555;
    int[] aimPos = null;
    int aimFace = -1;

    final double ACT_ACROSS_MIN = 0.35;
    final double ACT_ACROSS_MAX = 0.65;
    final double ACT_HEIGHT_MIN = 0.35;
    final double ACT_HEIGHT_MAX = 0.65;

    boolean debug = false;
    boolean hideOnLook = true;
    boolean autoSwitch = true;
    boolean showCount = true;
    boolean extraClicks = false;
    String[] MODE_OPTIONS = { "GreatWall", "Sy", "Clutch" };
    int MODE_GREATWALL = 0;
    int MODE_SY = 1;
    int MODE_CLUTCH = 2;
    int bridgeMode = MODE_GREATWALL;

    final float GREATWALL_PITCH = 67.0f;
    final float SY_BASE_PITCH = 68.0f;
    final int SY_JUMP_TICKS = 11;
    final int SY_GIVEUP_TICKS = 3;
    final double SY_SPEED_GUESS = 0.17;
    final double SY_LAND_MAX_INTO = 0.28;
    final double SY_RUNWAY_INTO = 0.15;
    final int SY_HOLD_MAX_TICKS = 2;
    final double SY_DRIFT_HI = 0.06;
    final double SY_DRIFT_LO = -0.06;
    final float SY_DRIFT_MIN_DEG = 32.0f;
    final float SY_DRIFT_MAX_DEG = 48.0f;
    final long SY_DRIFT_MS = 50;
    final long SY_FLICK_MS = 50;
    final float SY_AXIS_TOL_DEG = 2.0f;
    final int SY_CYCLE_BLOCKS = 2;
    final long SY_CYCLE_MS = 550;
    final int SY_USE_HOLD_PERIOD_TICKS = 4;
    final long CLUTCH_PAIR_GAP_MS = 100;
    final long CLUTCH_PAIR_WAIT_MS = 250;
    final long CLUTCH_PAIR_REST_MS = 350;
    final long CLUTCH_TAKEOFF_RELEASE_MS = 60;
    final long CLUTCH_VERIFY_MS = 50;
    final int CLUTCH_RETRY_MAX = 2;
    final long CLUTCH_EXTRA_GAP_MS = 30;
    final int CLUTCH_PHASE_EVERY = 9;
    final long CLUTCH_PHASE_CORRECT_MS = 20;
    final int SY_STATE_TURN = 1;
    final int SY_STATE_DRIFT = 2;
    final int SY_STATE_SETTLE = 3;
    int syState = SY_STATE_SETTLE;
    long syStateAt = 0;
    long sySwingAt = 0;
    int syCyclePlaced = 0;
    float syDriftAmp = 0;
    int syUseTick = 0;
    long syClickAt = 0;
    boolean syGround = false;
    Vec3 syLastCountTarget = null;
    Vec3 syPendingFill = null;
    long syPendingFillAt = 0;
    // 防重复放：刚放过的目标格（客户端方块状态要等服务器回包才更新，
    // 否则同一格会被 raycast 再次命中 → 每 tick 重复发 C08）
    Vec3 lastPlacedTarget = null;
    long lastPlacedAt = 0;
    final long PLACE_MIN_GAP_MS = 90;
    boolean syStartupClicks = true;
    float syBaseYaw = 0;
    Vec3 syPrevPos = null;
    int syGroundTicks = 0;
    double syDbgSpeed = 0;
    double syDbgLanding = 0;
    int syAirHoldTicks = 0;
    int syAirHoldLeft = 0;
    double syLastLandingFrac = -1;
    long clutchSecondAt = 0;
    long clutchNextAt = 0;
    long clutchLastPlaceAt = 0;
    int clutchJumpCount = 0;
    int clutchRetryCount = 0;
    double clutchMmAvg = 0;
    double clutchMmX = 0;
    double clutchMmZ = 0;
    boolean clutchMmInit = false;
    boolean clutchFirstTakeoff = false;
    double startY = 0;
    double bridgeStartX = 0;
    long bridgeStartMs = 0;
    long dbgTickAt = -1;
    int dbgTickLines = 0;
    String dbgBuf = "";
    int dbgBufLines = 0;
    long dbgBufAt = 0;
    long dbgFlushAt = 0;
    long dbgRecAt = -1;
    double lastActX = 0, lastActY = 0, lastActZ = 0;
    boolean lastActInit = false;
    float lastActYaw = 0, lastActPitch = 0;
    boolean lastActLookInit = false;

    void onLoad() {
        modules.registerDescription("Made By Monster_Sang(AI)");
        modules.registerDescription("Normal-click bridging");
        modules.registerSlider("Mode", "", 0, MODE_OPTIONS);
        modules.registerButton("Extra Clicks", false);
        modules.registerButton("Auto Switch", true);
        modules.registerButton("Show Count", true);
        modules.registerButton("Hide On Look", true);
        modules.registerButton("Debug", false);
    }

    void onEnable() {
        refreshSettings();
        stopBridge();
    }

    void onDisable() {
        stopBridge();
        restoreFastPlace();
    }

    String modeName() {
        if (bridgeMode == MODE_SY) return "Sy";
        if (bridgeMode == MODE_CLUTCH) return "Clutch";
        return "GreatWall";
    }

    float basePitch() {
        return bridgeMode == MODE_SY ? SY_BASE_PITCH : GREATWALL_PITCH;
    }

    void refreshSettings() {
        debug = modules.getButton(modules.scriptName(), "Debug");
        hideOnLook = modules.getButton(modules.scriptName(), "Hide On Look");
        autoSwitch = modules.getButton(modules.scriptName(), "Auto Switch");
        showCount = modules.getButton(modules.scriptName(), "Show Count");
        int mode = (int) modules.getSlider(modules.scriptName(), "Mode");
        bridgeMode = (mode == MODE_SY) ? MODE_SY : (mode == MODE_CLUTCH) ? MODE_CLUTCH : MODE_GREATWALL;
        extraClicks = bridgeMode == MODE_CLUTCH && modules.getButton(modules.scriptName(), "Extra Clicks");
    }

    boolean onMouse(int button, boolean state, int mouseX, int mouseY) {
        if (button == 1 && promptReady()) return false;
        return true;
    }

    void startBridge() {
        Entity player = client.getPlayer();
        if (player == null || bridging) return;
        if (!ensureBlock()) {
            debugWarn("No placeable blocks in hotbar");
            return;
        }
        bridging = true;
        clearActivation();
        suppressFastPlace();
        lastPlacedTarget = null;
        lastPlacedAt = 0;
        bridgeBlockStartTotal = totalBlocks();
        bridgePlacedMax = 0;
        bridgeCount = 0;
        enterPhase(PHASE_WALK);
        wasOnGround = player.onGround();
        placeTick = 0;
        placeCount = 0;
        releaseSUntil = 0;
        useStartAt = 0;
        placing = false;
        startY = player.getPosition().y;
        bridgeStartX = player.getPosition().x;
        bridgeStartMs = client.time();
        lastGroundY = startY;
        float snappedYaw = mRound(player.getYaw() / 90.0f) * 90.0f;
        syBaseYaw = snappedYaw;
        syState = SY_STATE_SETTLE;
        syStateAt = client.time();
        syCyclePlaced = 0;
        syLastCountTarget = null;
        syUseTick = 0;
        syClickAt = client.time();
        sySwingAt = client.time();
        setRotationTarget(snappedYaw, basePitch(), 300);
        debugForce("START", "&a");
    }

    void stopBridge() {
        if (!bridging) return;
        bridging = false;
        phase = PHASE_IDLE;
        rotationActive = false;
        placing = false;
        releaseAll();
        clearActivation();
        restoreFastPlace();
        lastPlacedTarget = null;
        lastPlacedAt = 0;
        noPromptUntil = client.time() + 1000;
        debugForce("STOP", "&c");
        dbgFlush();
    }

    // === FastPlace 互斥 ===
    // FastPlace 会把原版 rightClickDelayTimer 清零，导致原版右键连点；
    // Normalbridge 自己在每个 tick 直接调 playerController.onPlayerRightClick，
    // 两边叠加就是双倍 CPS → 服务器拒收 / 掉块。运行期间暂时关掉 FastPlace，
    // 结束后恢复它原来的开关状态。
    boolean fastPlaceWasEnabled = false;
    boolean fastPlaceSuppressed = false;

    void suppressFastPlace() {
        if (fastPlaceSuppressed) return;
        try {
            boolean wasEnabled = modules.isEnabled("FastPlace");
            if (wasEnabled) {
                fastPlaceWasEnabled = true;
                fastPlaceSuppressed = true;
                modules.disable("FastPlace");
            }
        } catch (Exception ignored) {}
    }

    void restoreFastPlace() {
        if (!fastPlaceSuppressed) return;
        fastPlaceSuppressed = false;
        try {
            if (fastPlaceWasEnabled && !modules.isEnabled("FastPlace")) modules.enable("FastPlace");
        } catch (Exception ignored) {}
        fastPlaceWasEnabled = false;
    }

    void enterPhase(int next) {
        phase = next;
        phaseStart = client.time();
        if (next == PHASE_BRIDGE) {
            useStartAt = client.time() + 320;
            clutchSecondAt = 0;
            clutchNextAt = useStartAt;
            clutchLastPlaceAt = 0;
            clutchJumpCount = 0;
            clutchFirstTakeoff = true;
            clutchRetryCount = 0;
            clutchMmAvg = 0;
            clutchMmInit = false;
            if (bridgeMode == MODE_SY) {
                syState = SY_STATE_SETTLE;
                syStateAt = client.time();
                syCyclePlaced = 0;
                syStartupClicks = true;
                syPrevPos = null;
                syGroundTicks = 0;
                syAirHoldTicks = 0;
                syAirHoldLeft = 0;
                syLastLandingFrac = -1;
            }
        }
    }

    void onPreUpdate() {
        if (!world.exists()) return;
        Entity player = client.getPlayer();
        if (player == null) return;
        refreshSettings();
        dbgFlushStale();

        if (!bridging) {
            updateActivation();
            // 全自动：不再要求玩家按住右键。
            if (promptReady()) {
                rightClickStopArmed = false; // 启动那一帧不把“已按住”当成停止信号
                startBridge();
            }
            return;
        }

        // 全自动：不再强制按住 use 键（那会让原版 runTick 每 4 tick 自己 rightClickMouse，
        // 与我们的精确放置叠加成双倍 CPS）。放置只走 doPrecisePlace()
        // → client.placeBlock() 一条路，CPS 由 PLACE_MIN_GAP_MS 完全控制。
        // 玩家按一下右键 → 停止。
        if (rightClickStopArmed && keybinds.isMouseDown(1)) {
            stopBridge();
            return;
        }
        if (!keybinds.isMouseDown(1)) rightClickStopArmed = true;

        double py = player.getPosition().y;
        if (player.onGround()) lastGroundY = py;
        if (py < lastGroundY - 1.5) {
            debugForce("FELL", "&e");
            stopBridge();
            return;
        }

        if (!ensureBlock()) {
            debugForce("NOBLOCK", "&e");
            stopBridge();
            return;
        }

        if (showCount) {
            int remaining = totalBlocks();
            if (remaining > 0) {
                int placed = bridgeBlockStartTotal - remaining;
                if (placed > bridgePlacedMax && placed - bridgePlacedMax <= 8) bridgePlacedMax = placed;
            }
            bridgeCount = bridgeMode == MODE_GREATWALL ? bridgePlacedMax / 3 : bridgePlacedMax / 2;
        }

        dbgRec(player);

        if (phase == PHASE_WALK) {
            if (isAtEdge()) {
                enterPhase(PHASE_BRIDGE);
                debugLog("EDGE");
            } else if (client.time() - phaseStart >= 900) {
                enterPhase(PHASE_BRIDGE);
                debugWarn("EDGE timeout");
            }
        } else if (phase == PHASE_BRIDGE) {
            if (bridgeMode == MODE_SY) {
                updateSyCycle(player);
            } else {
                boolean grounded = player.onGround();
                if (!wasOnGround && grounded) {
                    debugLog("LAND dx" + r2(player.getPosition().x - bridgeStartX));
                } else if (wasOnGround && !grounded && bridgeMode == MODE_CLUTCH) {
                    Vec3 tp = player.getPosition();
                    if (clutchMmInit) {
                        double mm = Math.hypot(tp.x - clutchMmX, tp.z - clutchMmZ);
                        clutchMmAvg = clutchMmAvg <= 0.0 ? mm : clutchMmAvg * 0.7 + mm * 0.3;
                    }
                    clutchMmInit = true;
                    clutchMmX = tp.x;
                    clutchMmZ = tp.z;
                    clutchRetryCount = 0;
                    if (clutchFirstTakeoff) {
                        clutchFirstTakeoff = false;
                    } else {
                        clutchJumpCount++;
                        long rel = clutchJumpCount % CLUTCH_PHASE_EVERY == 0 ? CLUTCH_PHASE_CORRECT_MS : CLUTCH_TAKEOFF_RELEASE_MS;
                        releaseSUntil = client.time() + rel;
                        debugLog("J mm" + r2(clutchMmAvg) + " w" + (keybinds.isKeyDown(keybinds.getKeycode("forward")) ? 1 : 0) + " s" + rel);
                    }
                }
                wasOnGround = grounded;
            }
        }
    }

    void syLanding(Entity player) {
        boolean grounded = player.onGround();
        if (grounded && !syGround) syUseTick = SY_USE_HOLD_PERIOD_TICKS;
        syGround = grounded;
    }

    void updateSyCycle(Entity player) {
        long now = client.time();
        syLanding(player);

        if (syState == SY_STATE_SETTLE) {
            boolean ready = syStartupClicks
                    ? syCyclePlaced >= SY_CYCLE_BLOCKS
                    : now - sySwingAt >= SY_CYCLE_MS && !syRescue(player);
            if (ready) {
                syDriftAmp = syDriftDeg(player);
                debugLog("D a" + r2(syDriftAmp) + " C" + syCyclePlaced + " L" + r2(syLag(player))
                        + " H" + syAirHoldTicks + " I" + r2(syLastLandingFrac));
                syState = SY_STATE_DRIFT;
                syStateAt = now;
                sySwingAt = now;
                syStartupClicks = false;
                setRotationTarget(syBaseYaw + syDriftAmp, SY_BASE_PITCH, SY_DRIFT_MS);
            }
        } else if (syState == SY_STATE_DRIFT) {
            if (now - syStateAt >= SY_DRIFT_MS) {
                player.setYaw(syBaseYaw + syDriftAmp);
                debugLog("K L" + r2(syLag(player)));
                syCyclePlaced = 0;
                setRotationTarget(syBaseYaw, SY_BASE_PITCH, SY_FLICK_MS);
                syState = SY_STATE_TURN;
                syStateAt = now;
            }
        } else if (syState == SY_STATE_TURN) {
            if (now - syStateAt >= SY_FLICK_MS) {
                syState = SY_STATE_SETTLE;
                syStateAt = now;
                syUseTick = SY_USE_HOLD_PERIOD_TICKS;
                syAirHoldLeft = syAirHoldTicks;
            }
        }
    }

    double syAxisFrac(Entity player) {
        Vec3 p = player.getPosition();
        double rad = mToRad(syBaseYaw);
        return mAbs(-mSin(rad)) > 0.5 ? (p.x - Math.floor(p.x)) : (p.z - Math.floor(p.z));
    }

    double syAxisDir() {
        double rad = mToRad(syBaseYaw);
        return (mAbs(-mSin(rad)) > 0.5 ? mSin(rad) : -mCos(rad)) > 0.0 ? 1.0 : -1.0;
    }

    double syAxisPos(Vec3 p) {
        double rad = mToRad(syBaseYaw);
        return p.x * (-mSin(rad)) + p.z * mCos(rad);
    }

    double r2(double v) {
        return mRound(v * 100) / 100.0;
    }

    double syLateralOffset(Entity player) {
        if (syLastCountTarget == null) return 0;
        Vec3 p = player.getPosition();
        double rad = mToRad(syBaseYaw);
        double rx = -mCos(rad);
        double rz = -mSin(rad);
        double dx = p.x - (Math.floor(syLastCountTarget.x) + 0.5);
        double dz = p.z - (Math.floor(syLastCountTarget.z) + 0.5);
        return dx * rx + dz * rz;
    }

    float syDriftDeg(Entity player) {
        double t = syLateralOffset(player) + 0.5;
        if (t < 0.0) t = 0.0;
        if (t > 1.0) t = 1.0;
        return (float) (SY_DRIFT_MIN_DEG + (SY_DRIFT_MAX_DEG - SY_DRIFT_MIN_DEG) * t);
    }

    void onRenderTick(float partialTicks) {
        if (bridging) {
            applySmoothedRotation();
            drawBridgeCount();
            return;
        }
        updateActivatePromptFade();
        drawActivatePrompt();
    }

    void onRenderWorld(float partialTicks) {
        if (bridging) return;
        if (promptAlpha < 0.05f) return;
        if (aimPos == null || aimFace < 0) return;
        drawActivationFace(aimPos, aimFace);
    }

    void onPostPlayerInput() {
        if (!bridging) return;

        if (phase == PHASE_WALK) {
            applyMovement(-1.0f, 0.0f, false);
            return;
        }

        if (bridgeMode == MODE_SY) {
            Entity syP = client.getPlayer();
            if (syStartupClicks) {
                if (client.time() >= useStartAt) {
                    if (!placing) {
                        placeBlock();
                        placing = true;
                        placeTick = 0;
                    } else {
                        placeTick++;
                        if (placeTick >= 4) {
                            placeBlock();
                            placeTick = 0;
                        }
                    }
                    verifyFill();
                }
            } else {
                syUseTick++;
                if (syP != null && client.time() - syClickAt >= 100 && syRescue(syP)) {
                    syUseTick = SY_USE_HOLD_PERIOD_TICKS;
                }
                if (syP != null && client.time() >= useStartAt && syUseTick >= SY_USE_HOLD_PERIOD_TICKS) {
                    Vec3 target = raycastTarget();
                    if (target != null && onBridgeLine(target, syP)) {
                        syUseTick = 0;
                        syClickAt = client.time();
                        syPendingFill = target;
                        syPendingFillAt = client.time();
                        doPrecisePlace();
                    }
                }
                verifyFill();
            }
        } else if (bridgeMode == MODE_CLUTCH) {
            long now = client.time();
            if (now >= useStartAt) {
                boolean clicked = false;
                if (clutchSecondAt != 0) {
                    if (now >= clutchSecondAt && (now - clutchSecondAt >= CLUTCH_PAIR_WAIT_MS || clutchSideFill())) {
                        clutchSecondAt = 0;
                        clutchNextAt = now + CLUTCH_PAIR_REST_MS;
                        placeBlock();
                        clicked = true;
                    }
                } else if (now >= clutchNextAt && clutchSideFill()) {
                    placeBlock();
                    clutchSecondAt = now + CLUTCH_PAIR_GAP_MS;
                    clicked = true;
                }
                if (extraClicks && !clicked && now - clutchLastPlaceAt >= CLUTCH_EXTRA_GAP_MS) {
                    Entity clutchP = client.getPlayer();
                    if (clutchP != null && !clutchP.onGround() && clutchSideFill()) placeBlock();
                }
                verifyFill();
            }
        } else if (client.time() >= useStartAt) {
            // 全自动 raycast-driven：每一 tick 都看当前准心射线能不能打到可放的边。
            // 能放就放（placeBlock 里会判断目标格是否空气），不能放就等下一 tick。
            // 旧实现是固定“每 4 tick 盲点一次”，CPS 与服务器节奏不匹配就掉。
            placeBlock();
            placing = true;
            placeTick = 0;
            verifyFill();
        }

        if (bridgeMode == MODE_SY) {
            Entity syP = client.getPlayer();
            boolean inSwing = syState == SY_STATE_DRIFT || syState == SY_STATE_TURN;
            float yawErr = syP == null ? 0.0f : wrapAngle(syP.getYaw() - syBaseYaw);
            if (yawErr < 0.0f) yawErr = -yawErr;
            boolean releaseS = inSwing && yawErr > SY_AXIS_TOL_DEG;
            boolean holdAir = false;
            boolean jump = false;
            if (syP != null) {
                Vec3 p = syP.getPosition();
                double speed = syPrevPos == null ? SY_SPEED_GUESS : Math.hypot(p.x - syPrevPos.x, p.z - syPrevPos.z);
                syPrevPos = p;
                if (syP.onGround()) {
                    double dir = syAxisDir();
                    double rawInto = syAxisFrac(syP);
                    if (dir < 0.0) rawInto = 1.0 - rawInto;
                    if (syGroundTicks == 0) {
                        double rawF = syAxisFrac(syP);
                        if (syLastLandingFrac >= 0.0) {
                            double drift = rawF - syLastLandingFrac;
                            if (drift > 0.5) drift -= 1.0;
                            else if (drift < -0.5) drift += 1.0;
                            if (drift > SY_DRIFT_HI) {
                                if (syAirHoldTicks < SY_HOLD_MAX_TICKS) syAirHoldTicks++;
                            } else if (drift < SY_DRIFT_LO) {
                                if (syAirHoldTicks > 0) syAirHoldTicks--;
                            }
                        }
                        syLastLandingFrac = rawF;
                        syAirHoldLeft = 0;
                    }
                    double advance = speed * SY_JUMP_TICKS;
                    advance -= Math.floor(advance);
                    double landing = syAxisFrac(syP) + dir * advance;
                    landing -= Math.floor(landing);
                    double into = dir > 0.0 ? landing : 1.0 - landing;
                    syDbgSpeed = speed;
                    syDbgLanding = into;
                    syGroundTicks++;
                    if (syStartupClicks || into <= SY_LAND_MAX_INTO || rawInto > SY_RUNWAY_INTO || syGroundTicks >= SY_GIVEUP_TICKS) {
                        jump = true;
                        syGroundTicks = 0;
                    }
                } else {
                    syGroundTicks = 0;
                    holdAir = syAirHoldLeft > 0;
                    if (holdAir) syAirHoldLeft--;
                }
            }
            applyMovement(releaseS || holdAir ? 0.0f : -1.0f, 0.0f, jump);
        } else {
            // GreatWall：后退速度必须与「脚下下一格是否已放好」绑定。
            // 旧实现是全速后退 + 恒跳，只靠每 3 次放置后的 70ms 停顿；
            // 一旦放置由于节流/射线没命中而变慢，人已退到边缘外→直接掉。
            // 现在：脚下前方那一格不是实心块就站住等，放好了才后退。
            boolean safeToStep = isSafeToStepBack(client.getPlayer());
            boolean hold = client.time() < releaseSUntil || !safeToStep;
            float forward = hold ? 0.0f : -1.0f;
            // 只在能走的那一帧才跳（站着就别跳，避免自己蹦下边缘）
            boolean jump = !hold;
            applyMovement(forward, 0.0f, jump);
        }
    }

    /**
     * 后退前确认：玩家脚下方块所在的那一格（下一格）已经不是空气。
     * 如果还是空气（没放好）→ 不能退，先站住等 placeBlock 把块放下去。
     */
    boolean isSafeToStepBack(Entity player) {
        if (player == null) return false;
        Vec3 feet = player.getPosition();
        // 以脚本朝向算后退方向（back = -forward）
        float yawRad = (float) mToRad(rotationTargetYaw);
        double fx = -mSin(yawRad);   // forward x
        double fz = mCos(yawRad);    // forward z
        // back = 反方向；取前方 0.45 格处作为"即将踩上去的那格"
        double bx = feet.x - fx * 0.45;
        double bz = feet.z - fz * 0.45;
        double by = Math.floor(feet.y) - 1.0; // 脚下的那一层（桥面高度）
        return !isAirBlock(new Vec3(bx, by, bz));
    }

    /** 按当前射线精确放一块（不算计数、不触发 release 节拍）。返回是否真的放了。 */
    boolean doPrecisePlace() {
        // 全自动改进：不再用 keybinds.rightClick()（它走 mc.objectMouseOver，
        // 在 silent-rotation 下打不准）；改为用脚本自己的 raycast 结果精确放置。
        Object[] info = raycastInfo();
        if (info == null) return false;
        Vec3 target = (Vec3) info[0];
        Vec3 support = (Vec3) info[1];
        String face = (String) info[2];
        // 目标格已经是实心块 → 不用再点；否则会白白浪费一个点击窗口/CPS。
        if (!isAirBlock(target)) return false;
        // 节流：同一目标格刚放过（服务器还没回包）→ 不再重复发 C08；
        // 且两次放置至少隔 PLACE_MIN_GAP_MS，避免 CPS 超过服务器容忍度。
        long nowMs = client.time();
        if (nowMs - lastPlacedAt < PLACE_MIN_GAP_MS) return false;
        if (lastPlacedTarget != null
                && Math.floor(lastPlacedTarget.x) == Math.floor(target.x)
                && Math.floor(lastPlacedTarget.y) == Math.floor(target.y)
                && Math.floor(lastPlacedTarget.z) == Math.floor(target.z)) return false;
        syPendingFill = target;
        syPendingFillAt = nowMs;
        // 用 support 面的中心点作为 hitVec（足够精确）
        Vec3 hitAbs = faceCenterHitVec(support, face);
        if (hitAbs != null) client.placeBlock(support, face, hitAbs);
        client.swing();
        lastPlacedTarget = target;
        lastPlacedAt = nowMs;
        return true;
    }

    void placeBlock() {
        if (!doPrecisePlace()) return;
        clutchLastPlaceAt = client.time();
        placeCount++;
        if (placeCount >= 3) {
            if (bridgeMode != MODE_CLUTCH) releaseSUntil = client.time() + RELEASE_S_MS;
            placeCount = 0;
        }
    }

    /** 取 support 方块指定面的中心点（世界坐标） */
    Vec3 faceCenterHitVec(Vec3 support, String face) {
        if (support == null || face == null) return null;
        double x = Math.floor(support.x) + 0.5;
        double y = Math.floor(support.y) + 0.5;
        double z = Math.floor(support.z) + 0.5;
        String u = face.toUpperCase();
        if (u.equals("UP")) y = Math.floor(support.y) + 1.0;
        else if (u.equals("DOWN")) y = Math.floor(support.y);
        else if (u.equals("NORTH")) z = Math.floor(support.z);
        else if (u.equals("SOUTH")) z = Math.floor(support.z) + 1.0;
        else if (u.equals("WEST")) x = Math.floor(support.x);
        else if (u.equals("EAST")) x = Math.floor(support.x) + 1.0;
        return new Vec3(x, y, z);
    }

    void verifyFill() {
        if (syPendingFill == null) return;
        long wait = bridgeMode == MODE_CLUTCH ? CLUTCH_VERIFY_MS : 100;
        if (client.time() - syPendingFillAt < wait) return;
        boolean filled = !isAirBlock(syPendingFill);
        debugLog("F " + (filled ? "ok" : "AIR") + " " + (int) syPendingFill.x + "," + (int) syPendingFill.y + "," + (int) syPendingFill.z);
        if (filled) {
            countSyPlacement(syPendingFill);
        } else if (bridgeMode == MODE_CLUTCH && bridging && clutchRetryCount < CLUTCH_RETRY_MAX && clutchSideFill()) {
            clutchRetryCount++;
            placeBlock();
            return;
        }
        syPendingFill = null;
    }

    boolean clutchSideFill() {
        Object[] info = raycastInfo();
        if (info == null) return false;
        String face = (String) info[2];
        if (face == null || face.equals("UP") || face.equals("DOWN")) return false;
        Vec3 target = (Vec3) info[0];
        Entity player = client.getPlayer();
        if (player == null) return false;
        Vec3 p = player.getPosition();
        if (mAbs(target.y - (lastGroundY - 1.0)) > 0.5) return false;
        double rad = mToRad(syBaseYaw);
        boolean alongX = mAbs(-mSin(rad)) > 0.5;
        double tLat = alongX ? target.z : target.x;
        double pLat = alongX ? p.z : p.x;
        double tAlong = alongX ? target.x : target.z;
        double pAlong = alongX ? p.x : p.z;
        if (mAbs(tLat - Math.floor(pLat)) > 0.5) return false;
        if (syAxisDir() * (tAlong - pAlong) > 0.5) return false;
        return isAirBlock(target);
    }

    double syLag(Entity player) {
        if (syLastCountTarget == null) return 0;
        Vec3 p = player.getPosition();
        boolean alongX = mAbs(-mSin(mToRad(syBaseYaw))) > 0.5;
        double a = alongX ? Math.floor(p.x) : Math.floor(p.z);
        double b = alongX ? syLastCountTarget.x : syLastCountTarget.z;
        return mAbs(a - b);
    }

    boolean syRescue(Entity player) {
        if (syLastCountTarget == null) return false;
        Vec3 m = client.getMotion();
        if (m == null || m.y >= 0.0) return false;
        Vec3 p = player.getPosition();
        return isAirBlock(new Vec3(Math.floor(p.x), syLastCountTarget.y, Math.floor(p.z)));
    }

    void countSyPlacement(Vec3 target) {
        syCyclePlaced++;
        syLastCountTarget = target;
    }

    boolean onBridgeLine(Vec3 target, Entity player) {
        if (syLastCountTarget != null && mAbs(target.y - syLastCountTarget.y) > 0.5) return false;
        Vec3 p = player.getPosition();
        double rad = mToRad(syBaseYaw);
        boolean alongX = mAbs(-mSin(rad)) > 0.5;
        double tLat = alongX ? Math.floor(target.z) : Math.floor(target.x);
        double pLat = alongX ? Math.floor(p.z) : Math.floor(p.x);
        return mAbs(tLat - pLat) < 0.5;
    }

    void applyMovement(float forward, float strafe, boolean jumping) {
        float fwd = forward > 0.5f ? 1.0f : (forward < -0.5f ? -1.0f : 0.0f);
        float str = strafe > 0.5f ? 1.0f : (strafe < -0.5f ? -1.0f : 0.0f);
        keybinds.setPressed("forward", fwd > 0.5f);
        keybinds.setPressed("back", fwd < -0.5f);
        keybinds.setPressed("left", str > 0.5f);
        keybinds.setPressed("right", str < -0.5f);
        keybinds.setPressed("jump", jumping);
        client.setForward(fwd);
        client.setStrafe(str);
        client.setJump(jumping);
        client.setSneak(false);
    }

    Object[] raycastInfo() {
        Object[] hit = client.raycastBlock(4.5);
        if (hit == null || hit.length < 3 || hit[0] == null || hit[2] == null) return null;
        Vec3 support = (Vec3) hit[0];
        String face = (String) hit[2];
        Vec3 target = targetFromFace(support, face);
        if (target == null) return null;
        return new Object[] { target, support, face };
    }

    Vec3 raycastTarget() {
        Object[] info = raycastInfo();
        if (info == null) {
            logPlaceMiss();
            return null;
        }
        logPlaceHit(info);
        return (Vec3) info[0];
    }

    void logPlaceHit(Object[] info) {
        if (!debug) return;
        Vec3 support = (Vec3) info[1];
        Vec3 target = (Vec3) info[0];
        String face = (String) info[2];
        debugLog("P " + (face == null ? "?" : face.substring(0, 1))
                + " " + (int) support.x + "," + (int) support.y + "," + (int) support.z
                + " " + (int) target.x + "," + (int) target.y + "," + (int) target.z);
    }

    void logPlaceMiss() {
        if (!debug) return;
        debugLog("M");
    }

    Vec3 targetFromFace(Vec3 support, String face) {
        if (face == null) return null;
        String u = face.toUpperCase();
        if (u.equals("UP")) return new Vec3(support.x, support.y + 1, support.z);
        if (u.equals("DOWN")) return new Vec3(support.x, support.y - 1, support.z);
        if (u.equals("NORTH")) return new Vec3(support.x, support.y, support.z - 1);
        if (u.equals("SOUTH")) return new Vec3(support.x, support.y, support.z + 1);
        if (u.equals("WEST")) return new Vec3(support.x - 1, support.y, support.z);
        if (u.equals("EAST")) return new Vec3(support.x + 1, support.y, support.z);
        return null;
    }

    void onPreMotion(PlayerState state) {
        if (!bridging || state == null) return;
        Entity player = client.getPlayer();
        if (player == null) return;
        state.yaw = player.getYaw();
        state.pitch = player.getPitch();
    }

    void setRotationTarget(float targetYaw, float targetPitch, long duration) {
        Entity player = client.getPlayer();
        if (player == null) return;
        rotationStartYaw = player.getYaw();
        rotationStartPitch = player.getPitch();
        rotationTargetYaw = rotationStartYaw + wrapAngle(targetYaw - rotationStartYaw);
        rotationTargetPitch = clamp(targetPitch, -90.0f, 90.0f);
        rotationStartedAt = client.time();
        rotationDuration = mMax(1L, duration);
        rotationActive = true;
    }

    void applySmoothedRotation() {
        if (!rotationActive) return;
        Entity player = client.getPlayer();
        if (player == null) return;

        double progress = (double) (client.time() - rotationStartedAt) / (double) rotationDuration;
        if (progress < 0.0) progress = 0.0;
        if (progress > 1.0) progress = 1.0;

        float desiredYaw = rotationStartYaw + (rotationTargetYaw - rotationStartYaw) * (float) progress;
        float desiredPitch = rotationStartPitch + (rotationTargetPitch - rotationStartPitch) * (float) progress;
        float qYaw = quantizeFrom(rotationStartYaw, desiredYaw);
        float qPitch = quantizeFrom(rotationStartPitch, desiredPitch);

        player.setYaw(qYaw);
        player.setPitch(clamp(qPitch, -90.0f, 90.0f));
        if (progress >= 1.0) rotationActive = false;
    }

    float quantizeFrom(float origin, float value) {
        double steps = mRound((value - origin) / SENSITIVITY_QUANTUM);
        return (float) (origin + steps * SENSITIVITY_QUANTUM);
    }

    void releaseAll() {
        keybinds.setPressed("forward", false);
        keybinds.setPressed("back", false);
        keybinds.setPressed("left", false);
        keybinds.setPressed("right", false);
        keybinds.setPressed("jump", false);
        keybinds.setPressed("use", false);
        keybinds.setPressed("sneak", false);
        keybinds.setPressed("sprint", false);
        rightClickStopArmed = false;
        client.setForward(0);
        client.setStrafe(0);
        client.setJump(false);
        client.setSneak(false);
        client.setSprinting(false);
    }

    float wrapAngle(float angle) {
        while (angle > 180.0f) angle -= 360.0f;
        while (angle < -180.0f) angle += 360.0f;
        return angle;
    }

    float clamp(float value, float min, float max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }

    String debugPrefix() {
        return "&7[&d" + modeName() + "&7]&r ";
    }

    void debugLog(String msg) {
        if (!debug || !dbgTake()) return;
        dbgAppend(debugPrefix() + "&7" + msg);
    }

    void debugWarn(String msg) {
        if (!debug || !dbgTake()) return;
        dbgAppend(debugPrefix() + "&e" + msg);
    }

    void debugForce(String msg, String color) {
        if (debug) dbgAppend(debugPrefix() + color + msg);
    }

    void dbgAppend(String colored) {
        if (dbgBufLines == 0) dbgBufAt = client.time();
        dbgBuf = dbgBufLines == 0 ? colored : dbgBuf + "&r | &r" + colored;
        dbgBufLines++;
        if (dbgBufLines >= 5 && client.time() - dbgFlushAt >= 200) dbgFlush();
    }

    void dbgFlush() {
        if (dbgBufLines == 0) return;
        client.print(util.color(dbgBuf));
        dbgBuf = "";
        dbgBufLines = 0;
        dbgFlushAt = client.time();
    }

    void dbgFlushStale() {
        if (dbgBufLines > 0 && client.time() - dbgBufAt >= 500) dbgFlush();
    }

    boolean dbgTake() {
        long t = client.time() / 50;
        if (t != dbgTickAt) {
            dbgTickAt = t;
            dbgTickLines = 0;
        }
        if (dbgTickLines >= 4) return false;
        dbgTickLines++;
        return true;
    }

    String dbgStateChar() {
        if (phase == PHASE_WALK) return "w";
        if (bridgeMode == MODE_CLUTCH) return "c";
        if (bridgeMode != MODE_SY) return "g";
        if (syState == SY_STATE_TURN) return "k";
        if (syState == SY_STATE_DRIFT) return "d";
        return "b";
    }

    void dbgRec(Entity player) {
        if (!debug) return;
        long t = client.time() / 50;
        if (t == dbgRecAt) return;
        dbgRecAt = t;
        Vec3 p = player.getPosition();
        String head = debugPrefix() + "&7R" + ((client.time() - bridgeStartMs) / 50) + " " + dbgStateChar();
        String tail = " " + r2(p.x) + "," + r2(p.y) + "," + r2(p.z)
                + " h" + r2(p.y - lastGroundY) + " g" + (player.onGround() ? 1 : 0)
                + " S" + (keybinds.isPressed("back") ? "+" : "-")
                + " J" + (keybinds.isPressed("jump") ? "+" : "-")
                + " U" + (keybinds.isMouseDown(1) ? "+" : "-");
        if (bridgeMode != MODE_SY) {
            dbgAppend(head + tail);
            return;
        }
        float yawErr = wrapAngle(player.getYaw() - syBaseYaw);
        if (yawErr < 0.0f) yawErr = -yawErr;
        dbgAppend(head
                + " y" + r2(player.getYaw())
                + tail
                + " e" + r2(yawErr)
                + " L" + r2(syLag(player)) + " C" + syCyclePlaced
                + " v" + r2(syDbgSpeed * 100) + " l" + r2(syDbgLanding));
    }

    boolean promptShown() {
        return activateAt != 0 && client.time() - activateAt >= 500;
    }

    boolean promptReady() {
        return activateAt != 0 && client.time() - activateAt >= 2000;
    }

    void updateActivation() {
        Entity player = client.getPlayer();
        if (player == null || !client.getScreen().isEmpty()) {
            clearActivation();
            return;
        }
        if (client.time() < noPromptUntil) {
            clearActivation();
            return;
        }

        Vec3 pos = player.getPosition();
        if (lastActInit) {
            double dx = pos.x - lastActX;
            double dy = pos.y - lastActY;
            double dz = pos.z - lastActZ;
            if (dx * dx + dy * dy + dz * dz > 0.0001) {
                debugActivation(player.getPitch(), "MOVING");
                clearActivation();
                lastActInit = false;
                lastActX = pos.x;
                lastActY = pos.y;
                lastActZ = pos.z;
                lastActYaw = player.getYaw();
                lastActPitch = player.getPitch();
                return;
            }
        }
        lastActX = pos.x;
        lastActY = pos.y;
        lastActZ = pos.z;
        lastActInit = true;

        float curYaw = player.getYaw();
        float curPitch = player.getPitch();
        if (hideOnLook && lastActLookInit) {
            if (mAbs(curYaw - lastActYaw) > 0.01f || mAbs(curPitch - lastActPitch) > 0.01f) {
                debugActivation(curPitch, "LOOK");
                clearActivation();
                lastActLookInit = false;
                lastActYaw = curYaw;
                lastActPitch = curPitch;
                lastActLookInit = true;
                return;
            }
        }
        lastActYaw = curYaw;
        lastActPitch = curPitch;
        lastActLookInit = true;

        if (isAimingForBridge(player)) {
            if (activateAt == 0) activateAt = client.time();
            promptRgb = promptReady() ? 0x55FF55 : 0xFF5555;
        } else {
            debugActivation(curPitch, "AIM");
            clearActivation();
        }
    }

    /** Debug: 每 1 秒输出一次激活失败原因（仅 Debug 开启时）。 */
    long dbgActAt = 0;

    void debugActivation(float pitch, String reason) {
        if (!debug) return;
        long now = client.time();
        if (now - dbgActAt < 1000) return;
        dbgActAt = now;
        float base = basePitch();
        boolean pitchOk = pitch >= base - 2.0f && pitch <= base + 2.0f;
        Object[] hit = client.raycastBlock(4.5);
        boolean hitOk = hit != null && hit.length >= 3 && hit[0] != null;
        client.print(util.color("&7[&dNB&7] &c" + reason + " &7pitch=" + String.format("%.1f", pitch)
                + " base=" + String.format("%.1f", base) + " pitchOk=" + pitchOk + " hit=" + hitOk + " mode=" + modeName()));
    }

    boolean isAimingForBridge(Entity player) {
        float pitch = player.getPitch();
        float base = basePitch();
        if (pitch < base - 2.0f || pitch > base + 2.0f) return false;
        Object[] hit = client.raycastBlock(4.5);
        if (hit == null || hit.length < 3) return false;
        if (hit[0] == null) return false;
        aimPos = posFromVec((Vec3) hit[0]);
        aimFace = 1;
        return aimPos != null;
    }

    void clearActivation() {
        activateAt = 0;
        aimPos = null;
        aimFace = -1;
    }

    void updateActivatePromptFade() {
        boolean show = promptShown();
        long now = client.time();
        long elapsed = promptFadeLastAt == 0 ? 0 : mMin(100, now - promptFadeLastAt);
        promptFadeLastAt = now;
        float step = elapsed / 200.0f;
        promptAlpha += show ? step : -step;
        if (promptAlpha < 0) promptAlpha = 0;
        if (promptAlpha > 1) promptAlpha = 1;
    }

    void drawActivatePrompt() {
        if (promptAlpha < 0.05f) return;
        int[] display = client.getDisplaySize();
        if (display == null || display.length < 2) return;

        String text = "Activate?";
        int alpha = (int) (promptAlpha * 255.0f);
        if (alpha < 16) alpha = 16;
        int color = (alpha << 24) | promptRgb;
        float x = display[0] / 2.0f - render.getFontWidth(text) / 2.0f;
        float y = display[1] / 2.0f + 10.0f;
        render.text(text, x, y, 1.0f, color, true);
    }

    void drawBridgeCount() {
        if (!showCount) return;
        int[] display = client.getDisplaySize();
        if (display == null || display.length < 2) return;
        if (countLabel == null || countLabelValue != bridgeCount || countLabelMode != bridgeMode) {
            countLabel = modeName() + " " + bridgeCount;
            countLabelValue = bridgeCount;
            countLabelMode = bridgeMode;
            countLabelWidth = render.getFontWidth(countLabel);
        }
        render.text(countLabel, display[0] / 2.0f - countLabelWidth / 2.0f, display[1] / 2.0f + 20.0f, 1.0f, 0xFFFFFFFF, true);
    }

    void drawActivationFace(int[] pos, int face) {
        Vec3 cam = render.getPosition();
        if (cam == null) return;

        double px = pos[0], py = pos[1], pz = pos[2];
        double yMin = py + ACT_HEIGHT_MIN;
        double yMax = py + ACT_HEIGHT_MAX;
        double aMin = ACT_ACROSS_MIN;
        double aMax = ACT_ACROSS_MAX;
        double[][] v = new double[4][3];

        if (face == 5) {
            double x = px + 1.005;
            v[0] = new double[]{x, yMin, pz + aMin};
            v[1] = new double[]{x, yMin, pz + aMax};
            v[2] = new double[]{x, yMax, pz + aMax};
            v[3] = new double[]{x, yMax, pz + aMin};
        } else if (face == 4) {
            double x = px - 0.005;
            v[0] = new double[]{x, yMin, pz + 1 - aMax};
            v[1] = new double[]{x, yMin, pz + 1 - aMin};
            v[2] = new double[]{x, yMax, pz + 1 - aMin};
            v[3] = new double[]{x, yMax, pz + 1 - aMax};
        } else if (face == 3) {
            double z = pz + 1.005;
            v[0] = new double[]{px + 1 - aMax, yMin, z};
            v[1] = new double[]{px + 1 - aMin, yMin, z};
            v[2] = new double[]{px + 1 - aMin, yMax, z};
            v[3] = new double[]{px + 1 - aMax, yMax, z};
        } else if (face == 2) {
            double z = pz - 0.005;
            v[0] = new double[]{px + aMin, yMin, z};
            v[1] = new double[]{px + aMax, yMin, z};
            v[2] = new double[]{px + aMax, yMax, z};
            v[3] = new double[]{px + aMin, yMax, z};
        } else if (face == 1) {
            double y = py + 1.005;
            v[0] = new double[]{px + aMin, y, pz + aMin};
            v[1] = new double[]{px + aMax, y, pz + aMin};
            v[2] = new double[]{px + aMax, y, pz + aMax};
            v[3] = new double[]{px + aMin, y, pz + aMax};
        } else {
            double y = py - 0.005;
            v[0] = new double[]{px + aMin, y, pz + aMin};
            v[1] = new double[]{px + aMax, y, pz + aMin};
            v[2] = new double[]{px + aMax, y, pz + aMax};
            v[3] = new double[]{px + aMin, y, pz + aMax};
        }

        int r = (promptRgb >> 16) & 0xFF;
        int g = (promptRgb >> 8) & 0xFF;
        int b = promptRgb & 0xFF;
        int fillAlpha = (int) (60.0f * promptAlpha);
        int lineAlpha = (int) (220.0f * promptAlpha);
        if (fillAlpha < 4) fillAlpha = 4;
        if (lineAlpha < 16) lineAlpha = 16;

        gl.push();
        gl.blend(true);
        gl.texture2d(false);
        gl.alpha(false);
        gl.cull(false);
        gl.depth(false);
        gl.depthMask(false);
        gl.translate(-cam.x, -cam.y, -cam.z);

        gl.color(r, g, b, fillAlpha);
        gl.begin(7);
        for (int i = 0; i < 4; i++) gl.vertex3(v[i][0], v[i][1], v[i][2]);
        gl.end();

        gl.lineWidth(2.0f);
        gl.color(r, g, b, lineAlpha);
        gl.begin(2);
        for (int i = 0; i < 4; i++) gl.vertex3(v[i][0], v[i][1], v[i][2]);
        gl.end();
        gl.lineWidth(1.0f);

        gl.depthMask(true);
        gl.depth(true);
        gl.cull(true);
        gl.alpha(true);
        gl.texture2d(true);
        gl.blend(false);
        gl.resetColor();
        gl.pop();
    }

    int faceFromName(String name) {
        if (name == null) return -1;
        String u = name.toUpperCase();
        if (u.equals("DOWN")) return 0;
        if (u.equals("UP")) return 1;
        if (u.equals("NORTH")) return 2;
        if (u.equals("SOUTH")) return 3;
        if (u.equals("WEST")) return 4;
        if (u.equals("EAST")) return 5;
        return -1;
    }

    int[] posFromVec(Vec3 vec) {
        return new int[]{floor(vec.x), floor(vec.y), floor(vec.z)};
    }

    int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }

    boolean isPlaceableBlock(ItemStack s) {
        if (s == null || !s.isBlock || s.name == null) return false;
        String n = s.name.toLowerCase();
        if (n.contains("slab") || n.contains("stairs")) return false;
        return true;
    }

    int heldBlockCount() {
        Entity player = client.getPlayer();
        if (player == null) return 0;
        ItemStack held = player.getHeldItem();
        if (!isPlaceableBlock(held) || held.stackSize <= 0) return 0;
        return held.stackSize;
    }

    int totalBlocks() {
        int total = 0;
        for (int i = 0; i < 9; i++) {
            ItemStack s = inventory.getStackInSlot(i);
            if (isPlaceableBlock(s) && s.stackSize > 0) {
                total += s.stackSize;
            }
        }
        return total;
    }

    int findBlockSlot() {
        int best = -1;
        int bestCount = 0;
        for (int i = 0; i < 9; i++) {
            ItemStack s = inventory.getStackInSlot(i);
            if (!isPlaceableBlock(s) || s.stackSize <= 0) continue;
            if (s.stackSize > bestCount) {
                best = i;
                bestCount = s.stackSize;
            }
        }
        return best;
    }

    boolean ensureBlock() {
        if (heldBlockCount() > 0) return true;
        if (!autoSwitch) return false;
        int slot = findBlockSlot();
        if (slot < 0) return false;
        inventory.setSlot(slot);
        return true;
    }

    boolean isAirBlock(Vec3 pos) {
        Block b = world.getBlockAt(new Vec3(Math.floor(pos.x), Math.floor(pos.y), Math.floor(pos.z)));
        if (b == null || b.name == null) return true;
        String n = b.name;
        if (n.startsWith("minecraft:")) n = n.substring(10);
        return n.equals("air") || n.equals("cave_air") || n.equals("void_air");
    }

    boolean isAtEdge() {
        Entity player = client.getPlayer();
        if (player == null) return false;
        Vec3 feet = player.getPosition();
        float yaw = (float) mToRad(player.getYaw());
        double fx = -mSin(yaw);
        double fz = mCos(yaw);
        Vec3 sample = new Vec3(feet.x - fx * 0.3, lastGroundY - 0.5, feet.z - fz * 0.3);
        return isAirBlock(sample);
    }


    // === math / helper wrappers (mirror RavenB4 ScriptDefaults semantics) ===
    static double mAbs(double v) { return Math.abs(v); }
    static float mAbs(float v) { return Math.abs(v); }
    static int mAbs(int v) { return Math.abs(v); }
    static long mAbs(long v) { return Math.abs(v); }

    static double mMax(double a, double b) { return Math.max(a, b); }
    static float mMax(float a, float b) { return Math.max(a, b); }
    static int mMax(int a, int b) { return Math.max(a, b); }
    static long mMax(long a, long b) { return Math.max(a, b); }

    static double mMin(double a, double b) { return Math.min(a, b); }
    static float mMin(float a, float b) { return Math.min(a, b); }
    static int mMin(int a, int b) { return Math.min(a, b); }
    static long mMin(long a, long b) { return Math.min(a, b); }

    static long mRound(double v) { return Math.round(v); }
    static int mRound(float v) { return Math.round(v); }
    static double mToRad(double v) { return Math.toRadians(v); }
    static double mSin(double v) { return Math.sin(v); }
    static double mCos(double v) { return Math.cos(v); }


    // ------------------------------------------------------------------
    // === RavenB4 API adaptation layer ===
    // ------------------------------------------------------------------

    private final class ModulesApi {
        String scriptName() {
            return scriptName;
        }

        void registerDescription(String description) {
        }

        void registerButton(String name, boolean defaultValue) {
        }

        void registerSlider(String name, String empty, int value, String[] options) {
        }

        boolean getButton(String moduleName, String name) {
            if (normalize(moduleName).equals(normalize(scriptName))) {
                String normalized = normalize(name);
                if (normalized.equals("debug")) return debugProperty.getValue();
                if (normalized.equals("hideonlook")) return hideOnLookProperty.getValue();
                if (normalized.equals("autoswitch")) return autoSwitchProperty.getValue();
                if (normalized.equals("showcount")) return showCountProperty.getValue();
                if (normalized.equals("extraclicks")) return extraClicksProperty.getValue();
            }
            return false;
        }

        double getSlider(String moduleName, String name) {
            if (normalize(moduleName).equals(normalize(scriptName))) {
                if (normalize(name).equals("mode")) return modeProperty.getValue();
            }
            return 0;
        }

        private Module getModule(String moduleName) {
            if (moduleName == null || Myau.moduleManager == null) return null;
            return Myau.moduleManager.getModule(moduleName);
        }

        boolean isEnabled(String moduleName) {
            Module module = getModule(moduleName);
            return module != null && module.isEnabled();
        }

        void enable(String moduleName) {
            Module module = getModule(moduleName);
            if (module != null) module.setEnabled(true);
        }

        void disable(String moduleName) {
            Module module = getModule(moduleName);
            if (module != null) module.setEnabled(false);
        }
    }

    private final class ClientApi {
        Entity getPlayer() {
            return mc.thePlayer == null ? null : Entity.convert(mc.thePlayer);
        }

        long time() {
            return System.currentTimeMillis();
        }

        void setSneak(boolean sneak) {
            if (mc.thePlayer != null && mc.thePlayer.movementInput != null) mc.thePlayer.movementInput.sneak = sneak;
        }

        void setJump(boolean jump) {
            if (mc.thePlayer != null && mc.thePlayer.movementInput != null) mc.thePlayer.movementInput.jump = jump;
        }

        void setForward(float forward) {
            if (mc.thePlayer != null && mc.thePlayer.movementInput != null) mc.thePlayer.movementInput.moveForward = forward;
        }

        void setStrafe(float strafe) {
            if (mc.thePlayer != null && mc.thePlayer.movementInput != null) mc.thePlayer.movementInput.moveStrafe = strafe;
        }

        void setSprinting(boolean sprinting) {
            if (mc.thePlayer != null) mc.thePlayer.setSprinting(sprinting);
        }

        Vec3 getMotion() {
            return mc.thePlayer == null ? new Vec3(0.0, 0.0, 0.0) : new Vec3(mc.thePlayer.motionX, mc.thePlayer.motionY, mc.thePlayer.motionZ);
        }

        String getScreen() {
            return mc.currentScreen == null ? "" : mc.currentScreen.getClass().getSimpleName();
        }

        int[] getDisplaySize() {
            ScaledResolution scaled = new ScaledResolution(mc);
            return new int[]{scaled.getScaledWidth(), scaled.getScaledHeight(), scaled.getScaleFactor()};
        }

        void print(String message) {
            ChatUtil.sendRaw(message);
        }

        Object[] raycastBlock(double distance) {
            if (mc.thePlayer == null || mc.theWorld == null) return null;
            // 运行中用脚本自己的目标角度算射线：Myau 的 silent-rotation 下
            // mc.thePlayer.rotationYaw/Pitch 仍是玩家相机视角，不是脚本朝向。
            float yaw = bridging ? rotationTargetYaw : mc.thePlayer.rotationYaw;
            float pitch = bridging ? rotationTargetPitch : mc.thePlayer.rotationPitch;
            MovingObjectPosition mop = RotationUtil.rayTrace(yaw, pitch, distance, 1.0f);
            if (mop == null || mop.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK || mop.getBlockPos() == null) return null;
            Vec3 pos = new Vec3(mop.getBlockPos());
            Vec3 offset = new Vec3(mop.hitVec.xCoord - pos.x, mop.hitVec.yCoord - pos.y, mop.hitVec.zCoord - pos.z);
            return new Object[]{pos, offset, mop.sideHit.name()};
        }

        /** 直接向指定 support 面放块（不依赖 mc.objectMouseOver）。 */
        boolean placeBlock(Vec3 supportPos, String side, Vec3 hitAbs) {
            if (mc.thePlayer == null || mc.theWorld == null || mc.playerController == null
                    || supportPos == null || side == null || hitAbs == null) return false;
            EnumFacing facing = enumFacing(side, EnumFacing.UP);
            BlockPos pos = new BlockPos((int) Math.floor(supportPos.x), (int) Math.floor(supportPos.y), (int) Math.floor(supportPos.z));
            net.minecraft.util.Vec3 hit = new net.minecraft.util.Vec3(hitAbs.x, hitAbs.y, hitAbs.z);
            return mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem(), pos, facing, hit);
        }

        void swing() {
            if (mc.thePlayer == null) return;
            mc.thePlayer.swingItem();
            if (mc.thePlayer.sendQueue != null) {
                mc.thePlayer.sendQueue.addToSendQueue(new net.minecraft.network.play.client.C0APacketAnimation());
            }
            if (mc.getItemRenderer() != null) mc.getItemRenderer().resetEquippedProgress();
        }
    }

    private final class InventoryApi {
        int getSlot() {
            return mc.thePlayer == null ? 0 : mc.thePlayer.inventory.currentItem;
        }

        void setSlot(int slot) {
            if (mc.thePlayer != null && slot >= 0 && slot <= 8) mc.thePlayer.inventory.currentItem = slot;
        }

        ItemStack getStackInSlot(int slot) {
            if (mc.thePlayer == null || slot < 0 || slot >= mc.thePlayer.inventory.getSizeInventory()) return null;
            return ItemStack.convert(mc.thePlayer.inventory.getStackInSlot(slot));
        }
    }

    private final class KeybindsApi {
        boolean isPressed(String key) {
            KeyBinding binding = binding(key);
            return binding != null && binding.isKeyDown();
        }

        void setPressed(String key, boolean pressed) {
            KeyBinding binding = binding(key);
            if (binding == null) return;
            int code = binding.getKeyCode();
            KeyBinding.setKeyBindState(code, pressed);
            try {
                ((IAccessorKeyBinding) binding).setPressed(pressed);
            } catch (Throwable ignored) {
            }
        }

        int getKeycode(String key) {
            KeyBinding binding = binding(key);
            return binding == null ? -1 : binding.getKeyCode();
        }

        boolean isMouseDown(int mouseButton) {
            return Mouse.isButtonDown(mouseButton);
        }

        boolean isKeyDown(int keyCode) {
            if (keyCode < 0) return Mouse.isButtonDown(keyCode + 100);
            return Keyboard.isKeyDown(keyCode);
        }

        void rightClick() {
            if (mc.thePlayer == null) return;
            try {
                // Faithful to RavenB4's PlayerUtils.rightClickMouse(): invokes vanilla
                // Minecraft#rightClickMouse(), which runs the full place/interact flow.
                ((IAccessorMinecraft) mc).setRightClickDelayTimer(0);
                ((IAccessorMinecraft) mc).callRightClickMouse();
            } catch (Throwable t) {
                if (mc.playerController != null && mc.theWorld != null && mc.objectMouseOver != null
                        && mc.objectMouseOver.getBlockPos() != null && mc.objectMouseOver.sideHit != null) {
                    mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem(),
                            mc.objectMouseOver.getBlockPos(), mc.objectMouseOver.sideHit, mc.objectMouseOver.hitVec);
                }
            }
        }

        private KeyBinding binding(String key) {
            if (key == null || mc.gameSettings == null) return null;
            String normalized = normalize(key);
            switch (normalized) {
                case "forward": return mc.gameSettings.keyBindForward;
                case "back": return mc.gameSettings.keyBindBack;
                case "left": return mc.gameSettings.keyBindLeft;
                case "right": return mc.gameSettings.keyBindRight;
                case "jump": return mc.gameSettings.keyBindJump;
                case "sneak": return mc.gameSettings.keyBindSneak;
                case "sprint": return mc.gameSettings.keyBindSprint;
                case "attack": return mc.gameSettings.keyBindAttack;
                case "use":
                case "useitem": return mc.gameSettings.keyBindUseItem;
                case "drop": return mc.gameSettings.keyBindDrop;
                default: return null;
            }
        }
    }

    private final class WorldApi {
        boolean exists() {
            return mc.theWorld != null && mc.thePlayer != null;
        }

        Block getBlockAt(int x, int y, int z) {
            return getBlockAt(new Vec3(x, y, z));
        }

        Block getBlockAt(Vec3 pos) {
            if (mc.theWorld == null) return new Block(Blocks.air, new BlockPos((int) Math.floor(pos.x), (int) Math.floor(pos.y), (int) Math.floor(pos.z)));
            BlockPos bp = new BlockPos((int) Math.floor(pos.x), (int) Math.floor(pos.y), (int) Math.floor(pos.z));
            return new Block(mc.theWorld.getBlockState(bp), bp);
        }
    }

    private final class RenderApi {
        Vec3 getPosition() {
            if (mc.getRenderManager() != null) {
                return new Vec3(mc.getRenderManager().viewerPosX, mc.getRenderManager().viewerPosY, mc.getRenderManager().viewerPosZ);
            }
            if (mc.getRenderViewEntity() == null) return new Vec3(0.0, 0.0, 0.0);
            net.minecraft.entity.Entity entity = mc.getRenderViewEntity();
            float partial = 1.0f;
            try {
                partial = ((IAccessorMinecraft) mc).getTimer().renderPartialTicks;
            } catch (Throwable ignored) {
            }
            return new Vec3(entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * partial,
                    entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * partial,
                    entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * partial);
        }

        int getFontWidth(String text) {
            return mc.fontRendererObj == null ? 0 : mc.fontRendererObj.getStringWidth(text);
        }

        void text(String text, float x, float y, float scale, int color, boolean shadow) {
            if (mc.fontRendererObj == null) return;
            GlStateManager.pushMatrix();
            if (scale != 1.0f) GlStateManager.scale(scale, scale, scale);
            mc.fontRendererObj.drawString(text, x / scale, y / scale, color, shadow);
            GlStateManager.popMatrix();
        }
    }

    private static final class GlApi {
        void push() { GL11.glPushMatrix(); }
        void pop() { GL11.glPopMatrix(); }
        void blend(boolean value) { if (value) GlStateManager.enableBlend(); else GlStateManager.disableBlend(); }
        void texture2d(boolean value) { if (value) GlStateManager.enableTexture2D(); else GlStateManager.disableTexture2D(); }
        void alpha(boolean value) { if (value) GlStateManager.enableAlpha(); else GlStateManager.disableAlpha(); }
        void cull(boolean value) { if (value) GlStateManager.enableCull(); else GlStateManager.disableCull(); }
        void depth(boolean value) { if (value) GlStateManager.enableDepth(); else GlStateManager.disableDepth(); }
        void depthMask(boolean value) { GlStateManager.depthMask(value); }
        void translate(double x, double y, double z) { GL11.glTranslated(x, y, z); }
        void color(int r, int g, int b, int a) { GlStateManager.color(r / 255.0f, g / 255.0f, b / 255.0f, a / 255.0f); }
        void color(float r, float g, float b, float a) { GlStateManager.color(norm(r), norm(g), norm(b), norm(a)); }
        void begin(int mode) { GL11.glBegin(mode); }
        void end() { GL11.glEnd(); }
        void vertex3(double x, double y, double z) { GL11.glVertex3d(x, y, z); }
        void lineWidth(float width) { GL11.glLineWidth(width); }
        void resetColor() { GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f); }
        private static float norm(float v) { return v > 1.0f ? v / 255.0f : v; }
    }

    private static final class UtilApi {
        String color(String message) {
            return ChatColors.formatColor(message);
        }
    }

    private static final class Entity {
        final net.minecraft.entity.Entity entity;
        final boolean isPlayer;
        final boolean isUser;

        Entity(net.minecraft.entity.Entity entity) {
            this.entity = entity;
            this.isPlayer = entity instanceof EntityPlayer;
            this.isUser = entity != null && mc.thePlayer != null && entity.getUniqueID().equals(mc.thePlayer.getUniqueID());
        }

        static Entity convert(net.minecraft.entity.Entity entity) {
            return entity == null ? null : new Entity(entity);
        }

        ItemStack getHeldItem() {
            if (!(entity instanceof EntityLivingBase)) return null;
            return ItemStack.convert(((EntityLivingBase) entity).getHeldItem());
        }

        Vec3 getPosition() { return entity == null ? null : new Vec3(entity.posX, entity.posY, entity.posZ); }
        float getYaw() { return entity == null ? 0.0f : entity.rotationYaw; }
        float getPitch() { return entity == null ? 0.0f : entity.rotationPitch; }
        boolean onGround() { return entity != null && entity.onGround; }
        void setYaw(float yaw) { if (entity != null) entity.rotationYaw = yaw; }
        void setPitch(float pitch) { if (entity != null) entity.rotationPitch = pitch; }
    }

    private static final class ItemStack {
        final net.minecraft.item.ItemStack itemStack;
        final String name;
        final int stackSize;
        final boolean isBlock;

        ItemStack(net.minecraft.item.ItemStack itemStack) {
            this.itemStack = itemStack;
            if (itemStack == null) {
                this.name = "";
                this.stackSize = 0;
                this.isBlock = false;
                return;
            }
            Item item = itemStack.getItem();
            this.isBlock = item instanceof ItemBlock;
            String registry = item.getRegistryName();
            this.name = registry == null ? "" : (registry.startsWith("minecraft:") ? registry.substring(10) : registry);
            this.stackSize = itemStack.stackSize;
        }

        static ItemStack convert(net.minecraft.item.ItemStack stack) {
            return stack == null ? null : new ItemStack(stack);
        }
    }

    private static final class Block {
        final String name;

        Block(net.minecraft.block.Block block, BlockPos pos) {
            this(block == null ? Blocks.air.getDefaultState() : block.getDefaultState(), pos);
        }

        Block(net.minecraft.block.state.IBlockState state, BlockPos pos) {
            net.minecraft.block.Block block = state == null ? Blocks.air : state.getBlock();
            String registry = block.getRegistryName();
            String n = registry == null ? "air" : (registry.startsWith("minecraft:") ? registry.substring(10) : registry);
            this.name = n;
        }
    }

    private static final class Vec3 {
        double x;
        double y;
        double z;

        Vec3(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        Vec3(BlockPos pos) {
            this(pos.getX(), pos.getY(), pos.getZ());
        }

        static Vec3 convert(BlockPos pos) {
            return pos == null ? null : new Vec3(pos);
        }

        static BlockPos getBlockPos(Vec3 vec) {
            return new BlockPos(vec.x, vec.y, vec.z);
        }
    }

    private static final class PlayerState {
        double x;
        double y;
        double z;
        float yaw;
        float pitch;
        boolean onGround;

        PlayerState(UpdateEvent event) {
            if (mc.thePlayer != null) {
                this.x = mc.thePlayer.posX;
                this.y = mc.thePlayer.posY;
                this.z = mc.thePlayer.posZ;
                this.onGround = mc.thePlayer.onGround;
            }
            this.yaw = event.getNewYaw();
            this.pitch = event.getNewPitch();
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase().replace("-", "").replace("_", "").replace(" ", "");
    }

    private static EnumFacing enumFacing(String name, EnumFacing fallback) {
        if (name == null) return fallback;
        try {
            return EnumFacing.valueOf(name.toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

}
