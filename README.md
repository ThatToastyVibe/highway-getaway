# Highway Getaway

A fast-paced, wrong-way endless pursuit arcade game built in pure Java Swing with procedural 2D graphics, real-time synthesized sound effects, unlockable getaway cars, and persistent garage upgrades.

---

## Features

* **Wrong-Way Endless Pursuit:** Weave between two lanes of oncoming traffic while outrunning pursuing police units that close in if you stay in one lane too long.
* **5-Star Wanted System:** Survive longer distances (`4,000m` to `30,000m`) to escalate your Wanted Level from `1★` to `5★`, bringing in faster law enforcement tiers—Patrol Cruisers, Highway Interceptors, Unmarked SUVs, SWAT Armored Vans, and Tactical Heavy Trucks.
* **4 Randomized Highway Themes:** Every run drops you into **Forest Highway**, **Mojave Desert**, **Midnight Neon**, or **Coastal Highway**, each with unique scenery and themed road obstacles (fallen logs, boulders, neon laser barricades, and coastal debris).
* **Near-Miss & Streak Economy:** Pull off last-second dodges for instant Near-Miss cash payouts, chain cash pickups for up to a `6×` multiplier, and stash your loot between runs.
* **Chop-Shop Garage & Car Dealership:** Spend your saved stash on 8 permanent upgrades and 4 unlockable getaway vehicles with distinct handling, cop pushback, and Nitro boost durations.
* **Zero External Dependencies:** Single-file Java application using built-in Java Swing (`Graphics2D`) and a real-time software audio synthesizer.

---

## Controls

| Action | Keyboard | Mouse |
| :--- | :--- | :--- |
| **Switch Left / Right Lane** | `A` / `D` or `Left` / `Right` Arrow | Click left or right side of the highway |
| **Start / Restart Run** | `Space`, `Enter`, or `R` | Click on-screen button |
| **Pause / Resume** | `P` or `Esc` | Click the top-right `\|\|` button |
| **Open Chop-Shop Garage** | `G` | Click **UPGRADES** |
| **Open Car Dealership** | `C` | Click **CARS** |
| **Buy / Equip Shop Items** | `1` – `8` (Garage) / `1` – `4` (Cars) | Click any item card |

---

## How to Run

### Requirements
* **Java 21 or newer** (JDK or JRE, such as [Eclipse Temurin](https://adoptium.net/))

### Option 1: Run the Pre-Built JAR (Recommended)
1. Download `Highway Getaway.jar` from the **Releases** page.
2. Double-click `Highway Getaway.jar`, or run it from a terminal:
   ```bash
   java -jar "Highway Getaway.jar"
   ```
   *(Progress is saved automatically to `highway_getaway_save.dat` in the same folder.)*

### Option 2: Compile from Source
```bash
mkdir build
javac --release 21 -d build HighwayGetaway.java
jar --create --file "Highway Getaway.jar" --main-class HighwayGetaway -C build .
java -jar "Highway Getaway.jar"
```

---

## Garage Upgrades & Vehicles

### Chop-Shop Upgrades
1. **Nitro Canisters (`$250`)** – Spawns Nitro pickups that grant temporary invincibility, traffic ramming, and a clear-road cooldown afterward.
2. **Gold Bars (`$750`)** – Spawns `5×` value gold bars on the highway.
3. **Police Scanner (`$1,800`)** – Unlocks a cash streak multiplier (`+1×` every 10 consecutive pickups, up to `6×`).
4. **Diamond Cases (`$3,500`)** – Spawns `10×` value diamonds on the highway.
5. **Twin-Turbo (`$6,000`)** – Raises your minimum streak multiplier floor to `2×`.
6. **Offroad Tires (`$7,500`)** – Smashes through **1 themed road obstacle** per run without crashing.
7. **Auto Repair Kit (`$9,500`)** – Absorbs **1 oncoming car collision** per run.
8. **Get Out of Jail Free Card (`$12,500`)** – Pushes pursuing cops offscreen once per run if they catch your bumper.

### Getaway Vehicles
* **Street Coupe (`Free`)** – Balanced starter handling and Nitro duration.
* **V8 Muscle (`$1,500`)** – Stronger cop pushback and longer Nitro boost.
* **JDM Tuner (`$5,000`)** – Snappy lane-switching and extended Nitro.
* **Apex Supercar (`$15,000`)** – Maximum steering response, cop escape distance, and Nitro duration.