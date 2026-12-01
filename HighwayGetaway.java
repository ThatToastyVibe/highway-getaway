import javax.sound.sampled.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public class HighwayGetaway extends JPanel implements ActionListener, KeyListener, MouseListener, MouseMotionListener {

    // Window & 2-Lane Highway Constants
    private static final int WIDTH = 480;
    private static final int HEIGHT = 720;
    private static final int ROAD_CENTER_X = WIDTH / 2;
    private static final int LANE_OFFSET = 58;
    private static final int PLAYER_Y = 485;
    private static final Path SAVE_FILE = Path.of("highway_getaway_save.dat");

    // Lane Constants (-1 = Left Lane, +1 = Right Lane)
    private static final int LANE_LEFT = -1;
    private static final int LANE_RIGHT = 1;

    // Randomized Highway Scenery Themes (with themed obstacle names & traffic palettes)
    private enum HighwayTheme {
        FOREST(
                "FOREST HIGHWAY",
                new Color(22, 52, 36), new Color(38, 43, 52),
                new Color(226, 232, 240), new Color(250, 204, 21),
                "SMASHED INTO A FALLEN LOG!",
                new Color[]{new Color(185, 28, 28), new Color(180, 83, 9), new Color(55, 65, 81), new Color(203, 213, 225)}
        ),
        DESERT(
                "MOJAVE DESERT",
                new Color(161, 98, 42), new Color(54, 48, 46),
                new Color(254, 243, 199), new Color(245, 158, 11),
                "CRASHED INTO A BOULDER!",
                new Color[]{new Color(194, 65, 12), new Color(202, 138, 4), new Color(153, 27, 27), new Color(214, 211, 209)}
        ),
        MIDNIGHT(
                "MIDNIGHT NEON",
                new Color(13, 16, 33), new Color(24, 28, 48),
                new Color(56, 189, 248), new Color(236, 72, 153),
                "HIT A NEON BARRICADE!",
                new Color[]{new Color(147, 51, 234), new Color(219, 39, 119), new Color(14, 165, 233), new Color(226, 232, 240)}
        ),
        COASTAL(
                "COASTAL HIGHWAY",
                new Color(212, 178, 122), new Color(45, 52, 64),
                new Color(255, 255, 255), new Color(250, 204, 21),
                "WRECKED ON COASTAL DEBRIS!",
                new Color[]{new Color(239, 68, 68), new Color(234, 179, 8), new Color(20, 184, 166), new Color(241, 245, 249)}
        );

        final String label;
        final Color shoulderColor;
        final Color roadColor;
        final Color edgeStripeColor;
        final Color centerDashColor;
        final String obstacleCrashMessage;
        final Color[] trafficColors;

        HighwayTheme(String label, Color shoulderColor, Color roadColor, Color edgeStripeColor,
                     Color centerDashColor, String obstacleCrashMessage, Color[] trafficColors) {
            this.label = label;
            this.shoulderColor = shoulderColor;
            this.roadColor = roadColor;
            this.edgeStripeColor = edgeStripeColor;
            this.centerDashColor = centerDashColor;
            this.obstacleCrashMessage = obstacleCrashMessage;
            this.trafficColors = trafficColors;
        }
    }

    // Unlockable Getaway Cars
    private enum CarModel {
        RUSTBUCKET("Street Coupe", 0, new Color(249, 115, 22), 0.38, 24.0, 145),
        INTERCEPTOR("V8 Muscle", 1500, new Color(239, 68, 68), 0.46, 29.0, 170),
        DRIFTER("JDM Tuner", 5000, new Color(168, 85, 247), 0.56, 33.0, 195),
        HYPERCAR("Apex Supercar", 15000, new Color(234, 179, 8), 0.68, 38.0, 235);

        final String name;
        final int cost;
        final Color color;
        final double steerSnap;
        final double copPushback;
        final int nitroDuration;

        CarModel(String name, int cost, Color color, double steerSnap, double copPushback, int nitroDuration) {
            this.name = name;
            this.cost = cost;
            this.color = color;
            this.steerSnap = steerSnap;
            this.copPushback = copPushback;
            this.nitroDuration = nitroDuration;
        }
    }

    // Hazard Types
    private enum HazardKind {
        ONCOMING_CAR,
        THEMED_OBSTACLE
    }

    // Player & Pursuit State
    private int playerLane = LANE_LEFT;
    private double visualPlayerX = getLaneCenterX(LANE_LEFT);
    private double baseSpeed = 6.8;
    private double roadScrollY = 0.0;
    private int score = 0;
    private int highScore = 0;
    private int totalCash = 0;
    private int runCash = 0;
    private HighwayTheme currentTheme = HighwayTheme.FOREST;

    // Wanted Level (1 to 5 stars) & Offscreen Cop Vehicle Tier
    private int wantedLevel = 1;
    private int displayedCopTier = 1;

    // Anti-Hold / Anti-Spam Input Guard
    private boolean leftKeyDown = false;
    private boolean rightKeyDown = false;
    private Point mousePos = new Point(-1, -1);

    // Cash Streak Multiplier (10 pickups per tier, max 6x)
    private int cashStreak = 0;
    private int cashMultiplier = 1;

    // Police Pursuit
    private double copCarY = HEIGHT + 95;
    private double copRiseSpeed = 0.40;
    private int lightbarPulse = 0;

    // Nitro Boost & Post-Nitro Traffic Grace Period
    private int nitroFrames = 0;
    private int postNitroGraceFrames = 0;

    // One-Hit Protection Consumables (refreshed each run if unlocked)
    private boolean hasOffroadTires = false;
    private boolean hasAutoRepair = false;
    private boolean hasGetOutOfJail = false;

    // Persistent Garage Upgrades
    private boolean ownNitroTanks = false;      // $250
    private boolean ownGoldBars = false;        // $750
    private boolean ownRadarDetector = false;   // $1,800
    private boolean ownDiamonds = false;        // $3,500
    private boolean ownTurboCharger = false;    // $6,000
    private boolean ownOffroadTires = false;    // $7,500 (1 Free Obstacle Hit)
    private boolean ownAutoRepairKit = false;   // $9,500 (1 Free Car Crash)
    private boolean ownJailFreeCard = false;    // $12,500 (1 Cop Escape)

    // Car Ownership & Selection
    private final boolean[] ownedCars = {true, false, false, false};
    private CarModel selectedCar = CarModel.RUSTBUCKET;

    // UI Screen State
    private enum GameState { START, PLAYING, PAUSED, GAME_OVER, GARAGE, CARS }
    private GameState state = GameState.START;
    private GameState returnStateAfterShop = GameState.START;
    private String gameOverReason = "";

    // Clickable Button Hitboxes
    private final Rectangle btnStartDrive = new Rectangle(90, 342, 300, 44);
    private final Rectangle btnStartGarage = new Rectangle(90, 398, 144, 38);
    private final Rectangle btnStartCars = new Rectangle(246, 398, 144, 38);

    private final Rectangle btnHudPause = new Rectangle(WIDTH - 46, 76, 32, 28);

    private final Rectangle btnPauseResume = new Rectangle(115, 285, 250, 44);
    private final Rectangle btnPauseRestart = new Rectangle(115, 343, 250, 44);
    private final Rectangle btnPauseTitle = new Rectangle(115, 401, 250, 44);

    private final Rectangle btnOverRetry = new Rectangle(100, 330, 280, 44);
    private final Rectangle btnOverGarage = new Rectangle(100, 386, 134, 40);
    private final Rectangle btnOverCars = new Rectangle(246, 386, 134, 40);
    private final Rectangle btnOverTitle = new Rectangle(140, 440, 200, 36);

    private final Rectangle btnShopBack = new Rectangle(22, 628, 112, 38);
    private final Rectangle btnShopSwitch = new Rectangle(146, 628, 188, 38);
    private final Rectangle btnShopDrive = new Rectangle(346, 628, 112, 38);

    // Camera Shake, Particles & Floating Callouts
    private double shakeIntensity = 0;
    private int shakeX = 0, shakeY = 0;

    private final Timer loopTimer;
    private final ArrayList<RoadHazard> hazards = new ArrayList<>();
    private final ArrayList<CashPickup> cashItems = new ArrayList<>();
    private final ArrayList<NitroPickup> nitros = new ArrayList<>();
    private final ArrayList<Particle> particles = new ArrayList<>();
    private final ArrayList<FloatingText> popups = new ArrayList<>();
    private final Random random = new Random();

    private double distanceSinceLastSpawn = 0;
    private int spawnStreakLane = LANE_LEFT;
    private int spawnStreakRemaining = 0;
    private int nitroCooldown = 240;

    private static class RoadHazard {
        final HazardKind kind;
        final int lane;
        double y;
        final int width;
        final int height;
        final int hitHalfHeight;
        final double speedMult;
        final Color bodyColor;
        boolean nearMissed = false;

        RoadHazard(HazardKind kind, int lane, double y, Color bodyColor) {
            this.kind = kind;
            this.lane = lane;
            this.y = y;
            this.bodyColor = bodyColor;
            if (kind == HazardKind.ONCOMING_CAR) {
                this.width = 44;
                this.height = 74;
                this.hitHalfHeight = 58;
                this.speedMult = 1.25;
            } else {
                this.width = 64;
                this.height = 34;
                this.hitHalfHeight = 46;
                this.speedMult = 1.0;
            }
        }
    }

    private static class CashPickup {
        int lane;
        double y;
        int value;
        int size = 22;
        boolean missed = false;

        CashPickup(int lane, double y, int value) {
            this.lane = lane;
            this.y = y;
            this.value = value;
        }
    }

    private static class NitroPickup {
        int lane;
        double y;
        double pulsePhase = 0;

        NitroPickup(int lane, double y) {
            this.lane = lane;
            this.y = y;
        }
    }

    private static class Particle {
        double x, y, vx, vy;
        int life, maxLife, size;
        Color color;

        Particle(double x, double y, double vx, double vy, int life, int size, Color color) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.life = life;
            this.maxLife = life;
            this.size = size;
            this.color = color;
        }
    }

    private static class FloatingText {
        String text;
        double x, y;
        int life, maxLife;
        Color color;

        FloatingText(String text, double x, double y, Color color) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.life = 48;
            this.maxLife = 48;
            this.color = color;
        }
    }

    public HighwayGetaway() {
        setPreferredSize(new Dimension(WIDTH, HEIGHT));
        setBackground(new Color(22, 52, 36));
        setFocusable(true);
        addKeyListener(this);
        addMouseListener(this);
        addMouseMotionListener(this);

        // Prevent stuck keys and auto-pause if the player clicks away from the game window
        addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                leftKeyDown = false;
                rightKeyDown = false;
                if (state == GameState.PLAYING) {
                    state = GameState.PAUSED;
                }
            }
        });

        AudioEngine.init();
        loadProgress();
        pickRandomTheme();
        state = GameState.START;

        loopTimer = new Timer(16, this);
        loopTimer.start();
    }

    private static double getLaneCenterX(int lane) {
        return ROAD_CENTER_X + (lane * LANE_OFFSET);
    }

    private static Color getCashColor(int value) {
        if (value == 10) return new Color(56, 189, 248);
        if (value == 5) return new Color(250, 204, 21);
        return new Color(74, 222, 128);
    }

    private void pickRandomTheme() {
        HighwayTheme[] themes = HighwayTheme.values();
        HighwayTheme next = themes[random.nextInt(themes.length)];
        if (themes.length > 1 && next == currentTheme) {
            next = themes[(next.ordinal() + 1) % themes.length];
        }
        currentTheme = next;
    }

    private void returnToTitle() {
        hazards.clear();
        cashItems.clear();
        nitros.clear();
        particles.clear();
        popups.clear();

        nitroFrames = 0;
        postNitroGraceFrames = 0;
        copCarY = HEIGHT + 95;
        playerLane = LANE_LEFT;
        visualPlayerX = getLaneCenterX(LANE_LEFT);
        leftKeyDown = false;
        rightKeyDown = false;
        shakeIntensity = 0;

        pickRandomTheme();
        state = GameState.START;
        AudioEngine.playClick();
        updateCursor();
    }

    private void startNewRun(boolean keepCurrentTheme) {
        hazards.clear();
        cashItems.clear();
        nitros.clear();
        particles.clear();
        popups.clear();

        if (!keepCurrentTheme) {
            pickRandomTheme();
        }
        playerLane = LANE_LEFT;
        visualPlayerX = getLaneCenterX(LANE_LEFT);
        leftKeyDown = false;
        rightKeyDown = false;

        baseSpeed = 6.8;
        roadScrollY = 0.0;
        score = 0;
        runCash = 0;
        cashStreak = 0;
        cashMultiplier = getBaseMultiplier();

        wantedLevel = 1;
        displayedCopTier = 1;
        copCarY = HEIGHT + 95;
        copRiseSpeed = 0.40;
        nitroFrames = 0;
        postNitroGraceFrames = 0;
        nitroCooldown = 210;
        distanceSinceLastSpawn = 0;
        spawnStreakRemaining = 0;

        hasOffroadTires = ownOffroadTires;
        hasAutoRepair = ownAutoRepairKit;
        hasGetOutOfJail = ownJailFreeCard;
        state = GameState.PLAYING;
        updateCursor();
    }

    private int getBaseMultiplier() {
        if (!ownRadarDetector) return 1;
        return ownTurboCharger ? 2 : 1;
    }

    // Higher Wanted Level distance milestones so Nitro runs don't max out too quickly
    private int calculateWantedLevel(int dist) {
        if (dist >= 30000) return 5;
        if (dist >= 18000) return 4;
        if (dist >= 10000) return 3;
        if (dist >= 4000) return 2;
        return 1;
    }

    private String getCopTierName(int tier) {
        return switch (tier) {
            case 2 -> "INTERCEPTORS INBOUND!";
            case 3 -> "UNMARKED ENFORCERS!";
            case 4 -> "SWAT VANS DEPLOYED!";
            case 5 -> "TACTICAL UNIT PURSUIT!";
            default -> "PATROL CRUISERS!";
        };
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (state == GameState.PAUSED) {
            repaint();
            return;
        }

        lightbarPulse++;
        if (state == GameState.START) {
            roadScrollY = (roadScrollY + 4.2) % 140.0;
            visualPlayerX += (getLaneCenterX(playerLane) - visualPlayerX) * 0.25;
        } else if (state == GameState.PLAYING) {
            updateGame();
        }
        updateJuice();
        repaint();
    }

    private void updateGame() {
        double targetX = getLaneCenterX(playerLane);
        visualPlayerX += (targetX - visualPlayerX) * selectedCar.steerSnap;

        double activeSpeed = baseSpeed;
        if (nitroFrames > 0) {
            nitroFrames--;
            activeSpeed = baseSpeed * 2.35;
            copCarY = Math.min(HEIGHT + 115, copCarY + 4.5);

            if (nitroFrames % 2 == 0) {
                spawnBurst(visualPlayerX, PLAYER_Y + 42, 5, 2.4, new Color(56, 189, 248));
            }
            if (nitroFrames == 0) {
                postNitroGraceFrames = 95;
            }
        } else {
            if (postNitroGraceFrames > 0) {
                postNitroGraceFrames--;
            }
            if (random.nextInt(100) < 55) {
                particles.add(new Particle(
                        visualPlayerX - 10, PLAYER_Y + 40,
                        (random.nextDouble() - 0.5) * 0.8, activeSpeed * 0.4,
                        14, 5, new Color(148, 163, 184)
                ));
            }
        }

        roadScrollY = (roadScrollY + activeSpeed) % 140.0;

        score += (int) Math.max(1, activeSpeed * 0.4);
        baseSpeed = Math.min(13.5, 6.8 + (score / 2600.0));

        // Update Wanted Level (1 to 5 stars)
        int newWanted = calculateWantedLevel(score);
        if (newWanted > wantedLevel) {
            wantedLevel = newWanted;
            popups.add(new FloatingText(wantedLevel + "★ " + getCopTierName(wantedLevel), ROAD_CENTER_X, PLAYER_Y - 65, new Color(250, 204, 21)));
            AudioEngine.playWantedUp();
        }

        // Swap pursuing vehicle models ONLY while completely offscreen below the bottom edge
        if (displayedCopTier != wantedLevel && copCarY >= HEIGHT + 55) {
            displayedCopTier = wantedLevel;
        }

        // Police creep scales gently with Wanted Level and distance
        copRiseSpeed = Math.min(1.50, 0.40 + ((wantedLevel - 1) * 0.11) + (score / 18000.0));

        if (nitroFrames <= 0) {
            copCarY -= copRiseSpeed;
            if (copCarY <= PLAYER_Y + 50) {
                if (hasGetOutOfJail) {
                    hasGetOutOfJail = false;
                    copCarY = HEIGHT + 115; // Pushes offscreen so upgraded cop tier can swap cleanly
                    triggerShake(9.5);
                    spawnBurst(ROAD_CENTER_X, PLAYER_Y + 45, 24, 5.2, new Color(250, 204, 21));
                    popups.add(new FloatingText("GET OUT OF JAIL FREE!", ROAD_CENTER_X, PLAYER_Y - 30, new Color(250, 204, 21)));
                    AudioEngine.playPowerupSave();
                } else {
                    triggerGameOver("BUSTED BY THE COPS!");
                    return;
                }
            }
        }

        distanceSinceLastSpawn += activeSpeed;
        if (distanceSinceLastSpawn >= 64) {
            distanceSinceLastSpawn = 0;
            spawnRow();
        }

        if (ownNitroTanks && nitroFrames <= 0 && postNitroGraceFrames <= 0) {
            nitroCooldown--;
            if (nitroCooldown <= 0) {
                int nLane = random.nextBoolean() ? LANE_LEFT : LANE_RIGHT;
                nitros.add(new NitroPickup(nLane, -40));
                nitroCooldown = 360 + random.nextInt(220);
            }
        }

        // Update & check Oncoming Traffic and Themed Road Obstacles
        Iterator<RoadHazard> hIt = hazards.iterator();
        while (hIt.hasNext()) {
            RoadHazard h = hIt.next();
            h.y += activeSpeed * h.speedMult;

            if (h.lane == playerLane && Math.abs(h.y - PLAYER_Y) < h.hitHalfHeight) {
                if (nitroFrames > 0) {
                    triggerShake(6.0);
                    Color shatterColor = (h.kind == HazardKind.THEMED_OBSTACLE)
                            ? currentTheme.centerDashColor
                            : new Color(251, 146, 60);
                    spawnBurst(getLaneCenterX(h.lane), h.y, 18, 5.0, shatterColor);
                    AudioEngine.playRam();
                    hIt.remove();
                    continue;
                } else if (h.kind == HazardKind.THEMED_OBSTACLE && hasOffroadTires) {
                    // Offroad Tires smash cleanly through 1 themed road obstacle per run
                    hasOffroadTires = false;
                    triggerShake(9.0);
                    spawnBurst(getLaneCenterX(h.lane), h.y, 24, 5.6, new Color(245, 158, 11));
                    popups.add(new FloatingText("OFFROAD TIRES SAVED!", ROAD_CENTER_X, PLAYER_Y - 30, new Color(245, 158, 11)));
                    AudioEngine.playPowerupSave();
                    hIt.remove();
                    continue;
                } else if (h.kind == HazardKind.ONCOMING_CAR && hasAutoRepair) {
                    // Auto Repair Kit absorbs 1 oncoming car crash per run
                    hasAutoRepair = false;
                    hazards.clear();
                    triggerShake(11.0);
                    spawnBurst(visualPlayerX, PLAYER_Y, 28, 6.5, new Color(52, 211, 153));
                    popups.add(new FloatingText("AUTO REPAIR SAVED!", ROAD_CENTER_X, PLAYER_Y - 30, new Color(52, 211, 153)));
                    AudioEngine.playPowerupSave();
                    break;
                } else {
                    String reason = (h.kind == HazardKind.THEMED_OBSTACLE)
                            ? currentTheme.obstacleCrashMessage
                            : "HEAD-ON COLLISION!";
                    triggerGameOver(reason);
                    return;
                }
            }

            if (h.y > HEIGHT + 80) hIt.remove();
        }

        // Update & check Cash Pickups (scrolls offscreen naturally & can be scooped up by pursuing cops)
        Iterator<CashPickup> cashIt = cashItems.iterator();
        while (cashIt.hasNext()) {
            CashPickup c = cashIt.next();
            c.y += activeSpeed;

            boolean collected = !c.missed && (Math.abs(c.y - PLAYER_Y) < 42) &&
                    (c.lane == playerLane || nitroFrames > 0);

            if (collected) {
                int earned = c.value * cashMultiplier;
                runCash += earned;
                totalCash += earned;
                score += earned * 5;

                if (ownRadarDetector) {
                    cashStreak++;
                    cashMultiplier = Math.min(6, getBaseMultiplier() + (cashStreak / 10));
                }

                spawnBurst(getLaneCenterX(c.lane), c.y, 8, 3.0, getCashColor(c.value));
                AudioEngine.playCash(cashMultiplier);
                cashIt.remove();
            } else {
                // Reset streak once cash slips past the player, without popping it out of existence
                if (!c.missed && c.y > PLAYER_Y + 45) {
                    c.missed = true;
                    cashStreak = 0;
                    cashMultiplier = getBaseMultiplier();
                }

                // Pursuing cop cars scoop up missed cash they drive over
                double laneCopY = (c.lane == LANE_LEFT) ? copCarY : copCarY + 12;
                boolean copPickedUp = (copCarY < HEIGHT + 65) && (c.y >= PLAYER_Y + 42) && (Math.abs(c.y - laneCopY) < 42);
                if (copPickedUp) {
                    if (!c.missed) {
                        cashStreak = 0;
                        cashMultiplier = getBaseMultiplier();
                    }
                    spawnBurst(getLaneCenterX(c.lane), c.y, 5, 2.0, getCashColor(c.value));
                    cashIt.remove();
                } else if (c.y > HEIGHT + 40) {
                    cashIt.remove();
                }
            }
        }

        // Update & check Nitro Canisters
        Iterator<NitroPickup> nIt = nitros.iterator();
        while (nIt.hasNext()) {
            NitroPickup n = nIt.next();
            n.y += activeSpeed;
            n.pulsePhase += 0.16;

            if (n.lane == playerLane && Math.abs(n.y - PLAYER_Y) < 44) {
                nitroFrames = selectedCar.nitroDuration;
                postNitroGraceFrames = 0;
                triggerShake(8.0);
                spawnBurst(visualPlayerX, PLAYER_Y, 24, 5.8, new Color(56, 189, 248));
                popups.add(new FloatingText("NITRO BOOST!", visualPlayerX, PLAYER_Y - 35, new Color(56, 189, 248)));
                AudioEngine.playNitro();
                nIt.remove();
            } else if (n.y > HEIGHT + 60) {
                nIt.remove();
            }
        }
    }

    private void spawnRow() {
        if (spawnStreakRemaining <= 0) {
            spawnStreakLane = (spawnStreakLane == LANE_LEFT) ? LANE_RIGHT : LANE_LEFT;
            spawnStreakRemaining = 3 + random.nextInt(4);
        }

        int cashVal = 1;
        int roll = random.nextInt(100);
        if (ownDiamonds && roll < 18) cashVal = 10;
        else if (ownGoldBars && roll < 28) cashVal = 5;

        cashItems.add(new CashPickup(spawnStreakLane, -40, cashVal));
        spawnStreakRemaining--;

        boolean canSpawnHazard = (nitroFrames <= 0 && postNitroGraceFrames <= 0);
        if (canSpawnHazard && random.nextInt(100) < 38) {
            int hazardLane = (spawnStreakLane == LANE_LEFT) ? LANE_RIGHT : LANE_LEFT;
            // 32% chance for a themed road obstacle, 68% for an oncoming car
            HazardKind nextKind = (random.nextInt(100) < 32)
                    ? HazardKind.THEMED_OBSTACLE
                    : HazardKind.ONCOMING_CAR;

            if (isSafeToSpawnHazard(hazardLane, nextKind)) {
                Color[] palette = currentTheme.trafficColors;
                Color bodyColor = palette[random.nextInt(palette.length)];
                hazards.add(new RoadHazard(nextKind, hazardLane, -60, bodyColor));
            }
        }
    }

    // Mathematically checks ALL active hazards to guarantee:
    // 1. No obstacle + oncoming car (or any 2 hazards) can ever block both lanes at PLAYER_Y.
    // 2. No faster oncoming car can overtake and clip through a slower obstacle in the same lane.
    private boolean isSafeToSpawnHazard(int lane, HazardKind nextKind) {
        double spawnY = -60.0;
        double candSpeed = (nextKind == HazardKind.ONCOMING_CAR) ? 1.25 : 1.0;
        double candHit = (nextKind == HazardKind.ONCOMING_CAR) ? 58.0 : 46.0;

        double candEnter = ((PLAYER_Y - candHit) - spawnY) / candSpeed;
        double candExit = ((PLAYER_Y + candHit) - spawnY) / candSpeed;

        double oppositeLaneGap = 140.0;
        double sameLaneGap = 115.0;

        for (RoadHazard existing : hazards) {
            double exEnter = ((PLAYER_Y - existing.hitHalfHeight) - existing.y) / existing.speedMult;
            double exExit = ((PLAYER_Y + existing.hitHalfHeight) - existing.y) / existing.speedMult;

            if (existing.lane != lane) {
                boolean separated = (candEnter >= exExit + oppositeLaneGap) || (exEnter >= candExit + oppositeLaneGap);
                if (!separated) {
                    return false;
                }
            } else {
                if (existing.y < spawnY + 150.0) {
                    return false;
                }
                boolean separated = (candEnter >= exExit + sameLaneGap) || (exEnter >= candExit + sameLaneGap);
                if (!separated) {
                    return false;
                }
                if (candSpeed > existing.speedMult) {
                    double scrollToExitScreen = (HEIGHT + 80.0 - existing.y) / existing.speedMult;
                    double candYAtExit = spawnY + (candSpeed * scrollToExitScreen);
                    if (candYAtExit > (HEIGHT + 80.0) - 115.0) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private void switchLane(int targetLane) {
        if (state != GameState.PLAYING) return;

        if (playerLane != targetLane) {
            int previousLane = playerLane;
            playerLane = targetLane;
            copCarY = Math.min(HEIGHT + 115, copCarY + selectedCar.copPushback);
            score += 6;
            spawnBurst(visualPlayerX, PLAYER_Y + 30, 6, 2.2, new Color(203, 213, 225));

            boolean triggeredNearMiss = false;
            for (RoadHazard h : hazards) {
                if (!h.nearMissed && h.lane == previousLane &&
                        h.y > PLAYER_Y - 155 && h.y < PLAYER_Y - h.hitHalfHeight) {
                    h.nearMissed = true;
                    triggeredNearMiss = true;

                    int baseBonus = 15 + ((wantedLevel - 1) * 5);
                    int bonus = baseBonus * cashMultiplier;
                    totalCash += bonus;
                    runCash += bonus;
                    score += 75;
                    copCarY = Math.min(HEIGHT + 115, copCarY + 12.0);

                    spawnBurst(visualPlayerX, PLAYER_Y - 15, 14, 4.0, new Color(250, 204, 21));
                    popups.add(new FloatingText("NEAR MISS! +$" + bonus, visualPlayerX, PLAYER_Y - 42, new Color(250, 204, 21)));
                }
            }

            if (triggeredNearMiss) {
                AudioEngine.playNearMiss();
            } else {
                AudioEngine.playTireScreech();
            }
        }
    }

    private void triggerGameOver(String reason) {
        state = GameState.GAME_OVER;
        gameOverReason = reason;
        leftKeyDown = false;
        rightKeyDown = false;
        triggerShake(14.0);
        spawnBurst(visualPlayerX, PLAYER_Y, 32, 6.8, new Color(249, 115, 22));
        AudioEngine.playCrash();

        if (score > highScore) highScore = score;
        saveProgress();
        updateCursor();
    }

    private void updateJuice() {
        if (shakeIntensity > 0.2) {
            shakeX = (int) Math.round((random.nextDouble() * 2 - 1) * shakeIntensity);
            shakeY = (int) Math.round((random.nextDouble() * 2 - 1) * shakeIntensity);
            shakeIntensity *= 0.84;
        } else {
            shakeIntensity = 0;
            shakeX = 0;
            shakeY = 0;
        }

        Iterator<Particle> pIt = particles.iterator();
        while (pIt.hasNext()) {
            Particle p = pIt.next();
            p.x += p.vx;
            p.y += p.vy;
            p.life--;
            if (p.life <= 0) pIt.remove();
        }

        Iterator<FloatingText> fIt = popups.iterator();
        while (fIt.hasNext()) {
            FloatingText ft = fIt.next();
            ft.y -= 1.2;
            ft.life--;
            if (ft.life <= 0) fIt.remove();
        }
    }

    private void spawnBurst(double x, double y, int count, double speed, Color color) {
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double mag = 0.8 + random.nextDouble() * speed;
            particles.add(new Particle(
                    x, y,
                    Math.cos(angle) * mag,
                    Math.sin(angle) * mag,
                    16 + random.nextInt(12),
                    4 + random.nextInt(4),
                    color
            ));
        }
    }

    private void triggerShake(double amount) {
        shakeIntensity = Math.max(shakeIntensity, amount);
    }

    private void saveProgress() {
        String data = highScore + "," + totalCash + "," +
                (ownNitroTanks ? 1 : 0) + "," +
                (ownGoldBars ? 1 : 0) + "," +
                (ownRadarDetector ? 1 : 0) + "," +
                (ownDiamonds ? 1 : 0) + "," +
                (ownTurboCharger ? 1 : 0) + "," +
                (ownAutoRepairKit ? 1 : 0) + "," +
                (ownJailFreeCard ? 1 : 0) + "," +
                (ownedCars[1] ? 1 : 0) + "," +
                (ownedCars[2] ? 1 : 0) + "," +
                (ownedCars[3] ? 1 : 0) + "," +
                selectedCar.ordinal() + "," +
                (ownOffroadTires ? 1 : 0);
        try {
            Files.writeString(SAVE_FILE, data);
        } catch (IOException ignored) {}
    }

    private void loadProgress() {
        try {
            if (Files.exists(SAVE_FILE)) {
                String[] parts = Files.readString(SAVE_FILE).trim().split(",");
                if (parts.length >= 9) {
                    highScore = Integer.parseInt(parts[0]);
                    totalCash = Integer.parseInt(parts[1]);
                    ownNitroTanks = parts[2].equals("1");
                    ownGoldBars = parts[3].equals("1");
                    ownRadarDetector = parts[4].equals("1");
                    ownDiamonds = parts[5].equals("1");
                    ownTurboCharger = parts[6].equals("1");
                    ownAutoRepairKit = parts[7].equals("1");
                    ownJailFreeCard = parts[8].equals("1");
                }
                if (parts.length >= 13) {
                    ownedCars[1] = parts[9].equals("1");
                    ownedCars[2] = parts[10].equals("1");
                    ownedCars[3] = parts[11].equals("1");
                    int carIdx = Integer.parseInt(parts[12]);
                    if (carIdx >= 0 && carIdx < CarModel.values().length && ownedCars[carIdx]) {
                        selectedCar = CarModel.values()[carIdx];
                    }
                }
                if (parts.length >= 14) {
                    ownOffroadTires = parts[13].equals("1");
                }
            }
        } catch (Exception ignored) {}
    }

    // 8 compact rows fit comfortably between the header and bottom action bar
    private Rectangle getGarageItemRect(int index) {
        int y = 108 + index * 62;
        return new Rectangle(22, y, WIDTH - 44, 46);
    }

    private Rectangle getCarItemRect(int index) {
        int y = 155 + index * 110;
        return new Rectangle(26, y - 34, WIDTH - 52, 86);
    }

    private boolean isHovered(Rectangle r) {
        return mousePos != null && r.contains(mousePos);
    }

    private void drawCenteredString(Graphics2D g2, String text, int centerX, int y) {
        int textWidth = g2.getFontMetrics().stringWidth(text);
        g2.drawString(text, centerX - textWidth / 2, y);
    }

    private void drawMenuButton(Graphics2D g2, Rectangle rect, String text, Color accent, int fontSize) {
        boolean hover = isHovered(rect);
        g2.setColor(hover ? new Color(36, 52, 77) : new Color(22, 32, 52, 235));
        g2.fillRoundRect(rect.x, rect.y, rect.width, rect.height, 10, 10);

        g2.setColor(hover ? accent.brighter() : accent);
        g2.setStroke(new BasicStroke(hover ? 2.2f : 1.5f));
        g2.drawRoundRect(rect.x, rect.y, rect.width, rect.height, 10, 10);
        g2.setStroke(new BasicStroke(1f));

        g2.setFont(new Font("SansSerif", Font.BOLD, fontSize));
        FontMetrics fm = g2.getFontMetrics();
        int textY = rect.y + (rect.height - fm.getHeight()) / 2 + fm.getAscent();
        drawCenteredString(g2, text, rect.x + rect.width / 2, textY);
    }

    private void drawStar(Graphics2D g2, int cx, int cy, int rOuter, int rInner, boolean filled) {
        int[] xs = new int[10];
        int[] ys = new int[10];
        for (int i = 0; i < 10; i++) {
            double angle = -Math.PI / 2 + (i * Math.PI / 5.0);
            int r = (i % 2 == 0) ? rOuter : rInner;
            xs[i] = cx + (int) Math.round(Math.cos(angle) * r);
            ys[i] = cy + (int) Math.round(Math.sin(angle) * r);
        }
        if (filled) {
            g2.setColor(wantedLevel >= 4 ? new Color(248, 113, 113) : new Color(250, 204, 21));
            g2.fillPolygon(xs, ys, 10);
        } else {
            g2.setColor(new Color(71, 85, 105));
            g2.drawPolygon(xs, ys, 10);
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g2.translate(shakeX, shakeY);

        // 1. Two-Lane Themed Highway & Roadside Scenery
        int roadWidth = 240;
        int roadLeft = ROAD_CENTER_X - roadWidth / 2;

        g2.setColor(currentTheme.shoulderColor);
        g2.fillRect(-20, -20, WIDTH + 40, HEIGHT + 40);

        if (currentTheme == HighwayTheme.COASTAL) {
            g2.setColor(new Color(14, 116, 144));
            g2.fillRect(WIDTH - 58, -20, 78, HEIGHT + 40);
            g2.setColor(new Color(186, 230, 253));
            g2.fillRect(WIDTH - 62, -20, 5, HEIGHT + 40);
        }

        int propOffset = (int) Math.round(roadScrollY);
        for (int y = propOffset - 140; y < HEIGHT + 70; y += 140) {
            drawRoadsideProp(g2, 56, y);
            if (currentTheme != HighwayTheme.COASTAL) {
                drawRoadsideProp(g2, WIDTH - 56, y + 70);
            }
        }

        g2.setColor(currentTheme.roadColor);
        g2.fillRect(roadLeft, -20, roadWidth, HEIGHT + 40);

        g2.setColor(currentTheme.edgeStripeColor);
        g2.fillRect(roadLeft + 6, -20, 4, HEIGHT + 40);
        g2.fillRect(roadLeft + roadWidth - 10, -20, 4, HEIGHT + 40);

        g2.setColor(currentTheme.centerDashColor);
        int dashOffset = (int) Math.round(roadScrollY % 70.0);
        for (int y = dashOffset - 70; y < HEIGHT; y += 70) {
            g2.fillRect(ROAD_CENTER_X - 4, y, 3, 38);
            g2.fillRect(ROAD_CENTER_X + 2, y, 3, 38);
        }

        // 2. Render Cash / Gold / Diamond Pickups
        for (CashPickup c : cashItems) {
            int cx = (int) getLaneCenterX(c.lane) - c.size / 2;
            int cy = (int) c.y - c.size / 2;
            if (c.value == 10) {
                g2.setColor(new Color(56, 189, 248));
                int[] px = {cx + c.size / 2, cx + c.size, cx + c.size / 2, cx};
                int[] py = {cy, cy + c.size / 2, cy + c.size, cy + c.size / 2};
                g2.fillPolygon(px, py, 4);
            } else if (c.value == 5) {
                g2.setColor(new Color(250, 204, 21));
                g2.fillRoundRect(cx - 2, cy + 3, c.size + 4, c.size - 6, 4, 4);
                g2.setColor(new Color(254, 240, 138));
                g2.drawRect(cx + 1, cy + 5, c.size - 2, c.size - 10);
            } else {
                g2.setColor(new Color(34, 197, 94));
                g2.fillRoundRect(cx - 2, cy + 4, c.size + 4, c.size - 8, 4, 4);
                g2.setColor(new Color(187, 247, 208));
                g2.fillRect(cx + 6, cy + 4, 6, c.size - 8);
            }
        }

        // 3. Render Nitro Canisters
        for (NitroPickup n : nitros) {
            int nx = (int) getLaneCenterX(n.lane);
            int ny = (int) n.y;
            int glow = (int) (Math.sin(n.pulsePhase) * 3);
            g2.setColor(new Color(56, 189, 248, 90));
            g2.fillOval(nx - 18 - glow, ny - 22 - glow, 36 + glow * 2, 44 + glow * 2);

            g2.setColor(new Color(14, 165, 233));
            g2.fillRoundRect(nx - 10, ny - 16, 20, 32, 8, 8);
            g2.setColor(Color.WHITE);
            g2.setFont(new Font("SansSerif", Font.BOLD, 10));
            drawCenteredString(g2, "N2O", nx, ny + 4);
        }

        // 4. Render Oncoming Traffic & Themed Road Obstacles
        for (RoadHazard h : hazards) {
            int hx = (int) getLaneCenterX(h.lane);
            int hy = (int) h.y;
            if (h.kind == HazardKind.ONCOMING_CAR) {
                drawCar(g2, hx, hy, h.width, h.height, h.bodyColor, true, false);
            } else {
                drawThemedObstacle(g2, hx, hy);
            }
        }

        // 5. Render Player Getaway Car
        int drawPlayerY = (state == GameState.START) ? 535 : PLAYER_Y;
        if (nitroFrames > 0) {
            g2.setColor(new Color(56, 189, 248, 95));
            g2.fillOval((int) visualPlayerX - 30, drawPlayerY - 46, 60, 92);
        }
        Color playerColor = (nitroFrames > 0) ? new Color(56, 189, 248) : selectedCar.color;
        drawCar(g2, (int) visualPlayerX, drawPlayerY, 44, 76, playerColor, false, (state == GameState.START) ? ownOffroadTires : hasOffroadTires);

        // 6. Render Pursuing Police Vehicles (Tier synced only while offscreen)
        if ((state == GameState.PLAYING || state == GameState.PAUSED) && copCarY < HEIGHT + 65) {
            int cy = (int) copCarY;
            drawCopVehicle(g2, (int) getLaneCenterX(LANE_LEFT), cy, displayedCopTier);
            drawCopVehicle(g2, (int) getLaneCenterX(LANE_RIGHT), cy + 12, displayedCopTier);

            g2.setColor(new Color(10, 15, 28, 190));
            g2.fillRoundRect(ROAD_CENTER_X - 70, cy - 64, 140, 20, 8, 8);
            g2.setColor(new Color(248, 113, 113));
            g2.setFont(new Font("SansSerif", Font.BOLD, 12));
            drawCenteredString(g2, "COPS CLOSING IN!", ROAD_CENTER_X, cy - 50);
        }

        // 7. Render Particles & Floating Popups
        for (Particle p : particles) {
            float alpha = Math.max(0f, Math.min(1f, (float) p.life / p.maxLife));
            g2.setColor(new Color(p.color.getRed(), p.color.getGreen(), p.color.getBlue(), (int) (alpha * 225)));
            int sz = Math.max(2, (int) (p.size * alpha));
            g2.fillRoundRect((int) p.x - sz / 2, (int) p.y - sz / 2, sz, sz, 3, 3);
        }

        for (FloatingText ft : popups) {
            float alpha = Math.max(0f, Math.min(1f, (float) ft.life / ft.maxLife));
            g2.setColor(new Color(ft.color.getRed(), ft.color.getGreen(), ft.color.getBlue(), (int) (alpha * 255)));
            g2.setFont(new Font("SansSerif", Font.BOLD, 14));
            drawCenteredString(g2, ft.text, (int) ft.x, (int) ft.y);
        }

        g2.translate(-shakeX, -shakeY);

        // 8. HUD (shown during active & paused runs)
        if (state == GameState.PLAYING || state == GameState.PAUSED) {
            drawActiveHud(g2);
        }

        // 9. Centered Interactive Screen Overlays
        if (state == GameState.START) {
            drawStartOverlay(g2);
        } else if (state == GameState.PAUSED) {
            drawPauseOverlay(g2);
        } else if (state == GameState.GAME_OVER) {
            drawGameOverOverlay(g2);
        } else if (state == GameState.GARAGE) {
            drawGarageOverlay(g2);
        } else if (state == GameState.CARS) {
            drawCarShopOverlay(g2);
        }
    }

    private void drawActiveHud(Graphics2D g2) {
        // Top HUD Bar
        g2.setColor(new Color(10, 15, 28, 195));
        g2.fillRect(0, 0, WIDTH, 66);
        g2.setColor(new Color(51, 65, 85, 190));
        g2.fillRect(0, 66, WIDTH, 1);

        // Left: Distance & Live Best
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("Monospaced", Font.BOLD, 15));
        g2.drawString("DIST: " + score + "m", 14, 25);
        g2.drawString("BEST: " + Math.max(highScore, score) + "m", 14, 49);

        // Center: Theme Banner & 1-5 Wanted Level Stars
        g2.setColor(new Color(203, 213, 225));
        g2.setFont(new Font("SansSerif", Font.BOLD, 11));
        drawCenteredString(g2, currentTheme.label, ROAD_CENTER_X, 20);

        int starStartX = ROAD_CENTER_X - 36;
        for (int s = 1; s <= 5; s++) {
            drawStar(g2, starStartX + (s - 1) * 18, 43, 7, 3, s <= wantedLevel);
        }

        // Right: Cash & Multiplier
        g2.setColor(new Color(74, 222, 128));
        g2.setFont(new Font("Monospaced", Font.BOLD, 15));
        String cashText = "CASH: $" + totalCash;
        g2.drawString(cashText, WIDTH - 14 - g2.getFontMetrics().stringWidth(cashText), 25);

        if (ownRadarDetector) {
            g2.setColor(cashMultiplier > getBaseMultiplier() ? new Color(56, 189, 248) : new Color(148, 163, 184));
            String multiText = "MULTI: " + cashMultiplier + "x";
            g2.drawString(multiText, WIDTH - 14 - g2.getFontMetrics().stringWidth(multiText), 49);
        }

        // Left Status Badges below top bar
        int badgeY = 86;
        g2.setFont(new Font("SansSerif", Font.BOLD, 11));
        drawBadge(g2, selectedCar.name.toUpperCase(), 14, badgeY, selectedCar.color);
        badgeY += 22;

        if (hasOffroadTires) {
            drawBadge(g2, "OFFROAD TIRES READY", 14, badgeY, new Color(245, 158, 11));
            badgeY += 22;
        }
        if (hasAutoRepair) {
            drawBadge(g2, "AUTO REPAIR READY", 14, badgeY, new Color(52, 211, 153));
            badgeY += 22;
        }
        if (hasGetOutOfJail) {
            drawBadge(g2, "GET OUT OF JAIL FREE CARD", 14, badgeY, new Color(250, 204, 21));
            badgeY += 22;
        }
        if (nitroFrames > 0 || postNitroGraceFrames > 0) {
            drawBadge(g2, nitroFrames > 0 ? "NITRO BOOST ACTIVE" : "CLEAR ROAD COOLDOWN", 14, badgeY, new Color(56, 189, 248));
        }

        // Top-Right Clickable Pause Button
        if (state == GameState.PLAYING) {
            boolean hover = isHovered(btnHudPause);
            g2.setColor(hover ? new Color(36, 52, 77, 230) : new Color(10, 15, 28, 195));
            g2.fillRoundRect(btnHudPause.x, btnHudPause.y, btnHudPause.width, btnHudPause.height, 8, 8);
            g2.setColor(hover ? Color.WHITE : new Color(148, 163, 184));
            g2.drawRoundRect(btnHudPause.x, btnHudPause.y, btnHudPause.width, btnHudPause.height, 8, 8);
            g2.fillRect(btnHudPause.x + 10, btnHudPause.y + 7, 4, 14);
            g2.fillRect(btnHudPause.x + 18, btnHudPause.y + 7, 4, 14);
        }

        // Bottom Control Bar
        g2.setColor(new Color(10, 15, 28, 170));
        g2.fillRect(0, HEIGHT - 28, WIDTH, 28);
        g2.setColor(new Color(226, 232, 240));
        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        drawCenteredString(g2, "Click Left/Right or Tap A / D to Switch Lanes   |   [P] Pause", ROAD_CENTER_X, HEIGHT - 10);
    }

    private void drawBadge(Graphics2D g2, String text, int x, int y, Color accent) {
        int w = g2.getFontMetrics().stringWidth(text) + 14;
        g2.setColor(new Color(10, 15, 28, 190));
        g2.fillRoundRect(x, y - 13, w, 18, 6, 6);
        g2.setColor(accent);
        g2.drawString(text, x + 7, y);
    }

    private void drawThemedObstacle(Graphics2D g2, int cx, int cy) {
        switch (currentTheme) {
            case FOREST -> {
                // Fallen Pine Log across lane
                g2.setColor(new Color(92, 54, 24));
                g2.fillRoundRect(cx - 32, cy - 11, 64, 22, 8, 8);
                g2.setColor(new Color(120, 74, 34));
                g2.fillRect(cx - 26, cy - 6, 52, 4);
                g2.setColor(new Color(168, 114, 62));
                g2.fillOval(cx - 32, cy - 10, 10, 20);
                g2.setColor(new Color(34, 139, 74));
                g2.fillOval(cx + 8, cy - 17, 18, 12);
                g2.fillOval(cx - 18, cy + 5, 16, 10);
            }
            case DESERT -> {
                // Red-Rock Boulder Cluster
                g2.setColor(new Color(124, 45, 18));
                int[] bx = {cx - 28, cx - 12, cx + 14, cx + 28, cx + 20, cx - 20};
                int[] by = {cy + 8, cy - 16, cy - 14, cy + 6, cy + 16, cy + 16};
                g2.fillPolygon(bx, by, 6);
                g2.setColor(new Color(180, 83, 38));
                int[] hx = {cx - 18, cx - 8, cx + 10, cx + 14, cx - 10};
                int[] hy = {cy + 4, cy - 11, cy - 10, cy + 4, cy + 9};
                g2.fillPolygon(hx, hy, 5);
                g2.setColor(new Color(217, 119, 6));
                g2.fillOval(cx + 16, cy + 8, 10, 8);
            }
            case MIDNIGHT -> {
                // Flashing Neon Laser Barricade
                boolean pulse = (lightbarPulse / 5) % 2 == 0;
                g2.setColor(pulse ? new Color(236, 72, 153, 120) : new Color(56, 189, 248, 120));
                g2.fillRoundRect(cx - 32, cy - 10, 64, 20, 8, 8);
                g2.setColor(pulse ? new Color(244, 114, 182) : new Color(125, 211, 252));
                g2.fillRect(cx - 26, cy - 3, 52, 6);
                g2.setColor(new Color(30, 41, 59));
                g2.fillRoundRect(cx - 34, cy - 12, 12, 24, 4, 4);
                g2.fillRoundRect(cx + 22, cy - 12, 12, 24, 4, 4);
                g2.setColor(Color.WHITE);
                g2.fillOval(cx - 30, cy - 4, 4, 8);
                g2.fillOval(cx + 26, cy - 4, 4, 8);
            }
            case COASTAL -> {
                // Fallen Palm Trunk & Orange Safety Cones
                g2.setColor(new Color(133, 77, 36));
                g2.fillRoundRect(cx - 30, cy - 8, 56, 16, 8, 8);
                g2.setColor(new Color(22, 163, 74));
                g2.fillOval(cx + 12, cy - 16, 22, 12);
                g2.fillOval(cx + 14, cy + 2, 20, 12);
                g2.setColor(new Color(249, 115, 22));
                g2.fillOval(cx - 28, cy - 15, 12, 12);
                g2.fillOval(cx - 6, cy + 5, 12, 12);
                g2.setColor(Color.WHITE);
                g2.fillOval(cx - 25, cy - 12, 6, 6);
                g2.fillOval(cx - 3, cy + 8, 6, 6);
            }
        }
    }

    private void drawRoadsideProp(Graphics2D g2, int x, int y) {
        switch (currentTheme) {
            case FOREST -> {
                g2.setColor(new Color(14, 38, 25));
                g2.fillOval(x - 18, y - 18, 36, 36);
                g2.setColor(new Color(34, 84, 52));
                g2.fillOval(x - 12, y - 14, 24, 24);
            }
            case DESERT -> {
                g2.setColor(new Color(120, 68, 26));
                g2.fillOval(x - 16, y - 10, 32, 20);
                g2.setColor(new Color(22, 101, 52));
                g2.fillRoundRect(x - 4, y - 16, 8, 24, 4, 4);
                g2.fillRoundRect(x - 10, y - 10, 20, 6, 3, 3);
            }
            case MIDNIGHT -> {
                g2.setColor(new Color(51, 65, 85));
                g2.fillRect(x - 3, y - 3, 6, 6);
                g2.setColor(new Color(236, 72, 153, 85));
                g2.fillOval(x - 16, y - 16, 32, 32);
                g2.setColor(new Color(244, 114, 182));
                g2.fillOval(x - 5, y - 5, 10, 10);
            }
            case COASTAL -> {
                g2.setColor(new Color(120, 53, 15));
                g2.fillRect(x - 3, y - 4, 6, 16);
                g2.setColor(new Color(22, 163, 74));
                g2.fillOval(x - 18, y - 14, 36, 12);
                g2.fillOval(x - 12, y - 20, 24, 16);
            }
        }
    }

    private void drawCar(Graphics2D g2, int cx, int cy, int w, int h, Color body, boolean oncoming, boolean offroadTires) {
        int x = cx - w / 2;
        int y = cy - h / 2;

        // Chunkier rugged tires when Offroad Tires are active on player car
        int tireW = offroadTires ? 6 : 4;
        int tireH = offroadTires ? 16 : 14;
        int tireOffset = offroadTires ? 5 : 3;
        g2.setColor(offroadTires ? new Color(28, 25, 23) : Color.BLACK);
        g2.fillRect(x - tireOffset, y + 9, tireW, tireH);
        g2.fillRect(x + w - 1, y + 9, tireW, tireH);
        g2.fillRect(x - tireOffset, y + h - 25, tireW, tireH);
        g2.fillRect(x + w - 1, y + h - 25, tireW, tireH);

        g2.setColor(body);
        g2.fillRoundRect(x, y, w, h, 12, 12);

        g2.setColor(new Color(15, 23, 42));
        int frontGlassY = oncoming ? y + h - 24 : y + 14;
        int rearGlassY = oncoming ? y + 12 : y + h - 20;
        g2.fillRoundRect(x + 6, frontGlassY, w - 12, 12, 4, 4);
        g2.fillRoundRect(x + 8, rearGlassY, w - 16, 8, 3, 3);

        if (oncoming) {
            g2.setColor(new Color(254, 240, 138));
            g2.fillOval(x + 5, y + h - 6, 8, 5);
            g2.fillOval(x + w - 13, y + h - 6, 8, 5);
        } else {
            g2.setColor(new Color(239, 68, 68));
            g2.fillRect(x + 5, y + h - 4, 9, 4);
            g2.fillRect(x + w - 14, y + h - 4, 9, 4);
        }
    }

    // Distinct Police Vehicles for Wanted Stars 1 through 5
    private void drawCopVehicle(Graphics2D g2, int cx, int cy, int tier) {
        boolean redFlash = (lightbarPulse / 6) % 2 == 0;
        Color flashA = redFlash ? Color.RED : Color.BLUE;
        Color flashB = redFlash ? Color.BLUE : Color.RED;

        switch (tier) {
            case 2 -> {
                // 2★ Highway Interceptor (Sleek navy/silver pursuit coupe)
                int w = 44, h = 78;
                int x = cx - w / 2, y = cy - h / 2;
                drawTires(g2, x, y, w, h);
                g2.setColor(new Color(30, 58, 138));
                g2.fillRoundRect(x, y, w, h, 14, 14);
                g2.setColor(new Color(203, 213, 225));
                g2.fillRect(cx - 5, y + 2, 10, h - 4);
                g2.setColor(new Color(15, 23, 42));
                g2.fillRoundRect(x + 6, y + 15, w - 12, 12, 4, 4);
                g2.setColor(flashA);
                g2.fillRect(x + 4, y + 32, w / 2 - 4, 6);
                g2.setColor(flashB);
                g2.fillRect(cx, y + 32, w / 2 - 4, 6);
            }
            case 3 -> {
                // 3★ Unmarked Enforcer SUV (Stealth matte black with hidden strobes)
                int w = 48, h = 80;
                int x = cx - w / 2, y = cy - h / 2;
                drawTires(g2, x, y, w, h);
                g2.setColor(new Color(24, 24, 27));
                g2.fillRoundRect(x, y, w, h, 10, 10);
                g2.setColor(new Color(39, 39, 42));
                g2.fillRoundRect(x + 5, y + 18, w - 10, h - 30, 6, 6);
                g2.setColor(flashA);
                g2.fillRect(x + 6, y + 2, 12, 4);
                g2.fillRect(x + 8, y + 14, 11, 4);
                g2.setColor(flashB);
                g2.fillRect(x + w - 18, y + 2, 12, 4);
                g2.fillRect(x + w - 19, y + 14, 11, 4);
            }
            case 4 -> {
                // 4★ SWAT Armored Van (Heavy slate-gray tactical van with ramming bumper)
                int w = 52, h = 84;
                int x = cx - w / 2, y = cy - h / 2;
                drawTires(g2, x, y, w, h);
                g2.setColor(new Color(51, 65, 85));
                g2.fillRoundRect(x, y, w, h, 8, 8);
                g2.setColor(new Color(148, 163, 184));
                g2.fillRect(x + 4, y - 3, w - 8, 5);
                g2.setColor(new Color(15, 23, 42));
                g2.fillRect(x + 7, y + 12, w - 14, 9);
                g2.setColor(new Color(30, 41, 59));
                g2.fillOval(cx - 10, cy + 2, 20, 20);
                g2.setColor(flashA);
                g2.fillRect(x + 6, y + 25, w / 2 - 7, 6);
                g2.setColor(flashB);
                g2.fillRect(cx + 1, y + 25, w / 2 - 7, 6);
            }
            case 5 -> {
                // 5★ Tactical Heavy Truck (Wide military olive/charcoal armored humvee)
                int w = 54, h = 86;
                int x = cx - w / 2, y = cy - h / 2;
                drawTires(g2, x, y, w, h);
                g2.setColor(new Color(45, 58, 42));
                g2.fillRoundRect(x, y, w, h, 6, 6);
                g2.setColor(new Color(30, 41, 30));
                g2.fillRect(x + 4, y - 4, w - 8, 6);
                g2.fillRect(x + 7, y + 24, w - 14, 42);
                g2.setColor(new Color(15, 23, 42));
                g2.fillRect(x + 7, y + 12, 18, 9);
                g2.fillRect(cx + 2, y + 12, 18, 9);
                g2.setColor(new Color(100, 116, 139));
                g2.drawOval(cx - 11, cy + 4, 22, 22);
                g2.setColor(flashA);
                g2.fillRect(x + 4, y + 24, 14, 5);
                g2.fillRect(x + w - 18, y + h - 10, 14, 5);
                g2.setColor(flashB);
                g2.fillRect(x + w - 18, y + 24, 14, 5);
                g2.fillRect(x + 4, y + h - 10, 14, 5);
            }
            default -> {
                // 1★ Classic Patrol Cruiser (Black & white sedan)
                int w = 44, h = 74;
                int x = cx - w / 2, y = cy - h / 2;
                drawTires(g2, x, y, w, h);
                g2.setColor(new Color(15, 23, 42));
                g2.fillRoundRect(x, y, w, h, 12, 12);
                g2.setColor(Color.WHITE);
                g2.fillRect(x + 3, y + 22, w - 6, 28);
                g2.setColor(flashA);
                g2.fillRect(x + 6, y + 32, w / 2 - 6, 6);
                g2.setColor(flashB);
                g2.fillRect(cx, y + 32, w / 2 - 6, 6);
            }
        }
    }

    private void drawTires(Graphics2D g2, int x, int y, int w, int h) {
        g2.setColor(Color.BLACK);
        g2.fillRect(x - 3, y + 10, 4, 15);
        g2.fillRect(x + w - 1, y + 10, 4, 15);
        g2.fillRect(x - 3, y + h - 25, 4, 15);
        g2.fillRect(x + w - 1, y + h - 25, 4, 15);
    }

    private void drawStartOverlay(Graphics2D g2) {
        g2.setColor(new Color(10, 15, 28, 175));
        g2.fillRect(0, 0, WIDTH, HEIGHT);

        // Centered Title Banner
        g2.setColor(new Color(249, 115, 22));
        g2.setFont(new Font("SansSerif", Font.BOLD, 40));
        drawCenteredString(g2, "HIGHWAY", ROAD_CENTER_X, 118);
        g2.setColor(Color.WHITE);
        drawCenteredString(g2, "GETAWAY", ROAD_CENTER_X, 160);

        g2.setColor(new Color(148, 163, 184));
        g2.setFont(new Font("SansSerif", Font.BOLD, 12));
        drawCenteredString(g2, currentTheme.label + "  •  WRONG-WAY PURSUIT", ROAD_CENTER_X, 186);

        // Centered Saved Stats Card
        int cardW = 300;
        int cardX = ROAD_CENTER_X - cardW / 2;
        g2.setColor(new Color(15, 23, 42, 225));
        g2.fillRoundRect(cardX, 212, cardW, 96, 14, 14);
        g2.setColor(new Color(51, 65, 85));
        g2.drawRoundRect(cardX, 212, cardW, 96, 14, 14);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("Monospaced", Font.BOLD, 16));
        drawCenteredString(g2, "BEST RUN: " + highScore + "m", ROAD_CENTER_X, 243);
        g2.setColor(new Color(74, 222, 128));
        drawCenteredString(g2, "STASH: $" + totalCash, ROAD_CENTER_X, 269);
        g2.setColor(selectedCar.color);
        g2.setFont(new Font("SansSerif", Font.BOLD, 13));
        drawCenteredString(g2, "EQUIPPED: " + selectedCar.name.toUpperCase(), ROAD_CENTER_X, 294);

        // Clickable Start Buttons (above idling car at y=535)
        drawMenuButton(g2, btnStartDrive, "HIT THE HIGHWAY  [SPACE]", new Color(56, 189, 248), 16);
        drawMenuButton(g2, btnStartGarage, "UPGRADES [G]", new Color(250, 204, 21), 13);
        drawMenuButton(g2, btnStartCars, "CARS [C]", new Color(192, 132, 252), 13);

        g2.setColor(new Color(203, 213, 225));
        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        drawCenteredString(g2, "Click Left/Right or tap A / D to dodge traffic & outrun the cops!", ROAD_CENTER_X, 655);
    }

    private void drawPauseOverlay(Graphics2D g2) {
        g2.setColor(new Color(10, 15, 28, 195));
        g2.fillRect(0, 0, WIDTH, HEIGHT);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 34));
        drawCenteredString(g2, "PAUSED", ROAD_CENTER_X, 215);

        g2.setColor(new Color(148, 163, 184));
        g2.setFont(new Font("SansSerif", Font.PLAIN, 14));
        drawCenteredString(g2, "Distance: " + score + "m   |   Wanted: " + wantedLevel + "★", ROAD_CENTER_X, 248);

        drawMenuButton(g2, btnPauseResume, "RESUME  [P]", new Color(56, 189, 248), 16);
        drawMenuButton(g2, btnPauseRestart, "RESTART RUN  [R]", new Color(250, 204, 21), 15);
        drawMenuButton(g2, btnPauseTitle, "TITLE SCREEN  [T]", new Color(248, 113, 113), 15);
    }

    private void drawGameOverOverlay(Graphics2D g2) {
        g2.setColor(new Color(0, 0, 0, 195));
        g2.fillRect(0, 0, WIDTH, HEIGHT);

        g2.setColor(new Color(248, 113, 113));
        g2.setFont(new Font("SansSerif", Font.BOLD, 25));
        drawCenteredString(g2, gameOverReason, ROAD_CENTER_X, 205);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.PLAIN, 16));
        drawCenteredString(g2, "Distance: " + score + "m   |   Best: " + highScore + "m", ROAD_CENTER_X, 248);
        g2.setColor(new Color(74, 222, 128));
        drawCenteredString(g2, "Run Loot: +$" + runCash + "   |   Stash: $" + totalCash, ROAD_CENTER_X, 276);
        g2.setColor(new Color(250, 204, 21));
        g2.setFont(new Font("SansSerif", Font.BOLD, 13));
        drawCenteredString(g2, "Peak Wanted Level: " + wantedLevel + "★", ROAD_CENTER_X, 304);

        drawMenuButton(g2, btnOverRetry, "DRIVE AGAIN  [R]", new Color(56, 189, 248), 16);
        drawMenuButton(g2, btnOverGarage, "UPGRADES [G]", new Color(250, 204, 21), 13);
        drawMenuButton(g2, btnOverCars, "CARS [C]", new Color(192, 132, 252), 13);
        drawMenuButton(g2, btnOverTitle, "TITLE SCREEN [ESC]", new Color(148, 163, 184), 13);
    }

    private void drawGarageOverlay(Graphics2D g2) {
        g2.setColor(new Color(15, 23, 42, 245));
        g2.fillRect(0, 0, WIDTH, HEIGHT);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 24));
        drawCenteredString(g2, "CHOP-SHOP GARAGE", ROAD_CENTER_X, 46);

        g2.setColor(new Color(74, 222, 128));
        g2.setFont(new Font("Monospaced", Font.BOLD, 17));
        drawCenteredString(g2, "STASH: $" + totalCash, ROAD_CENTER_X, 76);

        drawGarageItem(g2, 0, "Nitro Canisters (Invincible Boost)", 250, ownNitroTanks);
        drawGarageItem(g2, 1, "Gold Bars (5x Value Loot)", 750, ownGoldBars);
        drawGarageItem(g2, 2, "Police Scanner (Streak Multiplier)", 1800, ownRadarDetector);
        drawGarageItem(g2, 3, "Diamond Cases (10x Value Loot)", 3500, ownDiamonds);
        drawGarageItem(g2, 4, "Twin-Turbo (Min 2x Multiplier)", 6000, ownTurboCharger);
        drawGarageItem(g2, 5, "Offroad Tires (1 Free Obstacle Hit)", 7500, ownOffroadTires);
        drawGarageItem(g2, 6, "Auto Repair Kit (1 Free Car Crash)", 9500, ownAutoRepairKit);
        drawGarageItem(g2, 7, "Get Out of Jail Free Card (1 Cop Escape)", 12500, ownJailFreeCard);

        drawMenuButton(g2, btnShopBack, "BACK [ESC]", new Color(148, 163, 184), 13);
        drawMenuButton(g2, btnShopSwitch, "DEALERSHIP [C]", new Color(192, 132, 252), 13);
        drawMenuButton(g2, btnShopDrive, "DRIVE [R]", new Color(56, 189, 248), 13);
    }

    private void drawGarageItem(Graphics2D g2, int index, String name, int cost, boolean owned) {
        Rectangle r = getGarageItemRect(index);
        boolean hover = isHovered(r);

        if (owned) {
            g2.setColor(new Color(22, 56, 44));
        } else {
            g2.setColor(hover ? new Color(44, 58, 82) : new Color(30, 41, 59));
        }
        g2.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);

        if (!owned && hover) {
            g2.setColor(totalCash >= cost ? new Color(250, 204, 21) : new Color(100, 116, 139));
            g2.drawRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        }

        g2.setFont(new Font("SansSerif", Font.BOLD, 12));
        FontMetrics fm = g2.getFontMetrics();
        int textY = r.y + (r.height - fm.getHeight()) / 2 + fm.getAscent();

        g2.setColor(Color.WHITE);
        g2.drawString("[" + (index + 1) + "] " + name, r.x + 12, textY);

        String rightLabel = owned ? "OWNED" : "$" + cost;
        g2.setColor(owned ? new Color(74, 222, 128) : (totalCash >= cost ? new Color(250, 204, 21) : new Color(148, 163, 184)));
        int labelW = fm.stringWidth(rightLabel);
        g2.drawString(rightLabel, r.x + r.width - 12 - labelW, textY);
    }

    private void drawCarShopOverlay(Graphics2D g2) {
        g2.setColor(new Color(15, 23, 42, 245));
        g2.fillRect(0, 0, WIDTH, HEIGHT);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 24));
        drawCenteredString(g2, "GETAWAY CAR DEALERSHIP", ROAD_CENTER_X, 52);

        g2.setColor(new Color(74, 222, 128));
        g2.setFont(new Font("Monospaced", Font.BOLD, 18));
        drawCenteredString(g2, "STASH: $" + totalCash, ROAD_CENTER_X, 84);

        CarModel[] models = CarModel.values();
        for (int i = 0; i < models.length; i++) {
            CarModel m = models[i];
            Rectangle r = getCarItemRect(i);
            boolean isSelected = (selectedCar == m);
            boolean isOwned = ownedCars[i];
            boolean hover = isHovered(r);

            if (isSelected) {
                g2.setColor(new Color(30, 58, 82));
            } else {
                g2.setColor(hover ? new Color(44, 58, 82) : new Color(30, 41, 59));
            }
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 12, 12);

            if (hover || isSelected) {
                g2.setColor(isSelected ? new Color(56, 189, 248) : new Color(148, 163, 184));
                g2.drawRoundRect(r.x, r.y, r.width, r.height, 12, 12);
            }

            // Mini getaway car preview
            drawCar(g2, r.x + 32, r.y + r.height / 2, 28, 50, m.color, false, ownOffroadTires);

            g2.setColor(Color.WHITE);
            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            g2.drawString("[" + (i + 1) + "] " + m.name, r.x + 64, r.y + 30);

            g2.setColor(new Color(148, 163, 184));
            g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
            String stats = String.format("Cop Escape: +%.0f   |   Nitro: %.1fs", m.copPushback, m.nitroDuration / 60.0);
            g2.drawString(stats, r.x + 64, r.y + 56);

            String statusText;
            if (isSelected) {
                g2.setColor(new Color(56, 189, 248));
                statusText = "EQUIPPED";
            } else if (isOwned) {
                g2.setColor(new Color(74, 222, 128));
                statusText = "SELECT";
            } else {
                g2.setColor(totalCash >= m.cost ? new Color(250, 204, 21) : new Color(148, 163, 184));
                statusText = "$" + m.cost;
            }
            g2.setFont(new Font("SansSerif", Font.BOLD, 14));
            int statusW = g2.getFontMetrics().stringWidth(statusText);
            g2.drawString(statusText, r.x + r.width - 14 - statusW, r.y + 44);
        }

        drawMenuButton(g2, btnShopBack, "BACK [ESC]", new Color(148, 163, 184), 13);
        drawMenuButton(g2, btnShopSwitch, "UPGRADES [G]", new Color(250, 204, 21), 13);
        drawMenuButton(g2, btnShopDrive, "DRIVE [R]", new Color(56, 189, 248), 13);
    }

    private void tryBuyGarage(int slot) {
        if (slot == 1 && !ownNitroTanks && totalCash >= 250) { totalCash -= 250; ownNitroTanks = true; }
        else if (slot == 2 && !ownGoldBars && totalCash >= 750) { totalCash -= 750; ownGoldBars = true; }
        else if (slot == 3 && !ownRadarDetector && totalCash >= 1800) { totalCash -= 1800; ownRadarDetector = true; }
        else if (slot == 4 && !ownDiamonds && totalCash >= 3500) { totalCash -= 3500; ownDiamonds = true; }
        else if (slot == 5 && !ownTurboCharger && totalCash >= 6000) { totalCash -= 6000; ownTurboCharger = true; }
        else if (slot == 6 && !ownOffroadTires && totalCash >= 7500) { totalCash -= 7500; ownOffroadTires = true; }
        else if (slot == 7 && !ownAutoRepairKit && totalCash >= 9500) { totalCash -= 9500; ownAutoRepairKit = true; }
        else if (slot == 8 && !ownJailFreeCard && totalCash >= 12500) { totalCash -= 12500; ownJailFreeCard = true; }
        else return;

        AudioEngine.playPurchase();
        saveProgress();
    }

    private void tryBuyOrSelectCar(int idx) {
        CarModel[] models = CarModel.values();
        if (idx < 0 || idx >= models.length) return;

        if (ownedCars[idx]) {
            selectedCar = models[idx];
            AudioEngine.playTireScreech();
            saveProgress();
        } else if (totalCash >= models[idx].cost) {
            totalCash -= models[idx].cost;
            ownedCars[idx] = true;
            selectedCar = models[idx];
            AudioEngine.playPurchase();
            saveProgress();
        }
    }

    private void togglePause() {
        if (state == GameState.PLAYING) {
            state = GameState.PAUSED;
            leftKeyDown = false;
            rightKeyDown = false;
            AudioEngine.playClick();
            updateCursor();
        } else if (state == GameState.PAUSED) {
            state = GameState.PLAYING;
            AudioEngine.playClick();
            updateCursor();
        }
    }

    private void updateCursor() {
        boolean overClickable = false;
        if (state == GameState.START) {
            overClickable = isHovered(btnStartDrive) || isHovered(btnStartGarage) || isHovered(btnStartCars);
        } else if (state == GameState.PLAYING) {
            overClickable = isHovered(btnHudPause);
        } else if (state == GameState.PAUSED) {
            overClickable = isHovered(btnPauseResume) || isHovered(btnPauseRestart) || isHovered(btnPauseTitle);
        } else if (state == GameState.GAME_OVER) {
            overClickable = isHovered(btnOverRetry) || isHovered(btnOverGarage) || isHovered(btnOverCars) || isHovered(btnOverTitle);
        } else if (state == GameState.GARAGE) {
            overClickable = isHovered(btnShopBack) || isHovered(btnShopSwitch) || isHovered(btnShopDrive);
            for (int i = 0; i < 8 && !overClickable; i++) {
                if (isHovered(getGarageItemRect(i))) overClickable = true;
            }
        } else if (state == GameState.CARS) {
            overClickable = isHovered(btnShopBack) || isHovered(btnShopSwitch) || isHovered(btnShopDrive);
            for (int i = 0; i < CarModel.values().length && !overClickable; i++) {
                if (isHovered(getCarItemRect(i))) overClickable = true;
            }
        }
        setCursor(Cursor.getPredefinedCursor(overClickable ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
    }

    // Keyboard Controls
    @Override
    public void keyPressed(KeyEvent e) {
        int code = e.getKeyCode();

        if (state == GameState.START) {
            if (code == KeyEvent.VK_SPACE || code == KeyEvent.VK_ENTER || code == KeyEvent.VK_R) {
                startNewRun(true);
            } else if (code == KeyEvent.VK_G || code == KeyEvent.VK_S) {
                returnStateAfterShop = GameState.START;
                state = GameState.GARAGE;
                AudioEngine.playClick();
            } else if (code == KeyEvent.VK_C) {
                returnStateAfterShop = GameState.START;
                state = GameState.CARS;
                AudioEngine.playClick();
            }
        } else if (state == GameState.PLAYING) {
            if (code == KeyEvent.VK_P || code == KeyEvent.VK_ESCAPE) {
                togglePause();
            } else if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_A) {
                if (!leftKeyDown) {
                    leftKeyDown = true;
                    switchLane(LANE_LEFT);
                }
            } else if (code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_D) {
                if (!rightKeyDown) {
                    rightKeyDown = true;
                    switchLane(LANE_RIGHT);
                }
            }
        } else if (state == GameState.PAUSED) {
            if (code == KeyEvent.VK_P || code == KeyEvent.VK_ESCAPE || code == KeyEvent.VK_SPACE) {
                togglePause();
            } else if (code == KeyEvent.VK_R) {
                startNewRun(false);
            } else if (code == KeyEvent.VK_T) {
                returnToTitle();
            }
        } else if (state == GameState.GAME_OVER) {
            if (code == KeyEvent.VK_R || code == KeyEvent.VK_SPACE) {
                startNewRun(false);
            } else if (code == KeyEvent.VK_G || code == KeyEvent.VK_S) {
                returnStateAfterShop = GameState.GAME_OVER;
                state = GameState.GARAGE;
                AudioEngine.playClick();
            } else if (code == KeyEvent.VK_C) {
                returnStateAfterShop = GameState.GAME_OVER;
                state = GameState.CARS;
                AudioEngine.playClick();
            } else if (code == KeyEvent.VK_ESCAPE) {
                returnToTitle();
            }
        } else if (state == GameState.GARAGE) {
            if (code >= KeyEvent.VK_1 && code <= KeyEvent.VK_8) {
                tryBuyGarage(code - KeyEvent.VK_0);
            } else if (code == KeyEvent.VK_C) {
                state = GameState.CARS;
                AudioEngine.playClick();
            } else if (code == KeyEvent.VK_R) {
                startNewRun(returnStateAfterShop == GameState.START);
            } else if (code == KeyEvent.VK_ESCAPE) {
                state = returnStateAfterShop;
                AudioEngine.playClick();
            }
        } else if (state == GameState.CARS) {
            if (code >= KeyEvent.VK_1 && code <= KeyEvent.VK_4) {
                tryBuyOrSelectCar(code - KeyEvent.VK_1);
            } else if (code == KeyEvent.VK_G) {
                state = GameState.GARAGE;
                AudioEngine.playClick();
            } else if (code == KeyEvent.VK_R) {
                startNewRun(returnStateAfterShop == GameState.START);
            } else if (code == KeyEvent.VK_ESCAPE) {
                state = returnStateAfterShop;
                AudioEngine.playClick();
            }
        }
        updateCursor();
    }

    @Override
    public void keyReleased(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_A) {
            leftKeyDown = false;
        } else if (code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_D) {
            rightKeyDown = false;
        }
    }

    @Override public void keyTyped(KeyEvent e) {}

    // Mouse Controls for All Menus, Shops & Highway Steering
    @Override
    public void mousePressed(MouseEvent e) {
        Point p = e.getPoint();
        mousePos = p;
        requestFocusInWindow();

        if (state == GameState.START) {
            if (btnStartDrive.contains(p)) {
                startNewRun(true);
            } else if (btnStartGarage.contains(p)) {
                returnStateAfterShop = GameState.START;
                state = GameState.GARAGE;
                AudioEngine.playClick();
            } else if (btnStartCars.contains(p)) {
                returnStateAfterShop = GameState.START;
                state = GameState.CARS;
                AudioEngine.playClick();
            }
        } else if (state == GameState.PLAYING) {
            if (btnHudPause.contains(p)) {
                togglePause();
            } else if (p.y > 66) {
                switchLane(p.x < ROAD_CENTER_X ? LANE_LEFT : LANE_RIGHT);
            }
        } else if (state == GameState.PAUSED) {
            if (btnPauseResume.contains(p)) {
                togglePause();
            } else if (btnPauseRestart.contains(p)) {
                startNewRun(false);
            } else if (btnPauseTitle.contains(p)) {
                returnToTitle();
            }
        } else if (state == GameState.GAME_OVER) {
            if (btnOverRetry.contains(p)) {
                startNewRun(false);
            } else if (btnOverGarage.contains(p)) {
                returnStateAfterShop = GameState.GAME_OVER;
                state = GameState.GARAGE;
                AudioEngine.playClick();
            } else if (btnOverCars.contains(p)) {
                returnStateAfterShop = GameState.GAME_OVER;
                state = GameState.CARS;
                AudioEngine.playClick();
            } else if (btnOverTitle.contains(p)) {
                returnToTitle();
            }
        } else if (state == GameState.GARAGE) {
            if (btnShopBack.contains(p)) {
                state = returnStateAfterShop;
                AudioEngine.playClick();
            } else if (btnShopSwitch.contains(p)) {
                state = GameState.CARS;
                AudioEngine.playClick();
            } else if (btnShopDrive.contains(p)) {
                startNewRun(returnStateAfterShop == GameState.START);
            } else {
                for (int i = 0; i < 8; i++) {
                    if (getGarageItemRect(i).contains(p)) {
                        tryBuyGarage(i + 1);
                        break;
                    }
                }
            }
        } else if (state == GameState.CARS) {
            if (btnShopBack.contains(p)) {
                state = returnStateAfterShop;
                AudioEngine.playClick();
            } else if (btnShopSwitch.contains(p)) {
                state = GameState.GARAGE;
                AudioEngine.playClick();
            } else if (btnShopDrive.contains(p)) {
                startNewRun(returnStateAfterShop == GameState.START);
            } else {
                for (int i = 0; i < CarModel.values().length; i++) {
                    if (getCarItemRect(i).contains(p)) {
                        tryBuyOrSelectCar(i);
                        break;
                    }
                }
            }
        }
        updateCursor();
    }

    @Override
    public void mouseMoved(MouseEvent e) {
        mousePos = e.getPoint();
        updateCursor();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        mousePos = e.getPoint();
        updateCursor();
    }

    @Override
    public void mouseExited(MouseEvent e) {
        mousePos = new Point(-1, -1);
        updateCursor();
    }

    @Override public void mouseClicked(MouseEvent e) {}
    @Override public void mouseReleased(MouseEvent e) {}
    @Override public void mouseEntered(MouseEvent e) {}

    // Real-Time SFX Mixer (One-Shot Effects Only)
    private static class AudioEngine {
        private static final float SAMPLE_RATE = 22050f;
        private static final List<ActiveSfx> activeSfx = new ArrayList<>();
        private static boolean initialized = false;

        private static class ActiveSfx {
            final byte[] samples;
            int cursor = 0;
            ActiveSfx(byte[] samples) { this.samples = samples; }
        }

        static synchronized void init() {
            if (initialized) return;
            initialized = true;

            Thread mixerThread = new Thread(() -> {
                try {
                    AudioFormat format = new AudioFormat(SAMPLE_RATE, 8, 1, true, false);
                    DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
                    if (!AudioSystem.isLineSupported(info)) return;

                    try (SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info)) {
                        int chunkSamples = 512;
                        line.open(format, chunkSamples * 4);
                        line.start();

                        byte[] mixBuffer = new byte[chunkSamples];

                        while (!Thread.currentThread().isInterrupted()) {
                            for (int i = 0; i < chunkSamples; i++) {
                                double mixedSample = 0.0;

                                synchronized (activeSfx) {
                                    Iterator<ActiveSfx> it = activeSfx.iterator();
                                    while (it.hasNext()) {
                                        ActiveSfx sfx = it.next();
                                        if (sfx.cursor < sfx.samples.length) {
                                            mixedSample += (sfx.samples[sfx.cursor++] / 127.0);
                                        } else {
                                            it.remove();
                                        }
                                    }
                                }

                                double clamped = Math.max(-0.98, Math.min(0.98, mixedSample));
                                mixBuffer[i] = (byte) (clamped * 127.0);
                            }

                            line.write(mixBuffer, 0, chunkSamples);
                        }
                    }
                } catch (Exception ignored) {}
            }, "RealTimeAudioEngine");
            mixerThread.setDaemon(true);
            mixerThread.start();
        }

        static void playClick() { trigger(synth(740, 880, 30, 0.14, false)); }
        static void playTireScreech() { trigger(synth(560, 380, 45, 0.22, true)); }
        static void playCash(int multi) { trigger(synth(660 + multi * 40, 980 + multi * 50, 55, 0.24, false)); }
        static void playNearMiss() { trigger(synth(520, 1280, 130, 0.28, false)); }
        static void playWantedUp() { trigger(synth(440, 880, 180, 0.25, false)); }
        static void playNitro() { trigger(synth(240, 1180, 220, 0.30, true)); }
        static void playRam() { trigger(synth(175, 70, 95, 0.28, true)); }
        static void playPowerupSave() { trigger(synth(540, 240, 170, 0.28, false)); }
        static void playPurchase() { trigger(synth(523, 784, 140, 0.25, false)); }
        static void playCrash() { trigger(synth(210, 48, 280, 0.36, true)); }

        private static void trigger(byte[] data) {
            synchronized (activeSfx) {
                if (activeSfx.size() > 5) activeSfx.remove(0);
                activeSfx.add(new ActiveSfx(data));
            }
        }

        private static byte[] synth(double startHz, double endHz, int durationMs, double volume, boolean noise) {
            int samples = (int) ((durationMs / 1000.0) * SAMPLE_RATE);
            byte[] buffer = new byte[samples];
            double phase = 0.0;
            Random rng = new Random();

            for (int i = 0; i < samples; i++) {
                double progress = (double) i / samples;
                double freq = startHz + (endHz - startHz) * progress;
                double envelope = 1.0 - progress;

                double wave = noise
                        ? ((Math.sin(phase) >= 0 ? 1.0 : -1.0) * 0.42 + (rng.nextDouble() * 2 - 1) * 0.58)
                        : (Math.sin(phase) >= 0 ? 1.0 : -1.0);

                buffer[i] = (byte) (wave * envelope * volume * 127.0);
                phase += (2.0 * Math.PI * freq) / SAMPLE_RATE;
            }
            return buffer;
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Highway Getaway");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setResizable(false);
            frame.add(new HighwayGetaway());
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}